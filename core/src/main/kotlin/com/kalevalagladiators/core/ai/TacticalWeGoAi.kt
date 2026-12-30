package com.kalevalagladiators.core.ai

import com.kalevalagladiators.core.combat.SeededRng
import com.kalevalagladiators.core.grid.GridMath
import com.kalevalagladiators.core.grid.SubCell
import com.kalevalagladiators.core.los.LineOfSight
import com.kalevalagladiators.core.model.AbilityCategory
import com.kalevalagladiators.core.model.AbilityDefinition
import com.kalevalagladiators.core.model.AbilityId
import com.kalevalagladiators.core.model.BattleState
import com.kalevalagladiators.core.model.ClassRole
import com.kalevalagladiators.core.model.DefaultContentRegistry
import com.kalevalagladiators.core.model.GladiatorOrder
import com.kalevalagladiators.core.model.GladiatorState
import com.kalevalagladiators.core.model.TargetMode
import com.kalevalagladiators.core.model.TeamSide
import com.kalevalagladiators.core.model.TurnOrders

/**
 * Tactical WeGo AI planner.
 * Plans both Phase 1 combat actions and Phase 2 movement paths simultaneously,
 * adapting to each gladiator's class role, reach tier, LoS cover, and Runolaulu verses.
 */
class TacticalWeGoAi(
    private val abilities: Map<AbilityId, AbilityDefinition> = DefaultContentRegistry.abilities
) {

    fun planTurn(state: BattleState, aiTeam: TeamSide, rng: SeededRng): TurnOrders {
        val allies = state.aliveGladiators(aiTeam)
        val enemies = state.aliveGladiators(if (aiTeam == TeamSide.ENEMY) TeamSide.PLAYER else TeamSide.ENEMY)
        if (allies.isEmpty() || enemies.isEmpty()) {
            return TurnOrders(state.turnNumber, emptyMap())
        }

        val blocked = state.obstacleSubCells()
        val orders = LinkedHashMap<String, GladiatorOrder>()

        for (unit in allies) {
            if (unit.isKnockedDown) {
                orders[unit.id] = GladiatorOrder(unit.id)
                continue
            }
            orders[unit.id] = planUnitOrder(unit, allies, enemies, state, blocked, rng)
        }

        return TurnOrders(state.turnNumber, orders)
    }

    private fun planUnitOrder(
        unit: GladiatorState,
        allies: List<GladiatorState>,
        enemies: List<GladiatorState>,
        state: BattleState,
        blocked: Set<SubCell>,
        rng: SeededRng
    ): GladiatorOrder {
        val cls = DefaultContentRegistry.classes[unit.classId]
        val nearestEnemy = enemies.minByOrNull { unit.position.chebyshevDistanceTo(it.position) }!!
        val distToNearest = unit.position.chebyshevDistanceTo(nearestEnemy.position)
        val injuredAlly = allies.filter { it.hp < (it.maxHp * 0.8f).toInt() }.minByOrNull { it.hp }

        val unitAbilities = unit.abilityIds.mapNotNull { abilities[it] }.filter { unit.vaki >= it.vakiCost }

        var chosenAbility: AbilityDefinition? = null
        var targetUnitId: String? = null
        var targetCell: SubCell? = null

        // 1. Continue escalating Mahtisäe if already channeling a safe verse!
        val currentVerse = unit.activeVerse
        if (currentVerse != null && currentVerse.verseLevel < 3 && distToNearest > 3) {
            val verseAb = unitAbilities.firstOrNull { it.id == currentVerse.abilityId }
            if (verseAb != null && rng.chance(0.75f)) {
                chosenAbility = verseAb
                targetUnitId = currentVerse.targetUnitId
                targetCell = currentVerse.targetCell ?: nearestEnemy.position
            }
        }

        // 2. Healer / Support priority if ally is injured
        if (chosenAbility == null && injuredAlly != null) {
            val healAb = unitAbilities.firstOrNull { it.baseHeal > 0 && unit.position.chebyshevDistanceTo(injuredAlly.position) <= it.maxRangeSubCells }
            if (healAb != null) {
                chosenAbility = healAb
                targetUnitId = injuredAlly.id
            }
        }

        // 3. Melee / Charge / Parry-Step-In
        if (chosenAbility == null && (cls?.role == ClassRole.TANK || cls?.role == ClassRole.MELEE || cls?.role == ClassRole.MELEE_SUPPORT)) {
            // Try Charge if out of normal reach
            val chargeAb = unitAbilities.firstOrNull { it.isCharge && distToNearest in 3..it.maxRangeSubCells }
            val parryIn = unitAbilities.firstOrNull { it.isParryStepIn && distToNearest in 3..it.maxRangeSubCells }
            val inRangeMelee = unitAbilities
                .filter { it.category == AbilityCategory.MELEE && !it.isCharge && distToNearest <= it.maxRangeSubCells }
                .maxByOrNull { it.baseDamage }

            when {
                inRangeMelee != null -> {
                    chosenAbility = inRangeMelee
                    targetUnitId = nearestEnemy.id
                }
                chargeAb != null -> {
                    chosenAbility = chargeAb
                    targetUnitId = nearestEnemy.id
                }
                parryIn != null -> {
                    chosenAbility = parryIn
                    targetUnitId = nearestEnemy.id
                }
                else -> {
                    // Use team buff or block while advancing!
                    val buffAb = unitAbilities.firstOrNull {
                        it.category == AbilityCategory.RUNOLAULU_CHANNELED ||
                            (it.targetMode == TargetMode.ALLY_UNIT && it.armorGrant > 0)
                    }
                    if (buffAb != null && rng.chance(0.65f)) {
                        chosenAbility = buffAb
                        targetUnitId = unit.id
                    } else if (distToNearest <= 14 && rng.chance(0.55f)) {
                        chosenAbility = unitAbilities.firstOrNull { it.category == AbilityCategory.DEFENSE }
                    }
                }
            }
        }

        // 4. Ranged / Spellcaster / Support
        if (chosenAbility == null) {
            // Check ranged attacks with best LoS visibility
            val rangedAbs = unitAbilities.filter { it.category == AbilityCategory.RANGED }
            if (rangedAbs.isNotEmpty()) {
                val bestShot = enemies
                    .mapNotNull { foe ->
                        val d = unit.position.chebyshevDistanceTo(foe.position)
                        val ab = rangedAbs.firstOrNull { d in it.minRangeSubCells..it.maxRangeSubCells } ?: return@mapNotNull null
                        val los = LineOfSight.evaluate(unit.position, foe.position, state.arena, state.config)
                        if (los.hasLineOfSight || los.allowsNeedleEyeCrit) Triple(ab, foe, los.visibilityRatio) else null
                    }
                    .maxByOrNull { it.third }
                if (bestShot != null) {
                    chosenAbility = bestShot.first
                    targetUnitId = bestShot.second.id
                }
            }

            // Check direct AoE or Runolaulu spells
            if (chosenAbility == null) {
                val aoeAb = unitAbilities.firstOrNull {
                    it.targetMode == TargetMode.GROUND_CELL && distToNearest in it.minRangeSubCells..it.maxRangeSubCells
                }
                val teamRune = unitAbilities.firstOrNull {
                    it.category == AbilityCategory.RUNOLAULU_CHANNELED && it.targetMode == TargetMode.SELF_OR_TEAM
                }
                val bolt = unitAbilities.firstOrNull {
                    it.category == AbilityCategory.SPELL && it.targetMode == TargetMode.ENEMY_UNIT &&
                        distToNearest in it.minRangeSubCells..it.maxRangeSubCells
                }

                when {
                    aoeAb != null && rng.chance(0.60f) -> {
                        chosenAbility = aoeAb
                        targetCell = nearestEnemy.position
                    }
                    teamRune != null && unit.activeVerse == null && rng.chance(0.65f) -> {
                        chosenAbility = teamRune
                    }
                    bolt != null -> {
                        chosenAbility = bolt
                        targetUnitId = nearestEnemy.id
                    }
                    else -> {
                        chosenAbility = unitAbilities.firstOrNull { it.category == AbilityCategory.DEFENSE }
                    }
                }
            }
        }

        // 5. Phase 2 Movement Planning
        val movePath = planMovementPath(unit, chosenAbility, nearestEnemy, state, blocked, rng)

        return GladiatorOrder(
            gladiatorId = unit.id,
            abilityId = chosenAbility?.id,
            targetUnitId = targetUnitId,
            targetCell = targetCell,
            movePath = movePath
        )
    }

    private fun planMovementPath(
        unit: GladiatorState,
        chosenAbility: AbilityDefinition?,
        nearestEnemy: GladiatorState,
        state: BattleState,
        blocked: Set<SubCell>,
        rng: SeededRng
    ): List<SubCell> {
        val maxMove = unit.effectiveMoveRange()
        if (maxMove <= 0) return emptyList()

        // If channeling Runolaulu, hold position (or shift only 1-2 sub-cells) to avoid breaking verse!
        val isSinging = chosenAbility?.category == AbilityCategory.RUNOLAULU_CHANNELED ||
            chosenAbility?.category == AbilityCategory.RUNOLAULU_PREPARATORY
        if (isSinging) return emptyList()

        val cls = DefaultContentRegistry.classes[unit.classId]
        val dist = unit.position.chebyshevDistanceTo(nearestEnemy.position)

        return when (cls?.role) {
            ClassRole.TANK, ClassRole.MELEE, ClassRole.MELEE_SUPPORT -> {
                val desiredRange = if (cls.reachTier == com.kalevalagladiators.core.model.ReachTier.LONG_2H_MELEE) 3 else 2
                if (dist > desiredRange) {
                    // Advance toward enemy to close gap (with slight lateral weave for natural positioning)
                    val target = SubCell(
                        (nearestEnemy.position.x + rng.nextInt(-1, 2)).coerceIn(1, state.config.subGridWidth - 2),
                        (nearestEnemy.position.y + rng.nextInt(-1, 2)).coerceIn(1, state.config.subGridHeight - 2)
                    )
                    GridMath.plotDragPath(unit.position, target, maxMove, unit.footprintSize, blocked, state.config)
                } else {
                    emptyList()
                }
            }

            else -> {
                // Ranged / Casters: back off if enemy is too close, or strafe for better LoS
                if (dist < 8) {
                    val awayX = (unit.position.x + (unit.position.x - nearestEnemy.position.x).coerceIn(-1, 1) * maxMove)
                        .coerceIn(2, state.config.subGridWidth - 3)
                    val awayY = (unit.position.y + (unit.position.y - nearestEnemy.position.y).coerceIn(-1, 1) * maxMove)
                        .coerceIn(2, state.config.subGridHeight - 3)
                    GridMath.plotDragPath(unit.position, SubCell(awayX, awayY), maxMove, unit.footprintSize, blocked, state.config)
                } else {
                    val los = LineOfSight.evaluate(unit.position, nearestEnemy.position, state.arena, state.config)
                    if (!los.hasLineOfSight) {
                        // Sidestep laterally to find a clear firing lane!
                        val strafeDir = if (rng.chance(0.5f)) 1 else -1
                        val goal = SubCell(
                            (unit.position.x + strafeDir * maxMove).coerceIn(2, state.config.subGridWidth - 3),
                            unit.position.y
                        )
                        GridMath.plotDragPath(unit.position, goal, maxMove, unit.footprintSize, blocked, state.config)
                    } else {
                        emptyList()
                    }
                }
            }
        }
    }
}
