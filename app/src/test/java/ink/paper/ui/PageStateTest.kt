package ink.paper.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class PageStateTest {

    @Test
    fun clampsOutOfRangePageAndPersistsIt() {
        val state = PageState()
        var persisted = -1

        val page = state.update(pages = 2, saved = 5) { persisted = it }

        assertEquals(1, page)
        assertEquals(1, persisted)
        assertEquals(1, state.current)
        assertEquals(2, state.pages)
    }

    @Test
    fun keepsInRangePageWithoutPersisting() {
        val state = PageState()
        var persistCalls = 0

        val page = state.update(pages = 3, saved = 1) { persistCalls++ }

        assertEquals(1, page)
        assertEquals(0, persistCalls)
        assertEquals(1, state.current)
    }

    @Test
    fun emptyListStillHasOnePage() {
        val state = PageState()

        val page = state.update(pages = 0, saved = 0) {}

        assertEquals(1, state.pages)
        assertEquals(0, page)
    }
}
