package com.partitura.violao

import android.app.AlertDialog
import android.content.Context
import android.graphics.Color
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.View
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

/**
 * Full-screen interactive score reader & practice studio:
 * - Polyphonic playback (60/75/90/100% BPM, Both/Melody/Bass, Metronome, Swing, A-B loop)
 * - Mic "Wait-for-note" follow-along mode
 * - Optional Harmony labels & Fretboard hint drawer
 */
class ScoreStudioView(
    context: Context,
    private val score: GuitarScore,
    private val synth: PolyphonicGuitarSynth,
    private val progress: ProgressStore,
    private val requestMicPermission: (onGranted: () -> Unit) -> Unit,
    private val registerMicCallbacks: (
        onPitch: (Float, Float, Boolean) -> Unit,
        onSilence: () -> Unit
    ) -> Unit,
    private val startMicEngine: () -> Unit,
    private val stopMicEngine: () -> Unit,
    private val onClose: () -> Unit
) : LinearLayout(context) {

    private val colors = ThemeColors(context)
    private val handler = Handler(Looper.getMainLooper())

    private val scoreView = ScoreCanvasView(context)
    private val scrollView = ScrollView(context)
    private val hintDeck = LinearLayout(context)
    private val hintNeck = FretboardCanvasView(context)
    private val hintLabel = UiKit.makeText(context, "", 12.5f, colors.muted, medium = true, gravity = Gravity.CENTER)

    private var bpmScale = 1.0f
    private var voiceMode = VoicePlaybackMode.BOTH
    private var metronome = false
    private var showHarmony = true
    private var showHints = false
    private var micFollowMode = false
    private var loopSelecting = false
    private var loopStart = -1
    private var loopEnd = -1

    private var targetMeasureIdx = 0
    private var targetV1Idx = 0
    private var lastHitMs = 0L
    private var lastMatchedMidi = -1

    private lateinit var playBtn: TextView
    private lateinit var micBtn: TextView
    private lateinit var masterBtn: TextView
    private lateinit var metroChip: TextView
    private lateinit var loopChip: TextView
    private lateinit var harmonyChip: TextView
    private lateinit var hintChip: TextView
    private lateinit var voiceChip: TextView
    private val speedChips = ArrayList<Pair<Float, TextView>>()

    private val playback = ScorePlaybackEngine(
        synth = synth,
        onPosition = { mIdx, tick ->
            handler.post {
                scoreView.activeMeasure = mIdx
                scoreView.activeTick = tick
                if (tick == 0) {
                    scrollView.smoothScrollTo(0, scoreView.getMeasureY(mIdx))
                }
            }
        },
        onFinished = {
            handler.post {
                scoreView.activeMeasure = -1
                scoreView.activeTick = -1
                updatePlayButton()
            }
        }
    )

    init {
        orientation = VERTICAL
        setBackgroundColor(colors.bg)
        buildLayout()
    }

    fun cleanup() {
        playback.stop()
        if (micFollowMode) {
            micFollowMode = false
            stopMicEngine()
        }
        handler.removeCallbacksAndMessages(null)
    }

    private fun buildLayout() {
        val ctx = context

        // Top Bar
        val topBar = LinearLayout(ctx).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(UiKit.dp(ctx, 14), UiKit.dp(ctx, 10), UiKit.dp(ctx, 14), UiKit.dp(ctx, 10))
            layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT)
        }

        val backBtn = UiKit.makeChip(ctx, colors, "‹ Voltar", padH = 12, padV = 7, sizeSp = 13f).apply {
            setOnClickListener {
                cleanup()
                onClose()
            }
        }

        val titleCol = LinearLayout(ctx).apply {
            orientation = VERTICAL
            gravity = Gravity.CENTER
            layoutParams = LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f).apply {
                marginStart = UiKit.dp(ctx, 8)
                marginEnd = UiKit.dp(ctx, 8)
            }
        }
        titleCol.addView(UiKit.makeText(ctx, score.title, 14.5f, colors.text, medium = true, gravity = Gravity.CENTER, wrap = false).apply {
            maxLines = 1
        })
        titleCol.addView(UiKit.makeText(
            ctx,
            "${score.composer} · ${MusicTheory.keySignatureLabel(score.keyFifths, score.isMinor)}",
            11.5f, colors.muted, gravity = Gravity.CENTER, wrap = false
        ).apply { maxLines = 1 })

        val infoBtn = UiKit.makeChip(ctx, colors, "Info", padH = 11, padV = 7, sizeSp = 12.5f).apply {
            setOnClickListener { showInfoDialog() }
        }

        topBar.addView(backBtn)
        topBar.addView(titleCol)
        topBar.addView(infoBtn)
        addView(topBar)

        // Score Scroll Area
        scoreView.apply {
            this.score = this@ScoreStudioView.score
            showHarmony = this@ScoreStudioView.showHarmony
            showHints = this@ScoreStudioView.showHints
            highlightBaixaria = this@ScoreStudioView.score.category == "Choro"
            onMeasureTap = { idx -> handleMeasureTap(idx) }
        }
        val scoreWrap = LinearLayout(ctx).apply {
            orientation = VERTICAL
            setPadding(UiKit.dp(ctx, 10), UiKit.dp(ctx, 8), UiKit.dp(ctx, 10), UiKit.dp(ctx, 20))
            addView(scoreView, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
        }
        scrollView.apply {
            setBackgroundColor(colors.surface)
            isVerticalScrollBarEnabled = true
            layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f)
            addView(scoreWrap, android.widget.FrameLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
        }
        addView(scrollView)

        // Optional Fretboard Hint Drawer (hidden by default for true reading!)
        hintDeck.apply {
            orientation = VERTICAL
            visibility = View.GONE
            setPadding(UiKit.dp(ctx, 14), UiKit.dp(ctx, 8), UiKit.dp(ctx, 14), UiKit.dp(ctx, 6))
            setBackgroundColor(colors.bg)
            addView(hintLabel.apply { setPadding(0, 0, 0, UiKit.dp(ctx, 6)) })
            hintNeck.onFretTap = { _, _, midi -> synth.playNote(midi, 0.78f, 1.4f) }
            addView(hintNeck, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
        }
        addView(hintDeck)

        // Control Dock
        val dock = LinearLayout(ctx).apply {
            orientation = VERTICAL
            setBackgroundColor(colors.bg)
            setPadding(UiKit.dp(ctx, 14), UiKit.dp(ctx, 10), UiKit.dp(ctx, 14), UiKit.dp(ctx, 12))
            layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT)
        }

        // Row 1: Primary Actions (Play, Mic Wait-Note, Mastered)
        val row1 = LinearLayout(ctx).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = UiKit.dp(ctx, 9)
            }
        }
        playBtn = UiKit.makeChip(ctx, colors, "▶ Ouvir", active = true, activeBg = colors.text, activeFg = colors.bg, padH = 18, padV = 10, sizeSp = 13.5f).apply {
            layoutParams = LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = UiKit.dp(ctx, 6) }
            setOnClickListener { togglePlayback() }
        }
        micBtn = UiKit.makeChip(ctx, colors, "Seguir c/ Mic", active = false, padH = 14, padV = 10, sizeSp = 13f).apply {
            layoutParams = LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = UiKit.dp(ctx, 6) }
            setOnClickListener { toggleMicFollow() }
        }
        val isMast = progress.isPieceMastered(score.id)
        masterBtn = UiKit.makeChip(
            ctx, colors,
            if (isMast) "✓ Dominada" else "Marcar",
            active = isMast, activeBg = colors.accent, activeFg = colors.bg,
            padH = 12, padV = 10, sizeSp = 12.5f
        ).apply {
            setOnClickListener {
                val now = !progress.isPieceMastered(score.id)
                progress.setPieceMastered(score.id, now)
                text = if (now) "✓ Dominada" else "Marcar"
                UiKit.styleChip(ctx, this, colors, now, colors.accent, colors.bg)
            }
        }
        row1.addView(playBtn)
        row1.addView(micBtn)
        row1.addView(masterBtn)
        dock.addView(row1)

        // Row 2: Scrollable fine controls (Speed, Voice, Metronome, Loop A-B, Harmony, Hint)
        val rowScroll = HorizontalScrollView(ctx).apply {
            isHorizontalScrollBarEnabled = false
            layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT)
        }
        val row2 = LinearLayout(ctx).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

        val speeds = listOf(0.6f to "60%", 0.75f to "75%", 0.9f to "90%", 1.0f to "100%")
        for ((scVal, lbl) in speeds) {
            val chip = UiKit.makeChip(ctx, colors, lbl, active = (scVal == bpmScale), padH = 10, padV = 6, sizeSp = 12f).apply {
                (layoutParams as LayoutParams).marginEnd = UiKit.dp(ctx, 5)
                setOnClickListener {
                    bpmScale = scVal
                    for ((v, tv) in speedChips) UiKit.styleChip(ctx, tv, colors, v == bpmScale)
                    if (playback.isPlaying) restartPlayback()
                }
            }
            speedChips.add(scVal to chip)
            row2.addView(chip)
        }

        voiceChip = UiKit.makeChip(ctx, colors, "Ambas vozes", active = false, padH = 11, padV = 6, sizeSp = 12f).apply {
            (layoutParams as LayoutParams).marginEnd = UiKit.dp(ctx, 5)
            setOnClickListener {
                voiceMode = when (voiceMode) {
                    VoicePlaybackMode.BOTH -> VoicePlaybackMode.MELODY
                    VoicePlaybackMode.MELODY -> VoicePlaybackMode.BASS
                    VoicePlaybackMode.BASS -> VoicePlaybackMode.BOTH
                }
                text = when (voiceMode) {
                    VoicePlaybackMode.BOTH -> "Ambas vozes"
                    VoicePlaybackMode.MELODY -> "Só melodia"
                    VoicePlaybackMode.BASS -> "Só baixaria"
                }
                if (playback.isPlaying) restartPlayback()
            }
        }
        metroChip = UiKit.makeChip(ctx, colors, "Metrônomo", active = false, padH = 11, padV = 6, sizeSp = 12f).apply {
            (layoutParams as LayoutParams).marginEnd = UiKit.dp(ctx, 5)
            setOnClickListener {
                metronome = !metronome
                UiKit.styleChip(ctx, this, colors, metronome, colors.blue, colors.bg)
                if (playback.isPlaying) restartPlayback()
            }
        }
        loopChip = UiKit.makeChip(ctx, colors, "Loop A–B", active = false, padH = 11, padV = 6, sizeSp = 12f).apply {
            (layoutParams as LayoutParams).marginEnd = UiKit.dp(ctx, 5)
            setOnClickListener {
                if (loopStart >= 0 && loopEnd >= 0) {
                    loopStart = -1; loopEnd = -1; loopSelecting = false
                    scoreView.loopStart = -1; scoreView.loopEnd = -1
                    text = "Loop A–B"
                    UiKit.styleChip(ctx, this, colors, false)
                } else {
                    loopSelecting = true
                    text = "Toque 2 comp."
                    UiKit.styleChip(ctx, this, colors, true, colors.amber, colors.bg)
                }
            }
        }
        harmonyChip = UiKit.makeChip(ctx, colors, "Harmonia", active = showHarmony, activeBg = colors.surfaceActive, activeFg = colors.text, padH = 11, padV = 6, sizeSp = 12f).apply {
            (layoutParams as LayoutParams).marginEnd = UiKit.dp(ctx, 5)
            setOnClickListener {
                showHarmony = !showHarmony
                scoreView.showHarmony = showHarmony
                UiKit.styleChip(ctx, this, colors, showHarmony, colors.surfaceActive, colors.text)
            }
        }
        hintChip = UiKit.makeChip(ctx, colors, "Dica braço", active = showHints, padH = 11, padV = 6, sizeSp = 12f).apply {
            setOnClickListener {
                showHints = !showHints
                scoreView.showHints = showHints
                hintDeck.visibility = if (showHints) View.VISIBLE else View.GONE
                UiKit.styleChip(ctx, this, colors, showHints, colors.blue, colors.bg)
                if (showHints) updateHintForCurrentTarget()
            }
        }

        row2.addView(voiceChip)
        row2.addView(metroChip)
        row2.addView(loopChip)
        row2.addView(harmonyChip)
        row2.addView(hintChip)
        rowScroll.addView(row2)
        dock.addView(rowScroll)
        addView(dock)
    }

    private fun handleMeasureTap(idx: Int) {
        if (loopSelecting) {
            if (loopStart == -1) {
                loopStart = idx
                loopEnd = idx
                scoreView.loopStart = idx
                scoreView.loopEnd = idx
                loopChip.text = "A:${idx + 1} · B?"
            } else {
                val a = minOf(loopStart, idx)
                val b = maxOf(loopStart, idx)
                loopStart = a
                loopEnd = b
                loopSelecting = false
                scoreView.loopStart = a
                scoreView.loopEnd = b
                loopChip.text = "Loop ${a + 1}–${b + 1}"
                UiKit.styleChip(context, loopChip, colors, true, colors.blue, colors.bg)
                if (playback.isPlaying) restartPlayback()
            }
            return
        }

        // Otherwise jump playback / mic target to tapped measure
        if (micFollowMode) {
            targetMeasureIdx = idx
            targetV1Idx = 0
            advanceToNextPlayableEvent()
            updateHintForCurrentTarget()
        } else {
            val start = if (loopStart >= 0 && loopEnd >= 0) loopStart else 0
            val end = if (loopStart >= 0 && loopEnd >= 0) loopEnd else score.measures.lastIndex
            playback.start(score, bpmScale, voiceMode, metronome, start, end, loopStart >= 0, idx)
            updatePlayButton()
        }
    }

    private fun togglePlayback() {
        if (micFollowMode) {
            micFollowMode = false
            stopMicEngine()
            scoreView.targetMeasure = -1
            scoreView.targetV1Index = -1
            micBtn.text = "Seguir c/ Mic"
            UiKit.styleChip(context, micBtn, colors, false)
        }
        if (playback.isPlaying) {
            playback.stop()
            scoreView.activeMeasure = -1
            scoreView.activeTick = -1
        } else {
            restartPlayback()
        }
        updatePlayButton()
    }

    private fun restartPlayback() {
        val hasLoop = loopStart in 0..loopEnd
        playback.start(
            score = score,
            bpmScale = bpmScale,
            voiceMode = voiceMode,
            metronome = metronome,
            loopStart = if (hasLoop) loopStart else 0,
            loopEnd = if (hasLoop) loopEnd else score.measures.lastIndex,
            repeatLoop = hasLoop
        )
        updatePlayButton()
    }

    private fun updatePlayButton() {
        if (playback.isPlaying) {
            playBtn.text = "■ Parar (${(score.defaultBpm * bpmScale).toInt()})"
            UiKit.styleChip(context, playBtn, colors, true, colors.danger, colors.bg)
        } else {
            playBtn.text = "▶ Ouvir"
            UiKit.styleChip(context, playBtn, colors, true, colors.text, colors.bg)
        }
    }

    private fun toggleMicFollow() {
        if (micFollowMode) {
            micFollowMode = false
            stopMicEngine()
            scoreView.targetMeasure = -1
            scoreView.targetV1Index = -1
            micBtn.text = "Seguir c/ Mic"
            UiKit.styleChip(context, micBtn, colors, false)
            return
        }
        playback.stop()
        updatePlayButton()
        requestMicPermission {
            micFollowMode = true
            targetMeasureIdx = if (loopStart >= 0) loopStart else 0
            targetV1Idx = 0
            lastMatchedMidi = -1
            advanceToNextPlayableEvent()
            updateHintForCurrentTarget()
            micBtn.text = "■ Parar Mic"
            UiKit.styleChip(context, micBtn, colors, true, colors.accent, colors.bg)
            registerMicCallbacks(
                { freq, _, isOnset -> handler.post { handleMicPitch(freq, isOnset) } },
                {}
            )
            startMicEngine()
        }
    }

    private fun advanceToNextPlayableEvent() {
        val endM = if (loopEnd >= 0) loopEnd else score.measures.lastIndex
        val startM = if (loopStart >= 0) loopStart else 0
        var tries = 0
        while (tries < 300) {
            tries++
            if (targetMeasureIdx > endM) targetMeasureIdx = startM
            val bar = score.measures.getOrNull(targetMeasureIdx) ?: break
            if (targetV1Idx >= bar.v1.size) {
                targetMeasureIdx++
                targetV1Idx = 0
                continue
            }
            if (!bar.v1[targetV1Idx].isRest) break
            targetV1Idx++
        }
        scoreView.targetMeasure = targetMeasureIdx
        scoreView.targetV1Index = targetV1Idx
        scoreView.hitFlashActive = false
        scrollView.smoothScrollTo(0, scoreView.getMeasureY(targetMeasureIdx))
    }

    private fun handleMicPitch(freq: Float, isOnset: Boolean) {
        if (!micFollowMode) return
        val now = System.currentTimeMillis()
        if (now - lastHitMs < 240L) return
        val bar = score.measures.getOrNull(targetMeasureIdx) ?: return
        val ev = bar.v1.getOrNull(targetV1Idx) ?: return
        if (ev.isRest) return
        val detected = MusicTheory.freqToNearestMidi(freq)
        val sameNoteLatch = (detected == lastMatchedMidi && !isOnset && now - lastHitMs < 750L)
        if (sameNoteLatch) return
        val matched = ev.midis.any { m -> m == detected || kotlin.math.abs(MusicTheory.centsFromMidi(freq, m)) <= 38f }
        if (matched) {
            lastHitMs = now
            lastMatchedMidi = detected
            scoreView.hitFlashActive = true
            progress.recordSrsAttempt(ev.topMidi, true, 900L)
            handler.postDelayed({
                if (!micFollowMode) return@postDelayed
                targetV1Idx++
                advanceToNextPlayableEvent()
                updateHintForCurrentTarget()
            }, 130L)
        }
    }

    private fun updateHintForCurrentTarget() {
        if (!showHints) return
        val bar = score.measures.getOrNull(targetMeasureIdx.coerceAtLeast(0)) ?: return
        val ev = bar.v1.getOrNull(targetV1Idx) ?: bar.v1.firstOrNull { !it.isRest } ?: return
        val midi = ev.topMidi
        if (midi < 0) return
        val sn = MusicTheory.spellMidi(midi, score.keyFifths)
        val pos = MusicTheory.findBestFingering(midi)
        hintLabel.text = "Nota alvo: ${sn.labelPtOct} (${sn.labelCifraOct})" +
            (if (pos != null) "  ·  Corda ${pos.stringNum}ª, Casa ${pos.fret}" else "")
        hintNeck.markers = if (pos != null) {
            listOf(FretMarker(pos.stringNum, pos.fret, sn.cifra, FretDotRole.ROOT))
        } else emptyList()
    }

    private fun showInfoDialog() {
        val swingNote = if (score.swing) "\n• Swing ativado automaticamente no playback." else ""
        val msg = "${score.description}$swingNote\n\n" +
            "Compassos: ${score.measures.size}  ·  ${score.beatsPerMeasure}/${score.beatUnit}  ·  ${score.defaultBpm} BPM\n\n" +
            "Licença: ${score.license}\n${score.attribution}"
        AlertDialog.Builder(context)
            .setTitle("${score.title} (${score.year})")
            .setMessage(msg)
            .setPositiveButton("Fechar", null)
            .show()
    }
}
