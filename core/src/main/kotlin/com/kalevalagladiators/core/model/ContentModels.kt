package com.kalevalagladiators.core.model

import com.kalevalagladiators.core.grid.MajorTile
import com.kalevalagladiators.core.grid.SubCell
import kotlinx.serialization.Serializable

@Serializable
enum class RaceId {
    KALEVA_HUMAN,
    FORGE_DWARF,
    FOREST_KIN,
    NORTHBORN,
    HIISI_BLOODED,
    WATER_KIN
}

@Serializable
data class RaceDefinition(
    val id: RaceId,
    val nameKey: String,
    val displayNameEn: String,
    val flavorFi: String,
    val minRecruitAge: Int = 18,
    val maxRecruitAge: Int = 26,
    val retirementAge: Int,
    val strBonus: Int = 0,
    val agiBonus: Int = 0,
    val intBonus: Int = 0,
    val vitBonus: Int = 0,
    val spiritBonus: Int = 0,
    val baseWeight: Int = 10,
    val moveBonusSubCells: Int = 0,
    val collisionDodgeBonus: Float = 0f,
    val telegraphBonus: Float = 0f,
    val passiveDescriptionEn: String
)

@Serializable
enum class ClassRole {
    TANK,
    MELEE,
    MELEE_SUPPORT,
    RANGED_SUPPORT,
    SPELLCASTER,
    HEALER,
    RANGED
}

@Serializable
enum class ReachTier {
    SHORT_MELEE,    // 2 sub-cells (1 empty sub-cell gap)
    LONG_2H_MELEE,  // 4 sub-cells
    RANGED,         // Bow / sling
    SPELL           // Magic / Runolaulu
}

@Serializable
enum class ClassId {
    SHIELDBEARER,       // Tank (1)
    BEAR_BERSERKER,     // Melee (1/3)
    SPEARWARDEN,        // Melee (2/3)
    BLADE_SKIRMISHER,   // Melee (3/3)
    FORGE_SMITH,        // Melee Support (1/2)
    WAR_CHANTER,        // Melee Support (2/2)
    WOODSMAN_HUNTER,    // Ranged Support (1/2)
    BATTLE_PRIEST,      // Ranged Support (2/2)
    RUNE_SINGER,        // Spellcaster/Healer/Ranged (1/4)
    BLOOD_STANCHER,     // Spellcaster/Healer/Ranged (2/4)
    LONGBOW_MARKSMAN,   // Spellcaster/Healer/Ranged (3/4)
    FROST_FIRE_SORCERER // Spellcaster/Healer/Ranged (4/4)
}

@Serializable
data class ClassDefinition(
    val id: ClassId,
    val nameKey: String,
    val displayNameEn: String,
    val flavorFi: String,
    val role: ClassRole,
    val reachTier: ReachTier,
    val baseHp: Int,
    val baseArmor: Int,
    val baseVaki: Int,
    val baseStr: Int,
    val baseAgi: Int,
    val baseInt: Int,
    val baseVit: Int,
    val baseSpirit: Int,
    val baseMoveSubCells: Int,
    val weightBonus: Int = 0,
    val abilityIds: List<AbilityId>,
    val primaryColorHex: Long,
    val accentColorHex: Long
)

@Serializable
enum class AbilityId {
    // Core physical & weapon-reach abilities
    MELEE_STRIKE,
    LONG_SPEAR_THRUST,
    SPEAR_SWEEP,
    SHORT_LUNGE_STRIKE,
    PARRY_STEP_IN_SHOVE,
    BEAR_CHARGE,
    SHIELD_BASH_SHOVE,
    FORGE_HAMMER_SMITE,
    FORGE_SPARK_ARC,
    BLOCK_STANCE,

    // Ranged & support
    BOW_SHOT,
    MARKSMAN_AIMED_SHOT,
    HUNTER_SNARE_SHOT,
    PRIEST_WARD_BOLT,

    // Runolaulu (Preparatory / Channeled / Escalating Mahtisäe)
    UKKO_VERSE,          // Channeled team +2 Armor (+escalates on Mahtisäe)
    HEALING_RAY,         // Channeled beam healing ally (+escalates)
    THUNDER_MAHTISAE,    // Preparatory / escalating lightning rune burst
    WAR_CHANT_VERSE,     // Short frontline battle verse (+hit & collision str)

    // Direct Spells
    FROST_SHARD_AOE,
    FORGE_FLAME_AOE,
    BLOOD_STANCH_HEAL,
    FORGE_ARMOR_BOLSTER
}

@Serializable
enum class AbilityCategory {
    MELEE,
    RANGED,
    SPELL,
    RUNOLAULU_CHANNELED,
    RUNOLAULU_PREPARATORY,
    DEFENSE
}

@Serializable
enum class TargetMode {
    ENEMY_UNIT,
    ALLY_UNIT,
    GROUND_CELL,
    SELF_OR_TEAM
}

@Serializable
data class AbilityDefinition(
    val id: AbilityId,
    val nameKey: String,
    val displayNameEn: String,
    val shortLabelEn: String,
    val descriptionEn: String,
    val category: AbilityCategory,
    val targetMode: TargetMode,
    val minRangeSubCells: Int = 0,
    val maxRangeSubCells: Int = 2,
    val aoeRadiusSubCells: Int = 0,
    val vakiCost: Int = 0,
    val baseDamage: Int = 0,
    val baseHeal: Int = 0,
    val armorGrant: Int = 0,
    val hitChanceBonus: Float = 0f,
    val critChanceBonus: Float = 0f,
    val ignoresCoverPenalty: Boolean = false,
    val requiresLoS: Boolean = false,
    val isCharge: Boolean = false,
    val chargeMaxMoveSubCells: Int = 0,
    val isParryStepIn: Boolean = false,
    val shoveSubCells: Int = 0,
    val knockdownChance: Float = 0f,
    val appliesSnare: Boolean = false,
    val appliesMark: Boolean = false,
    val scalesWithMahtisae: Boolean = false,
    val damageRatioOverride: Float = 1.0f
)

@Serializable
enum class ObstacleType {
    RUNESTONE_PILLAR,
    BOULDER,
    FELLED_TIMBER,
    ICE_MONOLITH,
    FORGE_ANVIL,
    BRAZIER
}

@Serializable
enum class CoverHeight {
    LOW,    // Partial cover (blocks ~45% rays)
    FULL    // Full obstacle cover (blocks 100% of rays passing through it)
}

@Serializable
data class ArenaObstacle(
    val id: String,
    val type: ObstacleType,
    val majorTile: MajorTile,
    /** Sub-cell offset footprint inside or across major tiles; default fills center 2x2 or 3x3 of major tile. */
    val subCells: List<SubCell>,
    val coverHeight: CoverHeight = CoverHeight.FULL,
    val heightMeters: Float = 2.2f,
    val destructible: Boolean = false,
    val maxHp: Int = 40,
    val currentHp: Int = 40
)

@Serializable
data class ArenaDefinition(
    val id: String,
    val nameKey: String,
    val displayNameEn: String,
    val themeId: String,
    val majorGridWidth: Int = 20,
    val majorGridHeight: Int = 20,
    val floorColorHex: Long,
    val altFloorColorHex: Long,
    val rimColorHex: Long,
    val ambientHex: Long,
    val obstacles: List<ArenaObstacle>,
    val playerSpawns: List<SubCell>,
    val enemySpawns: List<SubCell>
)

/**
 * Default content registry containing all 6 Races, 12 Classes, Abilities, and starter Arenas.
 * Easily overridable from JSON files for live balance iteration.
 */
object DefaultContentRegistry {

    val races: Map<RaceId, RaceDefinition> = listOf(
        RaceDefinition(
            id = RaceId.KALEVA_HUMAN,
            nameKey = "race.kaleva_human",
            displayNameEn = "Kaleva Human",
            flavorFi = "Kalevalainen",
            retirementAge = 40,
            strBonus = 1, agiBonus = 1, intBonus = 1, vitBonus = 1, spiritBonus = 1,
            baseWeight = 10,
            passiveDescriptionEn = "Balanced stats and swift growth; retires at age 40."
        ),
        RaceDefinition(
            id = RaceId.FORGE_DWARF,
            nameKey = "race.forge_dwarf",
            displayNameEn = "Forge-Dwarf",
            flavorFi = "Sepänväki",
            retirementAge = 60,
            strBonus = 2, agiBonus = -1, vitBonus = 3, spiritBonus = 1,
            baseWeight = 15,
            moveBonusSubCells = -1,
            passiveDescriptionEn = "Long career up to age 60; heavy collision build and sturdy armor affinity."
        ),
        RaceDefinition(
            id = RaceId.FOREST_KIN,
            nameKey = "race.forest_kin",
            displayNameEn = "Forest-Kin",
            flavorFi = "Metsänväki",
            retirementAge = 50,
            agiBonus = 3, intBonus = 1, spiritBonus = 1,
            baseWeight = 8,
            moveBonusSubCells = 2,
            collisionDodgeBonus = 0.12f,
            passiveDescriptionEn = "Nimble Tapio kin; excels at bow precision and sidestepping/tripping collisions."
        ),
        RaceDefinition(
            id = RaceId.NORTHBORN,
            nameKey = "race.northborn",
            displayNameEn = "Northborn",
            flavorFi = "Pohjolan kasvatti",
            retirementAge = 45,
            strBonus = 3, vitBonus = 2,
            baseWeight = 13,
            passiveDescriptionEn = "Hardened by Pohjola frost; strong impact and swift injury recovery."
        ),
        RaceDefinition(
            id = RaceId.HIISI_BLOODED,
            nameKey = "race.hiisi_blooded",
            displayNameEn = "Hiisi-Blooded",
            flavorFi = "Hiidenväki",
            retirementAge = 55,
            strBonus = 2, intBonus = 1, spiritBonus = 2, vitBonus = -1,
            baseWeight = 12,
            passiveDescriptionEn = "Fierce mythological vigor and lethal critical strikes; retires at 55."
        ),
        RaceDefinition(
            id = RaceId.WATER_KIN,
            nameKey = "race.water_kin",
            displayNameEn = "Water-Kin",
            flavorFi = "Ahtolaiset",
            retirementAge = 48,
            intBonus = 3, spiritBonus = 3, agiBonus = 1,
            baseWeight = 9,
            telegraphBonus = 0.15f,
            passiveDescriptionEn = "Keen Ahto intuition; supreme Runolaulu focus and INT telegraph warnings."
        )
    ).associateBy { it.id }

    val abilities: Map<AbilityId, AbilityDefinition> = listOf(
        AbilityDefinition(
            id = AbilityId.MELEE_STRIKE,
            nameKey = "ability.melee_strike",
            displayNameEn = "Iron Strike",
            shortLabelEn = "Strike",
            descriptionEn = "Close-quarters 1H strike requiring adjacent spacing (2 sub-cells).",
            category = AbilityCategory.MELEE,
            targetMode = TargetMode.ENEMY_UNIT,
            minRangeSubCells = 1,
            maxRangeSubCells = 2,
            baseDamage = 14
        ),
        AbilityDefinition(
            id = AbilityId.LONG_SPEAR_THRUST,
            nameKey = "ability.long_spear_thrust",
            displayNameEn = "2H Spear Thrust",
            shortLabelEn = "2H Thrust",
            descriptionEn = "Extended two-handed thrust reaching up to 4 sub-cells.",
            category = AbilityCategory.MELEE,
            targetMode = TargetMode.ENEMY_UNIT,
            minRangeSubCells = 1,
            maxRangeSubCells = 4,
            baseDamage = 16,
            critChanceBonus = 0.05f
        ),
        AbilityDefinition(
            id = AbilityId.SPEAR_SWEEP,
            nameKey = "ability.spear_sweep",
            displayNameEn = "Haft Sweep",
            shortLabelEn = "Sweep",
            descriptionEn = "Wide 2H polearm sweep shoving an enemy back 2 sub-cells to maintain spear reach.",
            category = AbilityCategory.MELEE,
            targetMode = TargetMode.ENEMY_UNIT,
            minRangeSubCells = 1,
            maxRangeSubCells = 4,
            baseDamage = 12,
            shoveSubCells = 2,
            knockdownChance = 0.25f,
            vakiCost = 2
        ),
        AbilityDefinition(
            id = AbilityId.SHORT_LUNGE_STRIKE,
            nameKey = "ability.short_lunge",
            displayNameEn = "Extended Lunge",
            shortLabelEn = "Lunge",
            descriptionEn = "Short-weapon lunge into 2H reach (up to 4 sub-cells) at reduced damage.",
            category = AbilityCategory.MELEE,
            targetMode = TargetMode.ENEMY_UNIT,
            minRangeSubCells = 1,
            maxRangeSubCells = 4,
            baseDamage = 14,
            damageRatioOverride = 0.65f
        ),
        AbilityDefinition(
            id = AbilityId.PARRY_STEP_IN_SHOVE,
            nameKey = "ability.parry_step_in",
            displayNameEn = "Parry & Step-In",
            shortLabelEn = "Parry-In",
            descriptionEn = "Parry incoming attacks, slip inside 2H reach, and shove the target back 1 sub-cell.",
            category = AbilityCategory.MELEE,
            targetMode = TargetMode.ENEMY_UNIT,
            minRangeSubCells = 1,
            maxRangeSubCells = 4,
            baseDamage = 9,
            isParryStepIn = true,
            shoveSubCells = 1
        ),
        AbilityDefinition(
            id = AbilityId.BEAR_CHARGE,
            nameKey = "ability.bear_charge",
            displayNameEn = "Bear Charge",
            shortLabelEn = "Charge",
            descriptionEn = "Rule-breaker: rush up to 6 sub-cells into range and strike with knockdown force.",
            category = AbilityCategory.MELEE,
            targetMode = TargetMode.ENEMY_UNIT,
            minRangeSubCells = 1,
            maxRangeSubCells = 8,
            baseDamage = 18,
            isCharge = true,
            chargeMaxMoveSubCells = 6,
            knockdownChance = 0.35f,
            vakiCost = 3
        ),
        AbilityDefinition(
            id = AbilityId.SHIELD_BASH_SHOVE,
            nameKey = "ability.shield_bash",
            displayNameEn = "Shield Bash",
            shortLabelEn = "Bash",
            descriptionEn = "Heavy shield blow that shoves the enemy and can knock down channeling casters.",
            category = AbilityCategory.MELEE,
            targetMode = TargetMode.ENEMY_UNIT,
            minRangeSubCells = 1,
            maxRangeSubCells = 2,
            baseDamage = 11,
            shoveSubCells = 2,
            knockdownChance = 0.40f,
            vakiCost = 2
        ),
        AbilityDefinition(
            id = AbilityId.FORGE_HAMMER_SMITE,
            nameKey = "ability.forge_hammer",
            displayNameEn = "Anvil Smite",
            shortLabelEn = "Smite",
            descriptionEn = "Fiery smith's hammer blow with shove force; shatters destructible cover.",
            category = AbilityCategory.MELEE,
            targetMode = TargetMode.ENEMY_UNIT,
            minRangeSubCells = 1,
            maxRangeSubCells = 3,
            baseDamage = 15,
            shoveSubCells = 1,
            vakiCost = 2
        ),
        AbilityDefinition(
            id = AbilityId.FORGE_SPARK_ARC,
            nameKey = "ability.forge_spark_arc",
            displayNameEn = "Bellows Sparks",
            shortLabelEn = "Sparks",
            descriptionEn = "Short-range fiery slag arc scorching enemies inside a 3 sub-cell cone.",
            category = AbilityCategory.SPELL,
            targetMode = TargetMode.GROUND_CELL,
            minRangeSubCells = 1,
            maxRangeSubCells = 9,
            aoeRadiusSubCells = 3,
            baseDamage = 13,
            vakiCost = 3
        ),
        AbilityDefinition(
            id = AbilityId.BLOCK_STANCE,
            nameKey = "ability.block_stance",
            displayNameEn = "Iron Guard",
            shortLabelEn = "Block",
            descriptionEn = "Raise guard until next turn: +4 Armor and 35% reduced incoming damage.",
            category = AbilityCategory.DEFENSE,
            targetMode = TargetMode.SELF_OR_TEAM,
            maxRangeSubCells = 0,
            armorGrant = 4
        ),
        AbilityDefinition(
            id = AbilityId.BOW_SHOT,
            nameKey = "ability.bow_shot",
            displayNameEn = "Quick Arrow",
            shortLabelEn = "Bow",
            descriptionEn = "Ranged bow shot checking multi-ray Line of Sight. Crits can thread partial cover.",
            category = AbilityCategory.RANGED,
            targetMode = TargetMode.ENEMY_UNIT,
            minRangeSubCells = 3,
            maxRangeSubCells = 24,
            baseDamage = 13,
            requiresLoS = true
        ),
        AbilityDefinition(
            id = AbilityId.MARKSMAN_AIMED_SHOT,
            nameKey = "ability.aimed_shot",
            displayNameEn = "Needle-Eye Shot",
            shortLabelEn = "Aimed",
            descriptionEn = "Longbow precision shot with high crit chance to thread narrow obstacle gaps.",
            category = AbilityCategory.RANGED,
            targetMode = TargetMode.ENEMY_UNIT,
            minRangeSubCells = 4,
            maxRangeSubCells = 33,
            baseDamage = 16,
            hitChanceBonus = 0.10f,
            critChanceBonus = 0.22f,
            requiresLoS = true,
            vakiCost = 2
        ),
        AbilityDefinition(
            id = AbilityId.HUNTER_SNARE_SHOT,
            nameKey = "ability.snare_shot",
            displayNameEn = "Tapio's Snare",
            shortLabelEn = "Snare",
            descriptionEn = "Marks the target (+15% team hit) and halves their movement next turn.",
            category = AbilityCategory.RANGED,
            targetMode = TargetMode.ENEMY_UNIT,
            minRangeSubCells = 3,
            maxRangeSubCells = 24,
            baseDamage = 9,
            requiresLoS = true,
            appliesSnare = true,
            appliesMark = true,
            vakiCost = 3
        ),
        AbilityDefinition(
            id = AbilityId.PRIEST_WARD_BOLT,
            nameKey = "ability.ward_bolt",
            displayNameEn = "Sanctified Bolt",
            shortLabelEn = "Ward Bolt",
            descriptionEn = "Light spirit bolt with reliable LoS accuracy and bonus vs. channelers.",
            category = AbilityCategory.SPELL,
            targetMode = TargetMode.ENEMY_UNIT,
            minRangeSubCells = 2,
            maxRangeSubCells = 21,
            baseDamage = 11,
            requiresLoS = true,
            shoveSubCells = 1,
            vakiCost = 2
        ),
        AbilityDefinition(
            id = AbilityId.UKKO_VERSE,
            nameKey = "ability.ukko_verse",
            displayNameEn = "Ukko's Verse",
            shortLabelEn = "Ukko Rune",
            descriptionEn = "Channeled Runolaulu: grants all allies +2 Armor. Escalates into Mahtisäe if sustained!",
            category = AbilityCategory.RUNOLAULU_CHANNELED,
            targetMode = TargetMode.SELF_OR_TEAM,
            maxRangeSubCells = 0,
            armorGrant = 2,
            scalesWithMahtisae = true,
            vakiCost = 3
        ),
        AbilityDefinition(
            id = AbilityId.HEALING_RAY,
            nameKey = "ability.healing_ray",
            displayNameEn = "Healing Ray",
            shortLabelEn = "Heal Ray",
            descriptionEn = "Channeled Runolaulu restoring ally HP each turn; grows stronger on Verse 2 & Mahtisäe.",
            category = AbilityCategory.RUNOLAULU_CHANNELED,
            targetMode = TargetMode.ALLY_UNIT,
            minRangeSubCells = 0,
            maxRangeSubCells = 21,
            baseHeal = 12,
            scalesWithMahtisae = true,
            vakiCost = 3
        ),
        AbilityDefinition(
            id = AbilityId.THUNDER_MAHTISAE,
            nameKey = "ability.thunder_mahtisae",
            displayNameEn = "Ukko's Thunder Verse",
            shortLabelEn = "Thunder",
            descriptionEn = "Preparatory Runolaulu: sung at end of turn, strikes target area with lightning next turn (escalates!).",
            category = AbilityCategory.RUNOLAULU_PREPARATORY,
            targetMode = TargetMode.GROUND_CELL,
            minRangeSubCells = 3,
            maxRangeSubCells = 24,
            aoeRadiusSubCells = 4,
            baseDamage = 20,
            scalesWithMahtisae = true,
            vakiCost = 5
        ),
        AbilityDefinition(
            id = AbilityId.WAR_CHANT_VERSE,
            nameKey = "ability.war_chant",
            displayNameEn = "Kantele War-Chant",
            shortLabelEn = "War Chant",
            descriptionEn = "Frontline battle-verse empowering allies' strikes and collision strength.",
            category = AbilityCategory.RUNOLAULU_CHANNELED,
            targetMode = TargetMode.SELF_OR_TEAM,
            maxRangeSubCells = 0,
            hitChanceBonus = 0.10f,
            scalesWithMahtisae = true,
            vakiCost = 3
        ),
        AbilityDefinition(
            id = AbilityId.FROST_SHARD_AOE,
            nameKey = "ability.frost_shard",
            displayNameEn = "Pohjola Frost Nova",
            shortLabelEn = "Frost AoE",
            descriptionEn = "Direct frost blast over an area that chills and snares foes.",
            category = AbilityCategory.SPELL,
            targetMode = TargetMode.GROUND_CELL,
            minRangeSubCells = 3,
            maxRangeSubCells = 21,
            aoeRadiusSubCells = 4,
            baseDamage = 14,
            appliesSnare = true,
            vakiCost = 4
        ),
        AbilityDefinition(
            id = AbilityId.FORGE_FLAME_AOE,
            nameKey = "ability.forge_flame",
            displayNameEn = "Ilmarinen's Spark",
            shortLabelEn = "Flame AoE",
            descriptionEn = "Direct blazing surge scorching enemies inside a 4 sub-cell radius.",
            category = AbilityCategory.SPELL,
            targetMode = TargetMode.GROUND_CELL,
            minRangeSubCells = 3,
            maxRangeSubCells = 21,
            aoeRadiusSubCells = 4,
            baseDamage = 17,
            vakiCost = 4
        ),
        AbilityDefinition(
            id = AbilityId.BLOOD_STANCH_HEAL,
            nameKey = "ability.blood_stanch",
            displayNameEn = "Verensulku",
            shortLabelEn = "Stanch",
            descriptionEn = "Instant Kalevala blood-stanching incantation restoring ally HP and steadying focus.",
            category = AbilityCategory.SPELL,
            targetMode = TargetMode.ALLY_UNIT,
            minRangeSubCells = 0,
            maxRangeSubCells = 18,
            baseHeal = 16,
            vakiCost = 4
        ),
        AbilityDefinition(
            id = AbilityId.FORGE_ARMOR_BOLSTER,
            nameKey = "ability.forge_bolster",
            displayNameEn = "Temper Iron",
            shortLabelEn = "Temper",
            descriptionEn = "Bolster an ally's armor by +3 until next turn.",
            category = AbilityCategory.SPELL,
            targetMode = TargetMode.ALLY_UNIT,
            minRangeSubCells = 0,
            maxRangeSubCells = 12,
            armorGrant = 3,
            vakiCost = 3
        )
    ).associateBy { it.id }

    val classes: Map<ClassId, ClassDefinition> = listOf(
        // 1 Tank
        ClassDefinition(
            id = ClassId.SHIELDBEARER,
            nameKey = "class.shieldbearer",
            displayNameEn = "Shieldbearer",
            flavorFi = "Kilpisoturi",
            role = ClassRole.TANK,
            reachTier = ReachTier.SHORT_MELEE,
            baseHp = 78, baseArmor = 6, baseVaki = 10,
            baseStr = 8, baseAgi = 5, baseInt = 5, baseVit = 10, baseSpirit = 6,
            baseMoveSubCells = 6, weightBonus = 6,
            abilityIds = listOf(AbilityId.MELEE_STRIKE, AbilityId.SHIELD_BASH_SHOVE, AbilityId.SHORT_LUNGE_STRIKE, AbilityId.BLOCK_STANCE),
            primaryColorHex = 0xFF3E6B89, accentColorHex = 0xFFD9A441
        ),
        // 3 Melee
        ClassDefinition(
            id = ClassId.BEAR_BERSERKER,
            nameKey = "class.bear_berserker",
            displayNameEn = "Bear Berserker",
            flavorFi = "Karhunväki",
            role = ClassRole.MELEE,
            reachTier = ReachTier.LONG_2H_MELEE,
            baseHp = 70, baseArmor = 3, baseVaki = 10,
            baseStr = 11, baseAgi = 7, baseInt = 4, baseVit = 8, baseSpirit = 6,
            baseMoveSubCells = 8, weightBonus = 4,
            abilityIds = listOf(AbilityId.LONG_SPEAR_THRUST, AbilityId.BEAR_CHARGE, AbilityId.MELEE_STRIKE, AbilityId.BLOCK_STANCE),
            primaryColorHex = 0xFF8C3B2B, accentColorHex = 0xFFE29D3E
        ),
        ClassDefinition(
            id = ClassId.SPEARWARDEN,
            nameKey = "class.spearwarden",
            displayNameEn = "Spearwarden",
            flavorFi = "Keihäsrautio",
            role = ClassRole.MELEE,
            reachTier = ReachTier.LONG_2H_MELEE,
            baseHp = 66, baseArmor = 4, baseVaki = 10,
            baseStr = 9, baseAgi = 8, baseInt = 6, baseVit = 7, baseSpirit = 6,
            baseMoveSubCells = 7, weightBonus = 2,
            abilityIds = listOf(AbilityId.LONG_SPEAR_THRUST, AbilityId.SPEAR_SWEEP, AbilityId.SHIELD_BASH_SHOVE, AbilityId.BLOCK_STANCE),
            primaryColorHex = 0xFF4A6B4E, accentColorHex = 0xFFC7D3D4
        ),
        ClassDefinition(
            id = ClassId.BLADE_SKIRMISHER,
            nameKey = "class.blade_skirmisher",
            displayNameEn = "Blade Skirmisher",
            flavorFi = "Puukkosoturi",
            role = ClassRole.MELEE,
            reachTier = ReachTier.SHORT_MELEE,
            baseHp = 58, baseArmor = 3, baseVaki = 10,
            baseStr = 7, baseAgi = 11, baseInt = 6, baseVit = 6, baseSpirit = 6,
            baseMoveSubCells = 9, weightBonus = -1,
            abilityIds = listOf(AbilityId.MELEE_STRIKE, AbilityId.PARRY_STEP_IN_SHOVE, AbilityId.SHORT_LUNGE_STRIKE, AbilityId.BLOCK_STANCE),
            primaryColorHex = 0xFF6B4E71, accentColorHex = 0xFFE0B45A
        ),
        // 2 Melee Support
        ClassDefinition(
            id = ClassId.FORGE_SMITH,
            nameKey = "class.forge_smith",
            displayNameEn = "Forge-Smith",
            flavorFi = "Seppä-vartija",
            role = ClassRole.MELEE_SUPPORT,
            reachTier = ReachTier.SHORT_MELEE,
            baseHp = 68, baseArmor = 5, baseVaki = 14,
            baseStr = 9, baseAgi = 5, baseInt = 7, baseVit = 8, baseSpirit = 7,
            baseMoveSubCells = 6, weightBonus = 4,
            abilityIds = listOf(AbilityId.FORGE_HAMMER_SMITE, AbilityId.FORGE_SPARK_ARC, AbilityId.FORGE_ARMOR_BOLSTER, AbilityId.BLOCK_STANCE),
            primaryColorHex = 0xFFA65226, accentColorHex = 0xFFF2B649
        ),
        ClassDefinition(
            id = ClassId.WAR_CHANTER,
            nameKey = "class.war_chanter",
            displayNameEn = "War-Chanter",
            flavorFi = "Sotahuutaja",
            role = ClassRole.MELEE_SUPPORT,
            reachTier = ReachTier.SHORT_MELEE,
            baseHp = 62, baseArmor = 4, baseVaki = 16,
            baseStr = 7, baseAgi = 7, baseInt = 8, baseVit = 7, baseSpirit = 8,
            baseMoveSubCells = 7, weightBonus = 1,
            abilityIds = listOf(AbilityId.MELEE_STRIKE, AbilityId.WAR_CHANT_VERSE, AbilityId.UKKO_VERSE, AbilityId.BLOCK_STANCE),
            primaryColorHex = 0xFF8C6D2E, accentColorHex = 0xFF68C5DB
        ),
        // 2 Ranged Support
        ClassDefinition(
            id = ClassId.WOODSMAN_HUNTER,
            nameKey = "class.woodsman_hunter",
            displayNameEn = "Woodsman Hunter",
            flavorFi = "Metsästäjä",
            role = ClassRole.RANGED_SUPPORT,
            reachTier = ReachTier.RANGED,
            baseHp = 56, baseArmor = 2, baseVaki = 14,
            baseStr = 6, baseAgi = 10, baseInt = 7, baseVit = 6, baseSpirit = 6,
            baseMoveSubCells = 8, weightBonus = 0,
            abilityIds = listOf(AbilityId.BOW_SHOT, AbilityId.HUNTER_SNARE_SHOT, AbilityId.MELEE_STRIKE, AbilityId.BLOCK_STANCE),
            primaryColorHex = 0xFF365E48, accentColorHex = 0xFFC99E57
        ),
        ClassDefinition(
            id = ClassId.BATTLE_PRIEST,
            nameKey = "class.battle_priest",
            displayNameEn = "Battle-Priest",
            flavorFi = "Käräjäpappi",
            role = ClassRole.RANGED_SUPPORT,
            reachTier = ReachTier.SPELL,
            baseHp = 58, baseArmor = 3, baseVaki = 18,
            baseStr = 5, baseAgi = 6, baseInt = 11, baseVit = 6, baseSpirit = 10,
            baseMoveSubCells = 7, weightBonus = 0,
            abilityIds = listOf(AbilityId.PRIEST_WARD_BOLT, AbilityId.UKKO_VERSE, AbilityId.BLOOD_STANCH_HEAL, AbilityId.BLOCK_STANCE),
            primaryColorHex = 0xFF4F5D8C, accentColorHex = 0xFFF0D38C
        ),
        // 4 Spellcaster / Healer / Ranged
        ClassDefinition(
            id = ClassId.RUNE_SINGER,
            nameKey = "class.rune_singer",
            displayNameEn = "Rune-Singer",
            flavorFi = "Tietäjä",
            role = ClassRole.SPELLCASTER,
            reachTier = ReachTier.SPELL,
            baseHp = 52, baseArmor = 2, baseVaki = 22,
            baseStr = 4, baseAgi = 6, baseInt = 11, baseVit = 5, baseSpirit = 11,
            baseMoveSubCells = 6, weightBonus = -1,
            abilityIds = listOf(AbilityId.THUNDER_MAHTISAE, AbilityId.UKKO_VERSE, AbilityId.PRIEST_WARD_BOLT, AbilityId.BLOCK_STANCE),
            primaryColorHex = 0xFF286C7A, accentColorHex = 0xFF7BE3F6
        ),
        ClassDefinition(
            id = ClassId.BLOOD_STANCHER,
            nameKey = "class.blood_stancher",
            displayNameEn = "Blood-Stancher",
            flavorFi = "Parantaja",
            role = ClassRole.HEALER,
            reachTier = ReachTier.SPELL,
            baseHp = 54, baseArmor = 2, baseVaki = 22,
            baseStr = 4, baseAgi = 6, baseInt = 10, baseVit = 6, baseSpirit = 11,
            baseMoveSubCells = 6, weightBonus = -1,
            abilityIds = listOf(AbilityId.HEALING_RAY, AbilityId.BLOOD_STANCH_HEAL, AbilityId.PRIEST_WARD_BOLT, AbilityId.BLOCK_STANCE),
            primaryColorHex = 0xFF2E7D63, accentColorHex = 0xFF9DF0B8
        ),
        ClassDefinition(
            id = ClassId.LONGBOW_MARKSMAN,
            nameKey = "class.longbow_marksman",
            displayNameEn = "Longbow Marksman",
            flavorFi = "Jousimestari",
            role = ClassRole.RANGED,
            reachTier = ReachTier.RANGED,
            baseHp = 52, baseArmor = 2, baseVaki = 12,
            baseStr = 6, baseAgi = 11, baseInt = 7, baseVit = 5, baseSpirit = 5,
            baseMoveSubCells = 8, weightBonus = -1,
            abilityIds = listOf(AbilityId.MARKSMAN_AIMED_SHOT, AbilityId.BOW_SHOT, AbilityId.SHORT_LUNGE_STRIKE, AbilityId.BLOCK_STANCE),
            primaryColorHex = 0xFF6B5A38, accentColorHex = 0xFFE6C875
        ),
        ClassDefinition(
            id = ClassId.FROST_FIRE_SORCERER,
            nameKey = "class.frost_fire_sorcerer",
            displayNameEn = "Frost & Fire Sorcerer",
            flavorFi = "Pohjolan Velho",
            role = ClassRole.SPELLCASTER,
            reachTier = ReachTier.SPELL,
            baseHp = 50, baseArmor = 2, baseVaki = 22,
            baseStr = 4, baseAgi = 6, baseInt = 11, baseVit = 5, baseSpirit = 10,
            baseMoveSubCells = 6, weightBonus = -1,
            abilityIds = listOf(AbilityId.FROST_SHARD_AOE, AbilityId.FORGE_FLAME_AOE, AbilityId.PRIEST_WARD_BOLT, AbilityId.BLOCK_STANCE),
            primaryColorHex = 0xFF3F4E7A, accentColorHex = 0xFFFF884D
        )
    ).associateBy { it.id }

    private fun majorTileSubCells(tx: Int, ty: Int, pad: Int = 0): List<SubCell> {
        val startX = tx * 3 + pad
        val endX = tx * 3 + 2 - pad
        val startY = ty * 3 + pad
        val endY = ty * 3 + 2 - pad
        val cells = ArrayList<SubCell>()
        for (y in startY..endY) {
            for (x in startX..endX) {
                cells.add(SubCell(x, y))
            }
        }
        return cells
    }

    private fun obstacleAt(
        id: String,
        type: ObstacleType,
        tx: Int,
        ty: Int,
        coverHeight: CoverHeight = CoverHeight.FULL,
        heightMeters: Float = 2.4f,
        destructible: Boolean = false
    ): ArenaObstacle = ArenaObstacle(
        id = id,
        type = type,
        majorTile = MajorTile(tx, ty),
        subCells = majorTileSubCells(tx, ty, pad = 0),
        coverHeight = coverHeight,
        heightMeters = heightMeters,
        destructible = destructible,
        maxHp = if (destructible) 30 else 999,
        currentHp = if (destructible) 30 else 999
    )

    val arenas: List<ArenaDefinition> = listOf(
        // 1. Village Ring (20x20 major tiles => 60x60 sub-grid)
        ArenaDefinition(
            id = "village_ring",
            nameKey = "arena.village_ring",
            displayNameEn = "Village Ring (Kyläkäräjät)",
            themeId = "village",
            majorGridWidth = 20,
            majorGridHeight = 20,
            floorColorHex = 0xFF564E42,
            altFloorColorHex = 0xFF494238,
            rimColorHex = 0xFF6B4F37,
            ambientHex = 0xFF2B231C,
            obstacles = listOf(
                obstacleAt("pillar_nw", ObstacleType.RUNESTONE_PILLAR, 4, 5, CoverHeight.FULL, 2.8f),
                obstacleAt("pillar_ne", ObstacleType.RUNESTONE_PILLAR, 15, 5, CoverHeight.FULL, 2.8f),
                obstacleAt("pillar_sw", ObstacleType.RUNESTONE_PILLAR, 4, 14, CoverHeight.FULL, 2.8f),
                obstacleAt("pillar_se", ObstacleType.RUNESTONE_PILLAR, 15, 14, CoverHeight.FULL, 2.8f),
                obstacleAt("pillar_mid_w", ObstacleType.BOULDER, 6, 9, CoverHeight.FULL, 2.1f),
                obstacleAt("pillar_mid_e", ObstacleType.BOULDER, 13, 10, CoverHeight.FULL, 2.1f),
                obstacleAt("log_nw", ObstacleType.FELLED_TIMBER, 8, 7, CoverHeight.LOW, 1.1f, destructible = true),
                obstacleAt("log_se", ObstacleType.FELLED_TIMBER, 11, 12, CoverHeight.LOW, 1.1f, destructible = true),
                obstacleAt("log_center", ObstacleType.FELLED_TIMBER, 9, 9, CoverHeight.LOW, 1.1f, destructible = true),
                obstacleAt("brazier_n", ObstacleType.BRAZIER, 9, 3, CoverHeight.LOW, 1.5f),
                obstacleAt("brazier_s", ObstacleType.BRAZIER, 10, 16, CoverHeight.LOW, 1.5f),
                obstacleAt("brazier_w", ObstacleType.BRAZIER, 2, 10, CoverHeight.LOW, 1.5f),
                obstacleAt("brazier_e", ObstacleType.BRAZIER, 17, 9, CoverHeight.LOW, 1.5f)
            ),
            playerSpawns = listOf(SubCell(29, 51), SubCell(21, 53), SubCell(37, 53)),
            enemySpawns = listOf(SubCell(30, 8), SubCell(22, 6), SubCell(38, 6))
        ),
        // 2. Sacred Grove (20x20)
        ArenaDefinition(
            id = "sacred_grove",
            nameKey = "arena.sacred_grove",
            displayNameEn = "Sacred Grove (Hiidenlehto)",
            themeId = "grove",
            majorGridWidth = 20,
            majorGridHeight = 20,
            floorColorHex = 0xFF3E523D,
            altFloorColorHex = 0xFF344533,
            rimColorHex = 0xFF4C4030,
            ambientHex = 0xFF1C2920,
            obstacles = listOf(
                obstacleAt("stone_c1", ObstacleType.BOULDER, 9, 9, CoverHeight.FULL, 2.3f),
                obstacleAt("stone_c2", ObstacleType.BOULDER, 10, 10, CoverHeight.FULL, 2.1f),
                obstacleAt("tree_nw", ObstacleType.RUNESTONE_PILLAR, 3, 4, CoverHeight.FULL, 3.1f),
                obstacleAt("tree_ne", ObstacleType.RUNESTONE_PILLAR, 16, 4, CoverHeight.FULL, 3.1f),
                obstacleAt("tree_sw", ObstacleType.RUNESTONE_PILLAR, 3, 15, CoverHeight.FULL, 3.1f),
                obstacleAt("tree_se", ObstacleType.RUNESTONE_PILLAR, 16, 15, CoverHeight.FULL, 3.1f),
                obstacleAt("tree_mw", ObstacleType.RUNESTONE_PILLAR, 5, 10, CoverHeight.FULL, 2.8f),
                obstacleAt("tree_me", ObstacleType.RUNESTONE_PILLAR, 14, 9, CoverHeight.FULL, 2.8f),
                obstacleAt("log_n1", ObstacleType.FELLED_TIMBER, 12, 6, CoverHeight.LOW, 1.1f, destructible = true),
                obstacleAt("log_s1", ObstacleType.FELLED_TIMBER, 7, 13, CoverHeight.LOW, 1.1f, destructible = true),
                obstacleAt("log_w1", ObstacleType.FELLED_TIMBER, 7, 6, CoverHeight.LOW, 1.1f, destructible = true),
                obstacleAt("log_e1", ObstacleType.FELLED_TIMBER, 12, 13, CoverHeight.LOW, 1.1f, destructible = true)
            ),
            playerSpawns = listOf(SubCell(29, 52), SubCell(19, 54), SubCell(39, 54)),
            enemySpawns = listOf(SubCell(30, 7), SubCell(20, 5), SubCell(40, 5))
        ),
        // 3. Smith's Forge (20x20)
        ArenaDefinition(
            id = "smiths_forge",
            nameKey = "arena.smiths_forge",
            displayNameEn = "Smith's Forge (Sepän Ahjo)",
            themeId = "forge",
            majorGridWidth = 20,
            majorGridHeight = 20,
            floorColorHex = 0xFF453B3B,
            altFloorColorHex = 0xFF3A3131,
            rimColorHex = 0xFF5A3D31,
            ambientHex = 0xFF2B1C19,
            obstacles = listOf(
                obstacleAt("anvil_c1", ObstacleType.FORGE_ANVIL, 9, 8, CoverHeight.LOW, 1.35f),
                obstacleAt("anvil_c2", ObstacleType.FORGE_ANVIL, 10, 11, CoverHeight.LOW, 1.35f),
                obstacleAt("anvil_w", ObstacleType.FORGE_ANVIL, 4, 9, CoverHeight.LOW, 1.35f),
                obstacleAt("anvil_e", ObstacleType.FORGE_ANVIL, 15, 10, CoverHeight.LOW, 1.35f),
                obstacleAt("pillar_f1", ObstacleType.RUNESTONE_PILLAR, 6, 5, CoverHeight.FULL, 2.9f),
                obstacleAt("pillar_f2", ObstacleType.RUNESTONE_PILLAR, 13, 5, CoverHeight.FULL, 2.9f),
                obstacleAt("pillar_f3", ObstacleType.RUNESTONE_PILLAR, 6, 14, CoverHeight.FULL, 2.9f),
                obstacleAt("pillar_f4", ObstacleType.RUNESTONE_PILLAR, 13, 14, CoverHeight.FULL, 2.9f),
                obstacleAt("brazier_f1", ObstacleType.BRAZIER, 9, 4, CoverHeight.LOW, 1.6f),
                obstacleAt("brazier_f2", ObstacleType.BRAZIER, 10, 15, CoverHeight.LOW, 1.6f),
                obstacleAt("brazier_f3", ObstacleType.BRAZIER, 3, 6, CoverHeight.LOW, 1.6f),
                obstacleAt("brazier_f4", ObstacleType.BRAZIER, 16, 13, CoverHeight.LOW, 1.6f)
            ),
            playerSpawns = listOf(SubCell(29, 51), SubCell(21, 52), SubCell(37, 52)),
            enemySpawns = listOf(SubCell(30, 8), SubCell(22, 7), SubCell(38, 7))
        ),
        // 4. Pohjola's Ice (20x20)
        ArenaDefinition(
            id = "pohjola_ice",
            nameKey = "arena.pohjola_ice",
            displayNameEn = "Pohjola's Ice (Jääkehä)",
            themeId = "pohjola",
            majorGridWidth = 20,
            majorGridHeight = 20,
            floorColorHex = 0xFF476073,
            altFloorColorHex = 0xFF3B5060,
            rimColorHex = 0xFF607E94,
            ambientHex = 0xFF192733,
            obstacles = listOf(
                obstacleAt("ice_1", ObstacleType.ICE_MONOLITH, 5, 6, CoverHeight.FULL, 2.9f, destructible = true),
                obstacleAt("ice_2", ObstacleType.ICE_MONOLITH, 14, 6, CoverHeight.FULL, 2.9f, destructible = true),
                obstacleAt("ice_3", ObstacleType.ICE_MONOLITH, 5, 13, CoverHeight.FULL, 2.9f, destructible = true),
                obstacleAt("ice_4", ObstacleType.ICE_MONOLITH, 14, 13, CoverHeight.FULL, 2.9f, destructible = true),
                obstacleAt("ice_5", ObstacleType.ICE_MONOLITH, 8, 9, CoverHeight.FULL, 2.6f, destructible = true),
                obstacleAt("ice_6", ObstacleType.ICE_MONOLITH, 11, 10, CoverHeight.FULL, 2.6f, destructible = true),
                obstacleAt("boulder_w", ObstacleType.BOULDER, 2, 9, CoverHeight.FULL, 2.0f),
                obstacleAt("boulder_e", ObstacleType.BOULDER, 17, 10, CoverHeight.FULL, 2.0f),
                obstacleAt("anvil_n", ObstacleType.FORGE_ANVIL, 9, 4, CoverHeight.LOW, 1.3f),
                obstacleAt("anvil_s", ObstacleType.FORGE_ANVIL, 10, 15, CoverHeight.LOW, 1.3f)
            ),
            playerSpawns = listOf(SubCell(29, 51), SubCell(21, 52), SubCell(37, 52)),
            enemySpawns = listOf(SubCell(30, 8), SubCell(22, 7), SubCell(38, 7))
        ),
        // 5. Tuonela Gates (20x20)
        ArenaDefinition(
            id = "tuonela_gates",
            nameKey = "arena.tuonela_gates",
            displayNameEn = "Tuonela Gates (Tuonelan Portit)",
            themeId = "tuonela",
            majorGridWidth = 20,
            majorGridHeight = 20,
            floorColorHex = 0xFF393A4A,
            altFloorColorHex = 0xFF2E2F3D,
            rimColorHex = 0xFF4A4861,
            ambientHex = 0xFF171724,
            obstacles = listOf(
                obstacleAt("tuoni_p1", ObstacleType.RUNESTONE_PILLAR, 7, 5, CoverHeight.FULL, 3.2f),
                obstacleAt("tuoni_p2", ObstacleType.RUNESTONE_PILLAR, 12, 5, CoverHeight.FULL, 3.2f),
                obstacleAt("tuoni_p3", ObstacleType.RUNESTONE_PILLAR, 7, 14, CoverHeight.FULL, 3.2f),
                obstacleAt("tuoni_p4", ObstacleType.RUNESTONE_PILLAR, 12, 14, CoverHeight.FULL, 3.2f),
                obstacleAt("tuoni_c1", ObstacleType.RUNESTONE_PILLAR, 4, 9, CoverHeight.FULL, 2.8f),
                obstacleAt("tuoni_c2", ObstacleType.RUNESTONE_PILLAR, 15, 10, CoverHeight.FULL, 2.8f),
                obstacleAt("tuoni_ice1", ObstacleType.ICE_MONOLITH, 9, 8, CoverHeight.FULL, 2.4f, destructible = true),
                obstacleAt("tuoni_ice2", ObstacleType.ICE_MONOLITH, 10, 11, CoverHeight.FULL, 2.4f, destructible = true),
                obstacleAt("tuoni_br1", ObstacleType.BRAZIER, 3, 4, CoverHeight.LOW, 1.5f),
                obstacleAt("tuoni_br2", ObstacleType.BRAZIER, 16, 4, CoverHeight.LOW, 1.5f),
                obstacleAt("tuoni_br3", ObstacleType.BRAZIER, 3, 15, CoverHeight.LOW, 1.5f),
                obstacleAt("tuoni_br4", ObstacleType.BRAZIER, 16, 15, CoverHeight.LOW, 1.5f)
            ),
            playerSpawns = listOf(SubCell(29, 52), SubCell(20, 53), SubCell(38, 53)),
            enemySpawns = listOf(SubCell(30, 7), SubCell(21, 6), SubCell(39, 6))
        )
    )
}
