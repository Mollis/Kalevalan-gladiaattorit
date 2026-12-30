package com.kalevalagladiators.render

import android.opengl.Matrix
import com.google.android.filament.Camera
import com.kalevalagladiators.core.grid.WorldPos
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Adjustable elevated 3D camera centered behind the selected gladiator.
 * Supports smooth focus transitions, 1-finger orbit/tilt on empty ground,
 * 2-finger pinch zoom, Behind/Top presets, and exact screen-to-floor raycasting.
 */
class ArenaCameraController {

    enum class Preset { BEHIND_CHARACTER, OVERHEAD }

    // Current smoothed state
    private var curTargetX = 0f
    private var curTargetZ = 5f
    private var curYawDeg = 0f       // 0° = camera on +Z looking toward -Z (behind player team)
    private var curPitchDeg = 40f    // Elevated angle from ground
    private var curDistance = 12.5f

    // Desired target state
    var desiredTargetX = 0f
    var desiredTargetZ = 5f
    var desiredYawDeg = 0f
    var desiredPitchDeg = 40f
    var desiredDistance = 12.5f

    var activePreset: Preset = Preset.BEHIND_CHARACTER
        private set

    fun focusOn(worldPos: WorldPos, immediate: Boolean = false) {
        desiredTargetX = worldPos.x
        desiredTargetZ = worldPos.z
        if (immediate) {
            curTargetX = desiredTargetX
            curTargetZ = desiredTargetZ
        }
    }

    fun applyPreset(preset: Preset, focusPos: WorldPos) {
        activePreset = preset
        when (preset) {
            Preset.BEHIND_CHARACTER -> {
                desiredTargetX = focusPos.x
                desiredTargetZ = focusPos.z
                desiredYawDeg = 0f
                desiredPitchDeg = 40f
                desiredDistance = 12.5f
            }
            Preset.OVERHEAD -> {
                desiredTargetX = 0f
                desiredTargetZ = 0f
                desiredYawDeg = 0f
                desiredPitchDeg = 72f
                desiredDistance = 30.5f
            }
        }
    }

    fun orbitBy(deltaYawDeg: Float, deltaPitchDeg: Float) {
        desiredYawDeg = (desiredYawDeg + deltaYawDeg) % 360f
        desiredPitchDeg = (desiredPitchDeg + deltaPitchDeg).coerceIn(22f, 76f)
    }

    fun zoomBy(scaleFactor: Float) {
        if (scaleFactor <= 0f) return
        desiredDistance = (desiredDistance / scaleFactor).coerceIn(6.5f, 38f)
    }

    fun panByScreenDelta(dxPx: Float, dyPx: Float, viewWidth: Int) {
        if (viewWidth <= 0) return
        val speed = curDistance * 0.0014f
        val yawRad = curYawDeg * PI / 180.0
        val rightX = cos(yawRad).toFloat()
        val rightZ = -sin(yawRad).toFloat()
        val fwdX = -sin(yawRad).toFloat()
        val fwdZ = -cos(yawRad).toFloat()

        desiredTargetX = (desiredTargetX - rightX * dxPx * speed + fwdX * dyPx * speed).coerceIn(-15f, 15f)
        desiredTargetZ = (desiredTargetZ - rightZ * dxPx * speed + fwdZ * dyPx * speed).coerceIn(-15f, 15f)
    }

    /** Smoothly updates camera transform each frame (60fps). */
    fun update(camera: Camera, dtSeconds: Float) {
        val alpha = (dtSeconds * 9f).coerceIn(0.05f, 1f)
        curTargetX += (desiredTargetX - curTargetX) * alpha
        curTargetZ += (desiredTargetZ - curTargetZ) * alpha
        curYawDeg += shortestAngleDelta(curYawDeg, desiredYawDeg) * alpha
        curPitchDeg += (desiredPitchDeg - curPitchDeg) * alpha
        curDistance += (desiredDistance - curDistance) * alpha

        val yawRad = Math.toRadians(curYawDeg.toDouble())
        val pitchRad = Math.toRadians(curPitchDeg.toDouble())

        val horiz = curDistance * cos(pitchRad)
        val eyeX = curTargetX + horiz * sin(yawRad)
        val eyeY = 0.8 + curDistance * sin(pitchRad)
        val eyeZ = curTargetZ + horiz * cos(yawRad)

        camera.lookAt(
            eyeX, eyeY, eyeZ,
            curTargetX.toDouble(), 0.4, curTargetZ.toDouble(),
            0.0, 1.0, 0.0
        )
    }

    /**
     * Unprojects a screen touch (px) analytically onto the y = 0 arena floor plane.
     * Avoids Filament reverse-Z infinite-far-plane matrix inversion issues.
     */
    fun screenToFloor(
        touchX: Float,
        touchY: Float,
        viewWidth: Int,
        viewHeight: Int,
        @Suppress("UNUSED_PARAMETER") camera: Camera
    ): WorldPos? {
        if (viewWidth <= 0 || viewHeight <= 0) return null

        val yawRad = Math.toRadians(curYawDeg.toDouble())
        val pitchRad = Math.toRadians(curPitchDeg.toDouble())

        val horiz = curDistance * cos(pitchRad)
        val eyeX = (curTargetX + horiz * sin(yawRad)).toFloat()
        val eyeY = (0.8 + curDistance * sin(pitchRad)).toFloat()
        val eyeZ = (curTargetZ + horiz * cos(yawRad)).toFloat()

        // Forward vector from eye to look-at target (curTargetX, 0.4, curTargetZ)
        var fx = curTargetX - eyeX
        var fy = 0.4f - eyeY
        var fz = curTargetZ - eyeZ
        val fLen = kotlin.math.sqrt(fx * fx + fy * fy + fz * fz)
        if (fLen < 1e-5f) return null
        fx /= fLen; fy /= fLen; fz /= fLen

        // Right = normalize(forward x worldUp(0,1,0)) = (-fz, 0, fx) normalized
        var rx = -fz
        var ry = 0f
        var rz = fx
        val rLen = kotlin.math.sqrt(rx * rx + rz * rz)
        if (rLen < 1e-5f) return null
        rx /= rLen; rz /= rLen

        // True camera up = right x forward
        val ux = ry * fz - rz * fy
        val uy = rz * fx - rx * fz
        val uz = rx * fy - ry * fx

        val ndcX = (2f * touchX / viewWidth) - 1f
        val ndcY = 1f - (2f * touchY / viewHeight)
        val aspect = viewWidth.toFloat() / viewHeight.toFloat()
        val tanHalfFov = kotlin.math.tan(Math.toRadians(45.0 * 0.5)).toFloat()

        val rayX = fx + rx * (ndcX * aspect * tanHalfFov) + ux * (ndcY * tanHalfFov)
        val rayY = fy + ry * (ndcX * aspect * tanHalfFov) + uy * (ndcY * tanHalfFov)
        val rayZ = fz + rz * (ndcX * aspect * tanHalfFov) + uz * (ndcY * tanHalfFov)

        if (rayY >= -1e-4f) return null
        val t = -eyeY / rayY
        if (t <= 0f) return null

        return WorldPos(
            x = eyeX + rayX * t,
            y = 0f,
            z = eyeZ + rayZ * t
        )
    }

    private fun shortestAngleDelta(fromDeg: Float, toDeg: Float): Float {
        var diff = (toDeg - fromDeg) % 360f
        if (diff > 180f) diff -= 360f
        if (diff < -180f) diff += 360f
        return diff
    }
}
