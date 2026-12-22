package com.partitura.violao

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

data class ScoreEvent(
    val midis: IntArray,      // empty array = rest
    val durationTicks: Int,   // PPQ = 12 per quarter note
    val tie: Boolean = false
) {
    val isRest: Boolean get() = midis.isEmpty()
    val topMidi: Int get() = if (midis.isEmpty()) -1 else midis.maxOrNull() ?: -1

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is ScoreEvent) return false
        return durationTicks == other.durationTicks && tie == other.tie && midis.contentEquals(other.midis)
    }

    override fun hashCode(): Int {
        var result = midis.contentHashCode()
        result = 31 * result + durationTicks
        result = 31 * result + tie.hashCode()
        return result
    }
}

data class ScoreMeasure(
    val chord: String = "",
    val roman: String = "",
    val v1: List<ScoreEvent>,
    val v2: List<ScoreEvent> = emptyList()
)

data class GuitarScore(
    val id: String,
    val title: String,
    val composer: String,
    val year: String,
    val level: Int,
    val category: String,
    val tags: List<String>,
    val keyFifths: Int,
    val isMinor: Boolean,
    val beatsPerMeasure: Int,
    val beatUnit: Int,
    val defaultBpm: Int,
    val swing: Boolean,
    val license: String,
    val attribution: String,
    val description: String,
    val measures: List<ScoreMeasure>
) {
    val measureTicks: Int get() = beatsPerMeasure * (48 / beatUnit)
}

data class ScoreSummary(
    val id: String,
    val title: String,
    val composer: String,
    val year: String,
    val level: Int,
    val category: String,
    val tags: List<String>,
    val keyFifths: Int,
    val isMinor: Boolean,
    val beatsPerMeasure: Int,
    val beatUnit: Int,
    val defaultBpm: Int,
    val swing: Boolean,
    val measureCount: Int,
    val license: String,
    val attribution: String
)

class ScoreRepository(private val context: Context) {

    private var cachedIndex: List<ScoreSummary>? = null
    private val scoreCache = HashMap<String, GuitarScore>()

    fun getIndex(): List<ScoreSummary> {
        cachedIndex?.let { return it }
        val text = context.assets.open("scores/index.json").bufferedReader().use { it.readText() }
        val arr = JSONArray(text)
        val list = ArrayList<ScoreSummary>(arr.length())
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            val tagsArr = o.optJSONArray("tags")
            val tags = ArrayList<String>()
            if (tagsArr != null) {
                for (j in 0 until tagsArr.length()) tags.add(tagsArr.getString(j))
            }
            list.add(
                ScoreSummary(
                    id = o.getString("id"),
                    title = o.getString("title"),
                    composer = o.getString("composer"),
                    year = o.optString("year", ""),
                    level = o.getInt("level"),
                    category = o.getString("category"),
                    tags = tags,
                    keyFifths = o.getInt("keyFifths"),
                    isMinor = o.optBoolean("isMinor", false),
                    beatsPerMeasure = o.getInt("beatsPerMeasure"),
                    beatUnit = o.getInt("beatUnit"),
                    defaultBpm = o.optInt("defaultBpm", 84),
                    swing = o.optBoolean("swing", false),
                    measureCount = o.optInt("measureCount", 16),
                    license = o.optString("license", "Domínio Público"),
                    attribution = o.optString("attribution", "")
                )
            )
        }
        cachedIndex = list
        return list
    }

    fun loadScore(id: String): GuitarScore {
        scoreCache[id]?.let { return it }
        val text = context.assets.open("scores/$id.json").bufferedReader().use { it.readText() }
        val o = JSONObject(text)
        val tagsArr = o.optJSONArray("tags")
        val tags = ArrayList<String>()
        if (tagsArr != null) {
            for (j in 0 until tagsArr.length()) tags.add(tagsArr.getString(j))
        }
        val mArr = o.getJSONArray("measures")
        val measures = ArrayList<ScoreMeasure>(mArr.length())
        for (i in 0 until mArr.length()) {
            val mo = mArr.getJSONObject(i)
            measures.add(
                ScoreMeasure(
                    chord = mo.optString("chord", ""),
                    roman = mo.optString("roman", ""),
                    v1 = parseEvents(mo.optJSONArray("v1")),
                    v2 = parseEvents(mo.optJSONArray("v2"))
                )
            )
        }
        val score = GuitarScore(
            id = o.getString("id"),
            title = o.getString("title"),
            composer = o.getString("composer"),
            year = o.optString("year", ""),
            level = o.getInt("level"),
            category = o.getString("category"),
            tags = tags,
            keyFifths = o.getInt("keyFifths"),
            isMinor = o.optBoolean("isMinor", false),
            beatsPerMeasure = o.getInt("beatsPerMeasure"),
            beatUnit = o.getInt("beatUnit"),
            defaultBpm = o.optInt("defaultBpm", 84),
            swing = o.optBoolean("swing", false),
            license = o.optString("license", "Domínio Público"),
            attribution = o.optString("attribution", ""),
            description = o.optString("description", ""),
            measures = measures
        )
        scoreCache[id] = score
        return score
    }

    private fun parseEvents(arr: JSONArray?): List<ScoreEvent> {
        if (arr == null) return emptyList()
        val list = ArrayList<ScoreEvent>(arr.length())
        for (i in 0 until arr.length()) {
            val eo = arr.getJSONObject(i)
            val dur = eo.getInt("d")
            val tie = eo.optBoolean("tie", false)
            val midis = when {
                eo.optBoolean("r", false) -> IntArray(0)
                eo.has("ms") -> {
                    val ma = eo.getJSONArray("ms")
                    IntArray(ma.length()) { k -> ma.getInt(k) }
                }
                eo.has("m") -> intArrayOf(eo.getInt("m"))
                else -> IntArray(0)
            }
            list.add(ScoreEvent(midis, dur, tie))
        }
        return list
    }
}
