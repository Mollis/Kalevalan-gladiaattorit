package com.kalevalagladiators.core.meta

import com.kalevalagladiators.core.combat.SeededRng
import com.kalevalagladiators.core.config.GameConfig
import com.kalevalagladiators.core.grid.SubCell
import com.kalevalagladiators.core.model.ArmorWeight
import com.kalevalagladiators.core.model.CalendarEventType
import com.kalevalagladiators.core.model.ClassId
import com.kalevalagladiators.core.model.DefaultContentRegistry
import com.kalevalagladiators.core.model.DynastyState
import com.kalevalagladiators.core.model.EquipSlot
import com.kalevalagladiators.core.model.EquipmentLoadout
import com.kalevalagladiators.core.model.GladiatorFactory
import com.kalevalagladiators.core.model.GladiatorState
import com.kalevalagladiators.core.model.GuildLegacy
import com.kalevalagladiators.core.model.InjurySeverity
import com.kalevalagladiators.core.model.ItemCatalog
import com.kalevalagladiators.core.model.LeagueTeamEntry
import com.kalevalagladiators.core.model.LegacyBonusType
import com.kalevalagladiators.core.model.RaceId
import com.kalevalagladiators.core.model.RosterGladiator
import com.kalevalagladiators.core.model.TavernCandidate
import com.kalevalagladiators.core.model.TeamSide
import com.kalevalagladiators.core.model.TrainableStat
import kotlin.math.roundToInt

/**
 * Pure Kotlin deterministic Dynasty Meta-Game manager (Milestone 3):
 *  - 24 bi-weekly cycles/year calendar
 *  - Roster (up to 3 active + 6 reserve = 9 gladiators)
 *  - Tavern recruitment (ages 18-26), Training Grounds, Injuries (no permadeath)
 *  - Aging & Honorary Retirement (ages 40-60 => 50% equipped gear gold + 1 permanent Guild Legacy)
 *  - Divisions 10 -> 1 -> Championship League with Promotion & Relegation
 */
class DynastyManager(
    private val config: GameConfig = GameConfig()
) {
    private val firstNames = listOf(
        "Ahti", "Ilmari", "Lemmi", "Väinö", "Aino", "Mielikki", "Tapio", "Jouko",
        "Kullervo", "Sampsa", "Louhi", "Annikki", "Osmo", "Kalervo", "Turo", "Ilma",
        "Tuulikki", "Otso", "Nyyrikki", "Vellamo", "Kaleva", "Pellervo", "Untamo", "Tiera"
    )

    private val rivalClubNames = listOf(
        "Pohjola Frostguard", "Hiisi Stonebreakers", "Tapio's Arrowband",
        "Ilmarinen's Anvils", "Tuonela Shadewalkers", "Karelia Bear-Claw",
        "Savo Birch-Runes", "Sampo Seekers", "Ahto Tideborn", "Viro Iron-Shields"
    )

    fun createNewDynasty(rng: SeededRng = SeededRng(System.currentTimeMillis())): DynastyState {
        val starterRoster = listOf(
            RosterGladiator(
                id = "r_1",
                name = "Ahti",
                raceId = RaceId.FORGE_DWARF,
                classId = ClassId.SHIELDBEARER,
                age = 24,
                activeInSquad = true,
                loadout = EquipmentLoadout(
                    offhandId = "off_pine_buckler",
                    chestId = "chest_heavy_t1",
                    bootsId = "boots_heavy_t1"
                )
            ),
            RosterGladiator(
                id = "r_2",
                name = "Mielikki",
                raceId = RaceId.FOREST_KIN,
                classId = ClassId.LONGBOW_MARKSMAN,
                age = 21,
                activeInSquad = true,
                loadout = EquipmentLoadout(
                    chestId = "chest_light_t1",
                    bootsId = "boots_light_t1"
                )
            ),
            RosterGladiator(
                id = "r_3",
                name = "Väinö",
                raceId = RaceId.WATER_KIN,
                classId = ClassId.RUNE_SINGER,
                age = 23,
                activeInSquad = true,
                loadout = EquipmentLoadout(
                    helmetId = "helm_light_t1",
                    chestId = "chest_light_t1"
                )
            )
        )

        val division = 10
        return DynastyState(
            year = 1,
            cycle = 1,
            division = division,
            gold = config.startingGold, // 1000 starting gold
            roster = starterRoster,
            tavernCandidates = generateTavernPool(rng, division),
            leagueTable = generateDivisionTable(division, rng),
            chronicleLog = listOf("Year 1 • Your Kalevala warband enters Division 10 with ${config.startingGold} Gold!")
        )
    }

    fun generateTavernPool(rng: SeededRng, division: Int, count: Int = 5): List<TavernCandidate> {
        val races = RaceId.entries
        val classes = ClassId.entries
        val list = ArrayList<TavernCandidate>(count)
        for (i in 0 until count) {
            val raceId = races[rng.nextInt(0, races.size)]
            val classId = classes[rng.nextInt(0, classes.size)]
            val age = rng.nextInt(18, 27) // 18..26
            val name = firstNames[rng.nextInt(0, firstNames.size)]
            val tierBonus = ((10 - division).coerceAtLeast(0)) * 20
            val cost = rng.nextInt(140, 230) + tierBonus
            list.add(
                TavernCandidate(
                    id = "tav_${System.nanoTime()}_$i",
                    name = name,
                    raceId = raceId,
                    classId = classId,
                    age = age,
                    hireCostGold = cost,
                    starterLoadout = EquipmentLoadout(chestId = "chest_light_t1")
                )
            )
        }
        return list
    }

    fun generateDivisionTable(division: Int, rng: SeededRng): List<LeagueTeamEntry> {
        val shuffled = rivalClubNames.shuffled(kotlin.random.Random(rng.nextInt(1, 999_999)))
        val rivals = shuffled.take(5).mapIndexed { idx, name ->
            LeagueTeamEntry(
                id = "ai_div${division}_$idx",
                name = name,
                isPlayer = false,
                powerTier = (11 - division).coerceIn(1, 11)
            )
        }
        val player = LeagueTeamEntry(
            id = "player_guild",
            name = "Your Warband",
            isPlayer = true,
            powerTier = (11 - division).coerceIn(1, 11)
        )
        return listOf(player) + rivals
    }

    fun nextLeagueRival(state: DynastyState): LeagueTeamEntry {
        val rivals = state.leagueTable.filter { !it.isPlayer }
        if (rivals.isEmpty()) return LeagueTeamEntry("rival_default", "Pohjola Challengers", powerTier = 1)
        return rivals[(state.cycle + state.year) % rivals.size]
    }

    /** Generates an enemy squad scaled cleanly to the current Division (10 -> 1 -> Championship). */
    fun generateDivisionOpponentSquad(
        division: Int,
        rivalName: String,
        count: Int,
        spawns: List<SubCell>,
        rng: SeededRng
    ): List<GladiatorState> {
        val classes = ClassId.entries
        val races = RaceId.entries
        // Higher divisions (smaller division number) equip higher tier armor (T1 -> T5 Mahti!)
        val gearTier = when {
            division >= 9 -> 1
            division >= 7 -> 2
            division >= 4 -> 3
            division >= 2 -> 4
            else -> 5
        }
        val statBoost = ((10 - division) / 3).coerceAtLeast(0)

        return (0 until count).map { i ->
            val clsId = classes[rng.nextInt(0, classes.size)]
            val raceId = races[rng.nextInt(0, races.size)]
            val cls = DefaultContentRegistry.classes.getValue(clsId)
            val weightTag = when (cls.role) {
                com.kalevalagladiators.core.model.ClassRole.TANK -> ArmorWeight.HEAVY
                com.kalevalagladiators.core.model.ClassRole.MELEE,
                com.kalevalagladiators.core.model.ClassRole.MELEE_SUPPORT -> ArmorWeight.MEDIUM
                else -> ArmorWeight.LIGHT
            }.name.lowercase()

            val loadout = EquipmentLoadout(
                helmetId = "helm_${weightTag}_t$gearTier",
                chestId = "chest_${weightTag}_t$gearTier",
                legsId = if (gearTier >= 2) "legs_${weightTag}_t$gearTier" else null,
                bootsId = "boots_${weightTag}_t$gearTier"
            )
            val tagName = "${rivalName.substringBefore(' ')} ${cls.displayNameEn.substringBefore(' ')}"
            GladiatorFactory.create(
                id = "e_${i + 1}",
                name = tagName,
                raceId = raceId,
                classId = clsId,
                team = TeamSide.ENEMY,
                position = spawns[i % spawns.size],
                age = rng.nextInt(20, 35),
                loadout = loadout,
                trainedStr = statBoost,
                trainedAgi = statBoost,
                trainedInt = statBoost,
                trainedVit = statBoost,
                trainedSpirit = statBoost
            )
        }
    }

    // =========================================================================
    // ROSTER, RECRUITMENT & TRAINING
    // =========================================================================
    fun hireCandidate(state: DynastyState, candidateId: String): Pair<DynastyState, String> {
        val maxRoster = config.maxActiveGladiators + config.maxReserveGladiators // 9
        if (state.roster.size >= maxRoster) {
            return state to "Roster is full (max $maxRoster gladiators: 3 active + 6 reserve)."
        }
        val cand = state.tavernCandidates.firstOrNull { it.id == candidateId }
            ?: return state to "Recruit no longer available."
        if (state.gold < cand.hireCostGold) {
            return state to "Not enough gold to hire ${cand.name} (need ${cand.hireCostGold}g)."
        }
        val canAutoActivate = state.activeGladiators().size < config.maxActiveGladiators
        val newMember = RosterGladiator(
            id = "r_${System.nanoTime()}",
            name = cand.name,
            raceId = cand.raceId,
            classId = cand.classId,
            age = cand.age,
            activeInSquad = canAutoActivate,
            loadout = cand.starterLoadout
        )
        val msg = "Recruited ${cand.name} (Age ${cand.age}) for ${cand.hireCostGold}g!"
        return state.copy(
            gold = state.gold - cand.hireCostGold,
            roster = state.roster + newMember,
            tavernCandidates = state.tavernCandidates.filter { it.id != candidateId },
            chronicleLog = (listOf("Y${state.year} C${state.cycle}: $msg") + state.chronicleLog).take(40)
        ) to msg
    }

    fun releaseGladiator(state: DynastyState, gladiatorId: String): Pair<DynastyState, String> {
        if (state.roster.size <= 1) {
            return state to "Cannot release your last remaining gladiator!"
        }
        val target = state.roster.firstOrNull { it.id == gladiatorId } ?: return state to "Gladiator not found."
        val returnedGear = target.loadout.equippedItemIds()
        val sellGold = 60
        val msg = "Released ${target.name} (+${sellGold}g severance; gear returned to Stash)."
        return state.copy(
            gold = state.gold + sellGold,
            roster = state.roster.filter { it.id != gladiatorId },
            stashItemIds = state.stashItemIds + returnedGear,
            chronicleLog = (listOf("Y${state.year} C${state.cycle}: $msg") + state.chronicleLog).take(40)
        ) to msg
    }

    fun toggleActiveSquad(state: DynastyState, gladiatorId: String): Pair<DynastyState, String> {
        val target = state.roster.firstOrNull { it.id == gladiatorId } ?: return state to "Not found."
        if (!target.activeInSquad) {
            if (!target.isAvailableForArena) {
                return state to "${target.name} is recovering from ${target.recoveryLabelEn()} and cannot enter the arena yet."
            }
            if (state.activeGladiators().size >= config.maxActiveGladiators) {
                return state to "Active squad already has ${config.maxActiveGladiators} gladiators. Bench someone first."
            }
        }
        val updated = state.roster.map {
            if (it.id == gladiatorId) it.copy(activeInSquad = !it.activeInSquad) else it
        }
        val statusMsg = if (!target.activeInSquad) "${target.name} added to Active Squad." else "${target.name} moved to Reserve."
        return state.copy(roster = updated) to statusMsg
    }

    fun trainGladiator(state: DynastyState, gladiatorId: String, stat: TrainableStat): Pair<DynastyState, String> {
        val cost = 95
        if (state.gold < cost) return state to "Training costs ${cost}g."
        val target = state.roster.firstOrNull { it.id == gladiatorId } ?: return state to "Gladiator not found."
        if (!target.isAvailableForArena) {
            return state to "${target.name} must recover before heavy training."
        }
        val updated = state.roster.map { m ->
            if (m.id != gladiatorId) m else when (stat) {
                TrainableStat.STR -> m.copy(trainedStr = m.trainedStr + 1)
                TrainableStat.AGI -> m.copy(trainedAgi = m.trainedAgi + 1)
                TrainableStat.INT -> m.copy(trainedInt = m.trainedInt + 1)
                TrainableStat.VIT -> m.copy(trainedVit = m.trainedVit + 1)
                TrainableStat.SPIRIT -> m.copy(trainedSpirit = m.trainedSpirit + 1)
            }
        }
        val msg = "${target.name} trained ${stat.labelEn} +1 (-${cost}g)!"
        return state.copy(
            gold = state.gold - cost,
            trainedThisCycle = true,
            roster = updated,
            chronicleLog = (listOf("Y${state.year} C${state.cycle}: $msg") + state.chronicleLog).take(40)
        ) to msg
    }

    // =========================================================================
    // SHOP & 7-SLOT ARMORY
    // =========================================================================
    fun buyItem(state: DynastyState, itemId: String): Pair<DynastyState, String> {
        val item = ItemCatalog.byId[itemId] ?: return state to "Item not found."
        if (state.gold < item.priceGold) {
            return state to "Not enough gold for ${item.displayNameEn} (need ${item.priceGold}g)."
        }
        return state.copy(
            gold = state.gold - item.priceGold,
            stashItemIds = state.stashItemIds + item.id
        ) to "Bought ${item.displayNameEn} (-${item.priceGold}g). Equip in Armory!"
    }

    fun sellStashItem(state: DynastyState, stashIndex: Int): Pair<DynastyState, String> {
        if (stashIndex !in state.stashItemIds.indices) return state to "Invalid item."
        val item = ItemCatalog.byId[state.stashItemIds[stashIndex]] ?: return state to "Item not found."
        val refund = (item.priceGold * config.shopSellRatio).roundToInt()
        val updated = state.stashItemIds.toMutableList().apply { removeAt(stashIndex) }
        return state.copy(gold = state.gold + refund, stashItemIds = updated) to "Sold ${item.displayNameEn} (+${refund}g)."
    }

    fun equipFromStash(state: DynastyState, gladiatorId: String, stashIndex: Int): Pair<DynastyState, String> {
        if (stashIndex !in state.stashItemIds.indices) return state to "Invalid stash index."
        val member = state.roster.firstOrNull { it.id == gladiatorId } ?: return state to "Gladiator not found."
        val item = ItemCatalog.byId[state.stashItemIds[stashIndex]] ?: return state to "Item not found."

        val prevEquipped = member.loadout.getSlot(item.slot)
        val updatedStash = state.stashItemIds.toMutableList().apply {
            removeAt(stashIndex)
            if (prevEquipped != null) add(prevEquipped)
        }
        val updatedRoster = state.roster.map {
            if (it.id == gladiatorId) it.copy(loadout = it.loadout.withSlot(item.slot, item.id)) else it
        }
        return state.copy(roster = updatedRoster, stashItemIds = updatedStash) to "${member.name} equipped ${item.displayNameEn}."
    }

    fun unequipSlot(state: DynastyState, gladiatorId: String, slot: EquipSlot): Pair<DynastyState, String> {
        val member = state.roster.firstOrNull { it.id == gladiatorId } ?: return state to "Gladiator not found."
        val removed = member.loadout.getSlot(slot) ?: return state to "Slot already empty."
        val updatedRoster = state.roster.map {
            if (it.id == gladiatorId) it.copy(loadout = it.loadout.withSlot(slot, null)) else it
        }
        return state.copy(
            roster = updatedRoster,
            stashItemIds = state.stashItemIds + removed
        ) to "Moved ${ItemCatalog.byId[removed]?.displayNameEn ?: "item"} to Stash."
    }

    // =========================================================================
    // POST-BATTLE INJURIES, LEAGUE RESULTS & 24-CYCLE CALENDAR ADVANCEMENT
    // =========================================================================
    fun recordBattleOutcome(
        state: DynastyState,
        isLeagueMatch: Boolean,
        playerWon: Boolean,
        playerBattleUnits: List<GladiatorState>,
        matchCount: Int,
        rng: SeededRng
    ): Pair<DynastyState, Int> {
        val goldReward = when {
            playerWon && isLeagueMatch -> (if (matchCount >= 3) config.winReward3v3Gold else config.winReward1v1Gold) + (10 - state.division) * 25
            playerWon -> if (matchCount >= 3) config.winReward3v3Gold else config.winReward1v1Gold
            else -> config.lossParticipationGold
        }

        val logs = ArrayList<String>()
        val battleByRosterId = playerBattleUnits.mapNotNull { u -> u.rosterId?.let { it to u } }.toMap()

        // Apply post-battle injuries & XP to participating roster gladiators!
        val updatedRoster = state.roster.map { member ->
            val bu = battleByRosterId[member.id] ?: return@map member
            val injured = !bu.isAlive && bu.battleInjurySeverity != InjurySeverity.NONE
            val newSev = if (injured) bu.battleInjurySeverity else member.injurySeverity
            val newCycles = if (injured) bu.battleInjuryCycles else member.injuryCyclesRemaining
            val benchIfWounded = newSev == InjurySeverity.WOUNDED || newSev == InjurySeverity.SEVERE_INJURY
            if (injured) {
                logs.add("Y${state.year} C${state.cycle}: ${member.name} suffered ${newSev.labelEn} (${newCycles * 2}w recovery, ${bu.hp} HP).")
            }
            member.copy(
                xp = member.xp + if (playerWon) 35 else 15,
                matchesPlayed = member.matchesPlayed + 1,
                wins = member.wins + if (playerWon) 1 else 0,
                injurySeverity = newSev,
                injuryCyclesRemaining = newCycles,
                activeInSquad = if (benchIfWounded) false else member.activeInSquad
            )
        }

        // Update league standings if this was a scheduled Division Match
        val updatedTable = if (isLeagueMatch) {
            simulateAiLeagueRound(state.leagueTable, playerWon, rng)
        } else {
            state.leagueTable
        }

        val outcomeLabel = if (playerWon) "VICTORY" else "DEFEAT"
        logs.add(0, "Y${state.year} C${state.cycle}: ${if (isLeagueMatch) state.divisionLabelEn() else "Exhibition"} $outcomeLabel (+${goldReward}g).")

        val updatedState = state.copy(
            gold = state.gold + goldReward,
            totalWins = state.totalWins + if (playerWon) 1 else 0,
            totalLosses = state.totalLosses + if (!playerWon) 1 else 0,
            matchPlayedThisCycle = state.matchPlayedThisCycle || isLeagueMatch,
            roster = updatedRoster,
            leagueTable = updatedTable,
            chronicleLog = (logs + state.chronicleLog).take(50)
        )
        return updatedState to goldReward
    }

    /**
     * Advances the calendar by 1 bi-weekly cycle (2 weeks):
     *  - Recovers injuries by 1 cycle
     *  - Simulates missed league match if player skipped a match cycle
     *  - Refreshes Tavern candidates on Recruitment Fairs / periodically
     *  - At Cycle 24 -> Year+1 Cycle 1: Ages everyone +1 year, handles Honorary Retirement
     *    (50% gear gold + 1 permanent GuildLegacy), and evaluates Division Promotion / Relegation!
     */
    fun advanceCycle(state: DynastyState, rng: SeededRng): Pair<DynastyState, List<String>> {
        val notes = ArrayList<String>()
        var table = state.leagueTable

        // If player skipped a scheduled League Match cycle without playing, forfeit that fixture
        if (state.currentCycleEvent() == CalendarEventType.LEAGUE_MATCH && !state.matchPlayedThisCycle) {
            table = simulateAiLeagueRound(table, playerWon = false, rng = rng)
            notes.add("Forfeited Cycle ${state.cycle} League Match.")
        }

        // Heal injuries by 1 bi-weekly cycle (2 weeks)
        var roster = state.roster.map { m ->
            if (m.injuryCyclesRemaining > 1) {
                m.copy(injuryCyclesRemaining = m.injuryCyclesRemaining - 1)
            } else if (m.injuryCyclesRemaining == 1) {
                notes.add("${m.name} has fully recovered from ${m.injurySeverity.labelEn}!")
                m.copy(injurySeverity = InjurySeverity.NONE, injuryCyclesRemaining = 0)
            } else {
                m
            }
        }

        var gold = state.gold
        var year = state.year
        var nextCycle = state.cycle + 1
        var division = state.division
        var championshipsWon = state.championshipsWon
        var kalevalaQualified = state.kalevalaQualifiedNextSeason
        var legacies = state.legacies

        // END OF YEAR (Cycle 24 -> New Year Cycle 1!)
        if (nextCycle > config.biWeeklyCyclesPerYear) {
            nextCycle = 1
            year += 1
            notes.add("═══ NEW YEAR $year BEGINS! ═══")

            // 1. Evaluate End-of-Season Division Promotion & Relegation!
            val sorted = table.sortedWith(compareByDescending<LeagueTeamEntry> { it.points }.thenByDescending { it.wins })
            val playerRank = sorted.indexOfFirst { it.isPlayer } + 1 // 1..6
            when {
                division == 0 && playerRank == 1 -> {
                    championshipsWon += 1
                    kalevalaQualified = true
                    gold += 600
                    notes.add("CHAMPIONS OF KALEVALA! Won Championship League (+600g) & qualified for Kalevala Special Tournaments!")
                }
                division > 0 && playerRank in 1..2 -> {
                    division = (division - 1).coerceAtLeast(0)
                    gold += 350
                    val nextDivName = if (division == 0) "Championship League" else "Division $division"
                    notes.add("PROMOTED! Finished #$playerRank → Rising to $nextDivName (+350g)!")
                }
                division < 10 && playerRank >= sorted.size - 1 -> {
                    division = (division + 1).coerceAtMost(10)
                    notes.add("RELEGATED! Finished #$playerRank → Dropped to Division $division.")
                }
                else -> {
                    notes.add("Season complete: finished #$playerRank in ${state.divisionLabelEn()}.")
                }
            }
            table = generateDivisionTable(division, rng)

            // 2. Age every gladiator +1 year & process Honorary Retirements (40..60 by race!)
            val remaining = ArrayList<RosterGladiator>()
            val newLegacies = ArrayList<GuildLegacy>(legacies)

            for (m in roster) {
                val aged = m.copy(age = m.age + 1)
                val race = DefaultContentRegistry.races.getValue(aged.raceId)
                if (aged.age >= race.retirementAge) {
                    val gearGold = (aged.loadout.totalGearGoldValue() * config.retirementGearGoldRatio).roundToInt().coerceAtLeast(50)
                    gold += gearGold
                    val legacy = createLegacyForRetiree(aged, year, rng)
                    newLegacies.add(legacy)
                    notes.add("RETIREMENT: ${aged.name} (${race.displayNameEn}, age ${aged.age}) retires! Left +${gearGold}g & Legacy '${legacy.titleEn}' (${legacy.descriptionEn}).")
                } else {
                    remaining.add(aged)
                }
            }

            // Safety net: if ALL gladiators retired simultaneously, a young volunteer joins free so dynasty never soft-locks!
            if (remaining.isEmpty()) {
                val rookie = RosterGladiator(
                    id = "r_heir_${System.nanoTime()}",
                    name = firstNames[rng.nextInt(0, firstNames.size)],
                    raceId = RaceId.KALEVA_HUMAN,
                    classId = ClassId.SHIELDBEARER,
                    age = 19,
                    activeInSquad = true,
                    loadout = EquipmentLoadout(chestId = "chest_medium_t1")
                )
                remaining.add(rookie)
                notes.add("Young volunteer ${rookie.name} (Age 19) steps forward to keep the guild banner alive!")
            }

            roster = remaining
            legacies = newLegacies
        }

        // Refresh Tavern pool on recruitment fairs or every 3 cycles
        val nextTavern = if (nextCycle == 1 || nextCycle % 3 == 0) {
            generateTavernPool(rng, division)
        } else {
            state.tavernCandidates
        }

        val logPrefix = notes.map { "Y$year C$nextCycle: $it" }
        val nextState = state.copy(
            year = year,
            cycle = nextCycle,
            division = division,
            championshipsWon = championshipsWon,
            kalevalaQualifiedNextSeason = kalevalaQualified,
            gold = gold,
            matchPlayedThisCycle = false,
            trainedThisCycle = false,
            roster = roster,
            tavernCandidates = nextTavern,
            legacies = legacies,
            leagueTable = table,
            chronicleLog = (logPrefix + state.chronicleLog).take(60)
        )
        return nextState to notes
    }

    private fun simulateAiLeagueRound(
        table: List<LeagueTeamEntry>,
        playerWon: Boolean,
        rng: SeededRng
    ): List<LeagueTeamEntry> {
        return table.map { team ->
            if (team.isPlayer) {
                if (playerWon) team.copy(wins = team.wins + 1, points = team.points + 3)
                else team.copy(losses = team.losses + 1)
            } else {
                val aiWin = rng.chance(0.50f)
                if (aiWin) team.copy(wins = team.wins + 1, points = team.points + 3)
                else team.copy(losses = team.losses + 1)
            }
        }
    }

    private fun createLegacyForRetiree(member: RosterGladiator, year: Int, rng: SeededRng): GuildLegacy {
        val cls = DefaultContentRegistry.classes.getValue(member.classId)
        val (bonusType, bonusVal, title) = when (cls.role) {
            com.kalevalagladiators.core.model.ClassRole.TANK ->
                Triple(LegacyBonusType.GUILD_ARMOR, 1, "${member.name}'s Iron Wall")
            com.kalevalagladiators.core.model.ClassRole.SPELLCASTER,
            com.kalevalagladiators.core.model.ClassRole.HEALER ->
                Triple(LegacyBonusType.GUILD_MAGIC_PCT, 4, "${member.name}'s Eternal Verse")
            com.kalevalagladiators.core.model.ClassRole.RANGED,
            com.kalevalagladiators.core.model.ClassRole.RANGED_SUPPORT ->
                Triple(LegacyBonusType.GUILD_CRIT_PCT, 2, "${member.name}'s Keen Eye")
            else -> {
                if (rng.chance(0.5f)) Triple(LegacyBonusType.GUILD_HP, 4, "${member.name}'s Bear Vigor")
                else Triple(LegacyBonusType.GUILD_VAKI, 2, "${member.name}'s Spirit Flask")
            }
        }
        val desc = when (bonusType) {
            LegacyBonusType.GUILD_HP -> "+$bonusVal Max HP to all guild gladiators"
            LegacyBonusType.GUILD_ARMOR -> "+$bonusVal Armor to all guild gladiators"
            LegacyBonusType.GUILD_MAGIC_PCT -> "+$bonusVal% Magic Damage to all guild gladiators"
            LegacyBonusType.GUILD_VAKI -> "+$bonusVal Max Väkijuoma to all guild gladiators"
            LegacyBonusType.GUILD_CRIT_PCT -> "+$bonusVal% Crit Chance to all guild gladiators"
        }
        return GuildLegacy(
            id = "leg_${System.nanoTime()}",
            titleEn = title,
            retiredName = member.name,
            raceId = member.raceId,
            classId = member.classId,
            yearEarned = year,
            bonusType = bonusType,
            bonusValue = bonusVal,
            descriptionEn = desc
        )
    }
}
