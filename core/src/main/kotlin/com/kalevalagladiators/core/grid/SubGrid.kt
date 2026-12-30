package com.kalevalagladiators.core.grid

import com.kalevalagladiators.core.config.GameConfig
import kotlinx.serialization.Serializable
import java.util.PriorityQueue
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.roundToInt

/** Major 16x16 arena tile coordinate. */
@Serializable
data class MajorTile(val x: Int, val y: Int) {
    fun centerSubCell(subCellsPerMajor: Int = 3): SubCell =
        SubCell(x * subCellsPerMajor + subCellsPerMajor / 2, y * subCellsPerMajor + subCellsPerMajor / 2)
}

/** Precision 48x48 sub-grid coordinate (each major tile is 3x3 sub-cells). */
@Serializable
data class SubCell(val x: Int, val y: Int) {
    fun toMajorTile(subCellsPerMajor: Int = 3): MajorTile =
        MajorTile(x / subCellsPerMajor, y / subCellsPerMajor)

    fun chebyshevDistanceTo(other: SubCell): Int =
        max(abs(x - other.x), abs(y - other.y))

    fun euclideanDistanceTo(other: SubCell): Float =
        hypot((x - other.x).toDouble(), (y - other.y).toDouble()).toFloat()

    fun manhattanDistanceTo(other: SubCell): Int =
        abs(x - other.x) + abs(y - other.y)

    fun offset(dx: Int, dy: Int): SubCell = SubCell(x + dx, y + dy)
}

/** 3D world-space ground position in meters (centered at origin for Filament). */
data class WorldPos(val x: Float, val y: Float = 0f, val z: Float)

object GridMath {

    fun isInBounds(cell: SubCell, config: GameConfig = GameConfig()): Boolean =
        cell.x in 0 until config.subGridWidth && cell.y in 0 until config.subGridHeight

    fun isInMajorBounds(tile: MajorTile, config: GameConfig = GameConfig()): Boolean =
        tile.x in 0 until config.majorGridWidth && tile.y in 0 until config.majorGridHeight

    /**
     * Converts a sub-cell center to 3D world coordinates centered around (0, 0, 0).
     * X increases right, Z increases downward (towards player side at high Z).
     */
    fun subCellToWorld(cell: SubCell, config: GameConfig = GameConfig()): WorldPos {
        val halfW = config.subGridWidth * config.subCellMeters * 0.5f
        val halfH = config.subGridHeight * config.subCellMeters * 0.5f
        val wx = (cell.x + 0.5f) * config.subCellMeters - halfW
        val wz = (cell.y + 0.5f) * config.subCellMeters - halfH
        return WorldPos(wx, 0f, wz)
    }

    /** Converts a world floor hit (x, z) back to the nearest clamped SubCell. */
    fun worldToSubCell(wx: Float, wz: Float, config: GameConfig = GameConfig()): SubCell {
        val halfW = config.subGridWidth * config.subCellMeters * 0.5f
        val halfH = config.subGridHeight * config.subCellMeters * 0.5f
        val sx = ((wx + halfW) / config.subCellMeters - 0.5f).roundToInt()
            .coerceIn(0, config.subGridWidth - 1)
        val sy = ((wz + halfH) / config.subCellMeters - 0.5f).roundToInt()
            .coerceIn(0, config.subGridHeight - 1)
        return SubCell(sx, sy)
    }

    /**
     * Minimum required center-to-center Chebyshev distance between two units
     * given their footprint sizes (1 = standard 1x1, 2 = large 2x2, 3 = giant 3x3).
     * Standard 1x1 vs 1x1 requires distance >= 2 (at least 1 empty sub-cell between them).
     */
    fun requiredCenterSeparation(
        footprintA: Int,
        footprintB: Int,
        config: GameConfig = GameConfig()
    ): Int {
        val radiusA = footprintA / 2
        val radiusB = footprintB / 2
        return radiusA + radiusB + config.minCenterSeparation
    }

    /** True if two positions satisfy the non-overlap & 1-sub-cell buffer rule. */
    fun hasValidSeparation(
        posA: SubCell,
        footprintA: Int,
        posB: SubCell,
        footprintB: Int,
        config: GameConfig = GameConfig()
    ): Boolean = posA.chebyshevDistanceTo(posB) >= requiredCenterSeparation(footprintA, footprintB, config)

    /** Returns all sub-cells occupied by a unit footprint centered at [center]. */
    fun occupiedSubCells(center: SubCell, footprintSize: Int): List<SubCell> {
        if (footprintSize <= 1) return listOf(center)
        val half = footprintSize / 2
        val result = ArrayList<SubCell>(footprintSize * footprintSize)
        for (dy in -half..half) {
            for (dx in -half..half) {
                result.add(SubCell(center.x + dx, center.y + dy))
            }
        }
        return result
    }

    /**
     * Checks whether [center] is inside arena bounds and clear of obstacle sub-cells.
     */
    fun isWalkable(
        center: SubCell,
        footprintSize: Int,
        blockedSubCells: Set<SubCell>,
        config: GameConfig = GameConfig()
    ): Boolean {
        val cells = occupiedSubCells(center, footprintSize)
        return cells.all { isInBounds(it, config) && it !in blockedSubCells }
    }

    /**
     * Plots an obstacle-aware drag-to-move path from [start] toward [desiredTarget]
     * clamped to [maxMoveSteps] (Chebyshev/8-directional steps on the 48x48 sub-grid).
     *
     * Note: Other moving units are NOT hard-blocked here so WeGo collisions can occur
     * intentionally or tactically during Phase 2 Movement! Static obstacles ARE respected.
     */
    fun plotDragPath(
        start: SubCell,
        desiredTarget: SubCell,
        maxMoveSteps: Int,
        footprintSize: Int,
        blockedSubCells: Set<SubCell>,
        config: GameConfig = GameConfig()
    ): List<SubCell> {
        if (maxMoveSteps <= 0 || start == desiredTarget) return emptyList()

        // Clamp desired target roughly within maxMoveSteps if it's far away along the drag vector
        val clampedTarget = clampTargetToRange(start, desiredTarget, maxMoveSteps, config)
        val finalTarget = findNearestWalkable(clampedTarget, footprintSize, blockedSubCells, config)
            ?: return emptyList()
        if (finalTarget == start) return emptyList()

        val fullPath = findPathAStar(
            start = start,
            goal = finalTarget,
            maxSearchSteps = maxMoveSteps + 8,
            footprintSize = footprintSize,
            blockedSubCells = blockedSubCells,
            config = config
        )
        if (fullPath.isEmpty()) return emptyList()
        return fullPath.take(maxMoveSteps)
    }

    private fun clampTargetToRange(
        start: SubCell,
        target: SubCell,
        maxMoveSteps: Int,
        config: GameConfig
    ): SubCell {
        val dist = start.euclideanDistanceTo(target)
        if (dist <= maxMoveSteps.toFloat()) return target
        val scale = maxMoveSteps.toFloat() / dist
        val nx = (start.x + (target.x - start.x) * scale).roundToInt()
            .coerceIn(0, config.subGridWidth - 1)
        val ny = (start.y + (target.y - start.y) * scale).roundToInt()
            .coerceIn(0, config.subGridHeight - 1)
        return SubCell(nx, ny)
    }

    private fun findNearestWalkable(
        target: SubCell,
        footprintSize: Int,
        blockedSubCells: Set<SubCell>,
        config: GameConfig
    ): SubCell? {
        if (isWalkable(target, footprintSize, blockedSubCells, config)) return target
        for (radius in 1..6) {
            var best: SubCell? = null
            var bestDist = Float.MAX_VALUE
            for (dy in -radius..radius) {
                for (dx in -radius..radius) {
                    if (abs(dx) != radius && abs(dy) != radius) continue
                    val candidate = SubCell(target.x + dx, target.y + dy)
                    if (isWalkable(candidate, footprintSize, blockedSubCells, config)) {
                        val d = candidate.euclideanDistanceTo(target)
                        if (d < bestDist) {
                            bestDist = d
                            best = candidate
                        }
                    }
                }
            }
            if (best != null) return best
        }
        return null
    }

    /** 8-directional A* pathfinder returning steps AFTER [start] up to [goal]. */
    fun findPathAStar(
        start: SubCell,
        goal: SubCell,
        maxSearchSteps: Int,
        footprintSize: Int,
        blockedSubCells: Set<SubCell>,
        config: GameConfig = GameConfig()
    ): List<SubCell> {
        if (start == goal) return emptyList()

        data class Node(val cell: SubCell, val g: Float, val f: Float, val steps: Int)

        val open = PriorityQueue<Node>(compareBy { it.f })
        val cameFrom = HashMap<SubCell, SubCell>()
        val bestG = HashMap<SubCell, Float>()

        bestG[start] = 0f
        open.add(Node(start, 0f, start.euclideanDistanceTo(goal), 0))

        val dirs = arrayOf(
            intArrayOf(1, 0), intArrayOf(-1, 0), intArrayOf(0, 1), intArrayOf(0, -1),
            intArrayOf(1, 1), intArrayOf(1, -1), intArrayOf(-1, 1), intArrayOf(-1, -1)
        )

        var closestReached = start
        var closestDist = start.euclideanDistanceTo(goal)

        while (open.isNotEmpty()) {
            val current = open.poll()
            if (current.cell == goal) {
                return reconstructPath(cameFrom, goal)
            }
            val distToGoal = current.cell.euclideanDistanceTo(goal)
            if (distToGoal < closestDist) {
                closestDist = distToGoal
                closestReached = current.cell
            }
            if (current.steps >= maxSearchSteps) continue

            for (d in dirs) {
                val nx = current.cell.x + d[0]
                val ny = current.cell.y + d[1]
                val next = SubCell(nx, ny)
                if (!isWalkable(next, footprintSize, blockedSubCells, config)) continue

                // Prevent corner-cutting diagonally through tight obstacle corners
                if (d[0] != 0 && d[1] != 0) {
                    val sideA = SubCell(current.cell.x + d[0], current.cell.y)
                    val sideB = SubCell(current.cell.x, current.cell.y + d[1])
                    if (sideA in blockedSubCells || sideB in blockedSubCells) continue
                }

                val stepCost = if (d[0] != 0 && d[1] != 0) 1.414f else 1.0f
                val tentativeG = current.g + stepCost
                if (tentativeG < (bestG[next] ?: Float.MAX_VALUE)) {
                    bestG[next] = tentativeG
                    cameFrom[next] = current.cell
                    open.add(Node(next, tentativeG, tentativeG + next.euclideanDistanceTo(goal), current.steps + 1))
                }
            }
        }

        return if (closestReached != start) reconstructPath(cameFrom, closestReached) else emptyList()
    }

    private fun reconstructPath(cameFrom: Map<SubCell, SubCell>, end: SubCell): List<SubCell> {
        val result = ArrayList<SubCell>()
        var cur: SubCell? = end
        while (cur != null && cur in cameFrom) {
            result.add(cur)
            cur = cameFrom[cur]
        }
        result.reverse()
        return result
    }
}
