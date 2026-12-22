package com.partitura.violao

import android.content.Context
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.random.Random

/**
 * Offline progress, streak, completed lessons/pieces, and Leitner Spaced Repetition (SRS) store.
 */
class ProgressStore(context: Context) {

    private val prefs = context.getSharedPreferences("partitura_progress", Context.MODE_PRIVATE)

    data class SrsItem(
        val box: Int,         // 0..5
        val nextDueMs: Long,
        val avgMs: Long,
        val hits: Int,
        val misses: Int
    )

    private val boxIntervalsMs = longArrayOf(
        10_000L,            // box 0: ~10s
        60_000L,            // box 1: 1 min
        5 * 60_000L,        // box 2: 5 min
        30 * 60_000L,       // box 3: 30 min
        6 * 3600_000L,      // box 4: 6 h
        24 * 3600_000L      // box 5: 24 h
    )

    fun isLessonDone(id: String): Boolean = getStringSet("done_lessons").contains(id)

    fun setLessonDone(id: String, done: Boolean) {
        val set = HashSet(getStringSet("done_lessons"))
        if (done) set.add(id) else set.remove(id)
        prefs.edit().putStringSet("done_lessons", set).apply()
        if (done) touchStudyDay()
    }

    fun completedLessonCount(): Int = getStringSet("done_lessons").size

    fun isPieceMastered(id: String): Boolean = getStringSet("mastered_pieces").contains(id)

    fun setPieceMastered(id: String, mastered: Boolean) {
        val set = HashSet(getStringSet("mastered_pieces"))
        if (mastered) set.add(id) else set.remove(id)
        prefs.edit().putStringSet("mastered_pieces", set).apply()
        if (mastered) touchStudyDay()
    }

    fun masteredPieceCount(): Int = getStringSet("mastered_pieces").size

    fun totalNotesRead(): Int = prefs.getInt("total_notes_read", 0)

    fun getStreakDays(): Int {
        val last = prefs.getString("last_day", null) ?: return 0
        val today = dayKey(0)
        val yesterday = dayKey(-1)
        return if (last == today || last == yesterday) prefs.getInt("streak_days", 0) else 0
    }

    private fun touchStudyDay() {
        val today = dayKey(0)
        val last = prefs.getString("last_day", null)
        if (last == today) return
        val newStreak = if (last == dayKey(-1)) prefs.getInt("streak_days", 0) + 1 else 1
        prefs.edit()
            .putString("last_day", today)
            .putInt("streak_days", newStreak)
            .apply()
    }

    private fun dayKey(offsetDays: Int): String {
        val ms = System.currentTimeMillis() + offsetDays * 86_400_000L
        return SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(ms))
    }

    fun recordSrsAttempt(midi: Int, success: Boolean, reactionMs: Long) {
        val map = loadSrsMap()
        val prev = map[midi] ?: SrsItem(0, 0L, reactionMs, 0, 0)
        val newBox = if (success) {
            if (reactionMs <= 2200L) minOf(5, prev.box + 1) else prev.box
        } else {
            maxOf(0, prev.box - 1)
        }
        val nextDue = System.currentTimeMillis() + boxIntervalsMs[newBox]
        val hits = prev.hits + if (success) 1 else 0
        val misses = prev.misses + if (success) 0 else 1
        val avg = if (prev.hits == 0) reactionMs else ((prev.avgMs * 3L + reactionMs) / 4L)
        map[midi] = SrsItem(newBox, nextDue, avg, hits, misses)
        saveSrsMap(map)

        if (success) {
            prefs.edit().putInt("total_notes_read", totalNotesRead() + 1).apply()
            touchStudyDay()
        }
    }

    fun pickNextSrsMidi(pool: IntArray, excludeMidi: Int = -1): Int {
        if (pool.isEmpty()) return 64
        if (pool.size == 1) return pool[0]
        val map = loadSrsMap()
        val now = System.currentTimeMillis()
        var totalWeight = 0.0
        val weights = DoubleArray(pool.size)
        for (i in pool.indices) {
            val m = pool[i]
            if (m == excludeMidi) {
                weights[i] = 0.05
            } else {
                val item = map[m]
                weights[i] = if (item == null) {
                    3.0
                } else {
                    val overdueBonus = if (now >= item.nextDueMs) 2.5 else 0.5
                    val boxPenalty = (6 - item.box).toDouble()
                    val errRate = (item.misses + 0.5) / (item.hits + item.misses + 1.0)
                    (boxPenalty * 0.7 + overdueBonus) * (1.0 + errRate * 2.0)
                }
            }
            totalWeight += weights[i]
        }
        var r = Random.nextDouble() * totalWeight
        for (i in pool.indices) {
            r -= weights[i]
            if (r <= 0.0) return pool[i]
        }
        return pool[Random.nextInt(pool.size)]
    }

    fun srsMasterySummary(pool: IntArray): Pair<Int, Int> {
        val map = loadSrsMap()
        var mastered = 0
        for (m in pool) {
            val item = map[m]
            if (item != null && item.box >= 3) mastered++
        }
        return Pair(mastered, pool.size)
    }

    private fun getStringSet(key: String): Set<String> {
        return prefs.getStringSet(key, emptySet()) ?: emptySet()
    }

    private fun loadSrsMap(): HashMap<Int, SrsItem> {
        val out = HashMap<Int, SrsItem>()
        val raw = prefs.getString("srs_json", null) ?: return out
        return try {
            val o = JSONObject(raw)
            val keys = o.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                val midi = k.toIntOrNull() ?: continue
                val io = o.getJSONObject(k)
                out[midi] = SrsItem(
                    box = io.optInt("b", 0),
                    nextDueMs = io.optLong("n", 0L),
                    avgMs = io.optLong("a", 0L),
                    hits = io.optInt("h", 0),
                    misses = io.optInt("m", 0)
                )
            }
            out
        } catch (_: Throwable) {
            out
        }
    }

    private fun saveSrsMap(map: Map<Int, SrsItem>) {
        val root = JSONObject()
        for ((midi, item) in map) {
            val io = JSONObject()
                .put("b", item.box)
                .put("n", item.nextDueMs)
                .put("a", item.avgMs)
                .put("h", item.hits)
                .put("m", item.misses)
            root.put(midi.toString(), io)
        }
        prefs.edit().putString("srs_json", root.toString()).apply()
    }
}
