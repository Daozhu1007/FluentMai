package dev.fluentmai.android

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import dev.fluentmai.android.core.model.PlayerProfile
import dev.fluentmai.android.core.model.Region
import org.json.JSONArray
import java.util.UUID

/** Only the original CN card owns the pre-0.4 namespaces. No import reads an implicit "current" database. */
internal class ProfileStore(context: Context) {
    private val app = context.applicationContext
    private val prefs = app.getSharedPreferences("card_directory", Context.MODE_PRIVATE)
    var profiles by mutableStateOf(readProfiles())
        private set
    var current by mutableStateOf(profiles.firstOrNull { it.id == prefs.getString("selected", null) } ?: profiles.first())
        private set

    private fun readProfiles(): List<PlayerProfile> {
        val rows = JSONArray(prefs.getString("profiles", "[]"))
        return List(rows.length()) { index ->
            val row = rows.getJSONArray(index)
            PlayerProfile(row.getString(0), Region.valueOf(row.getString(1)), row.getString(2))
        }.ifEmpty { listOf(PlayerProfile.Default) }
    }

    private fun persist(cards: List<PlayerProfile>, active: PlayerProfile) {
        val rows = JSONArray()
        cards.forEach { rows.put(JSONArray().put(it.id).put(it.region.name).put(it.name)) }
        prefs.edit().putString("profiles", rows.toString()).putString("selected", active.id).apply()
        profiles = cards
        current = active
    }

    fun switchTo(card: PlayerProfile) {
        require(card in profiles)
        if (card.id != current.id) {
            check(!ImportTaskStore.state.value.busy)
            ImportTaskStore.state.value = ImportTaskState()
        }
        persist(profiles, card)
    }

    fun create(region: Region, name: String) {
        val card = PlayerProfile(UUID.randomUUID().toString(), region, name.trim())
        check(!ImportTaskStore.state.value.busy)
        ImportTaskStore.state.value = ImportTaskState()
        persist(profiles + card, card)
    }

    fun rename(card: PlayerProfile, name: String) {
        val updated = card.copy(name = name.trim())
        persist(profiles.map { if (it == card) updated else it }, if (current == card) updated else current)
    }

    fun delete(card: PlayerProfile) {
        require(card in profiles && current.id != card.id)
        check(!ImportTaskStore.state.value.busy)
        persist(profiles - card, current)
        app.deleteDatabase(card.databaseName)
        listOf("chart_favorites", "fluentmai_encrypted_upload_tokens", "wahlap_player_display",
            "session", "overseas_player").forEach { app.deleteSharedPreferences(it + card.suffix) }
    }
}
