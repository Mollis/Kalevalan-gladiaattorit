package com.kalevalagladiators

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.kalevalagladiators.core.ai.TacticalWeGoAi
import com.kalevalagladiators.core.combat.SeededRng
import com.kalevalagladiators.core.combat.WeGoResolver
import com.kalevalagladiators.core.grid.GridMath
import com.kalevalagladiators.core.grid.SubCell
import com.kalevalagladiators.core.los.LoSResult
import com.kalevalagladiators.core.los.LineOfSight
import com.kalevalagladiators.core.model.AbilityDefinition
import com.kalevalagladiators.core.model.AbilityId
import com.kalevalagladiators.core.model.ArenaDefinition
import com.kalevalagladiators.core.model.BattleEvent
import com.kalevalagladiators.core.model.BattleState
import com.kalevalagladiators.core.model.BattleStatus
import com.kalevalagladiators.core.model.ClassId
import com.kalevalagladiators.core.model.DefaultContentRegistry
import com.kalevalagladiators.core.model.GladiatorFactory
import com.kalevalagladiators.core.model.GladiatorOrder
import com.kalevalagladiators.core.model.RaceId
import com.kalevalagladiators.core.model.TargetMode
import com.kalevalagladiators.core.model.TeamSide
import com.kalevalagladiators.core.model.TurnOrders
import com.kalevalagladiators.render.RenderSnapshot

enum class AppScreen {
    SKIRMISH_SETUP,
    ARENA_BATTLE
}

enum class MatchSize(val count: Int, val labelEn: String) {
    DUEL_1V1(1, "1v1 Duel"),
    CLASH_3V3(3, "3v3 Clash")
}

data class SquadSlotConfig(
    val name: String,
    val raceId: RaceId,
    val classId: ClassId
)

data class ResolutionPlayback(
    val token: Long,
    val prevState: BattleState,
    val nextState: BattleState,
    val events: List<BattleEvent>
)

/**
 * UI & game-loop state holder bridging the pure Kotlin :core engine with
 * Google Filament 3D and Jetpack Compose Portrait UI.
 */
class BattleController {

    private val resolver = WeGoResolver()
    private val ai = TacticalWeGoAi()
    private var rng = SeededRng(System.currentTimeMillis())

    var currentScreen by mutableStateOf(AppScreen.SKIRMISH_SETUP)
        private set

    // Skirmish setup options (easily customizable for playtesting all 12 classes & 6 races!)
    var matchSize by mutableStateOf(MatchSize.CLASH_3V3)
    var selectedArenaIndex by mutableStateOf(0)
    var playerSquad by mutableStateOf(
        listOf(
            SquadSlotConfig("Ahti", RaceId.FORGE_DWARF, ClassId.SHIELDBEARER),
            SquadSlotConfig("Mielikki", RaceId.FOREST_KIN, ClassId.LONGBOW_MARKSMAN),
            SquadSlotConfig("Väinö", RaceId.WATER_KIN, ClassId.RUNE_SINGER)
        )
    )
    var enemySquad by mutableStateOf(
        listOf(
            SquadSlotConfig("Kullervo", RaceId.NORTHBORN, ClassId.BEAR_BERSERKER),
            SquadSlotConfig("Hiisi Spear", RaceId.HIISI_BLOODED, ClassId.SPEARWARDEN),
            SquadSlotConfig("Pohja Priest", RaceId.WATER_KIN, ClassId.BATTLE_PRIEST)
        )
    )

    // Live Battle State
    var battleState by mutableStateOf(createInitialBattleState())
        private set
    var playerOrders by mutableStateOf<Map<String, GladiatorOrder>>(emptyMap())
        private set
    var selectedGladiatorId by mutableStateOf<String?>(null)
        private set
    var activeBannerText by mutableStateOf<String?>(null)
        private set
    var activeBannerIsTelegraph by mutableStateOf(false)
        private set
    var battleLog by mutableStateOf<List<String>>(emptyList())
        private set
    var latestPlayback by mutableStateOf<ResolutionPlayback?>(null)
        private set

    val arenas: List<ArenaDefinition> = DefaultContentRegistry.arenas

    fun updatePlayerSlot(index: Int, raceId: RaceId? = null, classId: ClassId? = null) {
        val list = playerSquad.toMutableList()
        if (index !in list.indices) return
        val cur = list[index]
        list[index] = cur.copy(
            raceId = raceId ?: cur.raceId,
            classId = classId ?: cur.classId
        )
        playerSquad = list
    }

    fun updateEnemySlot(index: Int, raceId: RaceId? = null, classId: ClassId? = null) {
        val list = enemySquad.toMutableList()
        if (index !in list.indices) return
        val cur = list[index]
        list[index] = cur.copy(
            raceId = raceId ?: cur.raceId,
            classId = classId ?: cur.classId
        )
        enemySquad = list
    }

    fun startSkirmish() {
        rng = SeededRng(System.currentTimeMillis())
        val initial = createInitialBattleState()
        battleState = initial
        playerOrders = emptyMap()
        selectedGladiatorId = initial.aliveGladiators(TeamSide.PLAYER).firstOrNull()?.id
        activeBannerText = "Turn 1 — Drag your gladiator to plot movement, pick an action, then tap READY."
        activeBannerIsTelegraph = false
        battleLog = listOf("Battle begins at ${initial.arena.displayNameEn} (${matchSize.labelEn})!")
        latestPlayback = null
        currentScreen = AppScreen.ARENA_BATTLE
    }

    fun returnToSetup() {
        currentScreen = AppScreen.SKIRMISH_SETUP
    }

    fun selectGladiator(unitId: String) {
        val u = battleState.gladiatorById(unitId) ?: return
        if (u.team == TeamSide.PLAYER && u.isAlive) {
            selectedGladiatorId = u.id
        }
    }

    fun selectAbility(abilityId: AbilityId) {
        val selId = selectedGladiatorId ?: return
        val unit = battleState.gladiatorById(selId) ?: return
        if (!unit.isAlive || unit.isKnockedDown) return
        val ab = DefaultContentRegistry.abilities[abilityId] ?: return
        if (unit.vaki < ab.vakiCost) {
            activeBannerText = "Not enough Väki for ${ab.displayNameEn} (need ${ab.vakiCost}, have ${unit.vaki})."
            activeBannerIsTelegraph = false
            return
        }

        val currentOrder = playerOrders[selId] ?: GladiatorOrder(selId)
        val enemies = battleState.aliveGladiators(TeamSide.ENEMY)
        val allies = battleState.aliveGladiators(TeamSide.PLAYER)

        val autoTargetUnitId = when (ab.targetMode) {
            TargetMode.ENEMY_UNIT -> {
                val existing = currentOrder.targetUnitId?.let { battleState.gladiatorById(it) }
                if (existing != null && existing.isAlive && existing.team == TeamSide.ENEMY) {
                    existing.id
                } else {
                    enemies.minByOrNull { unit.position.chebyshevDistanceTo(it.position) }?.id
                }
            }
            TargetMode.ALLY_UNIT -> {
                allies.minByOrNull { it.hp }?.id ?: unit.id
            }
            else -> null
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
        val selId = selectedGladiatorId
        val selected = selId?.let { battleState.gladiatorById(it) }

        if (clicked.team == TeamSide.PLAYER && clicked.isAlive) {
            // If selected ability targets an ally, set ally target; otherwise switch selection!
            val selOrder = selected?.let { playerOrders[it.id] }
            val selAb = selOrder?.abilityId?.let { DefaultContentRegistry.abilities[it] }
            if (selected != null && selAb?.targetMode == TargetMode.ALLY_UNIT && clicked.id != selected.id) {
                playerOrders = playerOrders + (selected.id to selOrder.copy(targetUnitId = clicked.id))
            } else {
                selectedGladiatorId = clicked.id
            }
            return
        }

        if (clicked.team == TeamSide.ENEMY && clicked.isAlive && selected != null) {
            val curOrder = playerOrders[selected.id] ?: GladiatorOrder(selected.id)
            // Ensure an offensive ability is chosen if none selected yet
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
            // Convenience: tapping empty floor also plots a quick move path there!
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

        // Keep selection on an alive player unit
        val curSel = selectedGladiatorId?.let { result.nextState.gladiatorById(it) }
        if (curSel == null || !curSel.isAlive) {
            selectedGladiatorId = result.nextState.aliveGladiators(TeamSide.PLAYER).firstOrNull()?.id
        }

        // Highlight INT Telegraph Warning, Needle-Eye Crit, Collision Trip, or Mahtisäe in top banner!
        val telegraph = result.events.filterIsInstance<BattleEvent.TelegraphWarning>().firstOrNull()
        val needleCrit = result.events.filterIsInstance<BattleEvent.AttackResolved>().firstOrNull { it.needleEyeBypass }
        val collision = result.events.filterIsInstance<BattleEvent.CollisionOccurred>().firstOrNull()
        val mahtisae = result.events.filterIsInstance<BattleEvent.RunolauluStarted>().firstOrNull { it.verseLevel >= 3 }

        when {
            telegraph != null -> {
                activeBannerText = "${telegraph.summaryEn}"
                activeBannerIsTelegraph = true
            }
            needleCrit != null -> {
                activeBannerText = needleCrit.summaryEn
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
        battleLog = (newEntries + battleLog).take(60)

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
        val order = playerOrders[selId] ?: return null
        val targetId = order.targetUnitId ?: return null
        val target = battleState.gladiatorById(targetId) ?: return null
        if (!target.isAlive || target.team == sel.team) return null
        return LineOfSight.evaluate(sel.position, target.position, battleState.arena, battleState.config)
    }

    fun selectedAbilityDefinition(): AbilityDefinition? {
        val selId = selectedGladiatorId ?: return null
        val abId = playerOrders[selId]?.abilityId ?: return null
        return DefaultContentRegistry.abilities[abId]
    }

    fun buildRenderSnapshot(): RenderSnapshot {
        val selId = selectedGladiatorId
        val selOrder = selId?.let { playerOrders[it] }
        val selAb = selOrder?.abilityId?.let { DefaultContentRegistry.abilities[it] }
        return RenderSnapshot(
            battleState = battleState,
            selectedGladiatorId = selId,
            targetedUnitId = selOrder?.targetUnitId,
            targetedGroundCell = selOrder?.targetCell,
            aoeRadiusSubCells = selAb?.aoeRadiusSubCells ?: 0,
            playerOrders = playerOrders,
            activeLoS = computeCurrentLoSPreview()
        )
    }

    private fun createInitialBattleState(): BattleState {
        val arena = arenas[selectedArenaIndex.coerceIn(arenas.indices)]
        val count = matchSize.count

        val players = (0 until count).map { i ->
            val slot = playerSquad[i]
            GladiatorFactory.create(
                id = "p_${i + 1}",
                name = slot.name,
                raceId = slot.raceId,
                classId = slot.classId,
                team = TeamSide.PLAYER,
                position = arena.playerSpawns[i]
            )
        }
        val enemies = (0 until count).map { i ->
            val slot = enemySquad[i]
            GladiatorFactory.create(
                id = "e_${i + 1}",
                name = slot.name,
                raceId = slot.raceId,
                classId = slot.classId,
                team = TeamSide.ENEMY,
                position = arena.enemySpawns[i]
            )
        }
        return BattleState(
            turnNumber = 1,
            arena = arena,
            gladiators = players + enemies
        )
    }
}
