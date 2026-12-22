package com.partitura.violao

import kotlin.math.abs
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.roundToInt

/**
 * Core music theory, guitar 8vb staff mapping, enharmonic spelling,
 * fretboard fingering, and 13 scale/mode definitions for classical, choro, and jazz.
 */
object MusicTheory {

    // Standard 6-string tuning sounding MIDI (index 0 = string 1 high E4, index 5 = string 6 low E2)
    val OPEN_STRINGS_MIDI = intArrayOf(64, 59, 55, 50, 45, 40)
    val STRING_LABELS = arrayOf("1ª (e)", "2ª (B)", "3ª (G)", "4ª (D)", "5ª (A)", "6ª (E)")

    val KEY_NAMES_CIFRA = arrayOf("C", "Db", "D", "Eb", "E", "F", "F#", "G", "Ab", "A", "Bb", "B")
    val KEY_NAMES_PT = arrayOf("Dó", "Ré♭", "Ré", "Mi♭", "Mi", "Fá", "Fá♯", "Sol", "Lá♭", "Lá", "Si♭", "Si")
    val KEY_FIFTHS_BY_PC = intArrayOf(0, -5, 2, -3, 4, -1, 6, 1, -4, 3, -2, 5)

    // Diatonic index 0=C, 1=D, 2=E, 3=F, 4=G, 5=A, 6=B
    private val DIAT_TO_SEMI = intArrayOf(0, 2, 4, 5, 7, 9, 11)
    private val DIAT_CIFRA = arrayOf("C", "D", "E", "F", "G", "A", "B")
    private val DIAT_PT = arrayOf("Dó", "Ré", "Mi", "Fá", "Sol", "Lá", "Si")

    // Order of sharps/flats in key signature: F C G D A E B / B E A D G C F
    private val SHARP_DIAT_ORDER = intArrayOf(3, 0, 4, 1, 5, 2, 6)
    private val FLAT_DIAT_ORDER = intArrayOf(6, 2, 5, 1, 4, 0, 3)

    // Written staff steps (relative to bottom line E4 = step 0) for treble clef key signatures
    val SHARP_STAFF_STEPS = intArrayOf(8, 5, 9, 6, 3, 7, 4) // F5, C5, G5, D5, A4, E5, B4
    val FLAT_STAFF_STEPS = intArrayOf(4, 7, 3, 6, 2, 5, 1)  // B4, E5, A4, D5, G4, C5, F4

    data class SpelledNote(
        val diatAbs: Int,      // diatonic index including octave: C4 = 4*7+0 = 28
        val staffStep: Int,    // steps above E4 (bottom line of treble staff, written 8vb)
        val diatInOct: Int,    // 0..6 (C..B)
        val alter: Int,        // -1 flat, 0 natural, +1 sharp
        val cifra: String,     // e.g. "F#"
        val ptName: String,    // e.g. "Fá♯"
        val octave: Int,       // sounding octave
        val midi: Int
    ) {
        val labelCifraOct: String get() = "$cifra$octave"
        val labelPtOct: String get() = "$ptName$octave"
    }

    data class FretPos(val stringNum: Int, val fret: Int) {
        val shortLabel: String get() = "${stringNum}ª/$fret"
    }

    data class ScaleDef(
        val id: String,
        val name: String,
        val family: String,
        val intervals: IntArray,
        val chordQualities: Array<String>,
        val romanNumerals: Array<String>,
        val jazzTip: String
    )

    val SCALES: List<ScaleDef> = listOf(
        ScaleDef(
            "major", "Maior (Jônio)", "Diátônica",
            intArrayOf(0, 2, 4, 5, 7, 9, 11),
            arrayOf("maj7", "m7", "m7", "maj7", "7", "m7", "m7b5"),
            arrayOf("Imaj7", "ii7", "iii7", "IVmaj7", "V7", "vi7", "viiø7"),
            "Base de toda harmonia ocidental. Evite repousar na 4ª justa sobre acordes Imaj7; prefira 3ª, 6ª ou 7ª maior."
        ),
        ScaleDef(
            "natural_minor", "Menor Natural (Eólio)", "Diátônica",
            intArrayOf(0, 2, 3, 5, 7, 8, 10),
            arrayOf("m7", "m7b5", "maj7", "m7", "m7", "maj7", "7"),
            arrayOf("i7", "iiø7", "IIImaj7", "iv7", "v7", "VImaj7", "VII7"),
            "Som melancólico e aberto. No violão, explore as relações com a relativa maior (3 semitons acima)."
        ),
        ScaleDef(
            "harmonic_minor", "Menor Harmônica", "Menor",
            intArrayOf(0, 2, 3, 5, 7, 8, 11),
            arrayOf("mMaj7", "m7b5", "maj7#5", "m7", "7", "maj7", "dim7"),
            arrayOf("i(maj7)", "iiø7", "III+maj7", "iv7", "V7", "VImaj7", "vii°7"),
            "A alma do choro menor! A sensível (7ª maior) cria o dominante V7 que resolve com tensão dramática no i."
        ),
        ScaleDef(
            "melodic_minor", "Menor Melódica (Jazz)", "Menor",
            intArrayOf(0, 2, 3, 5, 7, 9, 11),
            arrayOf("mMaj7", "m7", "maj7#5", "7", "7", "m7b5", "m7b5"),
            arrayOf("i(maj7)", "ii7", "III+maj7", "IV7", "V7", "viø7", "viiø7"),
            "No jazz é usada igual na subida e descida. Gera os modos Lídio ♭7 e Alterado (Super Lócrio)!"
        ),
        ScaleDef(
            "dorian", "Dórico", "Modo Grego",
            intArrayOf(0, 2, 3, 5, 7, 9, 10),
            arrayOf("m7", "m7", "maj7", "7", "m7", "m7b5", "maj7"),
            arrayOf("i7", "ii7", "IIImaj7", "IV7", "v7", "viø7", "VIImaj7"),
            "O modo favorito do Jazz sobre acordes m7 (ex.: ii7 no II–V–I). A 6ª maior dá brilho sofisticado."
        ),
        ScaleDef(
            "phrygian", "Frígio", "Modo Grego",
            intArrayOf(0, 1, 3, 5, 7, 8, 10),
            arrayOf("m7", "maj7", "7", "m7", "m7b5", "maj7", "m7"),
            arrayOf("i7", "bIImaj7", "bIII7", "iv7", "vø7", "bVImaj7", "bvii7"),
            "A 2ª menor (♭2) evoca o flamenco, o nordeste e sonoridades ibéricas no violão."
        ),
        ScaleDef(
            "lydian", "Lídio", "Modo Grego",
            intArrayOf(0, 2, 4, 6, 7, 9, 11),
            arrayOf("maj7", "7", "m7", "m7b5", "maj7", "m7", "m7"),
            arrayOf("Imaj7", "II7", "iii7", "#ivø7", "Vmaj7", "vi7", "vii7"),
            "O som sonhador do Jazz moderno sobre Imaj7#11 e IVmaj7. A 4ª aumentada (#4) elimina a nota evitada."
        ),
        ScaleDef(
            "mixolydian", "Mixolídio", "Modo Grego",
            intArrayOf(0, 2, 4, 5, 7, 9, 10),
            arrayOf("7", "m7", "m7b5", "maj7", "m7", "m7", "maj7"),
            arrayOf("I7", "ii7", "iiiø7", "IVmaj7", "v7", "vi7", "bVIImaj7"),
            "Modo natural dos acordes dominantes V7 (sem alteração) e do Blues. Foque na 3ª maior e 7ª menor!"
        ),
        ScaleDef(
            "locrian", "Lócrio", "Modo Grego",
            intArrayOf(0, 1, 3, 5, 6, 8, 10),
            arrayOf("m7b5", "maj7", "m7", "m7", "maj7", "7", "m7"),
            arrayOf("iø7", "bIImaj7", "biii7", "iv7", "bVmaj7", "bVI7", "bvii7"),
            "Usado sobre acordes meio-diminutos (iiø7 em II–V–i menor). Resolva a ♭5 na tônica do V7."
        ),
        ScaleDef(
            "altered", "Alterada (Super Lócrio)", "Jazz Avançado",
            intArrayOf(0, 1, 3, 4, 6, 8, 10),
            arrayOf("7alt", "mMaj7", "m7", "maj7#5", "7", "7", "m7b5"),
            arrayOf("V7alt", "vi", "vii", "I+", "II7", "III7", "ivø"),
            "A arma secreta dos solos de Jazz em V7! É a menor melódica meio-tom acima da fundamental (contém ♭9, #9, ♭5, #5)."
        ),
        ScaleDef(
            "lydian_b7", "Lídio ♭7 (Dominante)", "Jazz Avançado",
            intArrayOf(0, 2, 4, 6, 7, 9, 10),
            arrayOf("7#11", "7", "m7b5", "m7b5", "mMaj7", "m7", "maj7#5"),
            arrayOf("IV7", "V7", "viø", "viiø", "i", "ii7", "III+"),
            "Perfeita sobre dominantes que NÃO resolvem em quinta (subV7, bVII7, II7). Menor melódica uma 4ª abaixo."
        ),
        ScaleDef(
            "penta_minor", "Pentatônica Menor / Blues", "Improviso",
            intArrayOf(0, 3, 5, 6, 7, 10),
            arrayOf("m7", "—", "—", "—", "7", "—"),
            arrayOf("i", "♭3", "4", "♭5", "5", "♭7"),
            "Adiciona a blue note (♭5). Use para frases cantáveis conectando acordes com passagens cromáticas."
        ),
        ScaleDef(
            "bebop_dom", "Bebop Dominante", "Jazz Avançado",
            intArrayOf(0, 2, 4, 5, 7, 9, 10, 11),
            arrayOf("7", "m7", "m7b5", "maj7", "m7", "m7", "maj7", "dim"),
            arrayOf("I7", "ii", "iiiø", "IV", "v", "vi", "bVII", "vii°"),
            "Mixolídio + 7ª maior cromática! Com 8 notas, as notas do acorde caem sempre nos tempos fortes."
        )
    )

    fun keyAlterMap(keyFifths: Int): IntArray {
        val map = IntArray(7)
        if (keyFifths > 0) {
            for (i in 0 until minOf(keyFifths, 7)) map[SHARP_DIAT_ORDER[i]] = 1
        } else if (keyFifths < 0) {
            for (i in 0 until minOf(-keyFifths, 7)) map[FLAT_DIAT_ORDER[i]] = -1
        }
        return map
    }

    /**
     * Spell a sounding MIDI note cleanly for guitar 8vb treble staff.
     * Sounding MIDI 40 (E2) -> written E3 (step -7 below bottom line E4).
     * Sounding MIDI 64 (E4) -> written E5 (step +7, top space).
     */
    fun spellMidi(midi: Int, keyFifths: Int = 0, preferFlatsOverride: Boolean? = null): SpelledNote {
        val pc = ((midi % 12) + 12) % 12
        val soundingOctave = (midi / 12) - 1
        val preferFlats = preferFlatsOverride ?: (keyFifths < 0)

        // First check if pitch fits diatonically inside key signature
        val keyAlters = keyAlterMap(keyFifths)
        var chosenDiat = -1
        var chosenAlter = 0
        for (d in 0..6) {
            val expectedPc = ((DIAT_TO_SEMI[d] + keyAlters[d]) % 12 + 12) % 12
            if (expectedPc == pc) {
                chosenDiat = d
                chosenAlter = keyAlters[d]
                break
            }
        }

        if (chosenDiat == -1) {
            val sharpTable = intArrayOf(0, 0, 1, 1, 2, 3, 3, 4, 4, 5, 5, 6)
            val sharpAlter = intArrayOf(0, 1, 0, 1, 0, 0, 1, 0, 1, 0, 1, 0)
            val flatTable = intArrayOf(0, 1, 1, 2, 2, 3, 4, 4, 5, 5, 6, 6)
            val flatAlter = intArrayOf(0, -1, 0, -1, 0, 0, -1, 0, -1, 0, -1, 0)
            if (preferFlats) {
                chosenDiat = flatTable[pc]
                chosenAlter = flatAlter[pc]
            } else {
                chosenDiat = sharpTable[pc]
                chosenAlter = sharpAlter[pc]
            }
        }

        // Guard octave boundary if accidental pushed note across C/B (e.g., Cb)
        var adjOct = soundingOctave
        if (chosenDiat == 0 && chosenAlter == -1 && pc == 11) adjOct += 1
        if (chosenDiat == 6 && chosenAlter == 1 && pc == 0) adjOct -= 1

        // Written pitch for guitar treble_8 is sounding + 1 octave
        val writtenOct = adjOct + 1
        val diatAbs = writtenOct * 7 + chosenDiat
        val staffStep = diatAbs - (4 * 7 + 2) // E4 (bottom line of treble staff) = 30

        val accAscii = when (chosenAlter) {
            1 -> "#"
            -1 -> "b"
            else -> ""
        }
        val accSym = when (chosenAlter) {
            1 -> "♯"
            -1 -> "♭"
            else -> ""
        }

        return SpelledNote(
            diatAbs = diatAbs,
            staffStep = staffStep,
            diatInOct = chosenDiat,
            alter = chosenAlter,
            cifra = DIAT_CIFRA[chosenDiat] + accAscii,
            ptName = DIAT_PT[chosenDiat] + accSym,
            octave = soundingOctave,
            midi = midi
        )
    }

    fun midiToFreq(midi: Int): Float {
        return (440.0 * 2.0.pow((midi - 69) / 12.0)).toFloat()
    }

    fun freqToNearestMidi(freq: Float): Int {
        return (69.0 + 12.0 * (ln(freq / 440.0) / ln(2.0))).roundToInt()
    }

    fun centsFromMidi(freq: Float, targetMidi: Int): Float {
        val targetFreq = midiToFreq(targetMidi)
        return (1200.0 * (ln(freq / targetFreq) / ln(2.0))).toFloat()
    }

    fun findBestFingering(midi: Int, minFret: Int = 0, maxFret: Int = 12): FretPos? {
        var best: FretPos? = null
        var bestScore = Int.MAX_VALUE
        for (i in OPEN_STRINGS_MIDI.indices) {
            val fret = midi - OPEN_STRINGS_MIDI[i]
            if (fret in minFret..maxFret) {
                // Prefer open strings in 1st position, otherwise lower comfortable frets
                val openBonus = if (fret == 0 && minFret == 0) -6 else 0
                val score = fret * 2 + openBonus + abs(i - 2)
                if (score < bestScore) {
                    bestScore = score
                    best = FretPos(i + 1, fret)
                }
            }
        }
        if (best == null) {
            for (i in OPEN_STRINGS_MIDI.indices) {
                val fret = midi - OPEN_STRINGS_MIDI[i]
                if (fret in 0..19) {
                    return FretPos(i + 1, fret)
                }
            }
        }
        return best
    }

    fun allPositionsForMidi(midi: Int, maxFret: Int = 12): List<FretPos> {
        val out = ArrayList<FretPos>(4)
        for (i in OPEN_STRINGS_MIDI.indices) {
            val fret = midi - OPEN_STRINGS_MIDI[i]
            if (fret in 0..maxFret) out.add(FretPos(i + 1, fret))
        }
        return out
    }

    fun keySignatureLabel(keyFifths: Int, isMinor: Boolean): String {
        val names = when (keyFifths) {
            -6 -> if (isMinor) "Mi♭m (6♭)" else "Sol♭ (6♭)"
            -5 -> if (isMinor) "Si♭m (5♭)" else "Ré♭ (5♭)"
            -4 -> if (isMinor) "Fám (4♭)" else "Lá♭ (4♭)"
            -3 -> if (isMinor) "Dóm (3♭)" else "Mi♭ (3♭)"
            -2 -> if (isMinor) "Solm (2♭)" else "Si♭ (2♭)"
            -1 -> if (isMinor) "Rém (1♭)" else "Fá (1♭)"
            0 -> if (isMinor) "Lám" else "Dó"
            1 -> if (isMinor) "Mim (1♯)" else "Sol (1♯)"
            2 -> if (isMinor) "Sim (2♯)" else "Ré (2♯)"
            3 -> if (isMinor) "Fá♯m (3♯)" else "Lá (3♯)"
            4 -> if (isMinor) "Dó♯m (4♯)" else "Mi (4♯)"
            5 -> if (isMinor) "Sol♯m (5♯)" else "Si (5♯)"
            6 -> if (isMinor) "Ré♯m (6♯)" else "Fá♯ (6♯)"
            else -> if (isMinor) "Lám" else "Dó"
        }
        return names
    }

    fun buildChordMidis(rootPc: Int, quality: String, baseOctave: Int = 3): IntArray {
        val r = (baseOctave + 1) * 12 + ((rootPc % 12) + 12) % 12
        val intervals = when (quality) {
            "maj7" -> intArrayOf(0, 4, 7, 11)
            "m7" -> intArrayOf(0, 3, 7, 10)
            "7" -> intArrayOf(0, 4, 7, 10)
            "7#11" -> intArrayOf(0, 4, 6, 10)
            "7alt" -> intArrayOf(0, 4, 8, 10, 13)
            "m7b5" -> intArrayOf(0, 3, 6, 10)
            "dim7" -> intArrayOf(0, 3, 6, 9)
            "mMaj7" -> intArrayOf(0, 3, 7, 11)
            "maj7#5" -> intArrayOf(0, 4, 8, 11)
            "min", "m" -> intArrayOf(0, 3, 7)
            "maj", "" -> intArrayOf(0, 4, 7)
            else -> intArrayOf(0, 4, 7)
        }
        return IntArray(intervals.size) { i ->
            var v = r + intervals[i]
            while (v < 45) v += 12
            while (v > 72) v -= 12
            v
        }
    }

    fun accidentalSymbol(alter: Int): String = when (alter) {
        1 -> "♯"
        -1 -> "♭"
        2 -> "♮"
        else -> ""
    }
}
