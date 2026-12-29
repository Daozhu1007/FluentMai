package dev.fluentmai.android

import android.content.Context
import androidx.compose.runtime.*
import dev.fluentmai.android.core.model.*
import org.json.JSONArray
import org.json.JSONObject

internal class VisitBook(context: Context, profile: PlayerProfile) {
    private val prefs = context.getSharedPreferences("session" + profile.suffix, Context.MODE_PRIVATE)
    var goals by mutableStateOf(decodeGoals())
        private set
    var active by mutableStateOf(prefs.contains("baseline"))
        private set

    private fun decodeGoals(): List<VisitGoal> {
        val list = JSONArray(prefs.getString("goals", "[]"))
        return List(list.length()) { i ->
            val item = list.getJSONArray(i)
            VisitGoal(item.getString(0), item.getDouble(1), item.getBoolean(2))
        }
    }

    fun update(list: List<VisitGoal>) {
        val json = JSONArray()
        list.forEach { json.put(JSONArray().put(it.key).put(it.target).put(it.checked)) }
        prefs.edit().putString("goals", json.toString()).apply()
        goals = list
    }

    fun add(chart: ChartRecord, target: Double) {
        val key = chart.visitKey()
        if (goals.none { it.key == key }) update(goals + VisitGoal(key, target))
    }

    fun start(snapshot: VisitSnapshot) {
        val rows = JSONObject()
        snapshot.scores.forEach { (key, score) ->
            rows.put(key, JSONArray().put(score.achievement).put(score.dx ?: -1).put(score.fc.orEmpty()).put(score.fs.orEmpty()))
        }
        val data = JSONObject().put("scores", rows).put("best", JSONArray(snapshot.best))
            .put("batch", snapshot.batchId).put("rating", snapshot.rating)
        prefs.edit().putString("baseline", data.toString()).apply()
        active = true
    }

    fun baseline(): VisitSnapshot? {
        val raw = prefs.getString("baseline", null) ?: return null
        val data = JSONObject(raw)
        val rows = data.getJSONObject("scores")
        val best = data.getJSONArray("best")
        return VisitSnapshot(data.optString("batch").ifEmpty { null }, data.getInt("rating"),
            (0 until best.length()).mapTo(linkedSetOf()) { best.getString(it) },
            rows.keys().asSequence().associateWith { key ->
                val row = rows.getJSONArray(key)
                VisitScore(row.getDouble(0), row.getInt(1).takeIf { it >= 0 },
                    row.getString(2).ifBlank { null }, row.getString(3).ifBlank { null })
            })
    }

    fun finish() {
        prefs.edit().remove("baseline").apply()
        update(goals.map { it.copy(checked = false) })
        active = false
    }
}
