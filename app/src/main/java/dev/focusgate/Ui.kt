package dev.focusgate

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView

/** Tiny helpers so the screens can be built in code, with no layout XML or extra libraries. */
object Ui {
    const val BG = 0xFF0B0B0B.toInt()
    const val CARD = 0xFF191919.toInt()
    const val CARD2 = 0xFF222222.toInt()
    const val INK = 0xFFEFEFEF.toInt()
    const val MUTED = 0xFF9C9C9C.toInt()
    const val ACCENT = 0xFF338CED.toInt()
    const val GOOD = 0xFF53C556.toInt()
    const val BAD = 0xFFEB6263.toInt()

    fun Context.dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()

    fun Context.text(s: CharSequence, sizeSp: Float = 16f, color: Int = INK, bold: Boolean = false): TextView =
        TextView(this).apply {
            text = s
            textSize = sizeSp
            setTextColor(color)
            if (bold) typeface = Typeface.DEFAULT_BOLD
            setLineSpacing(0f, 1.15f)
        }

    fun rounded(color: Int, radius: Float, stroke: Int = 0): GradientDrawable =
        GradientDrawable().apply {
            setColor(color)
            cornerRadius = radius
            if (stroke != 0) setStroke(2, stroke)
        }

    fun Context.button(label: String, primary: Boolean = true, onClick: () -> Unit): Button =
        Button(this).apply {
            text = label
            isAllCaps = false
            textSize = 15f
            setTextColor(if (primary) Color.WHITE else INK)
            background = rounded(if (primary) ACCENT else CARD2, dp(12).toFloat())
            minHeight = dp(48)
            setPadding(dp(16), 0, dp(16), 0)
            stateListAnimator = null
            setOnClickListener { onClick() }
        }

    fun Context.card(): LinearLayout =
        LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = rounded(CARD, dp(18).toFloat())
            setPadding(dp(18), dp(16), dp(18), dp(18))
        }

    fun Context.vgap(h: Int): View = View(this).apply { layoutParams = LinearLayout.LayoutParams(1, dp(h)) }

    fun LinearLayout.add(v: View, topMarginDp: Int = 0, matchWidth: Boolean = true): LinearLayout {
        val lp = LinearLayout.LayoutParams(
            if (matchWidth) LinearLayout.LayoutParams.MATCH_PARENT else LinearLayout.LayoutParams.WRAP_CONTENT,
            LinearLayout.LayoutParams.WRAP_CONTENT,
        )
        lp.topMargin = context.dp(topMarginDp)
        addView(v, lp)
        return this
    }

    fun Context.row(): LinearLayout = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
    }
}
