package dk.simon.plexhome.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.RectangleShape
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import dk.simon.plexhome.AppContainer
import dk.simon.plexhome.ui.debug.DebugScreen
import dk.simon.plexhome.ui.debug.DebugViewModel
import dk.simon.plexhome.ui.home.HomeScreen
import dk.simon.plexhome.ui.login.LoginScreen
import dk.simon.plexhome.ui.login.LoginViewModel
import dk.simon.plexhome.ui.settings.ManualSetupScreen
import dk.simon.plexhome.ui.settings.ManualSetupViewModel
import kotlinx.coroutines.launch

private object Routes {
    const val LOGIN = "login"
    const val MANUAL_SETUP = "manual-setup"
    const val HOME = "home"
    const val DEBUG = "debug"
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
                Text("Plex Home", style = MaterialTheme.typography.displaySmall)
            }
        }
        return
    }

    val nav = rememberNavController()
    val loggedIn = current.isLoggedIn

    // React to login/logout regardless of which screen triggered it.
    LaunchedEffect(loggedIn) {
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
            LoginScreen(vm, onManualSetup = { nav.navigate(Routes.MANUAL_SETUP) })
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
            if (server != null) {
                HomeScreen(
                    server = server,
                    onOpenDebug = { nav.navigate(Routes.DEBUG) },
                    onLogout = { container.appScope.launch { container.sessionStore.clear() } },
                )
            }
        }
        composable(Routes.DEBUG) {
            val vm: DebugViewModel = viewModel(
                factory = viewModelFactory {
                    initializer { DebugViewModel(container.sessionStore, container.pmsProbe, container.accountRepository) }
                },
            )
            DebugScreen(vm, onBack = { nav.popBackStack() })
        }
    }
}

private fun NavHostController.resetTo(route: String) {
    navigate(route) {
        popUpTo(graph.id) { inclusive = true }
        launchSingleTop = true
    }
}
