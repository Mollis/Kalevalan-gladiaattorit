package com.kalevalagladiators.core.combat

import com.kalevalagladiators.core.config.GameConfig
import com.kalevalagladiators.core.grid.GridMath
import com.kalevalagladiators.core.grid.SubCell
import com.kalevalagladiators.core.los.LineOfSight
import com.kalevalagladiators.core.model.AbilityCategory
import com.kalevalagladiators.core.model.AbilityDefinition
import com.kalevalagladiators.core.model.AbilityId
import com.kalevalagladiators.core.model.AbilityModifierBreakdown
import com.kalevalagladiators.core.model.ActiveStatus
import com.kalevalagladiators.core.model.ActiveVerseState
import com.kalevalagladiators.core.model.BattleEvent
import com.kalevalagladiators.core.model.BattleState
import com.kalevalagladiators.core.model.BattleStatus
import com.kalevalagladiators.core.model.DefaultContentRegistry
import com.kalevalagladiators.core.model.GladiatorOrder
import com.kalevalagladiators.core.model.GladiatorState
import com.kalevalagladiators.core.model.InjurySeverity
import com.kalevalagladiators.core.model.RaceId
import com.kalevalagladiators.core.model.StatusEffectType
import com.kalevalagladiators.core.model.TeamSide
import com.kalevalagladiators.core.model.TurnOrders
import kotlin.math.roundToInt
import kotlin.math.sign

data class TurnResolutionResult(
    val nextState: BattleState,
    val events: List<BattleEvent>
)

data class CombatPreview(
    val distanceSubCells: Int,
    val maxRangeSubCells: Int,
    val inRange: Boolean,
    val hitChancePct: Int,
    val critChancePct: Int,
    val estimatedDamage: Int,
    val los: com.kalevalagladiators.core.los.LoSResult?
)

/**
 * Deterministic simultaneous WeGo turn engine:
 *  - Phase 0: Väki regeneration, active Runolaulu ticks & preparatory rune releases
 *  - Phase 1: Simultaneous Combat Actions (Block/Parry, Charge, Strikes, Ranged LoS, Direct Spells)
 *  - Phase 2: Simultaneous Micro-Step Movement & Physics Collisions (Weight/STR Knockdown vs AGI Dodge/Crit-Trip)
 *  - Phase 3: End-of-Turn Runolaulu Start/Escalation (Mahtisäe) & INT-Based Telegraph Warnings
 */
class WeGoResolver(
    private val abilities: Map<AbilityId, AbilityDefinition> = DefaultContentRegistry.abilities
) {

    fun resolve(
        state: BattleState,
        playerOrders: TurnOrders,
        enemyOrders: TurnOrders,
        rng: SeededRng
    ): TurnResolutionResult {
        if (state.status != BattleStatus.PLANNING) {
            return TurnResolutionResult(state, emptyList())
        }

        val config = state.config.copy(
            majorGridWidth = state.arena.majorGridWidth,
            majorGridHeight = state.arena.majorGridHeight
        )
        var currentArena = state.arena
        val blocked = currentArena.obstacles
            .filter { !it.destructible || it.currentHp > 0 }
            .flatMap { it.subCells }
            .toMutableSet()
        val units = state.gladiators.associateBy { it.id }.toMutableMap()
        val allOrders = HashMap<String, GladiatorOrder>().apply {
            putAll(playerOrders.orders)
            putAll(enemyOrders.orders)
        }
        val events = ArrayList<BattleEvent>()

        // =========================================================================
        // PHASE 0: Väki Regen, Status Decay (keep TELEGRAPH_WARNED through Phase 1)
        //          & Resolve Prior Turn's Preparatory Runolaulu!
        // =========================================================================
        for (id in units.keys.toList()) {
            val u = units[id] ?: continue
            if (!u.isAlive) continue
            // Regen Väki and clear expired BLOCKING / PARRY_READY from last turn
            val refreshedStatuses = u.statuses.filter {
                it.type != StatusEffectType.BLOCKING &&
                    it.type != StatusEffectType.PARRY_READY &&
                    it.type != StatusEffectType.ARMOR_BUFF &&
                    it.type != StatusEffectType.WAR_CHANT
            }
            units[id] = u.copy(
                vaki = (u.vaki + config.vakiRegenPerTurn).coerceAtMost(u.maxVaki),
                statuses = refreshedStatuses
            )
        }

        // Release preparatory Runolaulu begun at end of last turn (e.g. Thunder Mahtisäe!)
        for (id in units.keys.toList()) {
            val caster = units[id] ?: continue
            val verse = caster.activeVerse ?: continue
            if (!caster.isAlive || caster.isKnockedDown) continue

            val ab = abilities[verse.abilityId] ?: continue
            val mult = mahtisaeMultiplier(verse.verseLevel, config)

            if (verse.isPreparatory && ab.category == AbilityCategory.RUNOLAULU_PREPARATORY) {
                val center = verse.targetCell ?: caster.position
                val affected = ArrayList<String>()
                var totalDmg = 0
                for (otherId in units.keys.toList()) {
                    val target = units[otherId] ?: continue
                    if (!target.isAlive || target.team == caster.team) continue
                    if (target.position.chebyshevDistanceTo(center) <= ab.aoeRadiusSubCells) {
                        val rawDmg = (((ab.baseDamage + caster.spirit / 2) * mult) * caster.magicDamageMultiplier).roundToInt()
                        val dmg = applyDamage(target, rawDmg, isMagic = true, config = config)
                        val updatedTarget = applyDamageAndInjury(target, dmg, "${caster.name}'s ${ab.displayNameEn}", rng)
                        units[otherId] = updatedTarget
                        affected.add(otherId)
                        totalDmg += dmg
                        if (!updatedTarget.isAlive) {
                            events.add(
                                BattleEvent.UnitDefeated(
                                    phase = 0,
                                    unitId = updatedTarget.id,
                                    unitName = updatedTarget.name,
                                    summaryEn = "${updatedTarget.name} falls to ${caster.name}'s ${ab.displayNameEn} (${updatedTarget.hp} HP, ${updatedTarget.battleInjurySeverity.labelEn})!"
                                )
                            )
                        } else {
                            checkConcentration(updatedTarget, dmg, knockedDown = false, rng = rng, config = config, units = units, events = events, phase = 0)
                        }
                    }
                }
                val verseTag = verseLabel(verse.verseLevel)
                events.add(
                    BattleEvent.AreaSpellCast(
                        phase = 0,
                        casterId = caster.id,
                        abilityId = ab.id,
                        center = center,
                        radius = ab.aoeRadiusSubCells,
                        affectedIds = affected,
                        totalDamage = totalDmg,
                        summaryEn = "${caster.name} unleashes ${ab.displayNameEn} ($verseTag) hitting ${affected.size} foe(s) for $totalDmg dmg!"
                    )
                )
                // If caster did NOT continue singing the same verse this turn, clear activeVerse
                val nextOrderAb = allOrders[caster.id]?.abilityId
                if (nextOrderAb != ab.id) {
                    units[id] = units[id]!!.copy(activeVerse = null)
                }
            } else if (!verse.isPreparatory && ab.category == AbilityCategory.RUNOLAULU_CHANNELED) {
                // Apply ongoing channeled verse effect (Ukko's Verse, Healing Ray, War-Chant)
                applyChanneledVerseTick(caster, verse, ab, mult, units, events, phase = 0)
            }
        }

        // =========================================================================
        // PHASE 1: SIMULTANEOUS COMBAT ACTIONS
        // =========================================================================
        // 1A: Activate Block / Parry stances first so incoming hits this turn see them!
        for ((unitId, order) in allOrders) {
            val actor = units[unitId] ?: continue
            if (!actor.isAlive || actor.isKnockedDown) continue
            val ab = order.abilityId?.let { abilities[it] } ?: continue
            if (ab.category == AbilityCategory.DEFENSE) {
                val totalBlockArmor = ab.armorGrant + actor.bonusBlockArmor
                val updated = actor.copy(
                    statuses = actor.statuses + ActiveStatus(StatusEffectType.BLOCKING, turnsRemaining = 1, magnitude = totalBlockArmor)
                )
                units[unitId] = updated
                events.add(
                    BattleEvent.HealOrBuffApplied(
                        phase = 1,
                        sourceId = unitId,
                        targetIds = listOf(unitId),
                        abilityId = ab.id,
                        armorBonus = totalBlockArmor,
                        summaryEn = "${actor.name} raises ${ab.displayNameEn} (+$totalBlockArmor Armor)."
                    )
                )
            } else if (ab.isParryStepIn) {
                units[unitId] = actor.copy(
                    statuses = actor.statuses + ActiveStatus(
                        StatusEffectType.PARRY_READY,
                        turnsRemaining = 1,
                        magnitude = config.parryStepInBonusArmor
                    )
                )
            }
        }

        // 1B: Rule-breakers — Charge (move into reach then strike) & Parry+Step-In
        for ((unitId, order) in allOrders) {
            val actor = units[unitId] ?: continue
            if (!actor.isAlive || actor.isKnockedDown) continue
            val ab = order.abilityId?.let { abilities[it] } ?: continue
            if (!ab.isCharge && !ab.isParryStepIn) continue
            if (actor.vaki < ab.vakiCost) continue
            val targetId = order.targetUnitId ?: continue
            val target = units[targetId] ?: continue
            if (!target.isAlive) continue

            if (ab.isCharge) {
                val dist = actor.position.chebyshevDistanceTo(target.position)
                if (dist > config.shortMeleeReachSubCells && dist <= ab.maxRangeSubCells) {
                    val dest = findStepNearTarget(
                        from = actor.position,
                        target = target.position,
                        maxSteps = ab.chargeMaxMoveSubCells,
                        desiredMinDist = config.minCenterSeparation,
                        actorId = unitId,
                        units = units,
                        blocked = blocked,
                        config = config
                    )
                    if (dest != null && dest != actor.position) {
                        units[unitId] = actor.copy(position = dest, facingTarget = target.position)
                        events.add(
                            BattleEvent.ChargeMoved(
                                phase = 1,
                                unitId = unitId,
                                from = actor.position,
                                to = dest,
                                summaryEn = "${actor.name} charges across the arena toward ${target.name}!"
                            )
                        )
                    }
                }
            } else if (ab.isParryStepIn) {
                val dist = actor.position.chebyshevDistanceTo(target.position)
                if (dist <= ab.maxRangeSubCells) {
                    val stepTo = findStepNearTarget(
                        from = actor.position,
                        target = target.position,
                        maxSteps = 2,
                        desiredMinDist = config.minCenterSeparation,
                        actorId = unitId,
                        units = units,
                        blocked = blocked,
                        config = config
                    ) ?: actor.position
                    val shovedTo = computeShoveDestination(
                        attackerPos = stepTo,
                        target = target,
                        shoveCells = ab.shoveSubCells,
                        units = units,
                        blocked = blocked,
                        config = config
                    )
                    units[unitId] = actor.copy(position = stepTo, facingTarget = target.position)
                    if (shovedTo != null && shovedTo != target.position) {
                        units[targetId] = target.copy(position = shovedTo)
                        checkConcentration(units[targetId]!!, damage = 4, knockedDown = false, rng = rng, config = config, units = units, events = events, phase = 1)
                    }
                    events.add(
                        BattleEvent.ParryStepIn(
                            phase = 1,
                            unitId = unitId,
                            targetId = targetId,
                            steppedTo = stepTo,
                            targetShovedTo = shovedTo,
                            summaryEn = "${actor.name} parries, slips inside ${target.name}'s guard, and shoves them!"
                        )
                    )
                }
            }
        }

        // Snapshot positions & alive status for simultaneous damage exchange in Phase 1
        val snapshotAlive = units.values.filter { it.isAlive }.map { it.id }.toSet()

        // 1C: Resolve Melee, Ranged, Direct Spells & Immediate Channeled Start
        val startedRunolaulu = ArrayList<Pair<String, GladiatorOrder>>()

        for ((unitId, order) in allOrders) {
            if (unitId !in snapshotAlive) continue
            val actor = units[unitId] ?: continue
            if (actor.isKnockedDown) continue
            val ab = order.abilityId?.let { abilities[it] } ?: continue
            if (ab.category == AbilityCategory.DEFENSE) continue

            // Check Väki cost
            if (actor.vaki < ab.vakiCost) continue
            units[unitId] = actor.copy(vaki = actor.vaki - ab.vakiCost)
            val currentActor = units[unitId]!!

            when (ab.category) {
                AbilityCategory.MELEE -> {
                    val targetId = order.targetUnitId ?: continue
                    val target = units[targetId] ?: continue
                    if (targetId !in snapshotAlive) continue

                    val dist = currentActor.position.chebyshevDistanceTo(target.position)
                    val allowedReach = (if (ab.isCharge) config.shortMeleeReachSubCells + 1 else ab.maxRangeSubCells) + currentActor.weaponBonusReach
                    // Update visual facing toward target
                    units[unitId] = currentActor.copy(facingTarget = target.position)
                    if (dist > allowedReach) {
                        events.add(
                            BattleEvent.AttackResolved(
                                phase = 1,
                                attackerId = unitId,
                                targetId = targetId,
                                abilityId = ab.id,
                                hit = false,
                                critical = false,
                                damageDealt = 0,
                                summaryEn = "${currentActor.name}'s ${ab.displayNameEn} falls out of reach of ${target.name}."
                            )
                        )
                        continue
                    }

                    resolveSingleTargetAttack(
                        attacker = units[unitId]!!,
                        target = units[targetId]!!,
                        ability = ab,
                        arena = state.arena,
                        blocked = blocked,
                        config = config,
                        rng = rng,
                        units = units,
                        events = events
                    )
                }

                AbilityCategory.RANGED -> {
                    val targetId = order.targetUnitId ?: continue
                    val target = units[targetId] ?: continue
                    if (targetId !in snapshotAlive) continue

                    val dist = currentActor.position.chebyshevDistanceTo(target.position)
                    units[unitId] = currentActor.copy(facingTarget = target.position)
                    if (dist < ab.minRangeSubCells || dist > ab.maxRangeSubCells) {
                        events.add(
                            BattleEvent.AttackResolved(
                                phase = 1,
                                attackerId = unitId,
                                targetId = targetId,
                                abilityId = ab.id,
                                hit = false,
                                critical = false,
                                damageDealt = 0,
                                summaryEn = "${currentActor.name}'s ${ab.displayNameEn} is out of range."
                            )
                        )
                        continue
                    }

                    resolveSingleTargetAttack(
                        attacker = units[unitId]!!,
                        target = units[targetId]!!,
                        ability = ab,
                        arena = state.arena,
                        blocked = blocked,
                        config = config,
                        rng = rng,
                        units = units,
                        events = events
                    )
                }

                AbilityCategory.SPELL -> {
                    when (ab.targetMode) {
                        com.kalevalagladiators.core.model.TargetMode.ENEMY_UNIT -> {
                            val targetId = order.targetUnitId ?: continue
                            val target = units[targetId] ?: continue
                            if (targetId !in snapshotAlive) continue
                            units[unitId] = currentActor.copy(facingTarget = target.position)
                            val dist = currentActor.position.chebyshevDistanceTo(target.position)
                            if (dist <= ab.maxRangeSubCells) {
                                resolveSingleTargetAttack(
                                    attacker = units[unitId]!!,
                                    target = units[targetId]!!,
                                    ability = ab,
                                    arena = state.arena,
                                    blocked = blocked,
                                    config = config,
                                    rng = rng,
                                    units = units,
                                    events = events
                                )
                            }
                        }

                        com.kalevalagladiators.core.model.TargetMode.ALLY_UNIT -> {
                            val targetId = order.targetUnitId ?: unitId
                            val ally = units[targetId] ?: continue
                            if (!ally.isAlive) continue
                            units[unitId] = currentActor.copy(facingTarget = ally.position)
                            if (ab.baseHeal > 0) {
                                val heal = ab.baseHeal + currentActor.spirit / 2
                                units[targetId] = ally.copy(hp = (ally.hp + heal).coerceAtMost(ally.maxHp))
                                events.add(
                                    BattleEvent.HealOrBuffApplied(
                                        phase = 1,
                                        sourceId = unitId,
                                        targetIds = listOf(targetId),
                                        abilityId = ab.id,
                                        healAmount = heal,
                                        summaryEn = "${currentActor.name} casts ${ab.displayNameEn} on ${ally.name} (+$heal HP)."
                                    )
                                )
                            }
                            if (ab.armorGrant > 0) {
                                units[targetId] = units[targetId]!!.copy(
                                    statuses = units[targetId]!!.statuses + ActiveStatus(
                                        StatusEffectType.ARMOR_BUFF,
                                        turnsRemaining = 1,
                                        magnitude = ab.armorGrant
                                    )
                                )
                                events.add(
                                    BattleEvent.HealOrBuffApplied(
                                        phase = 1,
                                        sourceId = unitId,
                                        targetIds = listOf(targetId),
                                        abilityId = ab.id,
                                        armorBonus = ab.armorGrant,
                                        summaryEn = "${currentActor.name} tempers ${ally.name}'s armor (+${ab.armorGrant} Armor)."
                                    )
                                )
                            }
                        }

                        com.kalevalagladiators.core.model.TargetMode.GROUND_CELL -> {
                            val center = order.targetCell ?: continue
                            units[unitId] = currentActor.copy(facingTarget = center)
                            val affected = ArrayList<String>()
                            var totalDmg = 0
                            for (otherId in units.keys.toList()) {
                                val target = units[otherId] ?: continue
                                if (otherId !in snapshotAlive || target.team == currentActor.team) continue
                                if (target.position.chebyshevDistanceTo(center) <= ab.aoeRadiusSubCells) {
                                    val raw = ((ab.baseDamage + currentActor.intel / 2) * currentActor.magicDamageMultiplier).roundToInt()
                                    val dmg = applyDamage(target, raw, isMagic = true, config = config)
                                    var updated = applyDamageAndInjury(target, dmg, "${currentActor.name}'s ${ab.displayNameEn}", rng)
                                    if (ab.appliesSnare && updated.isAlive) {
                                        updated = updated.copy(
                                            statuses = updated.statuses + ActiveStatus(StatusEffectType.SNARED, turnsRemaining = 1)
                                        )
                                    }
                                    units[otherId] = updated
                                    affected.add(otherId)
                                    totalDmg += dmg
                                    if (!updated.isAlive) {
                                        events.add(
                                            BattleEvent.UnitDefeated(
                                                phase = 1,
                                                unitId = updated.id,
                                                unitName = updated.name,
                                                summaryEn = "${updated.name} falls to ${currentActor.name}'s ${ab.displayNameEn} (${updated.hp} HP, ${updated.battleInjurySeverity.labelEn})!"
                                            )
                                        )
                                    } else {
                                        checkConcentration(updated, dmg, knockedDown = false, rng = rng, config = config, units = units, events = events, phase = 1)
                                    }
                                }
                            }
                            events.add(
                                BattleEvent.AreaSpellCast(
                                    phase = 1,
                                    casterId = unitId,
                                    abilityId = ab.id,
                                    center = center,
                                    radius = ab.aoeRadiusSubCells,
                                    affectedIds = affected,
                                    totalDamage = totalDmg,
                                    summaryEn = "${currentActor.name} casts ${ab.displayNameEn}, striking ${affected.size} foe(s) for $totalDmg dmg!"
                                )
                            )
                            // AoE spells also damage destructible obstacles (timber logs, ice monoliths) in radius!
                            val updatedObstacles = currentArena.obstacles.map { obs ->
                                if (obs.destructible && obs.currentHp > 0 &&
                                    obs.majorTile.centerSubCell(config.subCellsPerMajor).chebyshevDistanceTo(center) <= ab.aoeRadiusSubCells + 1
                                ) {
                                    val obsDmg = ((ab.baseDamage + currentActor.intel / 2) * currentActor.magicDamageMultiplier).roundToInt()
                                    val nextHp = (obs.currentHp - obsDmg).coerceAtLeast(0)
                                    if (nextHp == 0) {
                                        blocked.removeAll(obs.subCells.toSet())
                                        events.add(
                                            BattleEvent.ObstacleDestroyed(
                                                phase = 1,
                                                obstacleId = obs.id,
                                                sourceUnitId = unitId,
                                                summaryEn = "${currentActor.name}'s ${ab.displayNameEn} shatters ${obs.type.name.lowercase().replace('_', ' ')}!"
                                            )
                                        )
                                    }
                                    obs.copy(currentHp = nextHp)
                                } else {
                                    obs
                                }
                            }
                            currentArena = currentArena.copy(obstacles = updatedObstacles)
                        }

                        com.kalevalagladiators.core.model.TargetMode.SELF_OR_TEAM -> Unit
                    }
                }

                AbilityCategory.RUNOLAULU_CHANNELED,
                AbilityCategory.RUNOLAULU_PREPARATORY -> {
                    startedRunolaulu.add(unitId to order)
                }

                AbilityCategory.DEFENSE -> Unit
            }
        }

        // Clear TELEGRAPH_WARNED after Phase 1 resolution (it was for this turn's incoming magic)
        for (id in units.keys.toList()) {
            val u = units[id] ?: continue
            if (u.isTelegraphWarned) {
                units[id] = u.copy(statuses = u.statuses.filter { it.type != StatusEffectType.TELEGRAPH_WARNED })
            }
        }

        // =========================================================================
        // PHASE 2: SIMULTANEOUS MOVEMENT & COLLISIONS
        // =========================================================================
        resolveSimultaneousMovement(
            units = units,
            allOrders = allOrders,
            blocked = blocked,
            config = config,
            rng = rng,
            events = events
        )

        // =========================================================================
        // PHASE 3: END-OF-TURN RUNOLAULU START/ESCALATION & INT TELEGRAPH WARNINGS
        // =========================================================================
        for ((casterId, order) in startedRunolaulu) {
            val caster = units[casterId] ?: continue
            if (!caster.isAlive || caster.isKnockedDown) continue
            val ab = order.abilityId?.let { abilities[it] } ?: continue

            val prev = caster.activeVerse
            val nextLevel = if (prev != null && prev.abilityId == ab.id) {
                (prev.verseLevel + 1).coerceAtMost(3)
            } else {
                1
            }

            val isPrep = ab.category == AbilityCategory.RUNOLAULU_PREPARATORY
            val newVerse = ActiveVerseState(
                abilityId = ab.id,
                verseLevel = nextLevel,
                isPreparatory = isPrep,
                targetUnitId = order.targetUnitId,
                targetCell = order.targetCell
            )
            // Casters face forward / toward target cell stylistically
            val forwardFace = order.targetCell
                ?: order.targetUnitId?.let { units[it]?.position }
                ?: SubCell(caster.position.x, if (caster.team == TeamSide.PLAYER) 0 else config.subGridHeight - 1)

            units[casterId] = caster.copy(activeVerse = newVerse, facingTarget = forwardFace)

            // If it's a channeled buff/heal starting on Verse 1, also apply immediate first pulse!
            if (!isPrep && nextLevel == 1) {
                applyChanneledVerseTick(units[casterId]!!, newVerse, ab, mahtisaeMultiplier(1, config), units, events, phase = 3)
            }

            val verseTag = verseLabel(nextLevel)
            events.add(
                BattleEvent.RunolauluStarted(
                    phase = 3,
                    casterId = casterId,
                    abilityId = ab.id,
                    verseLevel = nextLevel,
                    isPreparatory = isPrep,
                    targetCell = order.targetCell,
                    summaryEn = "${caster.name} chants ${ab.displayNameEn} ($verseTag)!"
                )
            )

            // INT-based Telegraph Warning check by opposing alive team!
            runIntTelegraphCheck(
                caster = units[casterId]!!,
                ability = ab,
                units = units,
                config = config,
                rng = rng,
                events = events
            )
        }

        // Decay SNARED, MARKED, and recover KNOCKED_DOWN at end of turn if they were knocked down before Phase 2
        val finalUnits = units.values.map { u ->
            if (!u.isAlive) {
                u.copy(activeVerse = null, statuses = emptyList())
            } else {
                val decayed = u.statuses.mapNotNull { st ->
                    when (st.type) {
                        StatusEffectType.TELEGRAPH_WARNED,
                        StatusEffectType.ARMOR_BUFF,
                        StatusEffectType.WAR_CHANT -> st // kept for next turn's Phase 1
                        else -> if (st.turnsRemaining > 1) st.copy(turnsRemaining = st.turnsRemaining - 1) else null
                    }
                }
                u.copy(statuses = decayed)
            }
        }

        val playerAlive = finalUnits.any { it.isAlive && it.team == TeamSide.PLAYER }
        val enemyAlive = finalUnits.any { it.isAlive && it.team == TeamSide.ENEMY }
        val nextStatus = when {
            !playerAlive && !enemyAlive -> BattleStatus.DRAW
            !enemyAlive -> BattleStatus.PLAYER_VICTORY
            !playerAlive -> BattleStatus.ENEMY_VICTORY
            else -> BattleStatus.PLANNING
        }

        val nextState = state.copy(
            turnNumber = if (nextStatus == BattleStatus.PLANNING) state.turnNumber + 1 else state.turnNumber,
            arena = currentArena,
            gladiators = finalUnits,
            status = nextStatus,
            lastTurnEvents = events
        )
        return TurnResolutionResult(nextState, events)
    }

    /** Computes live Hit%, Crit%, Expected Damage, Reach & LoS preview for the Enemy Inspection Card. */
    fun previewAttack(
        attacker: GladiatorState,
        target: GladiatorState,
        ability: AbilityDefinition,
        arena: com.kalevalagladiators.core.model.ArenaDefinition,
        config: GameConfig = GameConfig()
    ): CombatPreview {
        val dist = attacker.position.chebyshevDistanceTo(target.position)
        val effectiveMaxRange = if (ability.category == AbilityCategory.MELEE) {
            ability.maxRangeSubCells + attacker.weaponBonusReach
        } else {
            ability.maxRangeSubCells
        }
        val inRange = dist in ability.minRangeSubCells..effectiveMaxRange
        val los = if (ability.requiresLoS) {
            LineOfSight.evaluate(attacker.position, target.position, arena, config)
        } else {
            null
        }
        val warChantBonus = if (attacker.hasStatus(StatusEffectType.WAR_CHANT)) 0.10f else 0f
        val markedBonus = if (target.isMarked) 0.15f else 0f
        val statAccBonus = when (ability.category) {
            AbilityCategory.RANGED -> (attacker.agi - 6) * 0.02f
            AbilityCategory.SPELL -> (attacker.intel - 6) * 0.02f
            else -> (attacker.str + attacker.agi - 12) * 0.015f
        }
        val rawHit = (config.baseHitChance + ability.hitChanceBonus + warChantBonus + markedBonus + statAccBonus)
            .coerceIn(0.15f, 0.98f)
        val effHit = if (!inRange) 0f else if (los != null) (rawHit * los.hitChanceMultiplier).coerceIn(0f, 0.98f) else rawHit
        val crit = (config.baseCritChance + ability.critChanceBonus + attacker.bonusCritChance + (attacker.agi - 6) * 0.012f)
            .coerceIn(0.05f, 0.70f)

        val statDmg = when (ability.category) {
            AbilityCategory.RANGED -> attacker.agi / 2 + attacker.weaponBonusDamage
            AbilityCategory.SPELL -> attacker.intel / 2
            else -> attacker.str / 2 + attacker.weaponBonusDamage
        }
        val magicMult = if (ability.category == AbilityCategory.SPELL) attacker.magicDamageMultiplier else 1f
        val rawDmg = ((ability.baseDamage + statDmg) * ability.damageRatioOverride * magicMult).roundToInt()
        val estDmg = applyDamage(target, rawDmg, isMagic = ability.category == AbilityCategory.SPELL, config = config)

        return CombatPreview(
            distanceSubCells = dist,
            maxRangeSubCells = effectiveMaxRange,
            inRange = inRange,
            hitChancePct = (effHit * 100f).roundToInt(),
            critChancePct = (crit * 100f).roundToInt(),
            estimatedDamage = estDmg,
            los = los
        )
    }

    private fun resolveSingleTargetAttack(
        attacker: GladiatorState,
        target: GladiatorState,
        ability: AbilityDefinition,
        arena: com.kalevalagladiators.core.model.ArenaDefinition,
        blocked: Set<SubCell>,
        config: GameConfig,
        rng: SeededRng,
        units: MutableMap<String, GladiatorState>,
        events: MutableList<BattleEvent>
    ) {
        val los = if (ability.requiresLoS) {
            LineOfSight.evaluate(attacker.position, target.position, arena, config)
        } else {
            null
        }

        val warChantBonus = if (attacker.hasStatus(StatusEffectType.WAR_CHANT)) 0.10f else 0f
        val markedBonus = if (target.isMarked) 0.15f else 0f
        val statAccBonus = when (ability.category) {
            AbilityCategory.RANGED -> (attacker.agi - 6) * 0.02f
            AbilityCategory.SPELL -> (attacker.intel - 6) * 0.02f
            else -> (attacker.str + attacker.agi - 12) * 0.015f
        }

        val rawHitChance = (config.baseHitChance + ability.hitChanceBonus + warChantBonus + markedBonus + statAccBonus)
            .coerceIn(0.15f, 0.98f)
        val effectiveHitChance = if (los != null) {
            (rawHitChance * los.hitChanceMultiplier).coerceIn(0f, 0.98f)
        } else {
            rawHitChance
        }

        val critChance = (config.baseCritChance + ability.critChanceBonus + attacker.bonusCritChance + (attacker.agi - 6) * 0.012f)
            .coerceIn(0.05f, 0.70f)

        val critRoll = rng.chance(critChance)
        val needleEyeBypass = los != null && !los.hasLineOfSight && los.allowsNeedleEyeCrit && critRoll
        val partialCoverNeedleEye = los != null && los.hasLineOfSight && los.visibilityRatio < 0.95f && critRoll
        val normalHit = (los == null || los.hasLineOfSight) && rng.chance(effectiveHitChance)
        val didHit = normalHit || needleEyeBypass || partialCoverNeedleEye

        if (!didHit) {
            val coverInfo = if (los != null && los.visibilityRatio < 0.95f) " (${los.coverLabelEn})" else ""
            events.add(
                BattleEvent.AttackResolved(
                    phase = 1,
                    attackerId = attacker.id,
                    targetId = target.id,
                    abilityId = ability.id,
                    hit = false,
                    critical = false,
                    visibilityRatio = los?.visibilityRatio ?: 1f,
                    damageDealt = 0,
                    summaryEn = "${attacker.name}'s ${ability.displayNameEn} misses ${target.name}$coverInfo."
                )
            )
            return
        }

        val statDmg = when (ability.category) {
            AbilityCategory.RANGED -> attacker.agi / 2 + attacker.weaponBonusDamage
            AbilityCategory.SPELL -> attacker.intel / 2
            else -> attacker.str / 2 + attacker.weaponBonusDamage
        }
        val magicMult = if (ability.category == AbilityCategory.SPELL) attacker.magicDamageMultiplier else 1.0f
        var rawDmg = ((ability.baseDamage + statDmg) * ability.damageRatioOverride * magicMult).roundToInt()
        if (critRoll) {
            rawDmg = (rawDmg * config.critDamageMultiplier).roundToInt()
        }

        val isMagic = ability.category == AbilityCategory.SPELL
        val finalDmg = applyDamage(target, rawDmg, isMagic = isMagic, config = config)
        val blockedAmt = (rawDmg - finalDmg).coerceAtLeast(0)

        var updatedTarget = applyDamageAndInjury(target, finalDmg, "${attacker.name}'s ${ability.displayNameEn}", rng)

        // Shove
        var shovedTo: SubCell? = null
        if (updatedTarget.isAlive && ability.shoveSubCells > 0 && !ability.isParryStepIn) {
            shovedTo = computeShoveDestination(
                attackerPos = attacker.position,
                target = updatedTarget,
                shoveCells = ability.shoveSubCells,
                units = units,
                blocked = blocked,
                config = config
            )
            if (shovedTo != null && shovedTo != updatedTarget.position) {
                updatedTarget = updatedTarget.copy(position = shovedTo)
            }
        }

        // Knockdown
        var knockedDown = false
        if (updatedTarget.isAlive && ability.knockdownChance > 0f) {
            val kdChance = (ability.knockdownChance + (attacker.weight - updatedTarget.weight) * 0.02f).coerceIn(0.1f, 0.85f)
            if (rng.chance(kdChance)) {
                knockedDown = true
                updatedTarget = updatedTarget.copy(
                    statuses = updatedTarget.statuses + ActiveStatus(StatusEffectType.KNOCKED_DOWN, turnsRemaining = 1)
                )
            }
        }

        // Snare / Mark
        if (updatedTarget.isAlive && ability.appliesSnare) {
            updatedTarget = updatedTarget.copy(
                statuses = updatedTarget.statuses + ActiveStatus(StatusEffectType.SNARED, turnsRemaining = 2)
            )
        }
        if (updatedTarget.isAlive && ability.appliesMark) {
            updatedTarget = updatedTarget.copy(
                statuses = updatedTarget.statuses + ActiveStatus(StatusEffectType.MARKED, turnsRemaining = 2)
            )
        }

        units[target.id] = updatedTarget

        val critTag = when {
            needleEyeBypass -> " [NEEDLE-EYE CRIT THROUGH COVER!]"
            partialCoverNeedleEye -> " [NEEDLE-EYE CRIT!]"
            critRoll -> " [CRIT!]"
            else -> ""
        }
        val kdTag = if (knockedDown) " (Knocked Down!)" else ""
        events.add(
            BattleEvent.AttackResolved(
                phase = 1,
                attackerId = attacker.id,
                targetId = target.id,
                abilityId = ability.id,
                hit = true,
                critical = critRoll,
                needleEyeBypass = needleEyeBypass || partialCoverNeedleEye,
                visibilityRatio = los?.visibilityRatio ?: 1f,
                damageDealt = finalDmg,
                blockedAmount = blockedAmt,
                shovedTo = shovedTo,
                knockedDown = knockedDown,
                summaryEn = "${attacker.name} hits ${target.name} with ${ability.displayNameEn} for $finalDmg dmg$critTag$kdTag"
            )
        )

        if (!updatedTarget.isAlive) {
            events.add(
                BattleEvent.UnitDefeated(
                    phase = 1,
                    unitId = updatedTarget.id,
                    unitName = updatedTarget.name,
                    summaryEn = "${updatedTarget.name} is knocked out (${updatedTarget.hp} HP • ${updatedTarget.battleInjurySeverity.labelEn})!"
                )
            )
        } else {
            // Concentration check on shove or knockdown or damage
            if (updatedTarget.activeVerse != null && (knockedDown || shovedTo != null || finalDmg >= 8)) {
                checkConcentration(updatedTarget, finalDmg, knockedDown, rng, config, units, events, phase = 1)
            }
        }
    }

    private fun resolveSimultaneousMovement(
        units: MutableMap<String, GladiatorState>,
        allOrders: Map<String, GladiatorOrder>,
        blocked: Set<SubCell>,
        config: GameConfig,
        rng: SeededRng,
        events: MutableList<BattleEvent>
    ) {
        val activePaths = HashMap<String, List<SubCell>>()
        val startPositions = HashMap<String, SubCell>()
        val progress = HashMap<String, MutableList<SubCell>>()
        val halted = HashSet<String>()

        for ((id, u) in units) {
            if (!u.isAlive || u.isKnockedDown) continue
            val order = allOrders[id] ?: continue
            val maxMove = u.effectiveMoveRange()
            val path = order.movePath.take(maxMove)
            if (path.isNotEmpty()) {
                activePaths[id] = path
                startPositions[id] = u.position
                progress[id] = ArrayList()
            }
        }

        val maxSteps = activePaths.values.maxOfOrNull { it.size } ?: 0
        val collidedPairs = HashSet<Pair<String, String>>()

        for (stepIdx in 0 until maxSteps) {
            // Sort by AGI descending for deterministic tie-breaking on simultaneous arrival
            val movers = activePaths.keys
                .filter { it !in halted && stepIdx < (activePaths[it]?.size ?: 0) }
                .sortedByDescending { units[it]?.agi ?: 0 }

            for (moverId in movers) {
                val mover = units[moverId] ?: continue
                if (!mover.isAlive || mover.isKnockedDown) {
                    halted.add(moverId)
                    continue
                }
                val desired = activePaths[moverId]!![stepIdx]
                if (!GridMath.isWalkable(desired, mover.footprintSize, blocked, config)) {
                    halted.add(moverId)
                    continue
                }

                // Check separation against every other alive unit
                val collidingOther = units.values.firstOrNull { other ->
                    other.id != moverId && other.isAlive &&
                        !GridMath.hasValidSeparation(desired, mover.footprintSize, other.position, other.footprintSize, config)
                }

                if (collidingOther == null) {
                    units[moverId] = mover.copy(position = desired)
                    progress[moverId]?.add(desired)
                } else {
                    halted.add(moverId)
                    if (collidingOther.team != mover.team) {
                        val pairKey = if (moverId < collidingOther.id) moverId to collidingOther.id else collidingOther.id to moverId
                        if (pairKey !in collidedPairs) {
                            collidedPairs.add(pairKey)
                            halted.add(collidingOther.id)
                            resolveCollision(mover, collidingOther, desired, units, config, rng, events)
                        }
                    }
                }
            }
        }

        // Emit movement events & check if long movement broke active verse
        for ((unitId, movedSteps) in progress) {
            if (movedSteps.isEmpty()) continue
            val u = units[unitId] ?: continue
            val from = startPositions[unitId] ?: continue
            if (u.activeVerse != null && movedSteps.size > 3) {
                units[unitId] = u.copy(activeVerse = null)
                events.add(
                    BattleEvent.ConcentrationEvent(
                        phase = 2,
                        unitId = unitId,
                        broken = true,
                        reason = "Moved too far while channeling",
                        summaryEn = "${u.name} breaks concentration by moving swiftly."
                    )
                )
            }
            events.add(
                BattleEvent.MovementCompleted(
                    phase = 2,
                    unitId = unitId,
                    from = from,
                    to = u.position,
                    pathTaken = movedSteps,
                    summaryEn = "${u.name} moves ${movedSteps.size} sub-cells."
                )
            )
        }
    }

    /**
     * Resolves a physical Phase 2 collision between two opposing units:
     *  - Heavier/stronger unit tries to knock the lighter unit down.
     *  - More agile unit rolls AGI to dodge/sidestep — or on a CRITICAL roll, TRIPS the opponent!
     */
    private fun resolveCollision(
        unitA: GladiatorState,
        unitB: GladiatorState,
        location: SubCell,
        units: MutableMap<String, GladiatorState>,
        config: GameConfig,
        rng: SeededRng,
        events: MutableList<BattleEvent>
    ) {
        val powerA = unitA.weight + unitA.str + (if (unitA.hasStatus(StatusEffectType.WAR_CHANT)) 3 else 0)
        val powerB = unitB.weight + unitB.str + (if (unitB.hasStatus(StatusEffectType.WAR_CHANT)) 3 else 0)

        val heavier = if (powerA >= powerB) unitA else unitB
        val lighter = if (powerA >= powerB) unitB else unitA

        val lighterRace = DefaultContentRegistry.races[lighter.raceId]
        val agiDodgeChance = (
            config.collisionBaseDodgeChance +
                (lighter.agi - heavier.agi).coerceAtLeast(0) * config.collisionAgiScalePerPoint +
                (lighterRace?.collisionDodgeBonus ?: 0f)
            ).coerceIn(0.10f, 0.85f)

        val dodgeRoll = rng.nextFloat()

        when {
            // Critical Agility roll => lighter unit TRIPS the heavier fighter!
            dodgeRoll < config.collisionTripCritThreshold && lighter.agi >= heavier.agi -> {
                val tripped = heavier.copy(
                    statuses = heavier.statuses + ActiveStatus(StatusEffectType.KNOCKED_DOWN, turnsRemaining = 1)
                )
                units[heavier.id] = tripped
                events.add(
                    BattleEvent.CollisionOccurred(
                        phase = 2,
                        unitAId = unitA.id,
                        unitBId = unitB.id,
                        outcome = "CRIT_TRIP",
                        knockedDownId = heavier.id,
                        location = location,
                        summaryEn = "COLLISION! ${lighter.name} nimbly TRIPS ${heavier.name} with a critical agility roll!"
                    )
                )
                if (tripped.activeVerse != null) {
                    checkConcentration(tripped, damage = 0, knockedDown = true, rng = rng, config = config, units = units, events = events, phase = 2)
                }
            }

            // Successful AGI dodge => clean sidestep, no knockdown
            dodgeRoll < agiDodgeChance -> {
                events.add(
                    BattleEvent.CollisionOccurred(
                        phase = 2,
                        unitAId = unitA.id,
                        unitBId = unitB.id,
                        outcome = "DODGE",
                        knockedDownId = null,
                        location = location,
                        summaryEn = "COLLISION! ${lighter.name} sidesteps ${heavier.name}'s charge cleanly."
                    )
                )
            }

            // Heavier build dominates => knocks lighter unit down!
            else -> {
                val kdChance = (0.45f + (heavier.weight + heavier.str - lighter.weight - lighter.str) * config.collisionWeightScalePerStr)
                    .coerceIn(0.25f, 0.92f)
                if (rng.chance(kdChance)) {
                    val downed = lighter.copy(
                        statuses = lighter.statuses + ActiveStatus(StatusEffectType.KNOCKED_DOWN, turnsRemaining = 1)
                    )
                    units[lighter.id] = downed
                    events.add(
                        BattleEvent.CollisionOccurred(
                            phase = 2,
                            unitAId = unitA.id,
                            unitBId = unitB.id,
                            outcome = "KNOCKDOWN",
                            knockedDownId = lighter.id,
                            location = location,
                            summaryEn = "COLLISION! Heavy ${heavier.name} bowls over and knocks down ${lighter.name}!"
                        )
                    )
                    if (downed.activeVerse != null) {
                        checkConcentration(downed, damage = 0, knockedDown = true, rng = rng, config = config, units = units, events = events, phase = 2)
                    }
                } else {
                    events.add(
                        BattleEvent.CollisionOccurred(
                            phase = 2,
                            unitAId = unitA.id,
                            unitBId = unitB.id,
                            outcome = "STANDOFF",
                            knockedDownId = null,
                            location = location,
                            summaryEn = "COLLISION! ${unitA.name} and ${unitB.name} clash shoulders and hold their footing."
                        )
                    )
                }
            }
        }
    }

    private fun checkConcentration(
        unit: GladiatorState,
        damage: Int,
        knockedDown: Boolean,
        rng: SeededRng,
        config: GameConfig,
        units: MutableMap<String, GladiatorState>,
        events: MutableList<BattleEvent>,
        phase: Int
    ) {
        if (unit.activeVerse == null) return
        if (knockedDown) {
            units[unit.id] = unit.copy(activeVerse = null)
            events.add(
                BattleEvent.ConcentrationEvent(
                    phase = phase,
                    unitId = unit.id,
                    broken = true,
                    reason = "Knocked down",
                    summaryEn = "${unit.name} is knocked down — Runolaulu concentration shatters immediately!"
                )
            )
            return
        }
        // Shove / hit triggers concentration check
        val focusRoll = unit.spirit + unit.intel / 2 + rng.nextInt(1, 13)
        val difficulty = config.baseConcentrationDifficulty + damage / 3
        if (focusRoll < difficulty) {
            units[unit.id] = unit.copy(activeVerse = null)
            events.add(
                BattleEvent.ConcentrationEvent(
                    phase = phase,
                    unitId = unit.id,
                    broken = true,
                    reason = "Failed focus check ($focusRoll vs $difficulty)",
                    summaryEn = "${unit.name} loses Runolaulu concentration under pressure!"
                )
            )
        } else {
            events.add(
                BattleEvent.ConcentrationEvent(
                    phase = phase,
                    unitId = unit.id,
                    broken = false,
                    reason = "Held focus ($focusRoll vs $difficulty)",
                    summaryEn = "${unit.name} steadies their breath and keeps singing!"
                )
            )
        }
    }

    private fun applyChanneledVerseTick(
        caster: GladiatorState,
        verse: ActiveVerseState,
        ability: AbilityDefinition,
        multiplier: Float,
        units: MutableMap<String, GladiatorState>,
        events: MutableList<BattleEvent>,
        phase: Int
    ) {
        val verseTag = verseLabel(verse.verseLevel)
        when (ability.id) {
            AbilityId.UKKO_VERSE -> {
                val armorBonus = (ability.armorGrant * multiplier).roundToInt().coerceAtLeast(ability.armorGrant)
                val allies = units.values.filter { it.isAlive && it.team == caster.team }
                for (ally in allies) {
                    units[ally.id] = ally.copy(
                        statuses = ally.statuses + ActiveStatus(StatusEffectType.ARMOR_BUFF, turnsRemaining = 1, magnitude = armorBonus)
                    )
                }
                events.add(
                    BattleEvent.HealOrBuffApplied(
                        phase = phase,
                        sourceId = caster.id,
                        targetIds = allies.map { it.id },
                        abilityId = ability.id,
                        armorBonus = armorBonus,
                        verseLevel = verse.verseLevel,
                        summaryEn = "${caster.name}'s ${ability.displayNameEn} ($verseTag) grants all allies +$armorBonus Armor!"
                    )
                )
            }

            AbilityId.HEALING_RAY -> {
                val targetId = verse.targetUnitId
                    ?: units.values.filter { it.isAlive && it.team == caster.team }.minByOrNull { it.hp }?.id
                    ?: return
                val ally = units[targetId] ?: return
                if (!ally.isAlive) return
                val heal = ((ability.baseHeal + caster.spirit / 2) * multiplier).roundToInt()
                units[targetId] = ally.copy(hp = (ally.hp + heal).coerceAtMost(ally.maxHp))
                events.add(
                    BattleEvent.HealOrBuffApplied(
                        phase = phase,
                        sourceId = caster.id,
                        targetIds = listOf(targetId),
                        abilityId = ability.id,
                        healAmount = heal,
                        verseLevel = verse.verseLevel,
                        summaryEn = "${caster.name}'s ${ability.displayNameEn} ($verseTag) mends ${ally.name} for +$heal HP!"
                    )
                )
            }

            AbilityId.WAR_CHANT_VERSE -> {
                val allies = units.values.filter { it.isAlive && it.team == caster.team }
                for (ally in allies) {
                    units[ally.id] = ally.copy(
                        statuses = ally.statuses + ActiveStatus(StatusEffectType.WAR_CHANT, turnsRemaining = 1, magnitude = verse.verseLevel)
                    )
                }
                events.add(
                    BattleEvent.HealOrBuffApplied(
                        phase = phase,
                        sourceId = caster.id,
                        targetIds = allies.map { it.id },
                        abilityId = ability.id,
                        verseLevel = verse.verseLevel,
                        summaryEn = "${caster.name}'s ${ability.displayNameEn} ($verseTag) emboldens the team!"
                    )
                )
            }

            else -> Unit
        }
    }

    /**
     * INT-based Telegraph Check:
     * Opposing smart characters (Battle-Priest, Rune-Singer, Water-Kin) spot enemy casting
     * at the end of the turn and shout a warning to an ally, granting a defense bonus next turn!
     */
    private fun runIntTelegraphCheck(
        caster: GladiatorState,
        ability: AbilityDefinition,
        units: MutableMap<String, GladiatorState>,
        config: GameConfig,
        rng: SeededRng,
        events: MutableList<BattleEvent>
    ) {
        val opponents = units.values.filter { it.isAlive && it.team != caster.team }
        val spotter = opponents.maxByOrNull { it.intel } ?: return
        val spotterRace = DefaultContentRegistry.races[spotter.raceId]
        val spotChance = (
            config.telegraphBaseChance +
                spotter.intel * config.telegraphIntScalePerPoint +
                (spotterRace?.telegraphBonus ?: 0f)
            ).coerceIn(0.15f, 0.92f)

        if (!rng.chance(spotChance)) return

        // Warn a frontline or threatened ally (preferring someone other than the spotter if available)
        val warnedAlly = opponents
            .filter { it.id != spotter.id }
            .minByOrNull { it.position.chebyshevDistanceTo(caster.position) }
            ?: spotter

        units[warnedAlly.id] = warnedAlly.copy(
            statuses = warnedAlly.statuses + ActiveStatus(
                StatusEffectType.TELEGRAPH_WARNED,
                turnsRemaining = 1,
                magnitude = config.telegraphWarnArmorBonus
            )
        )

        val callout = "\"Watch out, ${warnedAlly.name} — ${caster.name} is reaching for ${ability.displayNameEn}, brace yourself!\""
        events.add(
            BattleEvent.TelegraphWarning(
                phase = 3,
                spotterId = spotter.id,
                warnedAllyId = warnedAlly.id,
                enemyCasterId = caster.id,
                calloutTextEn = callout,
                summaryEn = "${spotter.name} warns ${warnedAlly.name}: $callout (+${config.telegraphWarnArmorBonus} Armor vs. next turn's magic)"
            )
        )
    }

    /**
     * Long-Press Ability Inspector: lists base properties + EVERY active attribute, gear, buff,
     * and Runolaulu/Mahtisäe modifier affecting [ability] for [unit] right now!
     */
    fun inspectAbility(
        unit: GladiatorState,
        ability: AbilityDefinition,
        config: GameConfig = GameConfig()
    ): AbilityModifierBreakdown {
        val mods = ArrayList<String>()

        val effectiveRange = if (ability.category == AbilityCategory.MELEE) {
            if (unit.weaponBonusReach > 0) mods.add("Weapon Reach: +${unit.weaponBonusReach} sub-cells")
            ability.maxRangeSubCells + unit.weaponBonusReach
        } else {
            ability.maxRangeSubCells
        }

        // Verse / Mahtisäe escalation check
        val nextVerseLvl = if (ability.scalesWithMahtisae) {
            val cur = unit.activeVerse
            if (cur != null && cur.abilityId == ability.id) (cur.verseLevel + 1).coerceAtMost(3) else 1
        } else 1
        val verseMult = if (ability.scalesWithMahtisae) mahtisaeMultiplier(nextVerseLvl, config) else 1f
        if (ability.scalesWithMahtisae) {
            val tag = verseLabel(nextVerseLvl)
            mods.add("Runolaulu Escalation: Next cast = $tag (${(verseMult * 100).roundToInt()}%)")
        }

        var effVal = 0
        when {
            ability.baseDamage > 0 -> {
                val attrName: String
                val attrBonus: Int
                when (ability.category) {
                    AbilityCategory.RANGED -> {
                        attrName = "AGI/2"; attrBonus = unit.agi / 2
                    }
                    AbilityCategory.SPELL, AbilityCategory.RUNOLAULU_PREPARATORY -> {
                        attrName = "INT/SPI"; attrBonus = (if (ability.category == AbilityCategory.RUNOLAULU_PREPARATORY) unit.spirit else unit.intel) / 2
                    }
                    else -> {
                        attrName = "STR/2"; attrBonus = unit.str / 2
                    }
                }
                mods.add("Attribute Scaling ($attrName): +$attrBonus")
                var raw = (ability.baseDamage + attrBonus).toFloat()
                if ((ability.category == AbilityCategory.MELEE || ability.category == AbilityCategory.RANGED) && unit.weaponBonusDamage > 0) {
                    raw += unit.weaponBonusDamage
                    mods.add("Equipped Weapon: +${unit.weaponBonusDamage} Dmg")
                }
                if (ability.damageRatioOverride != 1.0f) {
                    raw *= ability.damageRatioOverride
                    mods.add("Skill Multiplier: ${(ability.damageRatioOverride * 100).roundToInt()}%")
                }
                if ((ability.category == AbilityCategory.SPELL || ability.category == AbilityCategory.RUNOLAULU_PREPARATORY) && unit.magicDamageMultiplier > 1.001f) {
                    val pct = ((unit.magicDamageMultiplier - 1f) * 100f).roundToInt()
                    raw *= unit.magicDamageMultiplier
                    mods.add("Gear & Legacy Magic Power: +$pct%")
                }
                raw *= verseMult
                effVal = raw.roundToInt()
            }
            ability.baseHeal > 0 -> {
                val spiBonus = unit.spirit / 2
                mods.add("Spirit Scaling (SPI/2): +$spiBonus HP")
                effVal = ((ability.baseHeal + spiBonus) * verseMult).roundToInt()
            }
        }

        val effArmor = when {
            ability.category == AbilityCategory.DEFENSE -> {
                if (unit.bonusBlockArmor > 0) mods.add("Equipped Shield Block: +${unit.bonusBlockArmor} Armor")
                mods.add("Guard Stance: -${(config.blockDamageReductionRatio * 100).roundToInt()}% incoming damage")
                ability.armorGrant + unit.bonusBlockArmor
            }
            ability.armorGrant > 0 -> {
                (ability.armorGrant * verseMult).roundToInt().coerceAtLeast(ability.armorGrant)
            }
            else -> 0
        }

        if (unit.hasStatus(StatusEffectType.WAR_CHANT)) {
            mods.add("Active Kantele War-Chant: +10% Hit, +3 Collision Power")
        }
        if (unit.isTelegraphWarned) {
            mods.add("INT Telegraph Warning Active: +${config.telegraphWarnArmorBonus} Armor vs Magic")
        }
        if (unit.isSnared) {
            mods.add("Snared: Movement halved")
        }
        if (ability.shoveSubCells > 0) mods.add("Shove Force: ${ability.shoveSubCells} sub-cell(s) (forces Concentration check)")
        if (ability.knockdownChance > 0f) mods.add("Knockdown Chance: ${(ability.knockdownChance * 100).roundToInt()}% (breaks Runolaulu instantly)")
        if (ability.requiresLoS) mods.add("Line of Sight: Partial cover reduces Hit%; Crit can bypass cover")

        val critPct = ((config.baseCritChance + ability.critChanceBonus + unit.bonusCritChance + (unit.agi - 6) * 0.012f)
            .coerceIn(0.05f, 0.70f) * 100f).roundToInt()
        if (unit.bonusCritChance > 0f) {
            mods.add("Gear & Legacy Crit: +${(unit.bonusCritChance * 100).roundToInt()}%")
        }

        return AbilityModifierBreakdown(
            ability = ability,
            effectiveRangeSubCells = effectiveRange,
            effectiveDamageOrHeal = effVal,
            effectiveArmorGrant = effArmor,
            effectiveCritPct = critPct,
            activeModifiers = mods
        )
    }

    /**
     * Applies damage allowing HP to drop below 0 (overkill) so defeated units can be inspected!
     * Automatically rolls No-Permadeath Injury severity (Battle Scar / Wounded / Severe Injury).
     */
    private fun applyDamageAndInjury(
        target: GladiatorState,
        damage: Int,
        sourceLabel: String,
        rng: SeededRng
    ): GladiatorState {
        val nextHp = target.hp - damage
        if (nextHp > 0) {
            return target.copy(hp = nextHp)
        }
        // Only roll knockout injury once when crossing <= 0
        if (!target.isAlive) {
            return target.copy(hp = nextHp)
        }

        val overkill = -nextHp // 0, 1, 2, ...
        val northbornFastHeal = if (target.raceId == RaceId.NORTHBORN) 1 else 0
        val (severity, rawCycles) = when {
            overkill >= 22 -> InjurySeverity.SEVERE_INJURY to rng.nextInt(6, 9) // 3-4 months (6-8 cycles)
            overkill >= 10 -> InjurySeverity.WOUNDED to rng.nextInt(2, 5)       // 1-2 months (2-4 cycles)
            else -> InjurySeverity.BATTLE_SCAR to rng.nextInt(1, 4)             // 2-6 weeks (1-3 cycles)
        }
        val finalCycles = (rawCycles - northbornFastHeal).coerceAtLeast(1)
        val fatalText = "$sourceLabel dealt $damage dmg → $nextHp HP (${severity.labelEn}, ${finalCycles * 2}w recovery)"

        return target.copy(
            hp = nextHp,
            lastFatalBlowEn = fatalText,
            battleInjurySeverity = severity,
            battleInjuryCycles = finalCycles
        )
    }

    private fun applyDamage(target: GladiatorState, rawDamage: Int, isMagic: Boolean, config: GameConfig): Int {
        var dmg = rawDamage.toFloat()
        if (target.isBlocking) {
            dmg *= (1f - config.blockDamageReductionRatio)
        }
        if (isMagic && target.isTelegraphWarned) {
            dmg *= (1f - config.telegraphWarnDamageReduction)
        }
        val armor = target.effectiveArmor() + if (target.hasStatus(StatusEffectType.PARRY_READY)) config.parryStepInBonusArmor else 0
        // Pure HP + Armor mitigation (always at least 1 damage on a successful hit)
        return (dmg.roundToInt() - armor).coerceAtLeast(1)
    }

    private fun mahtisaeMultiplier(verseLevel: Int, config: GameConfig): Float = when (verseLevel) {
        1 -> 1.0f
        2 -> config.mahtisaeVerse2Multiplier
        else -> config.mahtisaeVerse3Multiplier
    }

    private fun verseLabel(level: Int): String = when (level) {
        1 -> "Verse I"
        2 -> "Verse II"
        else -> "MAHTISÄE!"
    }

    private fun findStepNearTarget(
        from: SubCell,
        target: SubCell,
        maxSteps: Int,
        desiredMinDist: Int,
        actorId: String,
        units: Map<String, GladiatorState>,
        blocked: Set<SubCell>,
        config: GameConfig
    ): SubCell? {
        val actor = units[actorId] ?: return null
        val path = GridMath.plotDragPath(from, target, maxSteps, actor.footprintSize, blocked, config)
        var best: SubCell? = null
        for (cell in path) {
            val clearOfUnits = units.values.all { other ->
                other.id == actorId || !other.isAlive ||
                    GridMath.hasValidSeparation(cell, actor.footprintSize, other.position, other.footprintSize, config)
            }
            if (clearOfUnits) {
                best = cell
                if (cell.chebyshevDistanceTo(target) <= desiredMinDist) break
            }
        }
        return best
    }

    private fun computeShoveDestination(
        attackerPos: SubCell,
        target: GladiatorState,
        shoveCells: Int,
        units: Map<String, GladiatorState>,
        blocked: Set<SubCell>,
        config: GameConfig
    ): SubCell? {
        val dx = (target.position.x - attackerPos.x).sign
        val dy = (target.position.y - attackerPos.y).sign
        if (dx == 0 && dy == 0) return null

        var current = target.position
        for (step in 1..shoveCells) {
            val next = SubCell(current.x + dx, current.y + dy)
            val walkable = GridMath.isWalkable(next, target.footprintSize, blocked, config)
            val clearOfUnits = units.values.all { other ->
                other.id == target.id || !other.isAlive ||
                    GridMath.hasValidSeparation(next, target.footprintSize, other.position, other.footprintSize, config)
            }
            if (walkable && clearOfUnits) {
                current = next
            } else {
                break
            }
        }
        return if (current != target.position) current else null
    }
}
