package ink.paper.ui

/** Pagination bookkeeping shared by the paged screens. */
class PageState {
    var pages: Int = 1
        private set
    var current: Int = 0
        private set

    /** Clamps [saved] to [pages] and persists it when it had to change. */
    fun update(pages: Int, saved: Int, persist: (Int) -> Unit): Int {
        this.pages = pages.coerceAtLeast(1)
        val page = saved.coerceIn(0, this.pages - 1)
        current = page
        if (page != saved) persist(page)
        return page
    }
}
