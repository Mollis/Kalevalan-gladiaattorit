package com.kalevalagladiators

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.kalevalagladiators.core.ai.TacticalWeGoAi
import com.kalevalagladiators.core.combat.CombatPreview
import com.kalevalagladiators.core.combat.SeededRng
import com.kalevalagladiators.core.combat.WeGoResolver
import com.kalevalagladiators.core.config.GameConfig
import com.kalevalagladiators.core.grid.GridMath
import com.kalevalagladiators.core.grid.SubCell
import com.kalevalagladiators.core.los.LoSResult
import com.kalevalagladiators.core.los.LineOfSight
import com.kalevalagladiators.core.meta.DynastyManager
import com.kalevalagladiators.core.model.AbilityCategory
import com.kalevalagladiators.core.model.AbilityId
import com.kalevalagladiators.core.model.AbilityModifierBreakdown
import com.kalevalagladiators.core.model.ArenaDefinition
import com.kalevalagladiators.core.model.BattleEvent
import com.kalevalagladiators.core.model.BattleState
import com.kalevalagladiators.core.model.BattleStatus
import com.kalevalagladiators.core.model.DefaultContentRegistry
import com.kalevalagladiators.core.model.DynastyState
import com.kalevalagladiators.core.model.EquipSlot
import com.kalevalagladiators.core.model.GladiatorFactory
import com.kalevalagladiators.core.model.GladiatorOrder
import com.kalevalagladiators.core.model.GladiatorState
import com.kalevalagladiators.core.model.RosterGladiator
import com.kalevalagladiators.core.model.TargetMode
import com.kalevalagladiators.core.model.TeamSide
import com.kalevalagladiators.core.model.TrainableStat
import com.kalevalagladiators.core.model.TurnOrders
import com.kalevalagladiators.data.SaveRepository
import com.kalevalagladiators.render.RenderSnapshot

enum class AppScreen {
    SKIRMISH_SETUP,
    ARENA_BATTLE
}

enum class CampTab(val labelEn: String) {
    LEAGUE("League"),
    ROSTER("Roster"),
    ARMORY("Armory"),
    SHOP("Shop"),
    TAVERN("Tavern"),
    LEGACIES("Legacies")
}

enum class MatchSize(val count: Int, val labelEn: String) {
    DUEL_1V1(1, "1v1 Duel"),
    CLASH_3V3(3, "3v3 Clash")
}

data class ResolutionPlayback(
    val token: Long,
    val prevState: BattleState,
    val nextState: BattleState,
    val events: List<BattleEvent>
)

data class CharacterSheetModalState(
    val gladiator: GladiatorState,
    val rosterInfo: RosterGladiator? = null
)

/**
 * Unified Dynasty & Battle Controller bridging pure Kotlin :core (WeGo engine + DynastyManager)
 * with local JSON persistence, Google Filament 3D, and Jetpack Compose Portrait UI.
 */
class BattleController(context: Context? = null) {

    private val config = GameConfig()
    private val dynastyManager = DynastyManager(config)
    private val saveRepo = context?.let { SaveRepository(it) }
    private val resolver = WeGoResolver()
    private val ai = TacticalWeGoAi()
    private var rng = SeededRng(System.currentTimeMillis())

    val arenas: List<ArenaDefinition> = DefaultContentRegistry.arenas

    var currentScreen by mutableStateOf(AppScreen.SKIRMISH_SETUP)
        private set
    var activeCampTab by mutableStateOf(CampTab.LEAGUE)
    var campToast by mutableStateOf<String?>(null)

    // Full Persistent Dynasty State (Year, 24 Cycles, Divisions 10->1->Champ, 1000g, Roster, 7-Slot Gear, Legacies)
    var dynasty by mutableStateOf(
        saveRepo?.load(dynastyManager) ?: dynastyManager.createNewDynasty(rng)
    )
        private set

    // Exhibition / Battle config
    var matchSize by mutableStateOf(MatchSize.CLASH_3V3)
    var selectedArenaIndex by mutableStateOf(0)
    var isCurrentBattleLeagueMatch by mutableStateOf(false)
        private set

    // Live Battle State
    var battleState by mutableStateOf(buildBattleStateFromDynasty(isLeague = false))
        private set
    var playerOrders by mutableStateOf<Map<String, GladiatorOrder>>(emptyMap())
        private set
    var selectedGladiatorId by mutableStateOf<String?>(null)
        private set
    /** Any inspected unit (alive enemy, fallen enemy, OR fallen ally!) */
    var inspectedUnitId by mutableStateOf<String?>(null)
        private set
    var activeBannerText by mutableStateOf<String?>(null)
        private set
    var activeBannerIsTelegraph by mutableStateOf(false)
        private set
    var battleLog by mutableStateOf<List<String>>(emptyList())
        private set
    var latestPlayback by mutableStateOf<ResolutionPlayback?>(null)
        private set
    var lastBattleGoldEarned by mutableStateOf(0)
        private set
    private var rewardPaidForCurrentBattle = false

    // Inspector Modals (Long-Press Ability & Full Character Sheet)
    var inspectedAbilityBreakdown by mutableStateOf<AbilityModifierBreakdown?>(null)
    var characterSheetModal by mutableStateOf<CharacterSheetModalState?>(null)

    private fun persist() {
        saveRepo?.save(dynasty)
    }

    // =========================================================================
    // DYNASTY CAMP ACTIONS
    // =========================================================================
    fun previewRosterStats(member: RosterGladiator): GladiatorState =
        GladiatorFactory.fromRoster(
            battleId = "preview_${member.id}",
            member = member,
            team = TeamSide.PLAYER,
            position = SubCell(0, 0),
            legacies = dynasty.legacies
        )

    fun openRosterCharacterSheet(member: RosterGladiator) {
        characterSheetModal = CharacterSheetModalState(
            gladiator = previewRosterStats(member),
            rosterInfo = member
        )
    }

    fun openBattleCharacterSheet(unitId: String) {
        val unit = battleState.gladiatorById(unitId) ?: return
        val rosterInfo = unit.rosterId?.let { rid -> dynasty.roster.firstOrNull { it.id == rid } }
        characterSheetModal = CharacterSheetModalState(gladiator = unit, rosterInfo = rosterInfo)
    }

    fun dismissCharacterSheet() {
        characterSheetModal = null
    }

    fun inspectAbilityForSelected(abilityId: AbilityId) {
        val selId = selectedGladiatorId ?: return
        val unit = battleState.gladiatorById(selId) ?: return
        val ab = DefaultContentRegistry.abilities[abilityId] ?: return
        inspectedAbilityBreakdown = resolver.inspectAbility(unit, ab, battleState.config)
    }

    fun dismissAbilityBreakdown() {
        inspectedAbilityBreakdown = null
    }

    fun advanceCalendarCycle() {
        val (next, notes) = dynastyManager.advanceCycle(dynasty, rng)
        dynasty = next
        campToast = notes.firstOrNull() ?: "Advanced 2 weeks → Year ${next.year}, Cycle ${next.cycle}/24."
        persist()
    }

    fun hireCandidate(candidateId: String) {
        val (next, msg) = dynastyManager.hireCandidate(dynasty, candidateId)
        dynasty = next
        campToast = msg
        persist()
    }

    fun releaseGladiator(gladiatorId: String) {
        val (next, msg) = dynastyManager.releaseGladiator(dynasty, gladiatorId)
        dynasty = next
        campToast = msg
        persist()
    }

    fun toggleActiveSquad(gladiatorId: String) {
        val (next, msg) = dynastyManager.toggleActiveSquad(dynasty, gladiatorId)
        dynasty = next
        campToast = msg
        persist()
    }

    fun trainGladiator(gladiatorId: String, stat: TrainableStat) {
        val (next, msg) = dynastyManager.trainGladiator(dynasty, gladiatorId, stat)
        dynasty = next
        campToast = msg
        persist()
    }

    fun buyItem(itemId: String) {
        val (next, msg) = dynastyManager.buyItem(dynasty, itemId)
        dynasty = next
        campToast = msg
        persist()
    }

    fun sellStashItem(stashIndex: Int) {
        val (next, msg) = dynastyManager.sellStashItem(dynasty, stashIndex)
        dynasty = next
        campToast = msg
        persist()
    }

    fun equipFromStash(gladiatorId: String, stashIndex: Int) {
        val (next, msg) = dynastyManager.equipFromStash(dynasty, gladiatorId, stashIndex)
        dynasty = next
        campToast = msg
        persist()
    }

    fun unequipSlot(gladiatorId: String, slot: EquipSlot) {
        val (next, msg) = dynastyManager.unequipSlot(dynasty, gladiatorId, slot)
        dynasty = next
        campToast = msg
        persist()
    }

    fun resetDynastySave() {
        dynasty = saveRepo?.reset(dynastyManager) ?: dynastyManager.createNewDynasty(SeededRng(System.currentTimeMillis()))
        campToast = "New Dynasty started in Division 10 with ${dynasty.gold} Gold!"
    }

    // =========================================================================
    // BATTLE LAUNCH & LOOP
    // =========================================================================
    fun startBattle(isLeagueMatch: Boolean) {
        val availableActive = dynasty.activeGladiators()
        if (availableActive.isEmpty()) {
            campToast = "No healthy active gladiators! Activate healthy fighters in Roster or advance cycles to heal."
            activeCampTab = CampTab.ROSTER
            return
        }

        rng = SeededRng(System.currentTimeMillis())
        isCurrentBattleLeagueMatch = isLeagueMatch
        val initial = buildBattleStateFromDynasty(isLeague = isLeagueMatch)
        battleState = initial
        playerOrders = emptyMap()
        selectedGladiatorId = initial.aliveGladiators(TeamSide.PLAYER).firstOrNull()?.id
        inspectedUnitId = null
        inspectedAbilityBreakdown = null
        characterSheetModal = null
        rewardPaidForCurrentBattle = false
        lastBattleGoldEarned = 0

        val matchLabel = if (isLeagueMatch) {
            "${dynasty.divisionLabelEn()} Match vs ${dynastyManager.nextLeagueRival(dynasty).name}"
        } else {
            "Exhibition (${initial.aliveGladiators(TeamSide.PLAYER).size}v${initial.aliveGladiators(TeamSide.ENEMY).size})"
        }
        activeBannerText = "Turn 1 • $matchLabel — Drag to move, long-press any skill for modifiers."
        activeBannerIsTelegraph = false
        battleLog = listOf("Battle begins at ${initial.arena.displayNameEn}: $matchLabel!")
        latestPlayback = null
        currentScreen = AppScreen.ARENA_BATTLE
    }

    fun returnToCamp() {
        inspectedAbilityBreakdown = null
        characterSheetModal = null
        currentScreen = AppScreen.SKIRMISH_SETUP
    }

    fun onTapAllyCard(unitId: String) {
        val u = battleState.gladiatorById(unitId) ?: return
        if (u.team == TeamSide.PLAYER) {
            if (u.isAlive) {
                selectedGladiatorId = u.id
                // Clear inspection if it was a previously inspected fallen ally
                if (inspectedUnitId == u.id) inspectedUnitId = null
            } else {
                // Fallen / knocked-out ally IS clickable to inspect negative overkill HP & injury!
                inspectedUnitId = u.id
            }
        }
    }

    fun selectGladiator(unitId: String) {
        onTapAllyCard(unitId)
    }

    fun selectAbility(abilityId: AbilityId) {
        val selId = selectedGladiatorId ?: return
        val unit = battleState.gladiatorById(selId) ?: return
        if (!unit.isAlive || unit.isKnockedDown) return
        val ab = DefaultContentRegistry.abilities[abilityId] ?: return
        if (unit.vaki < ab.vakiCost) {
            activeBannerText = "Not enough Väkijuoma for ${ab.displayNameEn} (need ${ab.vakiCost}, have ${unit.vaki})."
            activeBannerIsTelegraph = false
            return
        }

        val currentOrder = playerOrders[selId] ?: GladiatorOrder(selId)
        val enemies = battleState.aliveGladiators(TeamSide.ENEMY)
        val allies = battleState.aliveGladiators(TeamSide.PLAYER)

        val autoTargetUnitId = when (ab.targetMode) {
            TargetMode.ENEMY_UNIT -> {
                val existing = (inspectedUnitId ?: currentOrder.targetUnitId)?.let { battleState.gladiatorById(it) }
                if (existing != null && existing.isAlive && existing.team == TeamSide.ENEMY) {
                    existing.id
                } else {
                    enemies.minByOrNull { unit.position.chebyshevDistanceTo(it.position) }?.id
                }
            }
            TargetMode.ALLY_UNIT -> allies.minByOrNull { it.hp }?.id ?: unit.id
            else -> null
        }

        if (ab.targetMode == TargetMode.ENEMY_UNIT && autoTargetUnitId != null) {
            inspectedUnitId = autoTargetUnitId
        }

        val autoTargetCell = if (ab.targetMode == TargetMode.GROUND_CELL) {
            currentOrder.targetCell ?: enemies.minByOrNull { unit.position.chebyshevDistanceTo(it.position) }?.position
        } else {
            null
        }

        playerOrders = playerOrders + (selId to currentOrder.copy(
            abilityId = abilityId,
            targetUnitId = autoTargetUnitId,
            targetCell = autoTargetCell
        ))
    }

    fun onTapUnit(unitId: String) {
        val clicked = battleState.gladiatorById(unitId) ?: return

        // Tapping ANY fallen/knocked-out unit (ally or enemy!) opens their overkill & injury inspection card!
        if (!clicked.isAlive) {
            inspectedUnitId = clicked.id
            return
        }

        val selId = selectedGladiatorId
        val selected = selId?.let { battleState.gladiatorById(it) }

        if (clicked.team == TeamSide.PLAYER) {
            val selOrder = selected?.let { playerOrders[it.id] }
            val selAb = selOrder?.abilityId?.let { DefaultContentRegistry.abilities[it] }
            if (selected != null && selAb?.targetMode == TargetMode.ALLY_UNIT && clicked.id != selected.id) {
                playerOrders = playerOrders + (selected.id to selOrder.copy(targetUnitId = clicked.id))
            } else {
                selectedGladiatorId = clicked.id
            }
            return
        }

        // Alive Enemy tapped
        inspectedUnitId = clicked.id
        if (selected != null && selected.isAlive) {
            val curOrder = playerOrders[selected.id] ?: GladiatorOrder(selected.id)
            val abId = curOrder.abilityId ?: selected.abilityIds.firstOrNull { id ->
                val d = DefaultContentRegistry.abilities[id]
                d != null && d.targetMode == TargetMode.ENEMY_UNIT && selected.vaki >= d.vakiCost
            }
            val ab = abId?.let { DefaultContentRegistry.abilities[it] }
            playerOrders = playerOrders + (selected.id to curOrder.copy(
                abilityId = abId,
                targetUnitId = if (ab?.targetMode == TargetMode.GROUND_CELL) null else clicked.id,
                targetCell = if (ab?.targetMode == TargetMode.GROUND_CELL) clicked.position else curOrder.targetCell
            ))
        }
    }

    fun dismissUnitInspection() {
        inspectedUnitId = null
    }

    fun onDragMoveUpdate(unitId: String, desiredCell: SubCell) {
        val unit = battleState.gladiatorById(unitId) ?: return
        if (unit.team != TeamSide.PLAYER || !unit.isAlive || unit.isKnockedDown) return

        selectedGladiatorId = unitId
        val maxMove = unit.effectiveMoveRange()
        val path = GridMath.plotDragPath(
            start = unit.position,
            desiredTarget = desiredCell,
            maxMoveSteps = maxMove,
            footprintSize = unit.footprintSize,
            blockedSubCells = battleState.obstacleSubCells(),
            config = battleState.config
        )
        val curOrder = playerOrders[unitId] ?: GladiatorOrder(unitId)
        playerOrders = playerOrders + (unitId to curOrder.copy(movePath = path))
    }

    fun onTapGroundCell(cell: SubCell) {
        val selId = selectedGladiatorId ?: return
        val unit = battleState.gladiatorById(selId) ?: return
        if (!unit.isAlive || unit.isKnockedDown) return

        val curOrder = playerOrders[selId] ?: GladiatorOrder(selId)
        val curAb = curOrder.abilityId?.let { DefaultContentRegistry.abilities[it] }

        if (curAb?.targetMode == TargetMode.GROUND_CELL) {
            playerOrders = playerOrders + (selId to curOrder.copy(targetCell = cell))
        } else {
            onDragMoveUpdate(selId, cell)
        }
    }

    fun clearSelectedMovePath() {
        val selId = selectedGladiatorId ?: return
        val curOrder = playerOrders[selId] ?: return
        playerOrders = playerOrders + (selId to curOrder.copy(movePath = emptyList()))
    }

    fun executeWeGoTurn() {
        if (battleState.status != BattleStatus.PLANNING) return

        val prev = battleState
        val pTurn = TurnOrders(prev.turnNumber, playerOrders)
        val eTurn = ai.planTurn(prev, TeamSide.ENEMY, rng)

        val result = resolver.resolve(prev, pTurn, eTurn, rng)
        battleState = result.nextState
        playerOrders = emptyMap()

        if (result.nextState.status != BattleStatus.PLANNING && !rewardPaidForCurrentBattle) {
            rewardPaidForCurrentBattle = true
            val playerUnits = result.nextState.gladiators.filter { it.team == TeamSide.PLAYER }
            val (nextDyn, earned) = dynastyManager.recordBattleOutcome(
                state = dynasty,
                isLeagueMatch = isCurrentBattleLeagueMatch,
                playerWon = result.nextState.status == BattleStatus.PLAYER_VICTORY,
                playerBattleUnits = playerUnits,
                matchCount = playerUnits.size,
                rng = rng
            )
            dynasty = nextDyn
            lastBattleGoldEarned = earned
            persist()
        }

        val curSel = selectedGladiatorId?.let { result.nextState.gladiatorById(it) }
        if (curSel == null || !curSel.isAlive) {
            selectedGladiatorId = result.nextState.aliveGladiators(TeamSide.PLAYER).firstOrNull()?.id
        }

        val telegraph = result.events.filterIsInstance<BattleEvent.TelegraphWarning>().firstOrNull()
        val needleCrit = result.events.filterIsInstance<BattleEvent.AttackResolved>().firstOrNull { it.needleEyeBypass }
        val destroyed = result.events.filterIsInstance<BattleEvent.ObstacleDestroyed>().firstOrNull()
        val defeated = result.events.filterIsInstance<BattleEvent.UnitDefeated>().firstOrNull()
        val collision = result.events.filterIsInstance<BattleEvent.CollisionOccurred>().firstOrNull()
        val mahtisae = result.events.filterIsInstance<BattleEvent.RunolauluStarted>().firstOrNull { it.verseLevel >= 3 }

        when {
            telegraph != null -> {
                activeBannerText = telegraph.summaryEn
                activeBannerIsTelegraph = true
            }
            defeated != null -> {
                activeBannerText = defeated.summaryEn
                activeBannerIsTelegraph = false
            }
            needleCrit != null -> {
                activeBannerText = needleCrit.summaryEn
                activeBannerIsTelegraph = false
            }
            destroyed != null -> {
                activeBannerText = destroyed.summaryEn
                activeBannerIsTelegraph = false
            }
            collision != null -> {
                activeBannerText = collision.summaryEn
                activeBannerIsTelegraph = false
            }
            mahtisae != null -> {
                activeBannerText = mahtisae.summaryEn
                activeBannerIsTelegraph = true
            }
            else -> {
                activeBannerText = result.events.firstOrNull()?.summaryEn
                    ?: "Turn ${prev.turnNumber} resolved."
                activeBannerIsTelegraph = false
            }
        }

        val turnHeader = "── Turn ${prev.turnNumber} ──"
        val newEntries = listOf(turnHeader) + result.events.map { it.summaryEn }
        battleLog = (newEntries + battleLog).take(75)

        latestPlayback = ResolutionPlayback(
            token = System.nanoTime(),
            prevState = prev,
            nextState = result.nextState,
            events = result.events
        )
    }

    fun computeCurrentLoSPreview(): LoSResult? {
        val selId = selectedGladiatorId ?: return null
        val sel = battleState.gladiatorById(selId) ?: return null
        val targetId = playerOrders[selId]?.targetUnitId ?: inspectedUnitId ?: return null
        val target = battleState.gladiatorById(targetId) ?: return null
        if (!target.isAlive || target.team == sel.team) return null
        return LineOfSight.evaluate(sel.position, target.position, battleState.arena, battleState.config)
    }

    fun computeCombatPreview(): CombatPreview? {
        val selId = selectedGladiatorId ?: return null
        val sel = battleState.gladiatorById(selId) ?: return null
        val enemyId = playerOrders[selId]?.targetUnitId ?: inspectedUnitId ?: return null
        val enemy = battleState.gladiatorById(enemyId) ?: return null
        if (!enemy.isAlive || enemy.team == sel.team) return null

        val abId = playerOrders[selId]?.abilityId
            ?: sel.abilityIds.firstOrNull { DefaultContentRegistry.abilities[it]?.targetMode == TargetMode.ENEMY_UNIT }
            ?: return null
        val ab = DefaultContentRegistry.abilities[abId] ?: return null
        return resolver.previewAttack(sel, enemy, ab, battleState.arena, battleState.config)
    }

    fun buildRenderSnapshot(): RenderSnapshot {
        val selId = selectedGladiatorId
        val sel = selId?.let { battleState.gladiatorById(it) }
        val selOrder = selId?.let { playerOrders[it] }
        val selAb = selOrder?.abilityId?.let { DefaultContentRegistry.abilities[it] }
        val effectiveReach = when {
            selAb == null -> 0
            selAb.category == AbilityCategory.MELEE -> selAb.maxRangeSubCells + (sel?.weaponBonusReach ?: 0)
            else -> selAb.maxRangeSubCells
        }
        return RenderSnapshot(
            battleState = battleState,
            selectedGladiatorId = selId,
            targetedUnitId = selOrder?.targetUnitId ?: inspectedUnitId,
            targetedGroundCell = selOrder?.targetCell,
            aoeRadiusSubCells = selAb?.aoeRadiusSubCells ?: 0,
            selectedAbilityRangeSubCells = effectiveReach,
            playerOrders = playerOrders,
            activeLoS = computeCurrentLoSPreview()
        )
    }

    private fun buildBattleStateFromDynasty(isLeague: Boolean): BattleState {
        val arena = arenas[selectedArenaIndex.coerceIn(arenas.indices)]
        val arenaConfig = config.copy(
            majorGridWidth = arena.majorGridWidth,
            majorGridHeight = arena.majorGridHeight
        )
        val activeRoster = dynasty.activeGladiators().ifEmpty { dynasty.roster.take(1) }
        val count = if (isLeague) activeRoster.size.coerceIn(1, 3) else matchSize.count.coerceAtMost(activeRoster.size).coerceAtLeast(1)

        val players = (0 until count).map { i ->
            GladiatorFactory.fromRoster(
                battleId = "p_${i + 1}",
                member = activeRoster[i],
                team = TeamSide.PLAYER,
                position = arena.playerSpawns[i % arena.playerSpawns.size],
                legacies = dynasty.legacies
            )
        }
        val rivalName = if (isLeague) dynastyManager.nextLeagueRival(dynasty).name else "Challenger"
        val enemies = dynastyManager.generateDivisionOpponentSquad(
            division = dynasty.division,
            rivalName = rivalName,
            count = count,
            spawns = arena.enemySpawns,
            rng = rng
        )
        return BattleState(
            turnNumber = 1,
            arena = arena,
            gladiators = players + enemies,
            config = arenaConfig
        )
    }
}
