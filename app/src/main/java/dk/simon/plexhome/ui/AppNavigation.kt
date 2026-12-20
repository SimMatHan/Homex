package dk.simon.plexhome.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.RectangleShape
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.navArgument
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import dk.simon.plexhome.AppContainer
import dk.simon.plexhome.domain.MediaItem
import dk.simon.plexhome.domain.MediaType
import dk.simon.plexhome.ui.detail.DetailScreen
import dk.simon.plexhome.ui.detail.DetailViewModel
import dk.simon.plexhome.ui.home.HomeViewModel
import dk.simon.plexhome.ui.debug.DebugScreen
import dk.simon.plexhome.ui.debug.DebugViewModel
import dk.simon.plexhome.ui.debug.HandoffTestScreen
import dk.simon.plexhome.ui.debug.HandoffTestViewModel
import dk.simon.plexhome.ui.settings.SettingsActions
import dk.simon.plexhome.ui.guide.ChannelDayScreen
import dk.simon.plexhome.ui.guide.ChannelDayViewModel
import dk.simon.plexhome.ui.guide.GuideScreen
import dk.simon.plexhome.ui.guide.GuideViewModel
import dk.simon.plexhome.tvguide.LiveLauncher
import dk.simon.plexhome.tvguide.TvChannel
import android.widget.Toast
import dk.simon.plexhome.ui.settings.SettingsScreen
import dk.simon.plexhome.ui.shell.OfflineScreen
import dk.simon.plexhome.data.ServerStatus
import dk.simon.plexhome.ui.shell.MainScaffold
import dk.simon.plexhome.ui.shell.MainTab
import dk.simon.plexhome.data.pms.BrowseRepository
import dk.simon.plexhome.ui.browse.BrowseScreen
import dk.simon.plexhome.ui.browse.BrowseViewModel
import dk.simon.plexhome.ui.browse.SearchScreen
import dk.simon.plexhome.ui.browse.SearchViewModel
import dk.simon.plexhome.domain.LibraryType
import dk.simon.plexhome.ui.player.PlayerScreen
import dk.simon.plexhome.ui.player.PlayerViewModel
import dk.simon.plexhome.playback.PlaybackStrategy
import dk.simon.plexhome.ui.home.HomeScreen
import dk.simon.plexhome.ui.login.LoginScreen
import dk.simon.plexhome.ui.login.LoginViewModel
import dk.simon.plexhome.ui.settings.ManualSetupScreen
import dk.simon.plexhome.ui.settings.ManualSetupViewModel
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

private object Routes {
    const val LOGIN = "login"
    const val MANUAL_SETUP = "manual-setup"
    const val HOME = "home"
    const val DEBUG = "debug"
    const val HANDOFF_TEST = "handoff-test"
    const val PLAYER = "player/{ratingKey}?start={start}"
    fun player(ratingKey: String, startMillis: Long) = "player/$ratingKey?start=$startMillis"
    const val CHANNEL = "channel/{channelId}"
    fun channel(id: String) = "channel/$id"
    const val DETAIL = "detail/{ratingKey}?season={season}"
    fun detail(ratingKey: String, season: Int?) = "detail/$ratingKey" + (season?.let { "?season=$it" } ?: "")
    val loggedOutRoutes = setOf(LOGIN, MANUAL_SETUP)
}

@Composable
fun AppNavigation(container: AppContainer) {
    val session by container.session.collectAsStateWithLifecycle()
    val current = session

    if (current == null) {
        // DataStore not read yet – usually a few milliseconds.
        Surface(Modifier.fillMaxSize(), shape = RectangleShape) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("Homex", style = MaterialTheme.typography.displaySmall)
            }
        }
        return
    }

    val nav = rememberNavController()
    val loggedIn = current.isLoggedIn
    val context = LocalContext.current
    val uiScope = rememberCoroutineScope()
    val playback = remember(container) { PlaybackController(container, uiScope, context) }
    // TV-guide "Se live": hand the channel to its own app (DRTV, TV 2 Play, Viaplay, HBO Max).
    val watchLive: (TvChannel) -> Unit = remember(container) {
        { channel ->
            val result = container.liveLauncher.open(channel)
            if (result is LiveLauncher.Result.Failed) Toast.makeText(context, result.message, Toast.LENGTH_LONG).show()
        }
    }

    // The internal player launcher asks for the player screen through this flow.
    LaunchedEffect(container) {
        container.playerRequests.collect { request ->
            nav.navigate(Routes.player(request.ratingKey, request.startMillis))
        }
    }

    // Watch Next card on the Google TV home screen: resume that title through the playback chain.
    val deepLink by container.pendingDeepLink.collectAsStateWithLifecycle()
    LaunchedEffect(deepLink, loggedIn) {
        val ratingKey = deepLink ?: return@LaunchedEffect
        if (!loggedIn) return@LaunchedEffect
        container.pendingDeepLink.value = null
        playback.play(MediaItem(ratingKey, MediaType.MOVIE, ""), fromStart = false)
    }

    // React to login/logout regardless of which screen triggered it.
    LaunchedEffect(loggedIn) {
        if (loggedIn) container.loginMessage.value = null
        val route = nav.currentDestination?.route ?: return@LaunchedEffect
        if (loggedIn && route in Routes.loggedOutRoutes) nav.resetTo(Routes.HOME)
        if (!loggedIn && route !in Routes.loggedOutRoutes) nav.resetTo(Routes.LOGIN)
    }

    NavHost(navController = nav, startDestination = if (loggedIn) Routes.HOME else Routes.LOGIN) {
        composable(Routes.LOGIN) {
            val vm: LoginViewModel = viewModel(
                factory = viewModelFactory {
                    initializer {
                        LoginViewModel(
                            container.newPinLogin(),
                            container.accountRepository,
                            container.connectionSelector,
                            container.sessionStore,
                        )
                    }
                },
            )
            val notice by container.loginMessage.collectAsStateWithLifecycle()
            LoginScreen(vm, onManualSetup = { nav.navigate(Routes.MANUAL_SETUP) }, notice = notice)
        }
        composable(Routes.MANUAL_SETUP) {
            val vm: ManualSetupViewModel = viewModel(
                factory = viewModelFactory {
                    initializer { ManualSetupViewModel(container.pmsProbe, container.sessionStore) }
                },
            )
            ManualSetupScreen(vm, onBack = { nav.popBackStack() })
        }
        composable(Routes.HOME) {
            val server = session?.server
            val forYouMode by container.settingsStore.forYouMode.collectAsStateWithLifecycle(initialValue = null)
            // Wrapped so "no minimum" (null) can be told apart from "not loaded yet".
            val minScore by remember(container) { container.settingsStore.minScore.map { MinScore(it) } }
                .collectAsStateWithLifecycle(initialValue = null)
            val health = container.serverHealth
            val status by health.status.collectAsStateWithLifecycle()
            val checking by health.checking.collectAsStateWithLifecycle()
            val generation by health.generation.collectAsStateWithLifecycle()
            if (server != null) {
                val imageUrls = remember(server.uri) { container.imageUrls() }
                val openItem: (MediaItem) -> Unit = { item -> nav.navigate(detailRouteFor(item)) }
                val play: (MediaItem) -> Unit = { item -> playback.play(item, fromStart = false) }
                MainScaffold { tab, selectTab ->
                    // The TV guide does not need the Plex server.
                    if (status == ServerStatus.UNREACHABLE && tab != MainTab.SETTINGS && tab != MainTab.GUIDE) {
                        OfflineScreen(server.name, checking, onRetry = health::retryNow, onOpenSettings = { selectTab(MainTab.SETTINGS) })
                    } else {
                        when (tab) {
                            MainTab.HOME -> {
                                val mode = forYouMode
                                val min = minScore
                                if (mode != null && min != null) {
                                    // Keyed by address (Retrofit is bound to it) and by the recommendation settings.
                                    val vm: HomeViewModel = viewModel(
                                        key = "home-${server.uri}-$mode-${min.value}",
                                        factory = viewModelFactory {
                                            initializer {
                                                HomeViewModel(
                                                    container.libraryRepository(),
                                                    container.recommenderFor(mode),
                                                    onContinueWatching = container::publishContinueWatching,
                                                    minScore = min.value,
                                                )
                                            }
                                        },
                                    )
                                    ReloadOnReconnect(generation, vm.seenGeneration, { vm.seenGeneration = it }, vm::retry)
                                    HomeScreen(vm, imageUrls, openItem, play, onOpenSettings = { selectTab(MainTab.SETTINGS) })
                                }
                            }
                            MainTab.MOVIES, MainTab.SHOWS -> {
                                val type = if (tab == MainTab.MOVIES) LibraryType.MOVIE else LibraryType.SHOW
                                val vm: BrowseViewModel = viewModel(
                                    key = "browse-$type-${server.uri}",
                                    factory = viewModelFactory {
                                        initializer { BrowseViewModel(container.libraryRepository(), BrowseRepository(container.pmsApi()), type) }
                                    },
                                )
                                ReloadOnReconnect(generation, vm.seenGeneration, { vm.seenGeneration = it }, vm::retry)
                                BrowseScreen(vm, imageUrls, openItem)
                            }
                            MainTab.GUIDE -> {
                                val vm: GuideViewModel = viewModel(
                                    key = "guide",
                                    factory = viewModelFactory { initializer { GuideViewModel(container.tvGuide) } },
                                )
                                GuideScreen(vm, onWatchLive = watchLive, onOpenChannel = { nav.navigate(Routes.channel(it.id)) })
                            }
                            MainTab.SEARCH -> {
                                val vm: SearchViewModel = viewModel(
                                    key = "search",
                                    factory = viewModelFactory { initializer { SearchViewModel(container::pmsApi) } },
                                )
                                SearchScreen(vm, imageUrls, openItem)
                            }
                            MainTab.SETTINGS -> SettingsScreen(
                                settings = container.settingsStore,
                                server = server,
                                status = status,
                                checking = checking,
                                actions = remember(container) {
                                    SettingsActions(
                                        reconnect = health::retryNow,
                                        cacheSizeBytes = container::cacheSizeBytes,
                                        clearCaches = container::clearCaches,
                                        openHandoffTest = { nav.navigate(Routes.HANDOFF_TEST) },
                                        openDebug = { nav.navigate(Routes.DEBUG) },
                                        logout = {
                                            container.resetRecommendations()
                                            container.appScope.launch { container.sessionStore.clear() }
                                        },
                                    )
                                },
                            )
                        }
                    }
                }
            }
        }
        composable(
            Routes.DETAIL,
            arguments = listOf(
                navArgument("ratingKey") { type = NavType.StringType },
                navArgument("season") { type = NavType.IntType; defaultValue = -1 },
            ),
        ) { entry ->
            val server = session?.server
            val ratingKey = entry.arguments?.getString("ratingKey")
            if (server != null && ratingKey != null) {
                val season = entry.arguments?.getInt("season")?.takeIf { it >= 0 }
                val vm: DetailViewModel = viewModel(
                    factory = viewModelFactory {
                        initializer { DetailViewModel(ratingKey, season, container.libraryRepository()) }
                    },
                )
                DetailScreen(
                    viewModel = vm,
                    imageUrls = remember(server.uri) { container.imageUrls() },
                    onPlay = playback::play,
                    onBack = { nav.popBackStack() },
                )
            }
        }
        composable(Routes.CHANNEL, arguments = listOf(navArgument("channelId") { type = NavType.StringType })) { entry ->
            val channelId = entry.arguments?.getString("channelId").orEmpty()
            val vm: ChannelDayViewModel = viewModel(
                factory = viewModelFactory { initializer { ChannelDayViewModel(container.tvGuide, channelId) } },
            )
            ChannelDayScreen(vm, onWatchLive = watchLive, onBack = { nav.popBackStack() })
        }
        composable(Routes.DEBUG) {
            val vm: DebugViewModel = viewModel(
                factory = viewModelFactory {
                    initializer { DebugViewModel(container.sessionStore, container.pmsProbe, container.accountRepository) }
                },
            )
            DebugScreen(vm, onOpenHandoffTest = { nav.navigate(Routes.HANDOFF_TEST) }, onBack = { nav.popBackStack() })
        }
        composable(
            Routes.PLAYER,
            arguments = listOf(
                navArgument("ratingKey") { type = NavType.StringType },
                navArgument("start") { type = NavType.LongType; defaultValue = 0L },
            ),
        ) { entry ->
            val ratingKey = entry.arguments?.getString("ratingKey")
            if (session?.server != null && ratingKey != null) {
                val start = entry.arguments?.getLong("start") ?: 0L
                val vm: PlayerViewModel = viewModel(
                    factory = viewModelFactory {
                        initializer {
                            PlayerViewModel(
                                context = context,
                                initialRatingKey = ratingKey,
                                initialStartMillis = start,
                                repository = container.libraryRepository(),
                                api = container.pmsApi(),
                                okHttp = container.okHttp,
                                serverUri = container.serverUri(),
                                appScope = container.appScope,
                                onStopped = container::onPlaybackStopped,
                                handOffToPlex = { item ->
                                    container.playbackService.play(
                                        item,
                                        fromStart = false,
                                        chain = listOf(PlaybackStrategy.PLEX_DEEP_LINK, PlaybackStrategy.WATCH_LINK),
                                    ).launched != null
                                },
                            )
                        }
                    },
                )
                PlayerScreen(vm, onExit = { nav.popBackStack() })
            }
        }
        composable(Routes.HANDOFF_TEST) {
            if (session?.server != null) {
                val vm: HandoffTestViewModel = viewModel(
                    factory = viewModelFactory {
                        initializer { HandoffTestViewModel(container.libraryRepository(), container.playbackService) }
                    },
                )
                HandoffTestScreen(vm, onBack = { nav.popBackStack() })
            }
        }
    }
}

/** Episodes and seasons open their show, scrolled to the right season. */
private fun detailRouteFor(item: MediaItem): String = when (item.type) {
    MediaType.EPISODE, MediaType.SEASON ->
        item.showRatingKey?.let { Routes.detail(it, item.seasonNumber) } ?: Routes.detail(item.ratingKey, null)
    else -> Routes.detail(item.ratingKey, null)
}

private fun NavHostController.resetTo(route: String) {
    navigate(route) {
        popUpTo(graph.id) { inclusive = true }
        launchSingleTop = true
    }
}

/** After the server came back or moved to a new address: reload the tab once. */
@Composable
private fun ReloadOnReconnect(generation: Int, seen: Int, setSeen: (Int) -> Unit, reload: () -> Unit) {
    LaunchedEffect(generation) {
        if (seen >= 0 && seen != generation) reload()
        setSeen(generation)
    }
}

/** The "Mindste score" setting, wrapped so a null minimum differs from "not loaded yet". */
private data class MinScore(val value: Double?)
