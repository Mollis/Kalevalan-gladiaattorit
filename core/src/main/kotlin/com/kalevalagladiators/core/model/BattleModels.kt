package com.kalevalagladiators.core.model

import com.kalevalagladiators.core.config.GameConfig
import com.kalevalagladiators.core.grid.SubCell
import kotlinx.serialization.Serializable

@Serializable
enum class TeamSide {
    PLAYER,
    ENEMY
}

@Serializable
enum class StatusEffectType {
    KNOCKED_DOWN,
    BLOCKING,
    PARRY_READY,
    SNARED,
    MARKED,
    ARMOR_BUFF,
    WAR_CHANT,
    TELEGRAPH_WARNED
}

@Serializable
data class ActiveStatus(
    val type: StatusEffectType,
    val turnsRemaining: Int = 1,
    val magnitude: Int = 0
)

/**
 * Active Runolaulu state (either preparatory for next turn, or channeled & escalating into Mahtisäe).
 * verseLevel: 1 = Verse 1, 2 = Verse 2, 3 = Mahtisäe!
 */
@Serializable
data class ActiveVerseState(
    val abilityId: AbilityId,
    val verseLevel: Int = 1,
    val isPreparatory: Boolean = false,
    val targetUnitId: String? = null,
    val targetCell: SubCell? = null
)

@Serializable
data class GladiatorState(
    val id: String,
    val name: String,
    val raceId: RaceId,
    val classId: ClassId,
    val team: TeamSide,
    val age: Int = 22,
    val position: SubCell,
    /** Visual facing only — melee faces last target, casters face cast/forward direction. */
    val facingTarget: SubCell? = null,
    val hp: Int,
    val maxHp: Int,
    val baseArmor: Int,
    val vaki: Int,
    val maxVaki: Int,
    val str: Int,
    val agi: Int,
    val intel: Int,
    val vit: Int,
    val spirit: Int,
    val weight: Int,
    val moveRangeSubCells: Int,
    val footprintSize: Int = 1,
    val abilityIds: List<AbilityId>,
    val loadout: EquipmentLoadout = EquipmentLoadout(),
    val weaponBonusDamage: Int = 0,
    val weaponBonusReach: Int = 0,
    val bonusCritChance: Float = 0f,
    val magicDamageMultiplier: Float = 1.0f,
    val bonusBlockArmor: Int = 0,
    val activeVerse: ActiveVerseState? = null,
    val statuses: List<ActiveStatus> = emptyList(),
    /** Exact details when knocked out (hp can go negative to show overkill!). */
    val lastFatalBlowEn: String? = null,
    val battleInjurySeverity: InjurySeverity = InjurySeverity.NONE,
    val battleInjuryCycles: Int = 0,
    val rosterId: String? = null
) {
    val isAlive: Boolean get() = hp > 0
    val isKnockedDown: Boolean get() = statuses.any { it.type == StatusEffectType.KNOCKED_DOWN }
    val isBlocking: Boolean get() = statuses.any { it.type == StatusEffectType.BLOCKING }
    val isSnared: Boolean get() = statuses.any { it.type == StatusEffectType.SNARED }
    val isMarked: Boolean get() = statuses.any { it.type == StatusEffectType.MARKED }
    val isTelegraphWarned: Boolean get() = statuses.any { it.type == StatusEffectType.TELEGRAPH_WARNED }

    fun effectiveArmor(): Int {
        val statusBonus = statuses
            .filter { it.type == StatusEffectType.ARMOR_BUFF || it.type == StatusEffectType.BLOCKING || it.type == StatusEffectType.TELEGRAPH_WARNED }
            .sumOf { it.magnitude }
        return baseArmor + statusBonus
    }

    fun effectiveMoveRange(): Int {
        if (isKnockedDown) return 0
        return if (isSnared) (moveRangeSubCells / 2).coerceAtLeast(2) else moveRangeSubCells
    }

    fun hasStatus(type: StatusEffectType): Boolean = statuses.any { it.type == type }
}

/**
 * Planned order for one gladiator in a WeGo turn.
 * Both an action AND a movement path can be plotted for the same turn!
 */
@Serializable
data class GladiatorOrder(
    val gladiatorId: String,
    val abilityId: AbilityId? = null,
    val targetUnitId: String? = null,
    val targetCell: SubCell? = null,
    val movePath: List<SubCell> = emptyList()
)

@Serializable
data class TurnOrders(
    val turnNumber: Int,
    val orders: Map<String, GladiatorOrder>
)

@Serializable
enum class BattleStatus {
    PLANNING,
    PLAYER_VICTORY,
    ENEMY_VICTORY,
    DRAW
}

@Serializable
data class BattleState(
    val turnNumber: Int = 1,
    val arena: ArenaDefinition,
    val gladiators: List<GladiatorState>,
    val status: BattleStatus = BattleStatus.PLANNING,
    val config: GameConfig = GameConfig(),
    val lastTurnEvents: List<BattleEvent> = emptyList()
) {
    fun gladiatorById(id: String): GladiatorState? = gladiators.firstOrNull { it.id == id }
    fun aliveGladiators(team: TeamSide? = null): List<GladiatorState> =
        gladiators.filter { it.isAlive && (team == null || it.team == team) }

    fun obstacleSubCells(): Set<SubCell> =
        arena.obstacles.filter { !it.destructible || it.currentHp > 0 }
            .flatMap { it.subCells }
            .toSet()
}

/** Structured events produced by WeGoResolver for 3D animations, banners, and combat logs. */
@Serializable
sealed class BattleEvent {
    abstract val phase: Int
    abstract val summaryEn: String

    @Serializable
    data class AttackResolved(
        override val phase: Int = 1,
        val attackerId: String,
        val targetId: String,
        val abilityId: AbilityId,
        val hit: Boolean,
        val critical: Boolean,
        val needleEyeBypass: Boolean = false,
        val visibilityRatio: Float = 1f,
        val damageDealt: Int,
        val blockedAmount: Int = 0,
        val shovedTo: SubCell? = null,
        val knockedDown: Boolean = false,
        override val summaryEn: String
    ) : BattleEvent()

    @Serializable
    data class ChargeMoved(
        override val phase: Int = 1,
        val unitId: String,
        val from: SubCell,
        val to: SubCell,
        override val summaryEn: String
    ) : BattleEvent()

    @Serializable
    data class ParryStepIn(
        override val phase: Int = 1,
        val unitId: String,
        val targetId: String,
        val steppedTo: SubCell,
        val targetShovedTo: SubCell?,
        override val summaryEn: String
    ) : BattleEvent()

    @Serializable
    data class AreaSpellCast(
        override val phase: Int = 1,
        val casterId: String,
        val abilityId: AbilityId,
        val center: SubCell,
        val radius: Int,
        val affectedIds: List<String>,
        val totalDamage: Int,
        override val summaryEn: String
    ) : BattleEvent()

    @Serializable
    data class HealOrBuffApplied(
        override val phase: Int = 1,
        val sourceId: String,
        val targetIds: List<String>,
        val abilityId: AbilityId,
        val healAmount: Int = 0,
        val armorBonus: Int = 0,
        val verseLevel: Int = 0,
        override val summaryEn: String
    ) : BattleEvent()

    @Serializable
    data class ConcentrationEvent(
        override val phase: Int = 1,
        val unitId: String,
        val broken: Boolean,
        val reason: String,
        override val summaryEn: String
    ) : BattleEvent()

    @Serializable
    data class MovementCompleted(
        override val phase: Int = 2,
        val unitId: String,
        val from: SubCell,
        val to: SubCell,
        val pathTaken: List<SubCell>,
        override val summaryEn: String
    ) : BattleEvent()

    @Serializable
    data class CollisionOccurred(
        override val phase: Int = 2,
        val unitAId: String,
        val unitBId: String,
        val outcome: String, // "KNOCKDOWN", "DODGE", "CRIT_TRIP", "STANDOFF"
        val knockedDownId: String? = null,
        val location: SubCell,
        override val summaryEn: String
    ) : BattleEvent()

    @Serializable
    data class RunolauluStarted(
        override val phase: Int = 3,
        val casterId: String,
        val abilityId: AbilityId,
        val verseLevel: Int,
        val isPreparatory: Boolean,
        val targetCell: SubCell? = null,
        override val summaryEn: String
    ) : BattleEvent()

    @Serializable
    data class TelegraphWarning(
        override val phase: Int = 3,
        val spotterId: String,
        val warnedAllyId: String,
        val enemyCasterId: String,
        val calloutTextEn: String,
        override val summaryEn: String
    ) : BattleEvent()

    @Serializable
    data class UnitDefeated(
        override val phase: Int = 1,
        val unitId: String,
        val unitName: String,
        override val summaryEn: String
    ) : BattleEvent()

    @Serializable
    data class ObstacleDestroyed(
        override val phase: Int = 1,
        val obstacleId: String,
        val sourceUnitId: String,
        override val summaryEn: String
    ) : BattleEvent()
}

data class AbilityModifierBreakdown(
    val ability: AbilityDefinition,
    val effectiveRangeSubCells: Int,
    val effectiveDamageOrHeal: Int,
    val effectiveArmorGrant: Int,
    val effectiveCritPct: Int,
    val activeModifiers: List<String>
)

object GladiatorFactory {

    fun create(
        id: String,
        name: String,
        raceId: RaceId,
        classId: ClassId,
        team: TeamSide,
        position: SubCell,
        age: Int = 22,
        loadout: EquipmentLoadout = EquipmentLoadout(),
        trainedStr: Int = 0,
        trainedAgi: Int = 0,
        trainedInt: Int = 0,
        trainedVit: Int = 0,
        trainedSpirit: Int = 0,
        hasBattleScar: Boolean = false,
        legacies: List<GuildLegacy> = emptyList(),
        rosterId: String? = null
    ): GladiatorState {
        val race = DefaultContentRegistry.races.getValue(raceId)
        val cls = DefaultContentRegistry.classes.getValue(classId)

        val equippedItems = loadout.equippedItemIds().mapNotNull { ItemCatalog.byId[it] }
        val itemHp = equippedItems.sumOf { it.bonusHp }
        val itemArmor = equippedItems.sumOf { it.bonusArmor }
        val itemDmg = equippedItems.sumOf { it.bonusDamage }
        val itemVaki = equippedItems.sumOf { it.bonusVaki }
        val itemWeight = equippedItems.sumOf { it.bonusWeight }
        val itemMove = equippedItems.sumOf { it.moveDeltaSubCells }
        val itemReach = equippedItems.sumOf { it.bonusReachSubCells }
        val itemCrit = equippedItems.sumOf { it.bonusCritChance.toDouble() }.toFloat()
        val itemMagicBonus = equippedItems.sumOf { it.magicDamageBonusPct.toDouble() }.toFloat()
        val itemBlockArmor = equippedItems.sumOf { it.bonusBlockArmor }

        // Permanent Guild Legacies earned from retired veterans
        val legacyHp = legacies.filter { it.bonusType == LegacyBonusType.GUILD_HP }.sumOf { it.bonusValue }
        val legacyArmor = legacies.filter { it.bonusType == LegacyBonusType.GUILD_ARMOR }.sumOf { it.bonusValue }
        val legacyVaki = legacies.filter { it.bonusType == LegacyBonusType.GUILD_VAKI }.sumOf { it.bonusValue }
        val legacyMagic = legacies.filter { it.bonusType == LegacyBonusType.GUILD_MAGIC_PCT }.sumOf { it.bonusValue } / 100f
        val legacyCrit = legacies.filter { it.bonusType == LegacyBonusType.GUILD_CRIT_PCT }.sumOf { it.bonusValue } / 100f

        val scarPenalty = if (hasBattleScar) 1 else 0
        val vit = (cls.baseVit + race.vitBonus + trainedVit - scarPenalty).coerceAtLeast(2)
        val spirit = (cls.baseSpirit + race.spiritBonus + trainedSpirit).coerceAtLeast(2)
        val maxHp = (cls.baseHp + (race.vitBonus + trainedVit) * 4 + itemHp + legacyHp - if (hasBattleScar) 4 else 0).coerceAtLeast(20)
        val maxVaki = (cls.baseVaki + (race.spiritBonus + trainedSpirit) * 2 + itemVaki + legacyVaki).coerceAtLeast(6)

        val combinedAbilities = LinkedHashSet<AbilityId>(cls.abilityIds)
        for (item in equippedItems) {
            item.grantedAbilityId?.let { combinedAbilities.add(it) }
        }

        return GladiatorState(
            id = id,
            name = name,
            raceId = raceId,
            classId = classId,
            team = team,
            age = age,
            position = position,
            hp = maxHp,
            maxHp = maxHp,
            baseArmor = cls.baseArmor + itemArmor + legacyArmor,
            vaki = maxVaki,
            maxVaki = maxVaki,
            str = (cls.baseStr + race.strBonus + trainedStr - scarPenalty).coerceAtLeast(2),
            agi = (cls.baseAgi + race.agiBonus + trainedAgi).coerceAtLeast(2),
            intel = (cls.baseInt + race.intBonus + trainedInt).coerceAtLeast(2),
            vit = vit,
            spirit = spirit,
            weight = (race.baseWeight + cls.weightBonus + itemWeight).coerceAtLeast(4),
            moveRangeSubCells = (cls.baseMoveSubCells + race.moveBonusSubCells + itemMove).coerceAtLeast(4),
            footprintSize = 1,
            abilityIds = combinedAbilities.toList(),
            loadout = loadout,
            weaponBonusDamage = itemDmg,
            weaponBonusReach = itemReach,
            bonusCritChance = itemCrit + legacyCrit,
            magicDamageMultiplier = 1.0f + itemMagicBonus + legacyMagic,
            bonusBlockArmor = itemBlockArmor,
            rosterId = rosterId
        )
    }

    fun fromRoster(
        battleId: String,
        member: RosterGladiator,
        team: TeamSide,
        position: SubCell,
        legacies: List<GuildLegacy> = emptyList()
    ): GladiatorState = create(
        id = battleId,
        name = member.name,
        raceId = member.raceId,
        classId = member.classId,
        team = team,
        position = position,
        age = member.age,
        loadout = member.loadout,
        trainedStr = member.trainedStr,
        trainedAgi = member.trainedAgi,
        trainedInt = member.trainedInt,
        trainedVit = member.trainedVit,
        trainedSpirit = member.trainedSpirit,
        hasBattleScar = member.injurySeverity == InjurySeverity.BATTLE_SCAR,
        legacies = legacies,
        rosterId = member.id
    )
}
