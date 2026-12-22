package com.partitura.violao

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * High-DPI native Canvas musical notation engine for guitar (treble_8 / 8vb).
 * Supports multi-system wrapping, 2-voice polyphony (melody stems-up, baixaria stems-down),
 * beams, flags, dots, ties, key/time signatures, per-measure accidentals, ledger lines,
 * chord/roman symbols, A-B loop shading, playback cursor, and single-line sight-reading mode.
 */
class ScoreCanvasView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    private val colors = ThemeColors(context)
    private fun dp(v: Float): Float = UiKit.dpf(context, v)

    private val staffLinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = colors.staffLine
        strokeWidth = dp(1.0f)
    }
    private val barlinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = colors.muted
        strokeWidth = dp(1.25f)
    }
    private val clefPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = colors.text
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }
    private val chordPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = colors.text
        typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        textSize = dp(11.5f)
    }
    private val romanPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = colors.muted
        typeface = Typeface.create("sans-serif", Typeface.NORMAL)
        textSize = dp(9.5f)
    }
    private val smallTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = colors.muted
        typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        textSize = dp(9f)
        fontFeatureSettings = "tnum"
    }
    private val accPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = Typeface.create("serif", Typeface.BOLD)
    }
    private val timeSigPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = colors.text
        typeface = Typeface.create("serif", Typeface.BOLD)
        textAlign = Paint.Align.CENTER
    }
    private val shadePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val tiePath = Path()
    private val clefPath = Path()
    private val ovalRect = RectF()

    // Display options
    var score: GuitarScore? = null
        set(value) {
            field = value
            systemLayout = emptyList()
            requestLayout()
            invalidate()
        }
    var showHarmony: Boolean = true
        set(value) { field = value; invalidate() }
    var showHints: Boolean = false
        set(value) { field = value; invalidate() }
    var highlightBaixaria: Boolean = false
        set(value) { field = value; invalidate() }
    var singleLineMode: Boolean = false
        set(value) { field = value; requestLayout(); invalidate() }
    var drillCompletedCount: Int = 0
        set(value) { field = value; invalidate() }
    var drillActiveIndex: Int = -1
        set(value) { field = value; invalidate() }
    var drillErrorFlash: Boolean = false
        set(value) { field = value; invalidate() }
    var drillHideTimeSig: Boolean = false
        set(value) { field = value; invalidate() }

    // Playback / Mic / Loop state
    var activeMeasure: Int = -1
        set(value) { if (field != value) { field = value; invalidate() } }
    var activeTick: Int = -1
        set(value) { if (field != value) { field = value; invalidate() } }
    var targetMeasure: Int = -1
        set(value) { field = value; invalidate() }
    var targetV1Index: Int = -1
        set(value) { field = value; invalidate() }
    var hitFlashActive: Boolean = false
        set(value) { field = value; invalidate() }
    var loopStart: Int = -1
        set(value) { field = value; invalidate() }
    var loopEnd: Int = -1
        set(value) { field = value; invalidate() }

    var onMeasureTap: ((measureIndex: Int) -> Unit)? = null

    // Geometry constants
    private val lineSpace get() = dp(if (singleLineMode) 9.8f else 7.6f)
    private val systemHeight get() = dp(if (singleLineMode) 138f else 118f)
    private val staffTopOffset get() = dp(if (singleLineMode) 46f else 42f)
    private val padSide get() = dp(8f)

    private class MeasureBox(
        val measureIdx: Int,
        val systemIdx: Int,
        val left: Float,
        val top: Float,
        val right: Float,
        val bottom: Float,
        val noteStartX: Float,
        val noteEndX: Float
    )

    private var systemLayout: List<List<MeasureBox>> = emptyList()
    private var measureBoxes: List<MeasureBox> = emptyList()

    fun getMeasureY(measureIdx: Int): Int {
        val box = measureBoxes.firstOrNull { it.measureIdx == measureIdx } ?: return 0
        return max(0, (box.top - dp(16f)).toInt())
    }

    private fun computeLayout(totalWidth: Int): Int {
        val sc = score ?: return dp(if (singleLineMode) 138f else 120f).toInt()
        val n = sc.measures.size
        if (n == 0) return dp(120f).toInt()

        val w = max(totalWidth, dp(280f).toInt()).toFloat()
        val usableW = w - padSide * 2f
        val clefW = dp(34f)
        val keySigCount = abs(sc.keyFifths)
        val keyW = keySigCount * dp(8.5f) + if (keySigCount > 0) dp(4f) else 0f
        val timeW = if (drillHideTimeSig) 0f else dp(22f)
        val headerW = clefW + keyW + timeW + dp(6f)

        if (singleLineMode) {
            val left = padSide
            val right = w - padSide
            val box = MeasureBox(
                measureIdx = 0,
                systemIdx = 0,
                left = left,
                top = 0f,
                right = right,
                bottom = systemHeight,
                noteStartX = left + headerW,
                noteEndX = right - dp(12f)
            )
            systemLayout = listOf(listOf(box))
            measureBoxes = listOf(box)
            return systemHeight.toInt()
        }

        // Auto-group measures into clean systems based on event density
        val systems = ArrayList<List<MeasureBox>>()
        val flat = ArrayList<MeasureBox>(n)
        var i = 0
        var sysIdx = 0
        while (i < n) {
            val remaining = n - i
            val density0 = sc.measures[i].v1.size
            val perRow = when {
                w < dp(320f) -> 1
                density0 >= 8 -> 1
                remaining >= 2 && sc.measures[i + 1].v1.size >= 8 -> 1
                remaining >= 3 && density0 <= 3 && sc.measures[i + 1].v1.size <= 3 && sc.measures[i + 2].v1.size <= 3 && w >= dp(360f) -> 3
                remaining >= 2 -> 2
                else -> 1
            }

            val top = sysIdx * systemHeight + dp(6f)
            val bot = top + systemHeight
            val sysHeader = if (sysIdx == 0) headerW else (clefW + keyW + dp(4f))
            val availForBars = (usableW - sysHeader).coerceAtLeast(dp(80f))
            val barW = availForBars / perRow

            val rowBoxes = ArrayList<MeasureBox>(perRow)
            for (k in 0 until perRow) {
                val mIdx = i + k
                val l = if (k == 0) padSide else padSide + sysHeader + barW * k
                val r = padSide + sysHeader + barW * (k + 1)
                val ns = if (k == 0) padSide + sysHeader + dp(8f) else l + dp(10f)
                val ne = r - dp(10f)
                val box = MeasureBox(mIdx, sysIdx, l, top, r, bot, ns, ne)
                rowBoxes.add(box)
                flat.add(box)
            }
            systems.add(rowBoxes)
            i += perRow
            sysIdx++
        }

        systemLayout = systems
        measureBoxes = flat
        return (sysIdx * systemHeight + dp(20f)).toInt()
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val w = MeasureSpec.getSize(widthMeasureSpec).let { if (it <= 0) dp(360f).toInt() else it }
        val desiredH = computeLayout(w)
        setMeasuredDimension(w, resolveSize(desiredH, heightMeasureSpec))
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        val cb = onMeasureTap ?: return super.onTouchEvent(event)
        if (event.action == MotionEvent.ACTION_UP && !singleLineMode) {
            val x = event.x
            val y = event.y
            for (box in measureBoxes) {
                if (x in box.left..box.right && y in box.top..box.bottom) {
                    cb(box.measureIdx)
                    return true
                }
            }
        }
        return onMeasureTap != null || super.onTouchEvent(event)
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val sc = score ?: return
        if (systemLayout.isEmpty()) computeLayout(width)

        val ls = lineSpace
        for (sysIdx in systemLayout.indices) {
            val row = systemLayout[sysIdx]
            if (row.isEmpty()) continue
            val staffTop = row[0].top + staffTopOffset
            val rowLeft = row.first().left
            val rowRight = row.last().right

            // 1. Measure loop shading & active playback shading
            for (box in row) {
                val mIdx = box.measureIdx
                if (loopStart in 0..loopEnd && mIdx in loopStart..loopEnd) {
                    shadePaint.color = colors.blueSoft
                    canvas.drawRoundRect(
                        box.left + dp(1f), staffTop - ls * 2.2f,
                        box.right - dp(1f), staffTop + ls * 6.2f,
                        dp(6f), dp(6f), shadePaint
                    )
                }
                if (mIdx == activeMeasure && !singleLineMode) {
                    shadePaint.color = colors.accentSoft
                    canvas.drawRoundRect(
                        box.left + dp(1f), staffTop - ls * 2.2f,
                        box.right - dp(1f), staffTop + ls * 6.2f,
                        dp(6f), dp(6f), shadePaint
                    )
                }
            }

            // 2. Five crisp staff lines
            for (line in 0..4) {
                val y = staffTop + line * ls
                canvas.drawLine(rowLeft, y, rowRight, y, staffLinePaint)
            }

            // Left start barline
            canvas.drawLine(rowLeft, staffTop, rowLeft, staffTop + 4f * ls, barlinePaint)

            // 3. Treble clef (8vb)
            var cx = rowLeft + dp(14f)
            drawTrebleClef(canvas, cx, staffTop, ls)
            cx += dp(18f)

            // 4. Key signature
            cx = drawKeySignature(canvas, cx, staffTop, ls, sc.keyFifths)

            // 5. Time signature (first system only, unless hidden in note drills)
            if (sysIdx == 0 && !drillHideTimeSig) {
                drawTimeSignature(canvas, cx + dp(8f), staffTop, ls, sc.beatsPerMeasure, sc.beatUnit)
            }

            // 6. Draw each measure in system
            for (box in row) {
                val mIdx = box.measureIdx
                val bar = sc.measures[mIdx]

                // Measure number above start
                if (!singleLineMode) {
                    smallTextPaint.color = colors.muted
                    canvas.drawText("${mIdx + 1}", box.left + dp(3f), staffTop - ls * 2.1f, smallTextPaint)
                }

                // Harmony symbols above staff
                if (showHarmony && bar.chord.isNotEmpty() && !singleLineMode) {
                    chordPaint.color = colors.text
                    canvas.drawText(bar.chord, box.noteStartX, staffTop - ls * 1.9f, chordPaint)
                    if (bar.roman.isNotEmpty()) {
                        val cw = chordPaint.measureText(bar.chord)
                        romanPaint.color = colors.muted
                        canvas.drawText(bar.roman, box.noteStartX + cw + dp(5f), staffTop - ls * 1.9f, romanPaint)
                    }
                }

                val measureTicks = max(1, sc.measureTicks)
                val availX = (box.noteEndX - box.noteStartX).coerceAtLeast(dp(24f))
                val keyAlters = MusicTheory.keyAlterMap(sc.keyFifths)
                val barAccState = HashMap<Int, Int>() // diatAbs -> alter

                val beamUnit = if (sc.beatsPerMeasure == 6 && sc.beatUnit == 8) 18 else (48 / sc.beatUnit)

                // Draw Voice 2 (Bass / Baixaria) stems down first so melody sits clearly on top
                val v2Color = if (highlightBaixaria) colors.blue else colors.text
                drawVoice(
                    canvas = canvas,
                    events = bar.v2,
                    isVoice1 = false,
                    baseColor = v2Color,
                    staffTop = staffTop,
                    ls = ls,
                    noteStartX = box.noteStartX,
                    availX = availX,
                    measureTicks = measureTicks,
                    keyFifths = sc.keyFifths,
                    keyAlters = keyAlters,
                    barAccState = barAccState,
                    measureIdx = mIdx,
                    preferFlats = sc.keyFifths < 0,
                    beatTicks = beamUnit
                )

                // Draw Voice 1 (Melody) stems up
                drawVoice(
                    canvas = canvas,
                    events = bar.v1,
                    isVoice1 = true,
                    baseColor = colors.text,
                    staffTop = staffTop,
                    ls = ls,
                    noteStartX = box.noteStartX,
                    availX = availX,
                    measureTicks = measureTicks,
                    keyFifths = sc.keyFifths,
                    keyAlters = keyAlters,
                    barAccState = barAccState,
                    measureIdx = mIdx,
                    preferFlats = sc.keyFifths < 0,
                    beatTicks = beamUnit
                )

                // Playhead vertical line
                if (mIdx == activeMeasure && activeTick >= 0 && !singleLineMode) {
                    val px = box.noteStartX + (activeTick.toFloat() / measureTicks) * availX
                    strokePaint.color = colors.accent
                    strokePaint.strokeWidth = dp(2.0f)
                    canvas.drawLine(px, staffTop - ls * 1.1f, px, staffTop + ls * 5.2f, strokePaint)
                }

                // Right barline (double barline on final measure)
                val isFinal = mIdx == sc.measures.lastIndex
                if (isFinal) {
                    canvas.drawLine(box.right - dp(4f), staffTop, box.right - dp(4f), staffTop + 4f * ls, barlinePaint)
                    barlinePaint.strokeWidth = dp(2.6f)
                    canvas.drawLine(box.right - dp(1f), staffTop, box.right - dp(1f), staffTop + 4f * ls, barlinePaint)
                    barlinePaint.strokeWidth = dp(1.25f)
                } else {
                    canvas.drawLine(box.right, staffTop, box.right, staffTop + 4f * ls, barlinePaint)
                }
            }
        }
    }

    private class PlacedEvent(
        val idx: Int,
        val ev: ScoreEvent,
        val tick: Int,
        val x: Float,
        val spelled: List<MusicTheory.SpelledNote>,
        val stepMin: Int,
        val stepMax: Int,
        val stemEndY: Float,
        val stemX: Float,
        val color: Int
    )

    private fun drawVoice(
        canvas: Canvas,
        events: List<ScoreEvent>,
        isVoice1: Boolean,
        baseColor: Int,
        staffTop: Float,
        ls: Float,
        noteStartX: Float,
        availX: Float,
        measureTicks: Int,
        keyFifths: Int,
        keyAlters: IntArray,
        barAccState: HashMap<Int, Int>,
        measureIdx: Int,
        preferFlats: Boolean,
        beatTicks: Int
    ) {
        if (events.isEmpty()) return
        val rx = ls * 0.62f
        val ry = ls * 0.44f
        val stemLen = ls * 3.15f
        val placed = ArrayList<PlacedEvent>(events.size)

        var tick = 0
        for (idx in events.indices) {
            val ev = events[idx]
            val frac = if (singleLineMode) {
                (idx + 0.5f) / events.size.coerceAtLeast(1)
            } else {
                (tick.toFloat() + min(ev.durationTicks * 0.25f, 3f)) / measureTicks
            }
            val x = noteStartX + frac * availX

            val color = when {
                singleLineMode && idx < drillCompletedCount -> colors.accent
                singleLineMode && idx == drillActiveIndex && drillErrorFlash -> colors.danger
                singleLineMode && idx == drillActiveIndex -> colors.blue
                measureIdx == targetMeasure && isVoice1 && idx == targetV1Index ->
                    if (hitFlashActive) colors.accent else colors.blue
                else -> baseColor
            }

            if (ev.isRest) {
                drawRest(canvas, x, staffTop, ls, ev.durationTicks, isVoice1, colors.muted)
                tick += ev.durationTicks
                continue
            }

            val spelled = ev.midis.map { MusicTheory.spellMidi(it, keyFifths, preferFlats) }
            val stepMin = spelled.minOf { it.staffStep }
            val stepMax = spelled.maxOf { it.staffStep }

            // Active drill cursor column highlight
            if (singleLineMode && idx == drillActiveIndex) {
                shadePaint.color = if (drillErrorFlash) colors.dangerSoft else colors.blueSoft
                canvas.drawRoundRect(
                    x - ls * 1.4f, staffTop - ls * 2.3f,
                    x + ls * 1.4f, staffTop + ls * 6.5f,
                    dp(8f), dp(8f), shadePaint
                )
            }

            // Draw ledger lines once per note event covering extreme steps
            drawLedgerLines(canvas, x, staffTop, ls, stepMin, stepMax, rx)

            // Draw accidental + notehead(s)
            val isHollow = ev.durationTicks >= 24
            val isWhole = ev.durationTicks >= 48
            val isDotted = ev.durationTicks == 36 || ev.durationTicks == 18 || ev.durationTicks == 9

            for (sn in spelled) {
                val y = stepToY(staffTop, ls, sn.staffStep)

                // Check accidental vs key signature / measure state
                val curState = barAccState[sn.diatAbs] ?: keyAlters[sn.diatInOct]
                if (sn.alter != curState) {
                    val sym = when {
                        sn.alter == 1 -> "♯"
                        sn.alter == -1 -> "♭"
                        else -> "♮"
                    }
                    accPaint.color = color
                    accPaint.textSize = ls * 1.85f
                    canvas.drawText(sym, x - rx * 2.55f, y + ls * 0.55f, accPaint)
                    barAccState[sn.diatAbs] = sn.alter
                }

                // Draw angled oval notehead
                canvas.save()
                canvas.translate(x, y)
                if (!isWhole) canvas.rotate(-18f)
                ovalRect.set(-rx, -ry, rx, ry)
                if (isHollow) {
                    strokePaint.color = color
                    strokePaint.strokeWidth = dp(if (isWhole) 1.9f else 1.55f)
                    canvas.drawOval(ovalRect, strokePaint)
                } else {
                    fillPaint.color = color
                    canvas.drawOval(ovalRect, fillPaint)
                }
                canvas.restore()

                // Augmentation dot
                if (isDotted) {
                    val dotY = if (sn.staffStep % 2 == 0) y - ls * 0.35f else y
                    fillPaint.color = color
                    canvas.drawCircle(x + rx * 1.65f, dotY, dp(1.7f), fillPaint)
                }
            }

            // Optional string/fret hint under/above note
            if (showHints && isVoice1 && spelled.isNotEmpty()) {
                val topSn = spelled.maxByOrNull { it.midi }!!
                val pos = MusicTheory.findBestFingering(topSn.midi)
                if (pos != null) {
                    val hy = if (stepMin < -2) stepToY(staffTop, ls, stepMin) + ls * 1.8f else staffTop + ls * 6.0f
                    smallTextPaint.color = if (singleLineMode && idx == drillActiveIndex) colors.blue else colors.muted
                    val oldAlign = smallTextPaint.textAlign
                    smallTextPaint.textAlign = Paint.Align.CENTER
                    canvas.drawText("${pos.stringNum}ª:${pos.fret}", x, hy, smallTextPaint)
                    smallTextPaint.textAlign = oldAlign
                }
            }

            // Drill checkmark for completed notes
            if (singleLineMode && idx < drillCompletedCount) {
                smallTextPaint.color = colors.accent
                val oldAlign = smallTextPaint.textAlign
                smallTextPaint.textAlign = Paint.Align.CENTER
                canvas.drawText("✓", x, staffTop - ls * 1.4f, smallTextPaint)
                smallTextPaint.textAlign = oldAlign
            }

            // Stem coordinates
            val stemX = if (isVoice1) x + rx * 0.88f else x - rx * 0.88f
            val stemStartY = stepToY(staffTop, ls, if (isVoice1) stepMin else stepMax)
            val stemEndY = stepToY(staffTop, ls, if (isVoice1) stepMax else stepMin) +
                if (isVoice1) -stemLen else stemLen

            if (!isWhole) {
                placed.add(PlacedEvent(idx, ev, tick, x, spelled, stepMin, stepMax, stemEndY, stemX, color))
                // Draw base stem now (beam pass may extend stem end nicely)
                if (ev.durationTicks > 6) {
                    strokePaint.color = color
                    strokePaint.strokeWidth = dp(1.25f)
                    canvas.drawLine(stemX, stemStartY, stemX, stemEndY, strokePaint)
                }
            }

            tick += ev.durationTicks
        }

        // Beam pass for 8th/16th notes (duration <= 6) grouped by beat
        val beamGroups = ArrayList<MutableList<PlacedEvent>>()
        var curGroup = mutableListOf<PlacedEvent>()
        var curBeat = -1
        for (pe in placed) {
            if (pe.ev.durationTicks <= 6 && !singleLineMode) {
                val beat = pe.tick / max(1, beatTicks)
                if (curGroup.isNotEmpty() && beat == curBeat) {
                    curGroup.add(pe)
                } else {
                    if (curGroup.isNotEmpty()) beamGroups.add(curGroup)
                    curGroup = mutableListOf(pe)
                    curBeat = beat
                }
            } else {
                if (curGroup.isNotEmpty()) {
                    beamGroups.add(curGroup)
                    curGroup = mutableListOf()
                }
                if (pe.ev.durationTicks <= 6) {
                    // Single flagged note (e.g. single-line drill)
                    drawStemAndFlag(canvas, pe, staffTop, ls, isVoice1)
                }
            }
        }
        if (curGroup.isNotEmpty()) beamGroups.add(curGroup)

        for (grp in beamGroups) {
            if (grp.size == 1) {
                drawStemAndFlag(canvas, grp[0], staffTop, ls, isVoice1)
            } else {
                val extremeY = if (isVoice1) grp.minOf { it.stemEndY } else grp.maxOf { it.stemEndY }
                // Gentle slope following first to last note
                val slope = ((grp.last().stemEndY - grp.first().stemEndY) * 0.25f).coerceIn(-ls * 0.9f, ls * 0.9f)
                val firstY = extremeY - slope * 0.5f
                val lastY = extremeY + slope * 0.5f
                val x0 = grp.first().stemX
                val x1 = grp.last().stemX
                val span = (x1 - x0).coerceAtLeast(1f)

                for (pe in grp) {
                    val t = (pe.stemX - x0) / span
                    val by = firstY + (lastY - firstY) * t
                    val startY = stepToY(staffTop, ls, if (isVoice1) pe.stepMin else pe.stepMax)
                    strokePaint.color = pe.color
                    strokePaint.strokeWidth = dp(1.25f)
                    canvas.drawLine(pe.stemX, startY, pe.stemX, by, strokePaint)
                }
                // Primary beam (8th)
                val beamThick = dp(3.0f)
                val dir = if (isVoice1) 1f else -1f
                fillPaint.color = grp.first().color
                val bPath = Path().apply {
                    moveTo(x0, firstY)
                    lineTo(x1, lastY)
                    lineTo(x1, lastY + beamThick * dir)
                    lineTo(x0, firstY + beamThick * dir)
                    close()
                }
                canvas.drawPath(bPath, fillPaint)

                // Secondary beam for 16th notes
                var gIdx = 0
                while (gIdx < grp.size) {
                    if (grp[gIdx].ev.durationTicks <= 3) {
                        val sStart = gIdx
                        while (gIdx + 1 < grp.size && grp[gIdx + 1].ev.durationTicks <= 3) gIdx++
                        val sx0 = grp[sStart].stemX
                        val sx1 = if (sStart == gIdx) {
                            if (gIdx + 1 < grp.size) sx0 + dp(6f) else sx0 - dp(6f)
                        } else grp[gIdx].stemX
                        val t0 = ((sx0 - x0) / span).coerceIn(0f, 1f)
                        val t1 = ((sx1 - x0) / span).coerceIn(0f, 1f)
                        val sy0 = firstY + (lastY - firstY) * t0 + dp(4.5f) * dir
                        val sy1 = firstY + (lastY - firstY) * t1 + dp(4.5f) * dir
                        val sPath = Path().apply {
                            moveTo(sx0, sy0)
                            lineTo(sx1, sy1)
                            lineTo(sx1, sy1 + beamThick * 0.8f * dir)
                            lineTo(sx0, sy0 + beamThick * 0.8f * dir)
                            close()
                        }
                        canvas.drawPath(sPath, fillPaint)
                    }
                    gIdx++
                }
            }
        }

        // Ties inside measure
        for (i in 0 until placed.size - 1) {
            val a = placed[i]
            val b = placed[i + 1]
            if (a.ev.tie) {
                val y = stepToY(staffTop, ls, if (isVoice1) a.stepMax else a.stepMin) +
                    if (isVoice1) -ls * 0.55f else ls * 0.55f
                val ctrlY = y + if (isVoice1) -ls * 0.8f else ls * 0.8f
                tiePath.reset()
                tiePath.moveTo(a.x + dp(3f), y)
                tiePath.quadTo((a.x + b.x) * 0.5f, ctrlY, b.x - dp(3f), y)
                strokePaint.color = a.color
                strokePaint.strokeWidth = dp(1.1f)
                canvas.drawPath(tiePath, strokePaint)
            }
        }
    }

    private fun drawStemAndFlag(canvas: Canvas, pe: PlacedEvent, staffTop: Float, ls: Float, isVoice1: Boolean) {
        val startY = stepToY(staffTop, ls, if (isVoice1) pe.stepMin else pe.stepMax)
        strokePaint.color = pe.color
        strokePaint.strokeWidth = dp(1.25f)
        canvas.drawLine(pe.stemX, startY, pe.stemX, pe.stemEndY, strokePaint)
        val dir = if (isVoice1) 1f else -1f
        tiePath.reset()
        tiePath.moveTo(pe.stemX, pe.stemEndY)
        tiePath.cubicTo(
            pe.stemX + ls * 0.7f, pe.stemEndY + ls * 0.5f * dir,
            pe.stemX + ls * 1.1f, pe.stemEndY + ls * 1.2f * dir,
            pe.stemX + ls * 0.55f, pe.stemEndY + ls * 2.1f * dir
        )
        strokePaint.strokeWidth = dp(1.8f)
        canvas.drawPath(tiePath, strokePaint)
        if (pe.ev.durationTicks <= 3) {
            val y2 = pe.stemEndY + ls * 0.75f * dir
            tiePath.reset()
            tiePath.moveTo(pe.stemX, y2)
            tiePath.cubicTo(
                pe.stemX + ls * 0.65f, y2 + ls * 0.45f * dir,
                pe.stemX + ls * 1.0f, y2 + ls * 1.05f * dir,
                pe.stemX + ls * 0.5f, y2 + ls * 1.8f * dir
            )
            canvas.drawPath(tiePath, strokePaint)
        }
    }

    private fun drawLedgerLines(
        canvas: Canvas,
        x: Float,
        staffTop: Float,
        ls: Float,
        stepMin: Int,
        stepMax: Int,
        rx: Float
    ) {
        val halfW = rx * 1.6f
        // Below bottom line (E4 = step 0): ledger lines at -2, -4, -6
        var s = -2
        while (s >= stepMin) {
            val y = stepToY(staffTop, ls, s)
            canvas.drawLine(x - halfW, y, x + halfW, y, staffLinePaint)
            s -= 2
        }
        // Above top line (F5 = step 8): ledger lines at 10, 12, 14
        s = 10
        while (s <= stepMax) {
            val y = stepToY(staffTop, ls, s)
            canvas.drawLine(x - halfW, y, x + halfW, y, staffLinePaint)
            s += 2
        }
    }

    private fun drawRest(
        canvas: Canvas,
        x: Float,
        staffTop: Float,
        ls: Float,
        durationTicks: Int,
        isVoice1: Boolean,
        color: Int
    ) {
        fillPaint.color = color
        strokePaint.color = color
        val midY = staffTop + ls * if (isVoice1) 2.0f else 3.0f
        when {
            durationTicks >= 36 -> {
                canvas.drawRect(x - ls * 0.5f, staffTop + ls, x + ls * 0.5f, staffTop + ls * 1.45f, fillPaint)
            }
            durationTicks >= 24 -> {
                canvas.drawRect(x - ls * 0.5f, staffTop + ls * 1.55f, x + ls * 0.5f, staffTop + ls * 2.0f, fillPaint)
            }
            durationTicks >= 12 -> {
                // Minimal quarter rest zigzag
                tiePath.reset()
                tiePath.moveTo(x - ls * 0.25f, midY - ls * 1.0f)
                tiePath.lineTo(x + ls * 0.30f, midY - ls * 0.35f)
                tiePath.lineTo(x - ls * 0.25f, midY + ls * 0.25f)
                tiePath.lineTo(x + ls * 0.25f, midY + ls * 0.9f)
                strokePaint.strokeWidth = dp(1.9f)
                canvas.drawPath(tiePath, strokePaint)
            }
            else -> {
                // Clean eighth/sixteenth rest
                canvas.drawCircle(x - ls * 0.2f, midY - ls * 0.35f, dp(1.9f), fillPaint)
                strokePaint.strokeWidth = dp(1.3f)
                canvas.drawLine(x - ls * 0.1f, midY - ls * 0.3f, x + ls * 0.35f, midY - ls * 0.5f, strokePaint)
                canvas.drawLine(x + ls * 0.35f, midY - ls * 0.5f, x - ls * 0.05f, midY + ls * 0.95f, strokePaint)
            }
        }
    }

    private fun drawTrebleClef(canvas: Canvas, cx: Float, staffTop: Float, ls: Float) {
        clefPaint.color = colors.text
        clefPaint.strokeWidth = dp(1.9f)
        clefPath.reset()
        // Crisp stylized vector G-clef centered around the 2nd line (G4 = staffTop + 3*ls)
        val gY = staffTop + 3f * ls
        clefPath.moveTo(cx + ls * 0.15f, gY + ls * 0.1f)
        clefPath.cubicTo(
            cx + ls * 0.95f, gY - ls * 0.25f,
            cx + ls * 0.85f, gY + ls * 1.15f,
            cx - ls * 0.1f, gY + ls * 1.0f
        )
        clefPath.cubicTo(
            cx - ls * 1.05f, gY + ls * 0.85f,
            cx - ls * 0.95f, gY - ls * 1.25f,
            cx + ls * 0.35f, gY - ls * 2.25f
        )
        clefPath.cubicTo(
            cx + ls * 0.95f, gY - ls * 2.8f,
            cx + ls * 0.7f, gY - ls * 4.1f,
            cx + ls * 0.18f, gY - ls * 4.05f
        )
        clefPath.cubicTo(
            cx - ls * 0.22f, gY - ls * 3.98f,
            cx - ls * 0.12f, gY - ls * 2.7f,
            cx + ls * 0.12f, gY - ls * 1.2f
        )
        clefPath.lineTo(cx + ls * 0.2f, gY + ls * 1.85f)
        clefPath.cubicTo(
            cx + ls * 0.22f, gY + ls * 2.45f,
            cx - ls * 0.55f, gY + ls * 2.45f,
            cx - ls * 0.6f, gY + ls * 1.95f
        )
        canvas.drawPath(clefPath, clefPaint)

        // Small "8" below clef indicating guitar treble_8 (sounds 1 octave lower)
        smallTextPaint.color = colors.muted
        val oldAlign = smallTextPaint.textAlign
        smallTextPaint.textAlign = Paint.Align.CENTER
        smallTextPaint.textSize = ls * 1.05f
        canvas.drawText("8", cx, staffTop + 5.75f * ls, smallTextPaint)
        smallTextPaint.textSize = dp(9f)
        smallTextPaint.textAlign = oldAlign
    }

    private fun drawKeySignature(canvas: Canvas, startX: Float, staffTop: Float, ls: Float, keyFifths: Int): Float {
        if (keyFifths == 0) return startX
        val count = min(abs(keyFifths), 6)
        val isSharp = keyFifths > 0
        val steps = if (isSharp) MusicTheory.SHARP_STAFF_STEPS else MusicTheory.FLAT_STAFF_STEPS
        val sym = if (isSharp) "♯" else "♭"
        accPaint.color = colors.text
        accPaint.textSize = ls * 1.95f
        var x = startX
        for (i in 0 until count) {
            val y = stepToY(staffTop, ls, steps[i])
            canvas.drawText(sym, x, y + ls * 0.55f, accPaint)
            x += dp(8.5f)
        }
        return x + dp(4f)
    }

    private fun drawTimeSignature(canvas: Canvas, cx: Float, staffTop: Float, ls: Float, beats: Int, unit: Int) {
        timeSigPaint.textSize = ls * 2.3f
        timeSigPaint.color = colors.text
        canvas.drawText(beats.toString(), cx, staffTop + ls * 1.85f, timeSigPaint)
        canvas.drawText(unit.toString(), cx, staffTop + ls * 3.85f, timeSigPaint)
    }

    // Bottom staff line E4 = step 0 -> y = staffTop + 4 * ls
    private fun stepToY(staffTop: Float, ls: Float, step: Int): Float {
        return staffTop + 4f * ls - step * (ls * 0.5f)
    }
}
