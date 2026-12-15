package dev.focusgate

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.accessibility.AccessibilityEvent

/**
 * The always-on part. Android tells it whenever the app on screen changes; if that app is
 * Instagram, X or YouTube (or one of their websites in a browser) and today's screen time is
 * over the limit, it sends you home and shows the "closed for today" screen.
 */
class BlockerService : AccessibilityService() {

    private val handler = Handler(Looper.getMainLooper())
    private var foreground: String? = null
    private var lastBlockAt = 0L
    private var lastUrlCheck = 0L

    // Catches the moment you cross the limit while already scrolling.
    private val tick = object : Runnable {
        override fun run() {
            val pkg = foreground
            if (pkg != null && pkg in Config.BLOCKED_APPS && Usage.limitReached(this@BlockerService)) block(pkg)
            handler.postDelayed(this, 20_000)
        }
    }

    override fun onServiceConnected() {
        running = true
        handler.post(tick)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        val ev = event ?: return
        val pkg = ev.packageName?.toString() ?: return

        if (ev.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) {
            if (pkg != packageName && pkg != "com.android.systemui") foreground = pkg
            if (pkg in Config.BLOCKED_APPS && Usage.limitReached(this)) {
                block(pkg)
                return
            }
        }

        // Browsers: check the address bar (at most every 1.5 s).
        val urlBarId = Config.BROWSER_URL_BARS[pkg] ?: return
        val now = SystemClock.uptimeMillis()
        if (now - lastUrlCheck < 1_500) return
        lastUrlCheck = now
        if (!Usage.limitReached(this)) return
        val root = rootInActiveWindow ?: return
        val url = root.findAccessibilityNodeInfosByViewId(urlBarId).firstOrNull()?.text?.toString() ?: return
        if (Config.isBlockedUrl(url)) {
            performGlobalAction(GLOBAL_ACTION_BACK)
            block("web:" + url.substringBefore('/'))
        }
    }

    private fun block(what: String) {
        val now = SystemClock.uptimeMillis()
        if (now - lastBlockAt < 1_500) return
        lastBlockAt = now
        performGlobalAction(GLOBAL_ACTION_HOME)
        val name = Config.BLOCKED_APPS[what] ?: if (what.startsWith("web:")) "That website" else "This app"
        startActivity(
            Intent(this, BlockActivity::class.java)
                .putExtra(BlockActivity.EXTRA_NAME, name)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
        )
    }

    override fun onInterrupt() {}

    override fun onDestroy() {
        running = false
        handler.removeCallbacks(tick)
        super.onDestroy()
    }

    companion object {
        @Volatile var running = false
    }
}
