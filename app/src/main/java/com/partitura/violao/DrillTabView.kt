package com.partitura.violao

import android.content.Context
import android.graphics.Color
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.Gravity
import android.view.View
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import kotlin.math.abs
import kotlin.random.Random

/**
 * Tab 2: Treino Interativo com Microfone + Repetição Espaçada (SRS).
 * 4 modes: Leitura (SRS), Ritmo & Frases, Baixarias (Bordões), and Ouvido (Intervalos & Acordes).
 */
class DrillTabView(
    context: Context,
    private val synth: PolyphonicGuitarSynth,
    private val progress: ProgressStore,
    private val hasMicPermission: () -> Boolean,
    private val requestMicPermission: (onGranted: () -> Unit) -> Unit,
    private val registerMicCallbacks: (
        onPitch: (Float, Float, Boolean) -> Unit,
        onSilence: () -> Unit
    ) -> Unit,
    private val startMicEngine: () -> Unit,
    private val stopMicEngine: () -> Unit
) : ScrollView(context) {

    private val colors = ThemeColors(context)
    private val handler = Handler(Looper.getMainLooper())
    private val content = LinearLayout(context)

    private var mode = 0 // 0=Leitura, 1=Ritmo, 2=Baixarias, 3=Ouvido
    private var scopeIndex = 0
    private var showHint = false
    private var silentButtons = false
    private var micActive = false

    private data class ScopeDef(val id: String, val label: String, val keyFifths: Int, val pool: IntArray)

    private val scopes = listOf(
        ScopeDef("open_strings", "Cordas Soltas", 0, intArrayOf(40, 45, 50, 55, 59, 64)),
        ScopeDef("first_pos", "1ª Posição", 0, intArrayOf(40, 41, 43, 45, 47, 48, 50, 52, 53, 55, 57, 59, 60, 62, 64, 65, 67)),
        ScopeDef("accidentals", "Acidentes ♯/♭", 0, intArrayOf(42, 44, 46, 49, 51, 54, 56, 58, 61, 63, 66, 68)),
        ScopeDef("bass_lines", "Bordões / Baixarias", 0, intArrayOf(40, 41, 42, 43, 44, 45, 46, 47, 48, 49, 50, 51, 52)),
        ScopeDef("pos_v", "Posição V", 0, intArrayOf(45, 47, 48, 50, 52, 53, 55, 57, 59, 60, 62, 64, 65, 67, 69, 71, 72)),
        ScopeDef("full_neck", "Braço Todo", 1, intArrayOf(40, 43, 45, 47, 48, 50, 52, 54, 55, 57, 59, 60, 62, 64, 66, 67, 69, 71, 72, 74, 76)),
        ScopeDef("srs_review", "Revisão SRS", 0, intArrayOf(40, 43, 45, 47, 48, 50, 52, 53, 55, 57, 59, 60, 62, 64, 65, 67, 69, 71, 72))
    )

    // Note sequence state
    private var currentSequence: IntArray = IntArray(6)
    private var seqIdx = 0
    private var noteShownMs = 0L
    private var lastMatchedMs = 0L
    private var lastMatchedMidi = -1
    private var sessionHits = 0
    private var sessionStreak = 0
    private var detectedLabel = "Aguardando nota..."

    // Rhythm phrases
    private var phraseIndex = 0
    private val rhythmPhrases: List<Pair<String, GuitarScore>> by lazy { buildRhythmPhrases() }

    // Ear training state
    private var earIsChords = false
    private var earAnswerLabel = ""
    private var earPromptMidis = intArrayOf()
    private var earOptions = emptyList<String>()
    private var earFeedback = "Ouça e identifique o intervalo ou acorde."
    private var earAnswered = false
    private var earScoreView: ScoreCanvasView? = null
    private var earFeedbackTv: TextView? = null

    private var drillScoreView: ScoreCanvasView? = null
    private var statusTv: TextView? = null
    private var statsTv: TextView? = null
    private var hintTv: TextView? = null
    private var hintNeck: FretboardCanvasView? = null

    init {
        isVerticalScrollBarEnabled = false
        content.orientation = LinearLayout.VERTICAL
        content.setPadding(
            UiKit.dp(context, 16), UiKit.dp(context, 12),
            UiKit.dp(context, 16), UiKit.dp(context, 28)
        )
        addView(content, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
        generateSequence()
        render()
    }

    fun selectScope(scopeId: String) {
        if (scopeId == "bass_lines") {
            mode = 2
            scopeIndex = scopes.indexOfFirst { it.id == "bass_lines" }.coerceAtLeast(0)
        } else {
            mode = 0
            scopeIndex = scopes.indexOfFirst { it.id == scopeId }.coerceAtLeast(0)
        }
        generateSequence()
        render()
        if (isShown && hasMicPermission() && !silentButtons) beginMic()
    }

    fun onTabVisible() {
        if (mode in 0..2 && !silentButtons && hasMicPermission()) {
            beginMic()
        }
    }

    fun onTabHidden() {
        if (micActive) {
            micActive = false
            stopMicEngine()
        }
        handler.removeCallbacksAndMessages(null)
    }

    private fun beginMic() {
        if (mode == 3 || silentButtons) return
        if (!hasMicPermission()) {
            requestMicPermission { beginMic() }
            return
        }
        micActive = true
        registerMicCallbacks(
            onPitch = { freq, _, isOnset -> handler.post { handlePitch(freq, isOnset) } },
            onSilence = {}
        )
        startMicEngine()
    }

    private fun activeScope(): ScopeDef = if (mode == 2) {
        scopes.first { it.id == "bass_lines" }
    } else scopes[scopeIndex]

    private fun generateSequence() {
        seqIdx = 0
        noteShownMs = SystemClock.elapsedRealtime()
        lastMatchedMidi = -1
        when (mode) {
            1 -> {
                val sc = rhythmPhrases[phraseIndex].second
                val notes = sc.measures.flatMap { it.v1 }.filter { !it.isRest }.map { it.topMidi }
                currentSequence = notes.toIntArray()
            }
            2 -> {
                // Authentic bass-line pattern on strings 6-4 (E2..E3)
                val bassPool = intArrayOf(40, 41, 43, 45, 47, 48, 50, 52)
                var prev = -1
                currentSequence = IntArray(6) {
                    val m = progress.pickNextSrsMidi(bassPool, prev)
                    prev = m
                    m
                }
            }
            else -> {
                val sc = activeScope()
                var prev = -1
                currentSequence = IntArray(6) {
                    val m = progress.pickNextSrsMidi(sc.pool, prev)
                    prev = m
                    m
                }
            }
        }
    }

    private fun render() {
        content.removeAllViews()
        val ctx = context

        content.addView(UiKit.makeText(ctx, "Treino", 28f, colors.text, medium = true).apply {
            letterSpacing = -0.02f
        })
        content.addView(UiKit.makeText(
            ctx,
            "Leitura com microfone em tempo real e repetição espaçada.",
            14f, colors.muted
        ).apply { setPadding(0, UiKit.dp(ctx, 4), 0, UiKit.dp(ctx, 14)) })

        // Mode segmented chips
        val modeScroll = HorizontalScrollView(ctx).apply {
            isHorizontalScrollBarEnabled = false
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = UiKit.dp(ctx, 12) }
        }
        val modeRow = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL }
        val modeNames = listOf("Leitura SRS", "Ritmo & Frases", "Baixarias", "Ouvido")
        for (i in modeNames.indices) {
            val chip = UiKit.makeChip(ctx, colors, modeNames[i], active = (i == mode), padH = 14, padV = 8, sizeSp = 13f).apply {
                (layoutParams as LinearLayout.LayoutParams).marginEnd = UiKit.dp(ctx, 6)
                setOnClickListener {
                    if (mode == i) return@setOnClickListener
                    mode = i
                    if (mode == 3) {
                        onTabHidden()
                        nextEarQuestion()
                    } else {
                        generateSequence()
                        if (!silentButtons && hasMicPermission()) beginMic()
                    }
                    render()
                }
            }
            modeRow.addView(chip)
        }
        modeScroll.addView(modeRow)
        content.addView(modeScroll)

        if (mode == 3) {
            renderEarMode()
            return
        }

        // Scope selector (only for Leitura SRS)
        if (mode == 0) {
            val scScroll = HorizontalScrollView(ctx).apply {
                isHorizontalScrollBarEnabled = false
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = UiKit.dp(ctx, 12) }
            }
            val scRow = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL }
            for (i in scopes.indices) {
                val chip = UiKit.makeChip(
                    ctx, colors, scopes[i].label,
                    active = (i == scopeIndex), activeBg = colors.blue, activeFg = colors.bg,
                    padH = 11, padV = 6, sizeSp = 12f
                ).apply {
                    (layoutParams as LinearLayout.LayoutParams).marginEnd = UiKit.dp(ctx, 5)
                    setOnClickListener {
                        scopeIndex = i
                        generateSequence()
                        render()
                    }
                }
                scRow.addView(chip)
            }
            scScroll.addView(scRow)
            content.addView(scScroll)
        } else if (mode == 1) {
            val phScroll = HorizontalScrollView(ctx).apply {
                isHorizontalScrollBarEnabled = false
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = UiKit.dp(ctx, 12) }
            }
            val phRow = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL }
            for (i in rhythmPhrases.indices) {
                val chip = UiKit.makeChip(
                    ctx, colors, rhythmPhrases[i].first,
                    active = (i == phraseIndex), activeBg = colors.blue, activeFg = colors.bg,
                    padH = 11, padV = 6, sizeSp = 12f
                ).apply {
                    (layoutParams as LinearLayout.LayoutParams).marginEnd = UiKit.dp(ctx, 5)
                    setOnClickListener {
                        phraseIndex = i
                        generateSequence()
                        render()
                    }
                }
                phRow.addView(chip)
            }
            phScroll.addView(phRow)
            content.addView(phScroll)
        }

        // Staff Card
        val staffCard = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            background = UiKit.cardDrawable(ctx, colors.surface, colors.border, 18f)
            setPadding(UiKit.dp(ctx, 10), UiKit.dp(ctx, 12), UiKit.dp(ctx, 10), UiKit.dp(ctx, 14))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = UiKit.dp(ctx, 12) }
        }

        drillScoreView = ScoreCanvasView(ctx).apply {
            if (mode == 1) {
                singleLineMode = false
                showHarmony = true
                score = rhythmPhrases[phraseIndex].second
                targetMeasure = 0
                targetV1Index = 0
            } else {
                singleLineMode = true
                drillHideTimeSig = true
                showHarmony = false
                highlightBaixaria = (mode == 2)
                score = buildDrillScore()
                drillCompletedCount = seqIdx
                drillActiveIndex = seqIdx
            }
            showHints = showHint
        }
        staffCard.addView(drillScoreView, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
        ))

        statusTv = UiKit.makeText(
            ctx,
            if (hasMicPermission() || silentButtons) detectedLabel else "Toque em 'Ativar Mic' ou use o Modo Silencioso.",
            13.5f, colors.muted, medium = true, gravity = Gravity.CENTER, wrap = false
        ).apply { setPadding(0, UiKit.dp(ctx, 8), 0, 0) }
        staffCard.addView(statusTv)

        val mastery = progress.srsMasterySummary(activeScope().pool)
        statsTv = UiKit.makeText(
            ctx,
            "Acertos: $sessionHits  ·  Série: $sessionStreak  ·  SRS: ${mastery.first}/${mastery.second}",
            12f, colors.muted, gravity = Gravity.CENTER, wrap = false
        ).apply {
            fontFeatureSettings = "tnum"
            setPadding(0, UiKit.dp(ctx, 5), 0, 0)
        }
        staffCard.addView(statsTv)
        content.addView(staffCard)

        // Controls Row
        val ctrlRow = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = UiKit.dp(ctx, 12) }
        }

        val micActionLabel = when {
            silentButtons -> "Usar Mic"
            hasMicPermission() && micActive -> "Ouvir Nota"
            else -> "Ativar Mic"
        }
        val btn1 = UiKit.makeChip(
            ctx, colors, micActionLabel,
            active = true, activeBg = if (!silentButtons && !hasMicPermission()) colors.accent else colors.text,
            activeFg = colors.bg, padH = 14, padV = 9, sizeSp = 12.5f
        ).apply {
            (layoutParams as LinearLayout.LayoutParams).marginEnd = UiKit.dp(ctx, 6)
            setOnClickListener {
                if (silentButtons) {
                    silentButtons = false
                    beginMic()
                    render()
                } else if (!hasMicPermission()) {
                    beginMic()
                } else {
                    val target = currentSequence.getOrNull(seqIdx) ?: return@setOnClickListener
                    synth.playNote(target, 0.8f, 1.5f)
                }
            }
        }
        val hintBtn = UiKit.makeChip(
            ctx, colors, "Dica", active = showHint,
            activeBg = colors.blue, activeFg = colors.bg, padH = 13, padV = 9, sizeSp = 12.5f
        ).apply {
            (layoutParams as LinearLayout.LayoutParams).marginEnd = UiKit.dp(ctx, 6)
            setOnClickListener {
                showHint = !showHint
                drillScoreView?.showHints = showHint
                updateHintCard()
                UiKit.styleChip(ctx, this, colors, showHint, colors.blue, colors.bg)
            }
        }
        val silentBtn = UiKit.makeChip(
            ctx, colors, "Botões", active = silentButtons,
            activeBg = colors.surfaceActive, activeFg = colors.text, padH = 13, padV = 9, sizeSp = 12.5f
        ).apply {
            (layoutParams as LinearLayout.LayoutParams).marginEnd = UiKit.dp(ctx, 6)
            setOnClickListener {
                silentButtons = !silentButtons
                if (silentButtons) onTabHidden() else beginMic()
                render()
            }
        }
        val nextBtn = UiKit.makeChip(ctx, colors, "Pular", padH = 13, padV = 9, sizeSp = 12.5f).apply {
            setOnClickListener {
                generateSequence()
                render()
            }
        }
        ctrlRow.addView(btn1)
        ctrlRow.addView(hintBtn)
        ctrlRow.addView(silentBtn)
        ctrlRow.addView(nextBtn)
        content.addView(ctrlRow)

        // Optional Hint Drawer (OFF by default!)
        val hintCard = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            visibility = if (showHint) View.VISIBLE else View.GONE
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = UiKit.dp(ctx, 12) }
        }
        hintTv = UiKit.makeText(ctx, "", 12.5f, colors.blue, medium = true, gravity = Gravity.CENTER, wrap = false).apply {
            setPadding(0, 0, 0, UiKit.dp(ctx, 6))
        }
        hintNeck = FretboardCanvasView(ctx).apply {
            onFretTap = { _, _, midi -> synth.playNote(midi, 0.8f, 1.3f) }
        }
        hintCard.addView(hintTv)
        hintCard.addView(hintNeck, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
        ))
        content.addView(hintCard)
        updateHintCard()

        // Silent mode button dock (for practicing on the bus without a guitar!)
        if (silentButtons) {
            val lbls = listOf("C" to "Dó", "D" to "Ré", "E" to "Mi", "F" to "Fá", "G" to "Sol", "A" to "Lá", "B" to "Si")
            val btnRow = LinearLayout(ctx).apply {
                orientation = LinearLayout.HORIZONTAL
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
                )
            }
            for ((idx, pair) in lbls.withIndex()) {
                val b = LinearLayout(ctx).apply {
                    orientation = LinearLayout.VERTICAL
                    gravity = Gravity.CENTER
                    background = UiKit.cardDrawable(ctx, colors.surface, colors.border, 14f)
                    layoutParams = LinearLayout.LayoutParams(0, UiKit.dp(ctx, 56), 1f).apply {
                        marginStart = if (idx == 0) 0 else UiKit.dp(ctx, 2)
                        marginEnd = if (idx == lbls.lastIndex) 0 else UiKit.dp(ctx, 2)
                    }
                    addView(UiKit.makeText(ctx, pair.first, 17f, colors.text, medium = true, gravity = Gravity.CENTER))
                    addView(UiKit.makeText(ctx, pair.second, 10f, colors.muted, gravity = Gravity.CENTER))
                    setOnClickListener {
                        UiKit.animateTap(this)
                        handleLetterAnswer(pair.first)
                    }
                }
                btnRow.addView(b)
            }
            content.addView(btnRow)
        }
    }

    private fun renderEarMode() {
        val ctx = context
        if (earOptions.isEmpty()) nextEarQuestion()

        val toggleRow = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = UiKit.dp(ctx, 12) }
        }
        toggleRow.addView(UiKit.makeChip(ctx, colors, "Intervalos", active = !earIsChords, activeBg = colors.blue, activeFg = colors.bg).apply {
            (layoutParams as LinearLayout.LayoutParams).marginEnd = UiKit.dp(ctx, 8)
            setOnClickListener { earIsChords = false; nextEarQuestion(); render() }
        })
        toggleRow.addView(UiKit.makeChip(ctx, colors, "Acordes (Jazz)", active = earIsChords, activeBg = colors.blue, activeFg = colors.bg).apply {
            setOnClickListener { earIsChords = true; nextEarQuestion(); render() }
        })
        content.addView(toggleRow)

        val card = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            background = UiKit.cardDrawable(ctx, colors.surface, colors.border, 18f)
            setPadding(UiKit.dp(ctx, 14), UiKit.dp(ctx, 14), UiKit.dp(ctx, 14), UiKit.dp(ctx, 14))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = UiKit.dp(ctx, 14) }
        }

        earScoreView = ScoreCanvasView(ctx).apply {
            singleLineMode = true
            drillHideTimeSig = true
            showHarmony = false
            visibility = if (earAnswered) View.VISIBLE else View.INVISIBLE
            score = buildEarScore()
        }
        card.addView(earScoreView, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
        ))

        earFeedbackTv = UiKit.makeText(ctx, earFeedback, 14f, colors.muted, medium = true, gravity = Gravity.CENTER, wrap = false).apply {
            setPadding(0, UiKit.dp(ctx, 8), 0, UiKit.dp(ctx, 12))
        }
        card.addView(earFeedbackTv)

        val playBtn = UiKit.makeChip(ctx, colors, "▶ Ouvir novamente", active = true, padH = 18, padV = 10, sizeSp = 13.5f).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { gravity = Gravity.CENTER_HORIZONTAL }
            setOnClickListener { playEarPrompt() }
        }
        card.addView(playBtn)
        content.addView(card)

        // 2-column grid of answer buttons
        var row: LinearLayout? = null
        for (i in earOptions.indices) {
            if (i % 2 == 0) {
                row = LinearLayout(ctx).apply {
                    orientation = LinearLayout.HORIZONTAL
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
                    ).apply { bottomMargin = UiKit.dp(ctx, 8) }
                }
                content.addView(row)
            }
            val opt = earOptions[i]
            val btn = UiKit.makeChip(ctx, colors, opt, padH = 14, padV = 12, sizeSp = 13.5f).apply {
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                    marginStart = if (i % 2 == 0) 0 else UiKit.dp(ctx, 4)
                    marginEnd = if (i % 2 == 0) UiKit.dp(ctx, 4) else 0
                }
                setOnClickListener {
                    if (earAnswered) return@setOnClickListener
                    earAnswered = true
                    val ok = opt == earAnswerLabel
                    earFeedback = if (ok) "✓ Correto! $earAnswerLabel" else "✗ Era $earAnswerLabel"
                    earFeedbackTv?.text = earFeedback
                    earFeedbackTv?.setTextColor(if (ok) colors.accent else colors.danger)
                    earScoreView?.visibility = View.VISIBLE
                    UiKit.styleChip(ctx, this, colors, true, if (ok) colors.accent else colors.danger, colors.bg)
                    if (ok) sessionHits++
                }
            }
            row?.addView(btn)
        }

        val next = UiKit.makeChip(ctx, colors, "Próximo desafio ›", active = false, padH = 18, padV = 11, sizeSp = 13.5f).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                gravity = Gravity.CENTER_HORIZONTAL
                topMargin = UiKit.dp(ctx, 8)
            }
            setOnClickListener {
                nextEarQuestion()
                render()
                playEarPrompt()
            }
        }
        content.addView(next)
    }

    private fun nextEarQuestion() {
        earAnswered = false
        val root = Random.nextInt(48, 61)
        if (!earIsChords) {
            val intervals = listOf(
                "2ª menor" to 1, "2ª maior" to 2, "3ª menor" to 3, "3ª maior" to 4,
                "4ª justa" to 5, "5ª justa" to 7, "6ª maior" to 9, "7ª menor" to 10, "8ª justa" to 12
            )
            val pick = intervals.random()
            earAnswerLabel = pick.first
            earPromptMidis = intArrayOf(root, root + pick.second)
            val pool = intervals.map { it.first }.filter { it != pick.first }.shuffled().take(3)
            earOptions = (pool + pick.first).shuffled()
            earFeedback = "Qual é este intervalo?"
        } else {
            val chords = listOf(
                "Maior" to intArrayOf(0, 4, 7),
                "Menor" to intArrayOf(0, 3, 7),
                "Maj7" to intArrayOf(0, 4, 7, 11),
                "m7" to intArrayOf(0, 3, 7, 10),
                "7 (Dom)" to intArrayOf(0, 4, 7, 10),
                "m7♭5" to intArrayOf(0, 3, 6, 10),
                "dim7" to intArrayOf(0, 3, 6, 9)
            )
            val pick = chords.random()
            earAnswerLabel = pick.first
            earPromptMidis = pick.second.map { root + it }.toIntArray()
            val pool = chords.map { it.first }.filter { it != pick.first }.shuffled().take(3)
            earOptions = (pool + pick.first).shuffled()
            earFeedback = "Qual é a qualidade do acorde?"
        }
    }

    private fun playEarPrompt() {
        if (earIsChords) {
            synth.playChord(earPromptMidis, strumMs = 45L, velocity = 0.72f, durationSec = 2.2f)
        } else if (earPromptMidis.size >= 2) {
            synth.playNote(earPromptMidis[0], 0.78f, 1.3f)
            handler.postDelayed({ synth.playNote(earPromptMidis[1], 0.78f, 1.5f) }, 520L)
        }
    }

    private fun handleLetterAnswer(letter: String) {
        val target = currentSequence.getOrNull(seqIdx) ?: return
        val spelled = MusicTheory.spellMidi(target, activeScope().keyFifths)
        val ok = spelled.cifra.startsWith(letter)
        val reaction = (SystemClock.elapsedRealtime() - noteShownMs).coerceAtLeast(150L)
        if (ok) {
            onCorrectNote(target, spelled.labelPtOct, reaction)
        } else {
            sessionStreak = 0
            progress.recordSrsAttempt(target, false, reaction)
            drillScoreView?.drillErrorFlash = true
            statusTv?.text = "Tente outra — nota lida: ${letter}"
            statusTv?.setTextColor(colors.danger)
            handler.postDelayed({ drillScoreView?.drillErrorFlash = false }, 220L)
        }
    }

    private fun handlePitch(freq: Float, isOnset: Boolean) {
        if (!micActive || mode == 3 || silentButtons) return
        val target = currentSequence.getOrNull(seqIdx) ?: return
        val now = SystemClock.elapsedRealtime()
        if (now - lastMatchedMs < 230L) return

        val detectedMidi = MusicTheory.freqToNearestMidi(freq)
        val cents = abs(MusicTheory.centsFromMidi(freq, target))
        val detSpelled = MusicTheory.spellMidi(detectedMidi, activeScope().keyFifths)
        detectedLabel = "Ouvido: ${detSpelled.labelPtOct} (${detSpelled.labelCifraOct})"
        statusTv?.text = detectedLabel

        val sameNoteLatch = (detectedMidi == lastMatchedMidi && !isOnset && now - lastMatchedMs < 750L)
        if (!sameNoteLatch && (detectedMidi == target || cents <= 36f)) {
            val reaction = (now - noteShownMs).coerceAtLeast(150L)
            onCorrectNote(target, detSpelled.labelPtOct, reaction)
        }
    }

    private fun onCorrectNote(midi: Int, label: String, reactionMs: Long) {
        lastMatchedMs = SystemClock.elapsedRealtime()
        lastMatchedMidi = midi
        sessionHits++
        sessionStreak++
        progress.recordSrsAttempt(midi, true, reactionMs)

        seqIdx++
        statusTv?.text = "✓ $label (${reactionMs} ms)"
        statusTv?.setTextColor(colors.accent)
        drillScoreView?.drillErrorFlash = false

        val mastery = progress.srsMasterySummary(activeScope().pool)
        statsTv?.text = "Acertos: $sessionHits  ·  Série: $sessionStreak  ·  SRS: ${mastery.first}/${mastery.second}"

        if (mode == 1) {
            updateRhythmTargetHighlight()
        } else {
            drillScoreView?.drillCompletedCount = seqIdx
            drillScoreView?.drillActiveIndex = seqIdx
        }

        if (seqIdx >= currentSequence.size) {
            handler.postDelayed({
                if (mode == 1) phraseIndex = (phraseIndex + 1) % rhythmPhrases.size
                generateSequence()
                render()
            }, 340L)
        } else {
            noteShownMs = SystemClock.elapsedRealtime()
            updateHintCard()
        }
    }

    private fun updateRhythmTargetHighlight() {
        val sc = rhythmPhrases[phraseIndex].second
        var rem = seqIdx
        for (mi in sc.measures.indices) {
            val bar = sc.measures[mi]
            for (ei in bar.v1.indices) {
                if (bar.v1[ei].isRest) continue
                if (rem == 0) {
                    drillScoreView?.targetMeasure = mi
                    drillScoreView?.targetV1Index = ei
                    return
                }
                rem--
            }
        }
    }

    private fun updateHintCard() {
        val cardParent = hintTv?.parent as? View ?: return
        cardParent.visibility = if (showHint) View.VISIBLE else View.GONE
        if (!showHint) return
        val target = currentSequence.getOrNull(seqIdx) ?: return
        val sn = MusicTheory.spellMidi(target, activeScope().keyFifths)
        val pos = MusicTheory.findBestFingering(target)
        hintTv?.text = "${sn.labelPtOct} (${sn.labelCifraOct})" +
            if (pos != null) "  ·  Corda ${pos.stringNum}ª, Casa ${pos.fret}" else ""
        hintNeck?.markers = if (pos != null) {
            listOf(FretMarker(pos.stringNum, pos.fret, sn.cifra, FretDotRole.ROOT))
        } else emptyList()
    }

    private fun buildDrillScore(): GuitarScore {
        val evs = currentSequence.map { ScoreEvent(intArrayOf(it), 12) }
        return GuitarScore(
            id = "drill", title = "", composer = "", year = "", level = 1,
            category = "", tags = emptyList(), keyFifths = activeScope().keyFifths,
            isMinor = false, beatsPerMeasure = evs.size, beatUnit = 4, defaultBpm = 80,
            swing = false, license = "CC0", attribution = "", description = "",
            measures = listOf(ScoreMeasure(v1 = evs))
        )
    }

    private fun buildEarScore(): GuitarScore {
        val evs = if (earIsChords) {
            listOf(ScoreEvent(earPromptMidis, 48))
        } else {
            earPromptMidis.map { ScoreEvent(intArrayOf(it), 24) }
        }
        return GuitarScore(
            id = "ear", title = "", composer = "", year = "", level = 1,
            category = "", tags = emptyList(), keyFifths = 0,
            isMinor = false, beatsPerMeasure = 4, beatUnit = 4, defaultBpm = 80,
            swing = false, license = "CC0", attribution = "", description = "",
            measures = listOf(ScoreMeasure(v1 = evs))
        )
    }

    private fun buildRhythmPhrases(): List<Pair<String, GuitarScore>> {
        fun ev(m: Int, d: Int) = ScoreEvent(intArrayOf(m), d)
        return listOf(
            "Clássico 4/4" to GuitarScore(
                "rp1", "Frase Clássica", "", "", 1, "", emptyList(), 0, false, 4, 4, 84, false, "CC0", "", "",
                listOf(
                    ScoreMeasure("C", "I", listOf(ev(60, 12), ev(64, 6), ev(67, 6), ev(65, 12), ev(64, 12))),
                    ScoreMeasure("G7", "V7", listOf(ev(62, 6), ev(64, 6), ev(65, 12), ev(62, 24)))
                )
            ),
            "Síncope Choro 2/4" to GuitarScore(
                "rp2", "Síncope Choro", "", "", 4, "Choro", emptyList(), 1, false, 2, 4, 78, false, "CC0", "", "",
                listOf(
                    ScoreMeasure("G", "I", listOf(ev(71, 3), ev(74, 6), ev(71, 3), ev(67, 6), ev(69, 6))),
                    ScoreMeasure("D7", "V7", listOf(ev(72, 3), ev(76, 6), ev(72, 3), ev(69, 12)))
                )
            ),
            "Swing Jazz 4/4" to GuitarScore(
                "rp3", "Swing Jazz", "", "", 7, "Jazz", emptyList(), -1, false, 4, 4, 98, true, "CC0", "", "",
                listOf(
                    ScoreMeasure("Gm7", "ii7", listOf(ev(62, 6), ev(65, 6), ev(69, 6), ev(70, 6), ev(67, 12), ev(65, 12))),
                    ScoreMeasure("C7", "V7", listOf(ev(64, 6), ev(67, 6), ev(70, 6), ev(68, 6), ev(64, 24)))
                )
            )
        )
    }
}
