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
import com.kalevalagladiators.core.model.AbilityCategory
import com.kalevalagladiators.core.model.AbilityDefinition
import com.kalevalagladiators.core.model.AbilityId
import com.kalevalagladiators.core.model.ArenaDefinition
import com.kalevalagladiators.core.model.BattleEvent
import com.kalevalagladiators.core.model.BattleState
import com.kalevalagladiators.core.model.BattleStatus
import com.kalevalagladiators.core.model.ClassId
import com.kalevalagladiators.core.model.DefaultContentRegistry
import com.kalevalagladiators.core.model.EquipSlot
import com.kalevalagladiators.core.model.EquipmentLoadout
import com.kalevalagladiators.core.model.GladiatorFactory
import com.kalevalagladiators.core.model.GladiatorOrder
import com.kalevalagladiators.core.model.GladiatorState
import com.kalevalagladiators.core.model.ItemCatalog
import com.kalevalagladiators.core.model.RaceId
import com.kalevalagladiators.core.model.TargetMode
import com.kalevalagladiators.core.model.TeamSide
import com.kalevalagladiators.core.model.TurnOrders
import com.kalevalagladiators.data.CampSaveData
import com.kalevalagladiators.data.SaveRepository
import com.kalevalagladiators.data.SavedGladiatorSlot
import com.kalevalagladiators.render.RenderSnapshot
import kotlin.math.roundToInt

enum class AppScreen {
    SKIRMISH_SETUP,
    ARENA_BATTLE
}

enum class CampTab(val labelEn: String) {
    ARENA("Arena"),
    ARMORY("Armory"),
    SHOP("Shop")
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

/**
 * UI & game-loop state holder bridging the pure Kotlin :core engine with
 * local Camp persistence, Shop/Armory, Google Filament 3D, and Jetpack Compose Portrait UI.
 */
class BattleController(context: Context? = null) {

    private val saveRepo = context?.let { SaveRepository(it) }
    private val config = GameConfig()
    private val resolver = WeGoResolver()
    private val ai = TacticalWeGoAi()
    private var rng = SeededRng(System.currentTimeMillis())

    val arenas: List<ArenaDefinition> = DefaultContentRegistry.arenas

    var currentScreen by mutableStateOf(AppScreen.SKIRMISH_SETUP)
        private set
    var activeCampTab by mutableStateOf(CampTab.ARENA)
    var shopToast by mutableStateOf<String?>(null)

    // Persistent Camp Economy, Stash & Squads
    private val initialSave: CampSaveData = saveRepo?.load() ?: CampSaveData()
    var gold by mutableStateOf(initialSave.gold)
        private set
    var wins by mutableStateOf(initialSave.wins)
        private set
    var losses by mutableStateOf(initialSave.losses)
        private set
    var stashItemIds by mutableStateOf(initialSave.stashItemIds)
        private set
    var playerSquad by mutableStateOf(initialSave.playerSquad)
        private set
    var enemySquad by mutableStateOf(initialSave.enemySquad)
        private set

    // Skirmish setup options
    var matchSize by mutableStateOf(MatchSize.CLASH_3V3)
    var selectedArenaIndex by mutableStateOf(0)

    // Live Battle State
    var battleState by mutableStateOf(createInitialBattleState())
        private set
    var playerOrders by mutableStateOf<Map<String, GladiatorOrder>>(emptyMap())
        private set
    var selectedGladiatorId by mutableStateOf<String?>(null)
        private set
    var inspectedEnemyId by mutableStateOf<String?>(null)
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

    // =========================================================================
    // CAMP, ARMORY & SHOP ACTIONS
    // =========================================================================
    private fun persistCamp() {
        saveRepo?.save(
            CampSaveData(
                gold = gold,
                wins = wins,
                losses = losses,
                stashItemIds = stashItemIds,
                playerSquad = playerSquad,
                enemySquad = enemySquad
            )
        )
    }

    fun updatePlayerSlot(index: Int, raceId: RaceId? = null, classId: ClassId? = null) {
        val list = playerSquad.toMutableList()
        if (index !in list.indices) return
        val cur = list[index]
        list[index] = cur.copy(
            raceId = raceId ?: cur.raceId,
            classId = classId ?: cur.classId
        )
        playerSquad = list
        persistCamp()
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
        persistCamp()
    }

    fun previewGladiatorStats(slot: SavedGladiatorSlot): GladiatorState =
        GladiatorFactory.create(
            id = "preview",
            name = slot.name,
            raceId = slot.raceId,
            classId = slot.classId,
            team = TeamSide.PLAYER,
            position = SubCell(0, 0),
            loadout = slot.loadout
        )

    fun buyItem(itemId: String): Boolean {
        val item = ItemCatalog.byId[itemId] ?: return false
        if (gold < item.priceGold) {
            shopToast = "Not enough gold for ${item.displayNameEn} (need ${item.priceGold}g)."
            return false
        }
        gold -= item.priceGold
        stashItemIds = stashItemIds + item.id
        shopToast = "Bought ${item.displayNameEn} for ${item.priceGold}g! Equip it in Armory."
        persistCamp()
        return true
    }

    fun sellStashItem(stashIndex: Int) {
        if (stashIndex !in stashItemIds.indices) return
        val itemId = stashItemIds[stashIndex]
        val item = ItemCatalog.byId[itemId] ?: return
        val refund = (item.priceGold * config.shopSellRatio).roundToInt()
        val updated = stashItemIds.toMutableList()
        updated.removeAt(stashIndex)
        stashItemIds = updated
        gold += refund
        shopToast = "Sold ${item.displayNameEn} for +${refund}g."
        persistCamp()
    }

    fun equipFromStash(squadIndex: Int, stashIndex: Int) {
        if (squadIndex !in playerSquad.indices || stashIndex !in stashItemIds.indices) return
        val itemId = stashItemIds[stashIndex]
        val item = ItemCatalog.byId[itemId] ?: return

        val squadList = playerSquad.toMutableList()
        val gladiator = squadList[squadIndex]
        val previouslyEquipped = gladiator.loadout.getSlot(item.slot)

        val updatedStash = stashItemIds.toMutableList()
        updatedStash.removeAt(stashIndex)
        if (previouslyEquipped != null) {
            updatedStash.add(previouslyEquipped)
        }

        squadList[squadIndex] = gladiator.copy(loadout = gladiator.loadout.withSlot(item.slot, item.id))
        playerSquad = squadList
        stashItemIds = updatedStash
        shopToast = "${gladiator.name} equipped ${item.displayNameEn}."
        persistCamp()
    }

    fun unequipSlot(squadIndex: Int, slot: EquipSlot) {
        if (squadIndex !in playerSquad.indices) return
        val squadList = playerSquad.toMutableList()
        val gladiator = squadList[squadIndex]
        val removedId = gladiator.loadout.getSlot(slot) ?: return
        squadList[squadIndex] = gladiator.copy(loadout = gladiator.loadout.withSlot(slot, null))
        playerSquad = squadList
        stashItemIds = stashItemIds + removedId
        shopToast = "Moved ${ItemCatalog.byId[removedId]?.displayNameEn ?: "item"} to Stash."
        persistCamp()
    }

    fun resetCampSave() {
        val fresh = saveRepo?.reset() ?: CampSaveData()
        gold = fresh.gold
        wins = fresh.wins
        losses = fresh.losses
        stashItemIds = fresh.stashItemIds
        playerSquad = fresh.playerSquad
        enemySquad = fresh.enemySquad
        shopToast = "Camp reset to ${fresh.gold} Gold."
    }

    // =========================================================================
    // ARENA BATTLE LOOP
    // =========================================================================
    fun startSkirmish() {
        rng = SeededRng(System.currentTimeMillis())
        val initial = createInitialBattleState()
        battleState = initial
        playerOrders = emptyMap()
        selectedGladiatorId = initial.aliveGladiators(TeamSide.PLAYER).firstOrNull()?.id
        inspectedEnemyId = null
        rewardPaidForCurrentBattle = false
        lastBattleGoldEarned = 0
        activeBannerText = "Turn 1 (${initial.arena.majorGridWidth}×${initial.arena.majorGridHeight}) — Drag to move, pick an action, tap READY."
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
                val existing = (inspectedEnemyId ?: currentOrder.targetUnitId)?.let { battleState.gladiatorById(it) }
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

        if (ab.targetMode == TargetMode.ENEMY_UNIT && autoTargetUnitId != null) {
            inspectedEnemyId = autoTargetUnitId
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
            val selOrder = selected?.let { playerOrders[it.id] }
            val selAb = selOrder?.abilityId?.let { DefaultContentRegistry.abilities[it] }
            if (selected != null && selAb?.targetMode == TargetMode.ALLY_UNIT && clicked.id != selected.id) {
                playerOrders = playerOrders + (selected.id to selOrder.copy(targetUnitId = clicked.id))
            } else {
                selectedGladiatorId = clicked.id
            }
            return
        }

        if (clicked.team == TeamSide.ENEMY && clicked.isAlive) {
            inspectedEnemyId = clicked.id
            if (selected != null) {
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
    }

    fun dismissEnemyInspection() {
        inspectedEnemyId = null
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

        // Award Gold & update W/L record once battle finishes
        if (result.nextState.status != BattleStatus.PLANNING && !rewardPaidForCurrentBattle) {
            rewardPaidForCurrentBattle = true
            val earned = when (result.nextState.status) {
                BattleStatus.PLAYER_VICTORY -> {
                    wins++
                    if (matchSize == MatchSize.CLASH_3V3) config.winReward3v3Gold else config.winReward1v1Gold
                }
                BattleStatus.ENEMY_VICTORY -> {
                    losses++
                    config.lossParticipationGold
                }
                else -> config.lossParticipationGold
            }
            lastBattleGoldEarned = earned
            gold += earned
            persistCamp()
        }

        val curSel = selectedGladiatorId?.let { result.nextState.gladiatorById(it) }
        if (curSel == null || !curSel.isAlive) {
            selectedGladiatorId = result.nextState.aliveGladiators(TeamSide.PLAYER).firstOrNull()?.id
        }
        val curEnemy = inspectedEnemyId?.let { result.nextState.gladiatorById(it) }
        if (curEnemy == null || !curEnemy.isAlive) {
            inspectedEnemyId = null
        }

        val telegraph = result.events.filterIsInstance<BattleEvent.TelegraphWarning>().firstOrNull()
        val needleCrit = result.events.filterIsInstance<BattleEvent.AttackResolved>().firstOrNull { it.needleEyeBypass }
        val destroyed = result.events.filterIsInstance<BattleEvent.ObstacleDestroyed>().firstOrNull()
        val collision = result.events.filterIsInstance<BattleEvent.CollisionOccurred>().firstOrNull()
        val mahtisae = result.events.filterIsInstance<BattleEvent.RunolauluStarted>().firstOrNull { it.verseLevel >= 3 }

        when {
            telegraph != null -> {
                activeBannerText = telegraph.summaryEn
                activeBannerIsTelegraph = true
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
        val targetId = playerOrders[selId]?.targetUnitId ?: inspectedEnemyId ?: return null
        val target = battleState.gladiatorById(targetId) ?: return null
        if (!target.isAlive || target.team == sel.team) return null
        return LineOfSight.evaluate(sel.position, target.position, battleState.arena, battleState.config)
    }

    fun computeCombatPreview(): CombatPreview? {
        val selId = selectedGladiatorId ?: return null
        val sel = battleState.gladiatorById(selId) ?: return null
        val enemyId = playerOrders[selId]?.targetUnitId ?: inspectedEnemyId ?: return null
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
            targetedUnitId = selOrder?.targetUnitId ?: inspectedEnemyId,
            targetedGroundCell = selOrder?.targetCell,
            aoeRadiusSubCells = selAb?.aoeRadiusSubCells ?: 0,
            selectedAbilityRangeSubCells = effectiveReach,
            playerOrders = playerOrders,
            activeLoS = computeCurrentLoSPreview()
        )
    }

    private fun createInitialBattleState(): BattleState {
        val arena = arenas[selectedArenaIndex.coerceIn(arenas.indices)]
        val arenaConfig = config.copy(
            majorGridWidth = arena.majorGridWidth,
            majorGridHeight = arena.majorGridHeight
        )
        val count = matchSize.count

        val players = (0 until count).map { i ->
            val slot = playerSquad[i]
            GladiatorFactory.create(
                id = "p_${i + 1}",
                name = slot.name,
                raceId = slot.raceId,
                classId = slot.classId,
                team = TeamSide.PLAYER,
                position = arena.playerSpawns[i],
                loadout = slot.loadout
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
                position = arena.enemySpawns[i],
                loadout = slot.loadout
            )
        }
        return BattleState(
            turnNumber = 1,
            arena = arena,
            gladiators = players + enemies,
            config = arenaConfig
        )
    }
}
