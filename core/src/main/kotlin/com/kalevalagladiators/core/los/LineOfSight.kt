package com.kalevalagladiators.core.los

import com.kalevalagladiators.core.config.GameConfig
import com.kalevalagladiators.core.grid.SubCell
import com.kalevalagladiators.core.model.ArenaDefinition
import com.kalevalagladiators.core.model.ArenaObstacle
import com.kalevalagladiators.core.model.CoverHeight
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.hypot

data class LoSResult(
    val visibilityRatio: Float,        // 0.0 (completely hidden) .. 1.0 (fully clear)
    val clearRays: Int,
    val totalRays: Int,
    val blockingObstacleIds: Set<String>,
    val hitChanceMultiplier: Float,
    val hasLineOfSight: Boolean,
    val allowsNeedleEyeCrit: Boolean,
    val coverLabelEn: String
)

object LineOfSight {

    private val sampleOffsets = floatArrayOf(-0.48f, 0f, 0.48f)

    /**
     * Casts 9 sample rays from [from] across [to]'s visual body footprint on the 48x48 sub-grid.
     * Supports FULL obstacles (pillars, boulders, ice) and LOW cover (felled logs, braziers).
     */
    fun evaluate(
        from: SubCell,
        to: SubCell,
        arena: ArenaDefinition,
        config: GameConfig = GameConfig()
    ): LoSResult {
        if (from == to) {
            return LoSResult(
                visibilityRatio = 1f,
                clearRays = 9,
                totalRays = 9,
                blockingObstacleIds = emptySet(),
                hitChanceMultiplier = 1f,
                hasLineOfSight = true,
                allowsNeedleEyeCrit = false,
                coverLabelEn = "Clear"
            )
        }

        // Index active obstacle sub-cells -> obstacle
        val cellToObstacle = HashMap<SubCell, ArenaObstacle>()
        for (obs in arena.obstacles) {
            if (obs.destructible && obs.currentHp <= 0) continue
            for (sc in obs.subCells) {
                cellToObstacle[sc] = obs
            }
        }

        val startX = from.x + 0.5f
        val startY = from.y + 0.5f

        var clearWeight = 0f
        var fullyClearRays = 0
        var lowCoverOnly = true
        val blockers = LinkedHashSet<String>()
        var totalRays = 0

        for (oy in sampleOffsets) {
            for (ox in sampleOffsets) {
                totalRays++
                val endX = to.x + 0.5f + ox
                val endY = to.y + 0.5f + oy
                val rayResult = castSingleRay(startX, startY, endX, endY, from, to, cellToObstacle)
                clearWeight += rayResult.clarity
                if (rayResult.clarity >= 0.99f) fullyClearRays++
                if (rayResult.hitFullCover) lowCoverOnly = false
                blockers.addAll(rayResult.blockerIds)
            }
        }

        val visibility = (clearWeight / totalRays.toFloat()).coerceIn(0f, 1f)
        val hasLoS = visibility >= config.needleEyeCritMinVisibility

        val hitMult = if (!hasLoS) {
            0f
        } else {
            config.minPartialCoverHitFactor + (1f - config.minPartialCoverHitFactor) * visibility
        }

        // Needle-eye crits can thread partial cover, or even find a miraculous path past light/single cover!
        val allowsNeedleEye = visibility < 0.99f && (hasLoS || lowCoverOnly || blockers.size == 1)

        val label = when {
            visibility >= 0.95f -> "Clear (100%)"
            visibility >= 0.60f -> "Light Cover (${(visibility * 100).toInt()}%)"
            visibility >= config.needleEyeCritMinVisibility -> "Heavy Cover (${(visibility * 100).toInt()}%)"
            allowsNeedleEye -> "Blocked — Crit Gap Only"
            else -> "Blocked (0%)"
        }

        return LoSResult(
            visibilityRatio = visibility,
            clearRays = fullyClearRays,
            totalRays = totalRays,
            blockingObstacleIds = blockers,
            hitChanceMultiplier = hitMult,
            hasLineOfSight = hasLoS,
            allowsNeedleEyeCrit = allowsNeedleEye,
            coverLabelEn = label
        )
    }

    private data class RayHit(
        val clarity: Float,
        val hitFullCover: Boolean,
        val blockerIds: Set<String>
    )

    private fun castSingleRay(
        x0: Float,
        y0: Float,
        x1: Float,
        y1: Float,
        fromCell: SubCell,
        toCell: SubCell,
        cellToObstacle: Map<SubCell, ArenaObstacle>
    ): RayHit {
        val dx = x1 - x0
        val dy = y1 - y0
        val dist = hypot(dx.toDouble(), dy.toDouble()).toFloat()
        val steps = ceil(dist / 0.2f).toInt().coerceAtLeast(1)

        var clarity = 1f
        var hitFull = false
        val blockers = HashSet<String>()

        for (i in 1 until steps) {
            val t = i.toFloat() / steps.toFloat()
            val px = x0 + dx * t
            val py = y0 + dy * t
            val cell = SubCell(floor(px.toDouble()).toInt(), floor(py.toDouble()).toInt())
            if (cell == fromCell || cell == toCell) continue

            val obs = cellToObstacle[cell] ?: continue
            blockers.add(obs.id)
            if (obs.coverHeight == CoverHeight.FULL) {
                return RayHit(clarity = 0f, hitFullCover = true, blockerIds = blockers)
            } else {
                // Low cover (felled log / brazier) reduces clarity by 45%
                clarity = (clarity * 0.55f).coerceAtLeast(0.25f)
            }
        }

        return RayHit(clarity = clarity, hitFullCover = hitFull, blockerIds = blockers)
    }
}
