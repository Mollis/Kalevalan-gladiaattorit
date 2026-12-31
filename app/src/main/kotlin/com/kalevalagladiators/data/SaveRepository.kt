package com.kalevalagladiators.data

import android.content.Context
import com.kalevalagladiators.core.combat.SeededRng
import com.kalevalagladiators.core.meta.DynastyManager
import com.kalevalagladiators.core.model.DynastyState
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File

/** Local JSON persistence for the full Milestone 3 Dynasty (Calendar, Divisions, Roster, 7-Slot Gear, Legacies). */
class SaveRepository(context: Context) {

    private val saveFile = File(context.filesDir, "kalevala_dynasty_save.json")
    private val json = Json {
        prettyPrint = true
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    fun load(manager: DynastyManager): DynastyState {
        if (!saveFile.exists()) return manager.createNewDynasty(SeededRng(System.currentTimeMillis()))
        return runCatching {
            val loaded = json.decodeFromString<DynastyState>(saveFile.readText())
            if (loaded.roster.isEmpty() || loaded.leagueTable.isEmpty()) {
                manager.createNewDynasty(SeededRng(System.currentTimeMillis()))
            } else {
                loaded
            }
        }.getOrElse {
            manager.createNewDynasty(SeededRng(System.currentTimeMillis()))
        }
    }

    fun save(state: DynastyState) {
        runCatching {
            saveFile.writeText(json.encodeToString(state))
        }
    }

    fun reset(manager: DynastyManager): DynastyState {
        val fresh = manager.createNewDynasty(SeededRng(System.currentTimeMillis()))
        save(fresh)
        return fresh
    }
}
