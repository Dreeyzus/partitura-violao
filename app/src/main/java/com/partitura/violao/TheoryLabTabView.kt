package com.partitura.violao

import android.content.Context
import android.view.Gravity
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.ScrollView

/**
 * Tab 4: Laboratório de Teoria, Baixarias (Choro) & Jazz Improvisation.
 * 3 sub-tabs: Escalas & Harmonia, Baixarias (Choro), Jazz & Improv.
 */
class TheoryLabTabView(
    context: Context,
    private val synth: PolyphonicGuitarSynth,
    private val onOpenLicenses: () -> Unit
) : ScrollView(context) {

    private val colors = ThemeColors(context)
    private val content = LinearLayout(context)

    private var subTab = 0 // 0=Escalas, 1=Baixarias, 2=Jazz
    private var selectedKeyPc = 0 // C
    private var selectedScaleIdx = 0
    private var selectedBaixariaIdx = 0
    private var selectedJazzIdx = 0
    private var jazzViewMode = 0 // 0=Guide Tones, 1=Shell Voicings, 2=Bebop

    private val playback = ScorePlaybackEngine(
        synth = synth,
        onPosition = { _, _ -> },
        onFinished = {}
    )

    init {
        isVerticalScrollBarEnabled = false
        content.orientation = LinearLayout.VERTICAL
        content.setPadding(
            UiKit.dp(context, 16), UiKit.dp(context, 12),
            UiKit.dp(context, 16), UiKit.dp(context, 28)
        )
        addView(content, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
        render()
    }

    fun onTabHidden() {
        playback.stop()
    }

    private fun render() {
        playback.stop()
        content.removeAllViews()
        val ctx = context

        content.addView(UiKit.makeText(ctx, "Teoria & Jazz", 28f, colors.text, medium = true).apply {
            letterSpacing = -0.02f
        })
        content.addView(UiKit.makeText(
            ctx,
            "Escalas, campo harmônico, baixarias de choro e improviso.",
            13.5f, colors.muted
        ).apply { setPadding(0, UiKit.dp(ctx, 4), 0, UiKit.dp(ctx, 14)) })

        // Sub-tab bar
        val tabRow = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = UiKit.dp(ctx, 12) }
        }
        val names = listOf("Escalas", "Baixarias", "Jazz / II–V–I")
        for (i in names.indices) {
            val chip = UiKit.makeChip(ctx, colors, names[i], active = (i == subTab), padH = 12, padV = 8, sizeSp = 12.5f).apply {
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                    marginStart = if (i == 0) 0 else UiKit.dp(ctx, 4)
                    marginEnd = if (i == names.lastIndex) 0 else UiKit.dp(ctx, 4)
                }
                setOnClickListener { subTab = i; render() }
            }
            tabRow.addView(chip)
        }
        content.addView(tabRow)

        // 12-key horizontal selector
        val keyScroll = HorizontalScrollView(ctx).apply {
            isHorizontalScrollBarEnabled = false
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = UiKit.dp(ctx, 12) }
        }
        val keyRow = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL }
        for (pc in 0..11) {
            val lbl = MusicTheory.KEY_NAMES_CIFRA[pc]
            val chip = UiKit.makeChip(
                ctx, colors, lbl, active = (pc == selectedKeyPc),
                activeBg = colors.blue, activeFg = colors.bg,
                padH = 12, padV = 6, sizeSp = 12.5f
            ).apply {
                (layoutParams as LinearLayout.LayoutParams).marginEnd = UiKit.dp(ctx, 5)
                setOnClickListener { selectedKeyPc = pc; render() }
            }
            keyRow.addView(chip)
        }
        keyScroll.addView(keyRow)
        content.addView(keyScroll)

        when (subTab) {
            0 -> renderScalesView()
            1 -> renderBaixariasView()
            else -> renderJazzView()
        }

        // Legal attribution link
        val legalBtn = UiKit.makeChip(ctx, colors, "Fontes & Licenças (Domínio Público)", padH = 14, padV = 9, sizeSp = 12f).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                gravity = Gravity.CENTER_HORIZONTAL
                topMargin = UiKit.dp(ctx, 20)
            }
            setOnClickListener { onOpenLicenses() }
        }
        content.addView(legalBtn)
    }

    private fun renderScalesView() {
        val ctx = context
        val sScroll = HorizontalScrollView(ctx).apply {
            isHorizontalScrollBarEnabled = false
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = UiKit.dp(ctx, 12) }
        }
        val sRow = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL }
        for (i in MusicTheory.SCALES.indices) {
            val sc = MusicTheory.SCALES[i]
            val chip = UiKit.makeChip(ctx, colors, sc.name, active = (i == selectedScaleIdx), padH = 11, padV = 6, sizeSp = 12f).apply {
                (layoutParams as LinearLayout.LayoutParams).marginEnd = UiKit.dp(ctx, 5)
                setOnClickListener { selectedScaleIdx = i; render() }
            }
            sRow.addView(chip)
        }
        sScroll.addView(sRow)
        content.addView(sScroll)

        val scale = MusicTheory.SCALES[selectedScaleIdx]
        val keyFifths = MusicTheory.KEY_FIFTHS_BY_PC[selectedKeyPc]
        val pcs = scale.intervals.map { (selectedKeyPc + it) % 12 }.toSet()

        // Scale on staff (ascending 1 octave starting in MIDI 52..63)
        val startMidi = 52 + ((selectedKeyPc - 4) % 12 + 12) % 12
        val scaleMidis = scale.intervals.map { startMidi + it } + (startMidi + 12)
        val bars = ArrayList<ScoreMeasure>()
        var chunk = ArrayList<ScoreEvent>()
        for (m in scaleMidis) {
            chunk.add(ScoreEvent(intArrayOf(m), 6))
            if (chunk.size == 8) {
                bars.add(ScoreMeasure(v1 = chunk))
                chunk = ArrayList()
            }
        }
        if (chunk.isNotEmpty()) {
            while (chunk.size < 8) chunk.add(ScoreEvent(IntArray(0), 6))
            bars.add(ScoreMeasure(v1 = chunk))
        }
        val scaleScore = GuitarScore(
            "scale", scale.name, "", "", 1, "Escala", emptyList(),
            keyFifths, scale.id.contains("minor"), 4, 4, 96, false, "CC0", "", "", bars
        )

        val card = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            background = UiKit.cardDrawable(ctx, colors.surface, colors.border, 18f)
            setPadding(UiKit.dp(ctx, 12), UiKit.dp(ctx, 12), UiKit.dp(ctx, 12), UiKit.dp(ctx, 14))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = UiKit.dp(ctx, 12) }
        }
        card.addView(UiKit.makeText(
            ctx,
            "${MusicTheory.KEY_NAMES_CIFRA[selectedKeyPc]} ${scale.name}",
            16f, colors.text, medium = true, wrap = false
        ))
        card.addView(UiKit.makeText(ctx, scale.jazzTip, 12.5f, colors.muted, wrap = false).apply {
            setPadding(0, UiKit.dp(ctx, 4), 0, UiKit.dp(ctx, 8))
        })
        card.addView(ScoreCanvasView(ctx).apply {
            score = scaleScore
            showHarmony = false
        }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))

        card.addView(UiKit.makeChip(ctx, colors, "▶ Ouvir escala", active = true, padH = 14, padV = 8, sizeSp = 12.5f).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                gravity = Gravity.CENTER_HORIZONTAL
                topMargin = UiKit.dp(ctx, 6)
            }
            setOnClickListener { playback.start(scaleScore) }
        })
        content.addView(card)

        // Interactive Fretboard
        val markers = ArrayList<FretMarker>()
        for (sIdx in 0..5) {
            for (fret in 0..12) {
                val midi = MusicTheory.OPEN_STRINGS_MIDI[sIdx] + fret
                val pc = midi % 12
                if (pcs.contains(pc)) {
                    val semi = (pc - selectedKeyPc + 12) % 12
                    val role = when (semi) {
                        0 -> FretDotRole.ROOT
                        3, 4, 10, 11 -> FretDotRole.GUIDE_TONE
                        else -> FretDotRole.SCALE
                    }
                    val sn = MusicTheory.spellMidi(midi, keyFifths)
                    markers.add(FretMarker(sIdx + 1, fret, sn.cifra, role))
                }
            }
        }
        content.addView(UiKit.makeText(
            ctx,
            "Verde = Tônica  ·  Âmbar = Guide Tones (3ª/7ª)  ·  Toque para ouvir",
            11.5f, colors.muted, gravity = Gravity.CENTER, wrap = false
        ).apply { setPadding(0, 0, 0, UiKit.dp(ctx, 6)) })
        content.addView(FretboardCanvasView(ctx).apply {
            this.markers = markers
            onFretTap = { _, _, midi -> synth.playNote(midi, 0.8f, 1.5f) }
        }, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { bottomMargin = UiKit.dp(ctx, 14) })

        // Diatonic Chord Field (playable!)
        if (scale.chordQualities.size >= 7 && !scale.id.contains("penta")) {
            content.addView(UiKit.makeText(ctx, "Campo Harmônico (toque para ouvir)", 14f, colors.text, medium = true, wrap = false).apply {
                setPadding(0, 0, 0, UiKit.dp(ctx, 8))
            })
            val cScroll = HorizontalScrollView(ctx).apply { isHorizontalScrollBarEnabled = false }
            val cRow = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL }
            for (i in 0 until minOf(7, scale.intervals.size)) {
                val rootPc = (selectedKeyPc + scale.intervals[i]) % 12
                val q = scale.chordQualities[i]
                val roman = scale.romanNumerals[i]
                val chordName = MusicTheory.KEY_NAMES_CIFRA[rootPc] + q
                val box = LinearLayout(ctx).apply {
                    orientation = LinearLayout.VERTICAL
                    gravity = Gravity.CENTER
                    background = UiKit.cardDrawable(ctx, colors.surface, colors.border, 14f)
                    setPadding(UiKit.dp(ctx, 14), UiKit.dp(ctx, 10), UiKit.dp(ctx, 14), UiKit.dp(ctx, 10))
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT
                    ).apply { marginEnd = UiKit.dp(ctx, 7) }
                    addView(UiKit.makeText(ctx, chordName, 14f, colors.text, medium = true, gravity = Gravity.CENTER))
                    addView(UiKit.makeText(ctx, roman, 11f, colors.muted, gravity = Gravity.CENTER).apply {
                        setPadding(0, UiKit.dp(ctx, 2), 0, 0)
                    })
                    setOnClickListener {
                        UiKit.animateTap(this)
                        synth.playChord(MusicTheory.buildChordMidis(rootPc, q, 3), strumMs = 28L)
                    }
                }
                cRow.addView(box)
            }
            cScroll.addView(cRow)
            content.addView(cScroll)
        }
    }

    private fun renderBaixariasView() {
        val ctx = context
        val fScroll = HorizontalScrollView(ctx).apply {
            isHorizontalScrollBarEnabled = false
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = UiKit.dp(ctx, 12) }
        }
        val fRow = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL }
        for (i in CurriculumData.BAIXARIAS.indices) {
            val f = CurriculumData.BAIXARIAS[i]
            val chip = UiKit.makeChip(ctx, colors, f.name, active = (i == selectedBaixariaIdx), padH = 11, padV = 6, sizeSp = 12f).apply {
                (layoutParams as LinearLayout.LayoutParams).marginEnd = UiKit.dp(ctx, 5)
                setOnClickListener { selectedBaixariaIdx = i; render() }
            }
            fRow.addView(chip)
        }
        fScroll.addView(fRow)
        content.addView(fScroll)

        val formula = CurriculumData.BAIXARIAS[selectedBaixariaIdx]
        val sc = CurriculumData.buildBaixariaScore(formula, selectedKeyPc)

        val card = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            background = UiKit.cardDrawable(ctx, colors.surface, colors.border, 18f)
            setPadding(UiKit.dp(ctx, 12), UiKit.dp(ctx, 14), UiKit.dp(ctx, 12), UiKit.dp(ctx, 14))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = UiKit.dp(ctx, 12) }
        }
        card.addView(UiKit.makeText(ctx, formula.name, 16f, colors.text, medium = true, wrap = false))
        card.addView(UiKit.makeText(ctx, "${formula.context} · ${formula.description}", 12.5f, colors.muted, wrap = false).apply {
            setPadding(0, UiKit.dp(ctx, 4), 0, UiKit.dp(ctx, 8))
        })
        card.addView(ScoreCanvasView(ctx).apply {
            score = sc
            highlightBaixaria = true
            showHarmony = true
        }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))

        card.addView(UiKit.makeChip(ctx, colors, "▶ Ouvir baixaria", active = true, activeBg = colors.blue, activeFg = colors.bg, padH = 16, padV = 9, sizeSp = 13f).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                gravity = Gravity.CENTER_HORIZONTAL
                topMargin = UiKit.dp(ctx, 6)
            }
            setOnClickListener { playback.start(sc, repeatLoop = false) }
        })
        content.addView(card)

        // Show exact bass path on fretboard
        val markers = ArrayList<FretMarker>()
        val used = HashSet<Int>()
        for (bar in sc.measures) {
            for (ev in bar.v2) {
                if (ev.isRest) continue
                val m = ev.topMidi
                if (used.add(m)) {
                    val pos = MusicTheory.findBestFingering(m, 0, 7)
                    if (pos != null) {
                        val sn = MusicTheory.spellMidi(m, sc.keyFifths)
                        markers.add(FretMarker(pos.stringNum, pos.fret, sn.cifra, FretDotRole.BAIXARIA))
                    }
                }
            }
        }
        content.addView(FretboardCanvasView(ctx).apply {
            this.markers = markers
            onFretTap = { _, _, midi -> synth.playNote(midi, 0.8f, 1.5f) }
        }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
    }

    private fun renderJazzView() {
        val ctx = context
        val jScroll = HorizontalScrollView(ctx).apply {
            isHorizontalScrollBarEnabled = false
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = UiKit.dp(ctx, 10) }
        }
        val jRow = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL }
        for (i in CurriculumData.JAZZ_MODULES.indices) {
            val jm = CurriculumData.JAZZ_MODULES[i]
            val chip = UiKit.makeChip(ctx, colors, jm.name, active = (i == selectedJazzIdx), padH = 12, padV = 6, sizeSp = 12f).apply {
                (layoutParams as LinearLayout.LayoutParams).marginEnd = UiKit.dp(ctx, 5)
                setOnClickListener { selectedJazzIdx = i; render() }
            }
            jRow.addView(chip)
        }
        jScroll.addView(jRow)
        content.addView(jScroll)

        val jm = CurriculumData.JAZZ_MODULES[selectedJazzIdx]
        val vRow = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = UiKit.dp(ctx, 12) }
        }
        val subNames = listOf("Guide Tones", "Shell Voicings", "Frase Bebop")
        for (i in subNames.indices) {
            vRow.addView(UiKit.makeChip(
                ctx, colors, subNames[i], active = (i == jazzViewMode),
                activeBg = colors.amber, activeFg = colors.bg,
                padH = 11, padV = 6, sizeSp = 12f
            ).apply {
                (layoutParams as LinearLayout.LayoutParams).marginEnd = if (i < 2) UiKit.dp(ctx, 5) else 0
                setOnClickListener { jazzViewMode = i; render() }
            })
        }
        content.addView(vRow)

        val sc = CurriculumData.buildJazzScore(jm, selectedKeyPc, jazzViewMode)
        val card = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            background = UiKit.cardDrawable(ctx, colors.surface, colors.border, 18f)
            setPadding(UiKit.dp(ctx, 12), UiKit.dp(ctx, 14), UiKit.dp(ctx, 12), UiKit.dp(ctx, 14))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = UiKit.dp(ctx, 12) }
        }
        card.addView(UiKit.makeText(ctx, "${jm.name} em ${MusicTheory.KEY_NAMES_CIFRA[selectedKeyPc]}", 16f, colors.text, medium = true, wrap = false))
        card.addView(UiKit.makeText(ctx, "${jm.romanPattern} · ${jm.summary}", 12.5f, colors.muted, wrap = false).apply {
            setPadding(0, UiKit.dp(ctx, 4), 0, UiKit.dp(ctx, 8))
        })
        card.addView(ScoreCanvasView(ctx).apply {
            score = sc
            showHarmony = true
            highlightBaixaria = true
        }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))

        card.addView(UiKit.makeChip(ctx, colors, "▶ Ouvir com Swing", active = true, activeBg = colors.accent, activeFg = colors.bg, padH = 16, padV = 9, sizeSp = 13f).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                gravity = Gravity.CENTER_HORIZONTAL
                topMargin = UiKit.dp(ctx, 6)
            }
            setOnClickListener { playback.start(sc, repeatLoop = false) }
        })
        content.addView(card)

        // Show first chord Shell Voicing on fretboard
        val firstBar = sc.measures.firstOrNull()
        val markers = ArrayList<FretMarker>()
        if (firstBar != null) {
            for (ev in firstBar.v2) {
                if (!ev.isRest) {
                    MusicTheory.findBestFingering(ev.topMidi, 0, 9)?.let { pos ->
                        val sn = MusicTheory.spellMidi(ev.topMidi, sc.keyFifths)
                        markers.add(FretMarker(pos.stringNum, pos.fret, sn.cifra, FretDotRole.ROOT))
                    }
                }
            }
            val v1Unique = firstBar.v1.flatMap { it.midis.toList() }.distinct().take(4)
            for (m in v1Unique) {
                MusicTheory.findBestFingering(m, 0, 9)?.let { pos ->
                    val sn = MusicTheory.spellMidi(m, sc.keyFifths)
                    markers.add(FretMarker(pos.stringNum, pos.fret, sn.cifra, FretDotRole.GUIDE_TONE))
                }
            }
        }
        content.addView(FretboardCanvasView(ctx).apply {
            this.markers = markers
            onFretTap = { _, _, midi -> synth.playNote(midi, 0.8f, 1.5f) }
        }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
    }
}
