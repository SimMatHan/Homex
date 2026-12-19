@file:OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)

package dk.simon.plexhome.ui.home

import dk.simon.plexhome.Fixtures
import dk.simon.plexhome.data.model.MediaContainerResponse
import dk.simon.plexhome.data.pms.LibraryRepository
import dk.simon.plexhome.data.pms.PmsApi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.IOException

class HomeViewModelTest {

    private val dispatcher = StandardTestDispatcher()

    @Before
    fun setUp() = Dispatchers.setMain(dispatcher)

    @After
    fun tearDown() = Dispatchers.resetMain()

    private fun fixture(name: String) = Fixtures.json.decodeFromString<MediaContainerResponse>(Fixtures.read(name))

    private open class FakeApi(val owner: HomeViewModelTest) : PmsApi {
        var offline = false
        var emptyContinue = false
        fun check() { if (offline) throw IOException("offline") }
        override suspend fun sections() = check().let { owner.fixture("pms_library_sections.json") }
        override suspend fun continueWatching(size: Int) = check().let {
            if (emptyContinue) MediaContainerResponse(dk.simon.plexhome.data.model.MediaContainerDto())
            else owner.fixture("pms_hubs_continue_watching.json")
        }
        override suspend fun onDeck(size: Int) = check().let { MediaContainerResponse(dk.simon.plexhome.data.model.MediaContainerDto()) }
        override suspend fun recentlyAdded(start: Int, size: Int) = check().let { owner.fixture("pms_library_recently_added.json") }
        override suspend fun sectionItems(sectionId: String, sort: String, start: Int, size: Int) = check().let {
            owner.fixture(if (sectionId in setOf("4", "5", "6")) "pms_section_all_shows.json" else "pms_section_all_movies.json")
        }
        override suspend fun metadata(ratingKey: String, includeOnDeck: Int?) = error("unused")
        override suspend fun playbackMetadata(ratingKey: String, includeMarkers: Int) = error("unused")
        override suspend fun timeline(ratingKey: String, key: String, state: String, timeMillis: Long, durationMillis: Long, identifier: String) = error("unused")
        override suspend fun scrobble(ratingKey: String, identifier: String) = error("unused")
        override suspend fun filteredSectionItems(sectionId: String, filters: Map<String, String>, start: Int, size: Int) = error("unused")
        override suspend fun itemsByGuid(guid: String) = error("unused")
        override suspend fun search(query: String, limit: Int) = error("unused")
        override suspend fun allItems(type: Int, filters: Map<String, String>, start: Int, size: Int) = error("unused")
        override suspend fun sectionGenres(sectionId: String) = error("unused")
        override suspend fun related(ratingKey: String, count: Int) = error("unused")
        override suspend fun stopTranscode(session: String) = error("unused")
        override suspend fun children(ratingKey: String) = error("unused")
    }

    @Test
    fun `loads continue watching, placeholder, recently added and one row per library`() = runTest(dispatcher) {
        val vm = HomeViewModel(LibraryRepository(FakeApi(this@HomeViewModelTest)))
        advanceUntilIdle()

        val state = vm.state.value
        assertNull(state.error)
        assertEquals(3 + 8, state.rows.size)
        assertEquals(
            listOf(RowKind.CONTINUE_WATCHING, RowKind.FOR_YOU, RowKind.RECENTLY_ADDED),
            state.rows.take(3).map { it.kind },
        )
        assertTrue(state.rows[1].content is RowContent.Placeholder)
        assertEquals(3, (state.rows[0].content as RowContent.Loaded).items.size)
        assertTrue(state.rows.drop(3).all { it.kind == RowKind.LIBRARY && it.content is RowContent.Loaded })
        assertEquals("Danske Film", state.rows[4].title)
    }

    @Test
    fun `empty continue watching row is hidden`() = runTest(dispatcher) {
        val api = FakeApi(this@HomeViewModelTest).apply { emptyContinue = true }
        val vm = HomeViewModel(LibraryRepository(api))
        advanceUntilIdle()

        assertTrue(vm.state.value.rows.none { it.kind == RowKind.CONTINUE_WATCHING })
        assertEquals(RowKind.FOR_YOU, vm.state.value.rows.first().kind)
    }

    @Test
    fun `offline server shows an error and retry recovers`() = runTest(dispatcher) {
        val api = FakeApi(this@HomeViewModelTest).apply { offline = true }
        val vm = HomeViewModel(LibraryRepository(api))
        advanceUntilIdle()
        assertNotNull(vm.state.value.error)

        api.offline = false
        vm.retry()
        advanceUntilIdle()
        assertNull(vm.state.value.error)
        assertEquals(11, vm.state.value.rows.size)
    }
}
