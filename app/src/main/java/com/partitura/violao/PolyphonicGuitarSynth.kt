package com.partitura.violao

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.os.Process
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin
import kotlin.math.tanh

/**
 * Zero-allocation 12-voice polyphonic nylon-guitar synthesizer + woodblock metronome,
 * plus an accurate ScorePlaybackEngine with swing, BPM scaling, voice isolation, and A-B loop.
 */
class PolyphonicGuitarSynth {

    companion object {
        private const val SAMPLE_RATE = 44100
        private const val MAX_VOICES = 12
        private const val CHUNK_FRAMES = 512
        private const val TWO_PI = 2.0 * PI
    }

    private class Voice {
        var active = false
        var freq = 440.0
        var phase = 0.0
        var phaseInc = 0.0
        var ageSamples = 0
        var maxSamples = 0
        var velocity = 0.7
        var isClick = false
        var clickHigh = false
        var decayScale = 1.0
    }

    private val voices = Array(MAX_VOICES) { Voice() }
    private val voiceLock = Any()
    private val running = AtomicBoolean(false)
    private var renderThread: Thread? = null
    private var audioTrack: AudioTrack? = null
    private val mixChunk = ShortArray(CHUNK_FRAMES)

    fun start() {
        if (!running.compareAndSet(false, true)) return
        renderThread = Thread({
            Process.setThreadPriority(Process.THREAD_PRIORITY_AUDIO)
            runRenderLoop()
        }, "PartituraSynth").apply {
            isDaemon = true
            start()
        }
    }

    fun release() {
        if (!running.compareAndSet(true, false)) return
        val t = renderThread
        renderThread = null
        try { t?.join(300) } catch (_: InterruptedException) { Thread.currentThread().interrupt() }
        synchronized(voiceLock) {
            for (v in voices) v.active = false
        }
    }

    fun playNote(midi: Int, velocity: Float = 0.72f, durationSec: Float = 1.8f) {
        if (!running.get()) start()
        val freq = MusicTheory.midiToFreq(midi).toDouble()
        val clampedVel = velocity.coerceIn(0.15f, 1.0f).toDouble()
        val maxS = (SAMPLE_RATE * durationSec.coerceIn(0.2f, 3.5f)).toInt()
        // Slightly longer sustain on bass strings, brighter shorter decay on trebles
        val decayScale = when {
            midi < 50 -> 0.78
            midi > 68 -> 1.32
            else -> 1.0
        }

        synchronized(voiceLock) {
            var slot = voices.firstOrNull { !it.active }
            if (slot == null) {
                slot = voices.maxByOrNull { it.ageSamples } ?: voices[0]
            }
            slot.active = true
            slot.isClick = false
            slot.freq = freq
            slot.phase = 0.0
            slot.phaseInc = TWO_PI * freq / SAMPLE_RATE
            slot.ageSamples = 0
            slot.maxSamples = maxS
            slot.velocity = clampedVel
            slot.decayScale = decayScale
        }
    }

    fun playChord(midis: IntArray, strumMs: Long = 24L, velocity: Float = 0.65f, durationSec: Float = 2.0f) {
        if (midis.isEmpty()) return
        if (!running.get()) start()
        val sorted = midis.sortedArray()
        if (strumMs <= 0L || sorted.size == 1) {
            for (m in sorted) playNote(m, velocity, durationSec)
            return
        }
        Thread({
            for (i in sorted.indices) {
                playNote(sorted[i], velocity, durationSec)
                if (i < sorted.lastIndex) {
                    try { Thread.sleep(strumMs) } catch (_: InterruptedException) { break }
                }
            }
        }, "PartituraStrum").apply {
            isDaemon = true
            start()
        }
    }

    fun playClick(accent: Boolean) {
        if (!running.get()) start()
        synchronized(voiceLock) {
            val slot = voices.firstOrNull { !it.active } ?: voices.maxByOrNull { it.ageSamples } ?: voices[0]
            val f = if (accent) 1180.0 else 840.0
            slot.active = true
            slot.isClick = true
            slot.clickHigh = accent
            slot.freq = f
            slot.phase = 0.0
            slot.phaseInc = TWO_PI * f / SAMPLE_RATE
            slot.ageSamples = 0
            slot.maxSamples = (SAMPLE_RATE * 0.055).toInt()
            slot.velocity = if (accent) 0.42 else 0.25
        }
    }

    private fun runRenderLoop() {
        val minBytes = AudioTrack.getMinBufferSize(
            SAMPLE_RATE,
            AudioFormat.CHANNEL_OUT_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        )
        val bufBytes = maxOf(minBytes, CHUNK_FRAMES * 4)
        val track = try {
            AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                        .build()
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(SAMPLE_RATE)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build()
                )
                .setTransferMode(AudioTrack.MODE_STREAM)
                .setBufferSizeInBytes(bufBytes)
                .build()
        } catch (_: Throwable) {
            running.set(false)
            return
        }
        audioTrack = track
        try {
            track.play()
            val invSr = 1.0 / SAMPLE_RATE
            val attackSamples = (SAMPLE_RATE * 0.005).toInt()

            while (running.get()) {
                synchronized(voiceLock) {
                    for (s in 0 until CHUNK_FRAMES) {
                        var sum = 0.0
                        for (vi in 0 until MAX_VOICES) {
                            val v = voices[vi]
                            if (!v.active) continue
                            val t = v.ageSamples * invSr
                            val sample = if (v.isClick) {
                                sin(v.phase) * exp(-65.0 * t) * v.velocity
                            } else {
                                val att = if (v.ageSamples < attackSamples) v.ageSamples.toDouble() / attackSamples else 1.0
                                val d = v.decayScale
                                val p = v.phase
                                val h1 = sin(p) * exp(-2.1 * d * t)
                                val h2 = 0.44 * sin(p * 2.0) * exp(-4.3 * d * t)
                                val h3 = 0.22 * sin(p * 3.0) * exp(-7.2 * d * t)
                                val h4 = 0.10 * sin(p * 4.0) * exp(-10.5 * d * t)
                                val h5 = 0.05 * sin(p * 5.0) * exp(-14.0 * d * t)
                                val tailFade = if (v.maxSamples - v.ageSamples < 600) {
                                    (v.maxSamples - v.ageSamples) / 600.0
                                } else 1.0
                                (h1 + h2 + h3 + h4 + h5) * att * tailFade * v.velocity * 0.30
                            }
                            sum += sample
                            v.phase += v.phaseInc
                            if (v.phase > TWO_PI * 256.0) v.phase -= TWO_PI * 256.0
                            v.ageSamples++
                            if (v.ageSamples >= v.maxSamples) v.active = false
                        }
                        val limited = tanh(sum)
                        mixChunk[s] = (limited * 32767.0).toInt().toShort()
                    }
                }
                track.write(mixChunk, 0, CHUNK_FRAMES)
            }
        } catch (_: Throwable) {
        } finally {
            try {
                if (track.playState == AudioTrack.PLAYSTATE_PLAYING) track.stop()
            } catch (_: Throwable) {}
            try { track.release() } catch (_: Throwable) {}
            audioTrack = null
        }
    }
}

enum class VoicePlaybackMode { BOTH, MELODY, BASS }

/**
 * Threaded score playback engine driving PolyphonicGuitarSynth with BPM scaling,
 * voice isolation, metronome, jazz swing feel, and optional A-B measure looping.
 */
class ScorePlaybackEngine(
    private val synth: PolyphonicGuitarSynth,
    private val onPosition: (measureIdx: Int, tickInMeasure: Int) -> Unit,
    private val onFinished: () -> Unit
) {
    private val playing = AtomicBoolean(false)
    private var thread: Thread? = null

    val isPlaying: Boolean get() = playing.get()

    fun start(
        score: GuitarScore,
        bpmScale: Float = 1.0f,
        voiceMode: VoicePlaybackMode = VoicePlaybackMode.BOTH,
        metronome: Boolean = false,
        loopStart: Int = 0,
        loopEnd: Int = score.measures.lastIndex,
        repeatLoop: Boolean = false,
        startMeasure: Int = loopStart
    ) {
        stop()
        if (score.measures.isEmpty()) return
        synth.start()
        playing.set(true)

        val lStart = loopStart.coerceIn(0, score.measures.lastIndex)
        val lEnd = loopEnd.coerceIn(lStart, score.measures.lastIndex)
        var curStart = startMeasure.coerceIn(lStart, lEnd)

        thread = Thread({
            val tickMsBase = (60_000.0 / (score.defaultBpm * bpmScale.coerceIn(0.4f, 1.4f))) / 12.0
            val mTicks = score.measureTicks
            val beatTicks = 48 / score.beatUnit

            try {
                do {
                    for (mIdx in curStart..lEnd) {
                        if (!playing.get()) return@Thread
                        val bar = score.measures[mIdx]

                        // Build event map keyed by tick inside measure
                        val v1Map = HashMap<Int, ScoreEvent>()
                        var t1 = 0
                        for (ev in bar.v1) {
                            v1Map[t1] = ev
                            t1 += ev.durationTicks
                        }
                        val v2Map = HashMap<Int, ScoreEvent>()
                        var t2 = 0
                        for (ev in bar.v2) {
                            v2Map[t2] = ev
                            t2 += ev.durationTicks
                        }

                        var prevTied1 = HashSet<Int>()
                        var prevTied2 = HashSet<Int>()

                        for (tick in 0 until mTicks) {
                            if (!playing.get()) return@Thread
                            onPosition(mIdx, tick)

                            if (metronome && tick % beatTicks == 0) {
                                synth.playClick(tick == 0)
                            }

                            if (voiceMode == VoicePlaybackMode.BOTH || voiceMode == VoicePlaybackMode.MELODY) {
                                v1Map[tick]?.let { ev ->
                                    if (!ev.isRest) {
                                        val durSec = (ev.durationTicks * tickMsBase / 1000.0).toFloat() * 1.45f
                                        for (midi in ev.midis) {
                                            if (!prevTied1.contains(midi)) {
                                                synth.playNote(midi, 0.78f, maxOf(0.45f, durSec))
                                            }
                                        }
                                        prevTied1 = if (ev.tie) ev.midis.toHashSet() else HashSet()
                                    } else {
                                        prevTied1 = HashSet()
                                    }
                                }
                            }

                            if (voiceMode == VoicePlaybackMode.BOTH || voiceMode == VoicePlaybackMode.BASS) {
                                v2Map[tick]?.let { ev ->
                                    if (!ev.isRest) {
                                        val durSec = (ev.durationTicks * tickMsBase / 1000.0).toFloat() * 1.65f
                                        for (midi in ev.midis) {
                                            if (!prevTied2.contains(midi)) {
                                                synth.playNote(midi, 0.62f, maxOf(0.6f, durSec))
                                            }
                                        }
                                        prevTied2 = if (ev.tie) ev.midis.toHashSet() else HashSet()
                                    } else {
                                        prevTied2 = HashSet()
                                    }
                                }
                            }

                            // Gentle jazz swing: stretch first 8th tick group (0..5) and shorten offbeat (6..11)
                            val sleepMs = if (score.swing && beatTicks == 12) {
                                val sub = tick % 12
                                if (sub < 6) tickMsBase * 1.24 else tickMsBase * 0.76
                            } else {
                                tickMsBase
                            }
                            Thread.sleep(maxOf(4L, sleepMs.toLong()))
                        }
                    }
                    curStart = lStart
                } while (playing.get() && repeatLoop)
            } catch (_: InterruptedException) {
            } finally {
                val wasRunning = playing.getAndSet(false)
                if (wasRunning) onFinished()
            }
        }, "PartituraPlayback").apply {
            isDaemon = true
            start()
        }
    }

    fun stop() {
        playing.set(false)
        val t = thread
        thread = null
        t?.interrupt()
    }
}
