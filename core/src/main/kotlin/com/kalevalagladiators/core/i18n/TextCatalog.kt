package com.kalevalagladiators.core.i18n

import kotlinx.serialization.json.Json

/**
 * Simple key-based localization catalog.
 * Ships with English defaults and supports loading external JSON language packs
 * (e.g., assets/lang/en.json, future assets/lang/fi.json) without touching game logic.
 */
class TextCatalog(
    val languageCode: String = "en",
    private val entries: Map<String, String> = defaultEnglishEntries
) {
    fun get(key: String, fallback: String = key): String = entries[key] ?: defaultEnglishEntries[key] ?: fallback

    fun format(key: String, vararg args: Pair<String, Any>, fallback: String = key): String {
        var text = get(key, fallback)
        for ((k, v) in args) {
            text = text.replace("{$k}", v.toString())
        }
        return text
    }

    companion object {
        private val json = Json { ignoreUnknownKeys = true }

        fun fromJson(languageCode: String, rawJson: String): TextCatalog {
            val parsed = json.decodeFromString<Map<String, String>>(rawJson)
            return TextCatalog(languageCode, defaultEnglishEntries + parsed)
        }

        val defaultEnglishEntries: Map<String, String> = mapOf(
            "app.title" to "Gladiators of Kalevala",
            "app.subtitle" to "Epic WeGo Tactical Arena",
            "ui.ready" to "READY",
            "ui.resolving" to "RESOLVING...",
            "ui.turn" to "Turn {turn}",
            "ui.mode_1v1" to "1v1 Duel",
            "ui.mode_3v3" to "3v3 Clash",
            "ui.start_battle" to "ENTER THE ARENA",
            "ui.victory" to "VICTORY!",
            "ui.defeat" to "DEFEAT",
            "ui.draw" to "DRAW",
            "ui.rematch" to "Rematch",
            "ui.change_setup" to "Change Squad",
            "ui.battle_log" to "Battle Log",
            "ui.drag_hint" to "Drag gladiator to plot move • Tap enemy to target",
            "ui.clear_move" to "Clear Move",
            "ui.camera_behind" to "Behind",
            "ui.camera_overhead" to "Top"
        )
    }
}
