package com.kalevalagladiators.core.combat

import kotlin.random.Random

/** Deterministic RNG wrapper for reproducible WeGo turn resolution and future PvP sync. */
class SeededRng(seed: Long) {
    private val random = Random(seed)

    fun nextFloat(): Float = random.nextFloat()
    fun nextInt(from: Int, until: Int): Int = random.nextInt(from, until)
    fun chance(probability: Float): Boolean = nextFloat() < probability.coerceIn(0f, 1f)
}
