package com.example.feed

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.LinearLayout
import android.widget.TextView

/** Un'opzione del selettore: valore, testo, peso nella riga e riga di appartenenza. */
data class SegmentOption<T>(val value: T, val label: String, val weight: Float = 1f, val row: Int = 0)

/**
 * Selettore segmentato a pillola, usato per tutti i selettori delle Impostazioni.
 * Semantica radio per TalkBack: lo stato selezionato viene annunciato.
 */
object SegmentedSelector {

    /** Costruisce il selettore. Le opzioni con lo stesso [SegmentOption.row] stanno sulla stessa riga. */
    fun <T> build(
        context: Context,
        options: List<SegmentOption<T>>,
        selected: T?,
        enabled: Boolean = true,
        onSelect: (T) -> Unit
    ): LinearLayout {
        val density = context.resources.displayMetrics.density
        fun dp(value: Int) = (value * density).toInt()
        val root = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        }
        val newspaper = ThemeSettings.isNewspaper(context)

        options.groupBy { it.row }.toSortedMap().values.forEach { rowOptions ->
            val container = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                background = pill(themeColor(context, R.attr.app_segmented_bg), radius = dp(100).toFloat())
                setPadding(dp(4), dp(4), dp(4), dp(4))
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = dp(8) }
            }
            rowOptions.forEach { option ->
                val isSelected = option.value == selected
                val label = TextView(context).apply {
                    text = option.label
                    gravity = Gravity.CENTER
                    minHeight = dp(48)
                    textSize = 15f
                    setTypeface(if (newspaper) Typeface.SERIF else Typeface.DEFAULT, if (isSelected) Typeface.BOLD else Typeface.NORMAL)
                    setTextColor(
                        themeColor(context, if (isSelected) R.attr.app_segmented_text else R.attr.app_segmented_muted)
                    )
                    background = if (isSelected) {
                        pill(themeColor(context, R.attr.app_segmented_selected), strokeWidth = dp(1), radius = dp(100).toFloat(), strokeColor = themeColor(context, R.attr.app_border))
                    } else {
                        null
                    }
                    foreground = rippleForeground(context)
                    isEnabled = enabled
                    alpha = if (enabled) 1f else 0.4f
                    layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, option.weight)
                    setOnClickListener { if (enabled && !isSelected) onSelect(option.value) }
                    accessibilityDelegate = object : View.AccessibilityDelegate() {
                        override fun onInitializeAccessibilityNodeInfo(host: View, info: AccessibilityNodeInfo) {
                            super.onInitializeAccessibilityNodeInfo(host, info)
                            info.className = "android.widget.RadioButton"
                            info.isCheckable = true
                            info.isChecked = isSelected
                        }
                    }
                }
                container.addView(label)
            }
            root.addView(container)
        }
        return root
    }

    /** Forma a pillola: angoli completamente arrotondati, bordo opzionale. */
    private fun pill(color: Int, strokeWidth: Int = 0, radius: Float, strokeColor: Int = 0): GradientDrawable =
        GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = radius
            setColor(color)
            if (strokeWidth > 0) setStroke(strokeWidth, strokeColor)
        }

    private fun rippleForeground(context: Context) = context.obtainStyledAttributes(
        intArrayOf(android.R.attr.selectableItemBackgroundBorderless)
    ).let { typed ->
        val drawable = typed.getDrawable(0)
        typed.recycle()
        drawable
    }

    private fun themeColor(context: Context, attr: Int): Int {
        val value = TypedValue()
        context.theme.resolveAttribute(attr, value, true)
        return if (value.type in TypedValue.TYPE_FIRST_COLOR_INT..TypedValue.TYPE_LAST_COLOR_INT) {
            value.data
        } else {
            Color.TRANSPARENT
        }
    }
}
