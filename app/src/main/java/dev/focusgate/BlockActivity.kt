package dev.focusgate

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.view.Gravity
import android.widget.LinearLayout
import dev.focusgate.Ui.add
import dev.focusgate.Ui.button
import dev.focusgate.Ui.dp
import dev.focusgate.Ui.text

/** Full-screen "closed for today" page. It has no unblock button. */
class BlockActivity : Activity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        render()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        render()
    }

    private fun render() {
        val name = intent.getStringExtra(EXTRA_NAME) ?: "This app"
        val used = Usage.todayCountedMs(this, 0)
        val limit = Limits(this).limitMinutes() * 60_000L

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_VERTICAL
            setBackgroundColor(Ui.BG)
            setPadding(dp(28), dp(48), dp(28), dp(48))
        }
        root.add(text("🎯", 56f))
        root.add(text("$name is closed for today.", 30f, Ui.INK, bold = true), 16)
        root.add(
            text(
                "You've used your phone for ${fmt(used)} today. Your limit is ${fmt(limit)}.\n" +
                    "Instagram, X and YouTube open again at midnight.",
                17f, Ui.MUTED,
            ),
            12,
        )
        root.add(text("Back to what matters: your career.", 18f, Ui.ACCENT, bold = true), 28)

        val whatsapp = listOf("com.whatsapp", "com.whatsapp.w4b")
            .firstNotNullOfOrNull { packageManager.getLaunchIntentForPackage(it) }
        if (whatsapp != null) {
            root.add(button("Open WhatsApp") { startActivity(whatsapp); finish() }, 36)
        }
        root.add(button("Go to home screen", primary = false) { goHome() }, 12)
        setContentView(root)
    }

    private fun goHome() {
        startActivity(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        finish()
    }

    @Deprecated("Back always goes to the home screen, never back into the blocked app.")
    override fun onBackPressed() = goHome()

    companion object {
        const val EXTRA_NAME = "name"
    }
}
