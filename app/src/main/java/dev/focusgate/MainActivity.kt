package dev.focusgate

import android.app.Activity
import android.app.admin.DevicePolicyManager
import android.app.admin.DeviceAdminReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.Gravity
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.Toast
import android.content.res.ColorStateList
import dev.focusgate.Ui.add
import dev.focusgate.Ui.button
import dev.focusgate.Ui.card
import dev.focusgate.Ui.dp
import dev.focusgate.Ui.row
import dev.focusgate.Ui.text

/** Uninstall protection: while active, Android won't uninstall the app until it is switched off. */
class AdminReceiver : DeviceAdminReceiver() {
    override fun onDisableRequested(context: Context, intent: Intent): CharSequence =
        "Turning this off lets Focus Gate be uninstalled. Is this really what your future self wants?"
}

class MainActivity : Activity() {

    private val handler = Handler(Looper.getMainLooper())
    private val refresh = object : Runnable {
        override fun run() {
            render()
            handler.postDelayed(this, 30_000)
        }
    }

    override fun onResume() {
        super.onResume()
        handler.post(refresh)
    }

    override fun onPause() {
        handler.removeCallbacks(refresh)
        super.onPause()
    }

    private fun accessibilityOn(): Boolean {
        if (BlockerService.running) return true
        val enabled = Settings.Secure.getString(contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES) ?: return false
        return enabled.contains("$packageName/") && enabled.contains("BlockerService")
    }

    private fun adminComponent() = ComponentName(this, AdminReceiver::class.java)
    private fun adminOn(): Boolean =
        (getSystemService(Context.DEVICE_POLICY_SERVICE) as DevicePolicyManager).isAdminActive(adminComponent())

    private fun render() {
        val limits = Limits(this)
        val limitMs = limits.limitMinutes() * 60_000L
        val hasUsage = Usage.hasAccess(this)
        val usedMs = Usage.todayCountedMs(this, 0)
        val reached = hasUsage && usedMs >= limitMs
        val ready = hasUsage && accessibilityOn()

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(28), dp(20), dp(32))
        }
        root.add(text("Focus Gate", 28f, Ui.INK, bold = true))
        root.add(text("Instagram, X and YouTube close after ${fmt(limitMs)} of screen time a day. WhatsApp always works.", 15f, Ui.MUTED), 4)

        // ---- today ----
        val today = card()
        today.add(text("Screen time today", 14f, Ui.MUTED, bold = true))
        today.add(text(if (hasUsage) fmt(usedMs) else "—", 44f, Ui.INK, bold = true), 2)
        today.add(text("of ${fmt(limitMs)} · WhatsApp and the home screen don't count", 14f, Ui.MUTED))
        val bar = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
            max = 1000
            progress = if (limitMs > 0) ((usedMs * 1000) / limitMs).toInt().coerceIn(0, 1000) else 0
            progressTintList = ColorStateList.valueOf(if (reached) Ui.BAD else Ui.ACCENT)
            progressBackgroundTintList = ColorStateList.valueOf(Ui.CARD2)
        }
        today.add(bar, 12)
        val status = when {
            !ready -> "⚠  Setup isn't finished, so nothing is blocked yet."
            reached -> "⛔  Limit reached. Instagram, X and YouTube are closed until midnight."
            else -> "✅  Open for another ${fmt(limitMs - usedMs)}, then Instagram, X and YouTube close."
        }
        today.add(text(status, 15f, if (!ready || reached) Ui.BAD else Ui.GOOD, bold = true), 12)
        root.add(today, 20)

        // ---- setup ----
        val setup = card()
        setup.add(text("Setup", 18f, Ui.INK, bold = true))
        setup.add(step(
            "1. Allow usage access",
            "Lets Focus Gate count today's screen time.",
            hasUsage, "Open settings",
        ) { startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)) }, 12)
        setup.add(step(
            "2. Turn on the blocker",
            "Accessibility → Focus Gate blocker → On. If Android says \"Restricted setting\", open App info → ⋮ → Allow restricted settings, then try again.",
            accessibilityOn(), "Open settings",
        ) { startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }, 14)
        setup.add(step(
            "3. Protect from uninstall (recommended)",
            "Makes uninstalling a deliberate, two-step decision.",
            adminOn(), "Turn on",
        ) {
            startActivity(
                Intent(DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN)
                    .putExtra(DevicePolicyManager.EXTRA_DEVICE_ADMIN, adminComponent())
                    .putExtra(DevicePolicyManager.EXTRA_ADD_EXPLANATION, "Stops Focus Gate from being uninstalled on impulse."),
            )
        }, 14)
        setup.add(step(
            "4. Let it run in the background",
            "Some phones (Xiaomi, Oppo, Vivo, Samsung) stop background apps. Set Focus Gate's battery use to Unrestricted.",
            null, "App info",
        ) { startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName"))) }, 14)
        root.add(setup, 16)

        // ---- limit ----
        val lim = card()
        lim.add(text("Daily limit", 18f, Ui.INK, bold = true))
        lim.add(text("Lowering it applies now. Raising it only applies tomorrow, so you can't change it on impulse.", 14f, Ui.MUTED), 4)
        val choices = row()
        for (h in listOf(1, 2, 3, 4)) {
            val selected = limits.limitMinutes() == h * 60
            val b = button("${h}h", primary = selected) {
                Toast.makeText(this, limits.request(h * 60), Toast.LENGTH_LONG).show()
                render()
            }
            val lp = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            lp.marginEnd = if (h < 4) dp(8) else 0
            choices.addView(b, lp)
        }
        lim.add(choices, 12)
        val pending = limits.pendingMinutes()
        if (pending > 0) lim.add(text("Goes up to ${fmt(pending * 60_000L)} tomorrow.", 14f, Ui.ACCENT), 10)
        root.add(lim, 16)

        // ---- what's blocked ----
        val what = card()
        what.add(text("Closed after the limit", 18f, Ui.INK, bold = true))
        what.add(text("• Instagram and Instagram Lite\n• X (Twitter)\n• YouTube\n• instagram.com, x.com and youtube.com in Chrome, Brave, Edge, Firefox and Samsung Internet", 15f, Ui.INK), 8)
        what.add(text("WhatsApp and every other app keep working.", 14f, Ui.MUTED), 8)
        root.add(what, 16)

        // ---- top apps today ----
        if (hasUsage) {
            val top = Usage.perApp(this).filter { Usage.counts(this, it.key) }.entries.sortedByDescending { it.value }.take(6)
            if (top.isNotEmpty()) {
                val tc = card()
                tc.add(text("Where your time went today", 18f, Ui.INK, bold = true))
                for ((pkg, ms) in top) {
                    val r = row()
                    val label = Config.BLOCKED_APPS[pkg] ?: appLabel(pkg)
                    r.addView(text(label, 15f, if (pkg in Config.BLOCKED_APPS) Ui.BAD else Ui.INK), LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
                    r.addView(text(fmt(ms), 15f, Ui.MUTED).apply { gravity = Gravity.END })
                    tc.add(r, 8)
                }
                root.add(tc, 16)
            }
        }

        setContentView(ScrollView(this).apply { addView(root) })
    }

    private fun appLabel(pkg: String): String = try {
        packageManager.getApplicationLabel(packageManager.getApplicationInfo(pkg, 0)).toString()
    } catch (e: Exception) {
        pkg
    }

    /** One setup row. done = null means "no way to check": the button is always shown. */
    private fun step(title: String, body: String, done: Boolean?, action: String, onClick: () -> Unit): LinearLayout {
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val head = row()
        val mark = when (done) { true -> "✅ "; false -> "⬜ "; null -> "• " }
        head.addView(text(mark + title, 16f, Ui.INK, bold = true), LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        if (done != true) head.addView(button(action, primary = done == false, onClick = onClick))
        box.add(head)
        box.add(text(body, 14f, Ui.MUTED), 4)
        return box
    }
}
