package dev.focusgate

import android.app.AppOpsManager
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Process
import java.time.LocalDate
import java.time.ZoneId

/** What gets blocked, and what never counts toward the daily limit. */
object Config {
    /** Apps closed once the daily limit is reached (package -> display name). */
    val BLOCKED_APPS = mapOf(
        "com.instagram.android" to "Instagram",
        "com.instagram.lite" to "Instagram Lite",
        "com.twitter.android" to "X",
        "com.twitter.android.lite" to "X Lite",
        "com.google.android.youtube" to "YouTube",
        "app.revanced.android.youtube" to "YouTube",
    )

    /** Websites closed in browsers once the limit is reached. */
    val BLOCKED_DOMAINS = listOf("instagram.com", "x.com", "twitter.com", "youtube.com", "youtu.be")

    /** Address-bar view ids of common browsers. */
    val BROWSER_URL_BARS = mapOf(
        "com.android.chrome" to "com.android.chrome:id/url_bar",
        "com.chrome.beta" to "com.chrome.beta:id/url_bar",
        "com.brave.browser" to "com.brave.browser:id/url_bar",
        "com.microsoft.emmx" to "com.microsoft.emmx:id/url_bar",
        "com.sec.android.app.sbrowser" to "com.sec.android.app.sbrowser:id/location_bar_edit_text",
        "org.mozilla.firefox" to "org.mozilla.firefox:id/mozac_browser_toolbar_url_view",
    )

    /** Time in these apps never counts toward the limit. */
    val NOT_COUNTED = setOf("com.whatsapp", "com.whatsapp.w4b", "com.android.systemui")

    const val DEFAULT_LIMIT_MIN = 180

    fun isBlockedUrl(raw: String): Boolean {
        val host = raw.trim().lowercase()
            .removePrefix("https://").removePrefix("http://")
            .substringBefore('/').substringBefore('?').removePrefix("www.").removePrefix("m.")
        return BLOCKED_DOMAINS.any { host == it || host.endsWith(".$it") }
    }
}

/** Daily limit, stored on the phone. Lowering applies now; raising only applies tomorrow. */
class Limits(ctx: Context) {
    private val p = ctx.getSharedPreferences("focusgate", Context.MODE_PRIVATE)
    private fun today() = LocalDate.now().toEpochDay()

    private fun applyPending() {
        val pend = p.getInt("pending", -1)
        if (pend > 0 && today() >= p.getLong("pendingFrom", Long.MAX_VALUE)) {
            p.edit().putInt("limit", pend).remove("pending").remove("pendingFrom").apply()
        }
    }

    fun limitMinutes(): Int {
        applyPending()
        return p.getInt("limit", Config.DEFAULT_LIMIT_MIN)
    }

    fun pendingMinutes(): Int {
        applyPending()
        return p.getInt("pending", -1)
    }

    /** Returns a message for the user. */
    fun request(minutes: Int): String {
        val current = limitMinutes()
        return if (minutes <= current) {
            p.edit().putInt("limit", minutes).remove("pending").remove("pendingFrom").apply()
            "Limit set to ${fmt(minutes * 60_000L)}."
        } else {
            p.edit().putInt("pending", minutes).putLong("pendingFrom", today() + 1).apply()
            "Your limit goes up to ${fmt(minutes * 60_000L)} tomorrow. Raising it never applies the same day."
        }
    }
}

/** Reads today's screen time from Android's usage stats. */
object Usage {
    @Volatile private var cacheAt = 0L
    @Volatile private var cacheMs = 0L
    private var launchers: Set<String>? = null

    fun startOfToday(): Long =
        LocalDate.now().atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()

    fun hasAccess(ctx: Context): Boolean {
        val ops = ctx.getSystemService(Context.APP_OPS_SERVICE) as AppOpsManager
        val mode = if (Build.VERSION.SDK_INT >= 29) {
            ops.unsafeCheckOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), ctx.packageName)
        } else {
            @Suppress("DEPRECATION")
            ops.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), ctx.packageName)
        }
        return mode == AppOpsManager.MODE_ALLOWED
    }

    private fun homeApps(ctx: Context): Set<String> {
        launchers?.let { return it }
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        val set = ctx.packageManager.queryIntentActivities(intent, 0).map { it.activityInfo.packageName }.toSet()
        launchers = set
        return set
    }

    fun counts(ctx: Context, pkg: String): Boolean =
        pkg != ctx.packageName && pkg !in Config.NOT_COUNTED && pkg !in homeApps(ctx)

    /** Foreground time per app since midnight. */
    fun perApp(ctx: Context, now: Long = System.currentTimeMillis()): Map<String, Long> {
        val usm = ctx.getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager
        val events = usm.queryEvents(startOfToday(), now) ?: return emptyMap()
        val totals = HashMap<String, Long>()
        val e = UsageEvents.Event()
        var current: String? = null
        var start = 0L
        fun close(t: Long) {
            val c = current ?: return
            totals[c] = (totals[c] ?: 0L) + maxOf(0L, t - start)
            current = null
        }
        while (events.hasNextEvent()) {
            events.getNextEvent(e)
            val t = e.timeStamp
            when (e.eventType) {
                1 -> if (current != e.packageName) { close(t); current = e.packageName; start = t } // ACTIVITY_RESUMED
                2 -> if (current == e.packageName) close(t)                                       // ACTIVITY_PAUSED
                16, 17 -> close(t)                                                                // screen off / keyguard
            }
        }
        close(now)
        return totals
    }

    /** Counted screen time today (WhatsApp, home screen and this app excluded). Cached briefly. */
    fun todayCountedMs(ctx: Context, maxAgeMs: Long = 15_000): Long {
        val now = System.currentTimeMillis()
        if (now - cacheAt < maxAgeMs) return cacheMs
        val ms = if (hasAccess(ctx)) perApp(ctx, now).filterKeys { counts(ctx, it) }.values.sum() else 0L
        cacheMs = ms
        cacheAt = now
        return ms
    }

    fun limitReached(ctx: Context): Boolean =
        hasAccess(ctx) && todayCountedMs(ctx) >= Limits(ctx).limitMinutes() * 60_000L
}

fun fmt(ms: Long): String {
    val m = ms / 60_000
    val h = m / 60
    return if (h > 0) "${h}h ${m % 60}m" else "${m}m"
}
