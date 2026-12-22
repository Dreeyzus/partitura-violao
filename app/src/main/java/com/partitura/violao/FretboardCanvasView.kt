package com.partitura.violao

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View
import kotlin.math.abs

enum class FretDotRole { ROOT, GUIDE_TONE, SCALE, BAIXARIA }

data class FretMarker(
    val stringNum: Int, // 1..6
    val fret: Int,      // 0..12
    val label: String,
    val role: FretDotRole
)

/**
 * Interactive 12-fret horizontal guitar fretboard rendered cleanly on Canvas.
 * Tapping any string/fret plays the exact sounding pitch and triggers onFretTap.
 */
class FretboardCanvasView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    private val colors = ThemeColors(context)
    private fun dp(v: Float): Float = UiKit.dpf(context, v)

    private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = colors.surface }
    private val wirePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = colors.staffLine; strokeWidth = dp(1.2f) }
    private val nutPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = colors.text; strokeWidth = dp(3.5f) }
    private val stringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = colors.muted }
    private val inlayPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = colors.border }
    private val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val dotTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = colors.bg
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
    }
    private val fretNumPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = colors.muted
        textAlign = Paint.Align.CENTER
        textSize = dp(9.5f)
        fontFeatureSettings = "tnum"
    }

    var maxFrets: Int = 12
        set(value) { field = value; invalidate() }
    var markers: List<FretMarker> = emptyList()
        set(value) { field = value; invalidate() }
    var onFretTap: ((stringNum: Int, fret: Int, midi: Int) -> Unit)? = null

    private var padLeft = 0f
    private var padRight = 0f
    private var padTop = 0f
    private var padBottom = 0f
    private var fretW = 0f
    private var stringSpacing = 0f

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val w = MeasureSpec.getSize(widthMeasureSpec).let { if (it <= 0) dp(340f).toInt() else it }
        val h = dp(158f).toInt()
        setMeasuredDimension(w, resolveSize(h, heightMeasureSpec))
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        padLeft = dp(30f)
        padRight = dp(12f)
        padTop = dp(20f)
        padBottom = dp(24f)

        val neckW = (width - padLeft - padRight).coerceAtLeast(10f)
        val neckH = (height - padTop - padBottom).coerceAtLeast(10f)
        fretW = neckW / maxFrets
        stringSpacing = neckH / 5f

        // Background rounded card
        canvas.drawRoundRect(0f, 0f, width.toFloat(), height.toFloat(), dp(16f), dp(16f), bgPaint)

        // Subtle inlay dots at frets 3, 5, 7, 9, 12
        val inlays = intArrayOf(3, 5, 7, 9, 12)
        for (f in inlays) {
            if (f > maxFrets) continue
            val cx = padLeft + (f - 0.5f) * fretW
            if (f == 12) {
                canvas.drawCircle(cx, padTop + stringSpacing * 1.5f, dp(3.8f), inlayPaint)
                canvas.drawCircle(cx, padTop + stringSpacing * 3.5f, dp(3.8f), inlayPaint)
            } else {
                canvas.drawCircle(cx, padTop + neckH * 0.5f, dp(3.8f), inlayPaint)
            }
        }

        // Nut + fret wires + fret numbers
        canvas.drawLine(padLeft, padTop, padLeft, padTop + neckH, nutPaint)
        for (f in 1..maxFrets) {
            val fx = padLeft + f * fretW
            canvas.drawLine(fx, padTop, fx, padTop + neckH, wirePaint)
            if (f == 1 || f == 3 || f == 5 || f == 7 || f == 9 || f == 12) {
                canvas.drawText(f.toString(), fx - fretW * 0.5f, height - dp(7f), fretNumPaint)
            }
        }

        // 6 strings (top = string 1 high e, bottom = string 6 low E)
        for (s in 0..5) {
            val sy = padTop + s * stringSpacing
            stringPaint.strokeWidth = dp(0.9f + s * 0.28f)
            canvas.drawLine(padLeft, sy, width - padRight, sy, stringPaint)
        }

        // Markers
        val dotR = dp(9.5f).coerceAtMost(fretW * 0.43f).coerceAtLeast(dp(7f))
        dotTextPaint.textSize = dotR * 0.98f
        for (m in markers) {
            if (m.stringNum !in 1..6 || m.fret !in 0..maxFrets) continue
            val cy = padTop + (m.stringNum - 1) * stringSpacing
            val cx = if (m.fret == 0) dp(15f) else padLeft + (m.fret - 0.5f) * fretW
            dotPaint.color = when (m.role) {
                FretDotRole.ROOT -> colors.accent
                FretDotRole.GUIDE_TONE -> colors.amber
                FretDotRole.BAIXARIA -> colors.blue
                FretDotRole.SCALE -> colors.text
            }
            canvas.drawCircle(cx, cy, dotR, dotPaint)
            val textOffset = (dotTextPaint.descent() + dotTextPaint.ascent()) / 2f
            canvas.drawText(m.label, cx, cy - textOffset, dotTextPaint)
        }
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (event.action == MotionEvent.ACTION_UP) {
            val cb = onFretTap ?: return false
            if (stringSpacing <= 0f || fretW <= 0f) return false

            val sIdx = ((event.y - padTop) / stringSpacing).let {
                val r = kotlin.math.round(it).toInt()
                if (abs(it - r) <= 0.55f) r.coerceIn(0, 5) else -1
            }
            if (sIdx == -1) return false

            val fret = if (event.x < padLeft) {
                0
            } else {
                (((event.x - padLeft) / fretW).toInt() + 1).coerceIn(1, maxFrets)
            }
            val midi = MusicTheory.OPEN_STRINGS_MIDI[sIdx] + fret
            cb(sIdx + 1, fret, midi)
            return true
        }
        return onFretTap != null || super.onTouchEvent(event)
    }
}
