package com.kalevalagladiators.data

import android.content.Context
import com.kalevalagladiators.core.config.GameConfig
import com.kalevalagladiators.core.model.ClassId
import com.kalevalagladiators.core.model.EquipmentLoadout
import com.kalevalagladiators.core.model.RaceId
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File

@Serializable
data class SavedGladiatorSlot(
    val name: String,
    val raceId: RaceId,
    val classId: ClassId,
    val loadout: EquipmentLoadout = EquipmentLoadout()
)

@Serializable
data class CampSaveData(
    val gold: Int = GameConfig().startingGold, // 1000 starting gold
    val wins: Int = 0,
    val losses: Int = 0,
    val stashItemIds: List<String> = emptyList(),
    val playerSquad: List<SavedGladiatorSlot> = defaultPlayerSquad(),
    val enemySquad: List<SavedGladiatorSlot> = defaultEnemySquad()
) {
    companion object {
        fun defaultPlayerSquad(): List<SavedGladiatorSlot> = listOf(
            SavedGladiatorSlot(
                name = "Ahti",
                raceId = RaceId.FORGE_DWARF,
                classId = ClassId.SHIELDBEARER,
                loadout = EquipmentLoadout(
                    armorId = "armor_heavy_t1",
                    offhandId = "off_pine_buckler"
                )
            ),
            SavedGladiatorSlot(
                name = "Mielikki",
                raceId = RaceId.FOREST_KIN,
                classId = ClassId.LONGBOW_MARKSMAN,
                loadout = EquipmentLoadout(
                    armorId = "armor_light_t1"
                )
            ),
            SavedGladiatorSlot(
                name = "Väinö",
                raceId = RaceId.WATER_KIN,
                classId = ClassId.RUNE_SINGER,
                loadout = EquipmentLoadout(
                    armorId = "armor_light_t1"
                )
            )
        )

        fun defaultEnemySquad(): List<SavedGladiatorSlot> = listOf(
            SavedGladiatorSlot(
                name = "Kullervo",
                raceId = RaceId.NORTHBORN,
                classId = ClassId.BEAR_BERSERKER,
                loadout = EquipmentLoadout(armorId = "armor_medium_t1")
            ),
            SavedGladiatorSlot(
                name = "Hiisi Spear",
                raceId = RaceId.HIISI_BLOODED,
                classId = ClassId.SPEARWARDEN,
                loadout = EquipmentLoadout(armorId = "armor_medium_t1")
            ),
            SavedGladiatorSlot(
                name = "Pohja Priest",
                raceId = RaceId.WATER_KIN,
                classId = ClassId.BATTLE_PRIEST,
                loadout = EquipmentLoadout(armorId = "armor_light_t1")
            )
        )
    }
}

/** Local JSON persistence for Camp Treasury, Squad Loadouts, and Item Stash. */
class SaveRepository(context: Context) {

    private val saveFile = File(context.filesDir, "kalevala_camp_save.json")
    private val json = Json {
        prettyPrint = true
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    fun load(): CampSaveData {
        if (!saveFile.exists()) return CampSaveData()
        return runCatching {
            json.decodeFromString<CampSaveData>(saveFile.readText())
        }.getOrElse { CampSaveData() }
    }

    fun save(data: CampSaveData) {
        runCatching {
            saveFile.writeText(json.encodeToString(data))
        }
    }

    fun reset(): CampSaveData {
        val fresh = CampSaveData()
        save(fresh)
        return fresh
    }
}
