package com.partitura.violao

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import kotlin.math.roundToInt

class ThemeColors(context: Context) {
    val bg: Int = context.getColor(R.color.bg)
    val surface: Int = context.getColor(R.color.surface)
    val surfaceActive: Int = context.getColor(R.color.surface_active)
    val border: Int = context.getColor(R.color.border)
    val text: Int = context.getColor(R.color.text_primary)
    val muted: Int = context.getColor(R.color.text_muted)
    val accent: Int = context.getColor(R.color.accent)
    val accentSoft: Int = context.getColor(R.color.accent_soft)
    val blue: Int = context.getColor(R.color.blue)
    val blueSoft: Int = context.getColor(R.color.blue_soft)
    val amber: Int = context.getColor(R.color.amber)
    val amberSoft: Int = context.getColor(R.color.amber_soft)
    val danger: Int = context.getColor(R.color.danger)
    val dangerSoft: Int = context.getColor(R.color.danger_soft)
    val staffLine: Int = context.getColor(R.color.staff_line)
}

object UiKit {

    fun dp(ctx: Context, v: Int): Int = (v * ctx.resources.displayMetrics.density).roundToInt()
    fun dpf(ctx: Context, v: Float): Float = v * ctx.resources.displayMetrics.density

    fun pillDrawable(ctx: Context, fill: Int, stroke: Int = Color.TRANSPARENT, strokeDp: Int = 1): GradientDrawable {
        return GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dpf(ctx, 999f)
            setColor(fill)
            if (stroke != Color.TRANSPARENT) {
                setStroke(dp(ctx, strokeDp), stroke)
            }
        }
    }

    fun cardDrawable(ctx: Context, fill: Int, stroke: Int, radiusDp: Float = 16f): GradientDrawable {
        return GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dpf(ctx, radiusDp)
            setColor(fill)
            setStroke(dp(ctx, 1), stroke)
        }
    }

    fun makeText(
        ctx: Context,
        text: String,
        sizeSp: Float,
        color: Int,
        medium: Boolean = false,
        gravity: Int = Gravity.START,
        wrap: Boolean = true
    ): TextView {
        return TextView(ctx).apply {
            this.text = text
            setTextSize(TypedValue.COMPLEX_UNIT_SP, sizeSp)
            typeface = Typeface.create(if (medium) "sans-serif-medium" else "sans-serif", Typeface.NORMAL)
            setTextColor(color)
            this.gravity = gravity
            includeFontPadding = false
            layoutParams = LinearLayout.LayoutParams(
                if (wrap) LinearLayout.LayoutParams.WRAP_CONTENT else LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        }
    }

    fun makeChip(
        ctx: Context,
        colors: ThemeColors,
        label: String,
        active: Boolean = false,
        activeBg: Int = colors.text,
        activeFg: Int = colors.bg,
        padH: Int = 13,
        padV: Int = 7,
        sizeSp: Float = 13f
    ): TextView {
        return TextView(ctx).apply {
            text = label
            setTextSize(TypedValue.COMPLEX_UNIT_SP, sizeSp)
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            gravity = Gravity.CENTER
            maxLines = 1
            includeFontPadding = false
            setPadding(dp(ctx, padH), dp(ctx, padV), dp(ctx, padH), dp(ctx, padV))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
            styleChip(ctx, this, colors, active, activeBg, activeFg)
        }
    }

    fun styleChip(
        ctx: Context,
        tv: TextView,
        colors: ThemeColors,
        active: Boolean,
        activeBg: Int = colors.text,
        activeFg: Int = colors.bg
    ) {
        if (active) {
            tv.background = pillDrawable(ctx, activeBg, Color.TRANSPARENT)
            tv.setTextColor(activeFg)
        } else {
            tv.background = pillDrawable(ctx, colors.surface, colors.border)
            tv.setTextColor(colors.text)
        }
    }

    fun animateTap(view: View) {
        view.animate().scaleX(0.95f).scaleY(0.95f).setDuration(75).withEndAction {
            view.animate().scaleX(1f).scaleY(1f).setDuration(110).start()
        }.start()
    }
}
