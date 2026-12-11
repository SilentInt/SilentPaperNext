package ink.paper.ui

import android.content.Context
import android.widget.LinearLayout
import ink.paper.LauncherController

/** Shared pagination, size-change and revision plumbing for paged screens. */
abstract class PagedScreenView(
    context: Context,
    protected val controller: LauncherController
) : LinearLayout(context), ScreenView {

    protected val pager = PageState()
    private var lastRevision: Long = controller.homeRevision()
    private var lastBuildW = 0
    private var lastBuildH = 0

    protected abstract fun rebuild()

    protected abstract fun rebuildWith(w: Int, h: Int)

    protected fun markBuilt(w: Int, h: Int) {
        lastBuildW = w
        lastBuildH = h
    }

    protected fun rebuildIfSized() {
        if (width > 0 && height > 0) rebuildWith(width, height)
    }

    /** True once per app-data revision, so tick handlers rebuild lazily. */
    protected fun revisionChanged(): Boolean {
        val revision = controller.homeRevision()
        if (revision == lastRevision) return false
        lastRevision = revision
        return true
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        if (w != lastBuildW || h != lastBuildH) post { rebuild() }
    }
}
