package com.kalevalagladiators.core.model

import com.kalevalagladiators.core.config.GameConfig
import kotlinx.serialization.Serializable

@Serializable
enum class InjurySeverity(val labelEn: String) {
    NONE("Healthy"),
    BATTLE_SCAR("Battle Scar"),
    WOUNDED("Wounded"),
    SEVERE_INJURY("Severe Injury")
}

@Serializable
enum class TrainableStat(val labelEn: String) {
    STR("Strength (STR)"),
    AGI("Agility (AGI)"),
    INT("Intellect (INT)"),
    VIT("Vitality (VIT)"),
    SPIRIT("Spirit (SPI)")
}

@Serializable
data class RosterGladiator(
    val id: String,
    val name: String,
    val raceId: RaceId,
    val classId: ClassId,
    val age: Int,
    val activeInSquad: Boolean = false,
    val trainedStr: Int = 0,
    val trainedAgi: Int = 0,
    val trainedInt: Int = 0,
    val trainedVit: Int = 0,
    val trainedSpirit: Int = 0,
    val xp: Int = 0,
    val matchesPlayed: Int = 0,
    val wins: Int = 0,
    val injurySeverity: InjurySeverity = InjurySeverity.NONE,
    val injuryCyclesRemaining: Int = 0, // 1 cycle = 2 weeks; 2 cycles = 1 month
    val loadout: EquipmentLoadout = EquipmentLoadout()
) {
    val isAvailableForArena: Boolean
        get() = injurySeverity != InjurySeverity.WOUNDED && injurySeverity != InjurySeverity.SEVERE_INJURY

    fun recoveryLabelEn(): String {
        if (injuryCyclesRemaining <= 0 || injurySeverity == InjurySeverity.NONE) return "Healthy"
        val weeks = injuryCyclesRemaining * 2
        return if (weeks >= 4) {
            val months = weeks / 4.0
            val mStr = if (weeks % 4 == 0) "${weeks / 4} mo" else "${"%.1f".format(months)} mo"
            "${injurySeverity.labelEn} ($mStr)"
        } else {
            "${injurySeverity.labelEn} (${weeks}w)"
        }
    }
}

@Serializable
data class TavernCandidate(
    val id: String,
    val name: String,
    val raceId: RaceId,
    val classId: ClassId,
    val age: Int, // 18..26
    val hireCostGold: Int,
    val starterLoadout: EquipmentLoadout = EquipmentLoadout()
)

@Serializable
enum class LegacyBonusType(val labelEn: String) {
    GUILD_HP("Guild +Max HP"),
    GUILD_ARMOR("Guild +Armor"),
    GUILD_MAGIC_PCT("Guild +Magic Dmg%"),
    GUILD_VAKI("Guild +Max Väkijuoma"),
    GUILD_CRIT_PCT("Guild +Crit%")
}

@Serializable
data class GuildLegacy(
    val id: String,
    val titleEn: String,
    val retiredName: String,
    val raceId: RaceId,
    val classId: ClassId,
    val yearEarned: Int,
    val bonusType: LegacyBonusType,
    val bonusValue: Int, // e.g. +3 HP, +1 Armor, +4% Magic, +2 Väkijuoma, +2% Crit
    val descriptionEn: String
)

@Serializable
data class LeagueTeamEntry(
    val id: String,
    val name: String,
    val isPlayer: Boolean = false,
    val wins: Int = 0,
    val losses: Int = 0,
    val points: Int = 0,
    val powerTier: Int = 1
)

@Serializable
enum class CalendarEventType(val labelEn: String) {
    LEAGUE_MATCH("League Match"),
    TRAINING_WEEK("Training & Camp"),
    HOLIDAY_REST("Festival Holiday"),
    RECRUITMENT_FAIR("Tavern Fair"),
    SEASON_FINALE("Season Awards & Aging")
}

@Serializable
data class DynastyState(
    val year: Int = 1,
    val cycle: Int = 1, // 1..24 bi-weekly cycles per year (2 cycles = 1 month)
    val division: Int = 10, // 10 -> 1, 0 = Championship League (Mestaruussarja)
    val championshipsWon: Int = 0,
    val kalevalaQualifiedNextSeason: Boolean = false,
    val gold: Int = GameConfig().startingGold, // 1000 starting gold
    val totalWins: Int = 0,
    val totalLosses: Int = 0,
    val matchPlayedThisCycle: Boolean = false,
    val trainedThisCycle: Boolean = false,
    val stashItemIds: List<String> = emptyList(),
    val roster: List<RosterGladiator> = emptyList(),
    val tavernCandidates: List<TavernCandidate> = emptyList(),
    val legacies: List<GuildLegacy> = emptyList(),
    val leagueTable: List<LeagueTeamEntry> = emptyList(),
    val chronicleLog: List<String> = emptyList()
) {
    fun divisionLabelEn(): String = if (division == 0) "Championship League" else "Division $division"

    fun monthNameEn(): String = when (((cycle - 1) / 2).coerceIn(0, 11)) {
        0 -> "January (Tammikuu)"
        1 -> "February (Helmikuu)"
        2 -> "March (Maaliskuu)"
        3 -> "April (Huhtikuu)"
        4 -> "May (Toukokuu)"
        5 -> "June (Kesäkuu)"
        6 -> "July (Heinäkuu)"
        7 -> "August (Elokuu)"
        8 -> "September (Syyskuu)"
        9 -> "October (Lokakuu)"
        10 -> "November (Marraskuu)"
        else -> "December (Joulukuu)"
    }

    fun currentCycleEvent(): CalendarEventType = when (cycle) {
        2, 4, 6, 8, 10, 13, 15, 17, 19, 21 -> CalendarEventType.LEAGUE_MATCH
        11, 12, 22, 23 -> CalendarEventType.HOLIDAY_REST
        1, 7, 14 -> CalendarEventType.RECRUITMENT_FAIR
        24 -> CalendarEventType.SEASON_FINALE
        else -> CalendarEventType.TRAINING_WEEK
    }

    fun activeGladiators(): List<RosterGladiator> =
        roster.filter { it.activeInSquad && it.isAvailableForArena }.take(3)

    fun reserveGladiators(): List<RosterGladiator> =
        roster.filter { !it.activeInSquad || !it.isAvailableForArena }

    fun sortedStandings(): List<LeagueTeamEntry> =
        leagueTable.sortedWith(compareByDescending<LeagueTeamEntry> { it.points }.thenByDescending { it.wins }.thenBy { it.losses })

    fun legacyBonusSum(type: LegacyBonusType): Int =
        legacies.filter { it.bonusType == type }.sumOf { it.bonusValue }
}
