package com.kalevalagladiators.core.config

import kotlinx.serialization.Serializable

/**
 * Central gameplay tuning parameters.
 * Kept in one serializable data class so balance, grid rules, economy, and combat formulas
 * are trivial to adjust after playtesting without hunting through engine code.
 */
@Serializable
data class GameConfig(
    // Grid dimensions: 20x20 major tiles, each subdivided 3x3 => 60x60 sub-cells
    val majorGridWidth: Int = 20,
    val majorGridHeight: Int = 20,
    val subCellsPerMajor: Int = 3,

    // World scale in meters (Google Filament: 20x20 major tiles => 30m x 30m arena)
    val subCellMeters: Float = 0.5f,

    // Minimum empty sub-cells between standard characters (1 empty cell => Chebyshev dist >= 2)
    val minEmptySubCellsBetweenUnits: Int = 1,

    // Weapon reach tiers in sub-cells (Chebyshev distance between centers)
    val shortMeleeReachSubCells: Int = 2,      // Adjacent with 1 empty sub-cell buffer
    val long2HMeleeReachSubCells: Int = 4,     // Spears, greatswords, poleaxes
    val defaultRangedMaxSubCells: Int = 27,    // 9 major tiles
    val longbowMaxSubCells: Int = 36,          // 12 major tiles
    val defaultSpellMaxSubCells: Int = 24,     // 8 major tiles

    // Line of Sight & Critical "Needle-Eye" rules
    val losSampleRays: Int = 9,
    val baseHitChance: Float = 0.85f,
    val baseCritChance: Float = 0.12f,
    val minPartialCoverHitFactor: Float = 0.25f,
    val critDamageMultiplier: Float = 1.65f,
    val needleEyeCritMinVisibility: Float = 0.08f,

    // Combat & Armor
    val blockArmorBonus: Int = 4,
    val blockDamageReductionRatio: Float = 0.35f,
    val shortWeaponLungeDamageRatio: Float = 0.65f,
    val parryStepInBonusArmor: Int = 3,

    // Movement collisions
    val collisionBaseDodgeChance: Float = 0.25f,
    val collisionAgiScalePerPoint: Float = 0.03f,
    val collisionTripCritThreshold: Float = 0.15f,
    val collisionWeightScalePerStr: Float = 0.04f,

    // Magic, Väki & Runolaulu
    val vakiRegenPerTurn: Int = 3,
    val mahtisaeVerse2Multiplier: Float = 1.45f,
    val mahtisaeVerse3Multiplier: Float = 2.10f,
    val baseConcentrationDifficulty: Int = 12,

    // INT-based Telegraph Warning
    val telegraphBaseChance: Float = 0.25f,
    val telegraphIntScalePerPoint: Float = 0.045f,
    val telegraphWarnArmorBonus: Int = 2,
    val telegraphWarnDamageReduction: Float = 0.18f,

    // Milestone 2 Economy (initial sandbox values, refined in Milestone 3)
    val startingGold: Int = 1000,
    val winReward1v1Gold: Int = 180,
    val winReward3v3Gold: Int = 320,
    val lossParticipationGold: Int = 75,
    val shopSellRatio: Float = 0.50f,

    // Campaign / Calendar reference (used in Milestone 3+)
    val biWeeklyCyclesPerYear: Int = 24,
    val maxActiveGladiators: Int = 3,
    val maxReserveGladiators: Int = 6,
    val retirementGearGoldRatio: Float = 0.50f
) {
    val subGridWidth: Int get() = majorGridWidth * subCellsPerMajor
    val subGridHeight: Int get() = majorGridHeight * subCellsPerMajor
    val majorTileMeters: Float get() = subCellMeters * subCellsPerMajor
    val minCenterSeparation: Int get() = minEmptySubCellsBetweenUnits + 1
}
