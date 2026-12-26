package com.bondhu.agent.agent.overlay

/** Bridge between the tools and the floating bubble service. */
object BondhuOverlay {

    @Volatile
    private var service: BubbleOverlayService? = null

    fun attach(service: BubbleOverlayService) {
        this.service = service
    }

    fun detach(service: BubbleOverlayService) {
        if (this.service === service) this.service = null
    }

    val isRunning: Boolean get() = service != null

    /** Moves the visible cursor to a screen point. Returns false when the bubble is not running. */
    fun moveCursor(x: Float, y: Float): Boolean {
        val running = service ?: return false
        running.animateCursor(x, y)
        return true
    }

    fun hideCursor() {
        service?.hideCursor()
    }

    fun showStop() {
        service?.showStopButton()
    }

    fun hideStop() {
        service?.hideStopButton()
    }
}
