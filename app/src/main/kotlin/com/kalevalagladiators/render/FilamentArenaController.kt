package com.kalevalagladiators.render

import android.annotation.SuppressLint
import android.opengl.Matrix
import android.os.Build
import android.util.Log
import android.view.Choreographer
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import android.view.Surface
import android.view.TextureView
import com.google.android.filament.Camera
import com.google.android.filament.Engine
import com.google.android.filament.EntityManager
import com.google.android.filament.Filament
import com.google.android.filament.IndirectLight
import com.google.android.filament.LightManager
import com.google.android.filament.MaterialInstance
import com.google.android.filament.RenderableManager
import com.google.android.filament.Renderer
import com.google.android.filament.Scene
import com.google.android.filament.Skybox
import com.google.android.filament.SwapChain
import com.google.android.filament.View
import com.google.android.filament.Viewport
import com.google.android.filament.android.DisplayHelper
import com.google.android.filament.android.UiHelper
import com.kalevalagladiators.core.grid.GridMath
import com.kalevalagladiators.core.grid.SubCell
import com.kalevalagladiators.core.grid.WorldPos
import com.kalevalagladiators.core.los.LoSResult
import com.kalevalagladiators.core.model.ArenaDefinition
import com.kalevalagladiators.core.model.BattleEvent
import com.kalevalagladiators.core.model.BattleState
import com.kalevalagladiators.core.model.ClassId
import com.kalevalagladiators.core.model.ClassRole
import com.kalevalagladiators.core.model.DefaultContentRegistry
import com.kalevalagladiators.core.model.GladiatorOrder
import com.kalevalagladiators.core.model.GladiatorState
import com.kalevalagladiators.core.model.ObstacleType
import com.kalevalagladiators.core.model.TeamSide
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.sin

data class RenderSnapshot(
    val battleState: BattleState,
    val selectedGladiatorId: String?,
    val targetedUnitId: String?,
    val targetedGroundCell: SubCell?,
    val aoeRadiusSubCells: Int,
    val selectedAbilityRangeSubCells: Int,
    val playerOrders: Map<String, GladiatorOrder>,
    val activeLoS: LoSResult?
)

interface ArenaInteractionListener {
    fun onSelectGladiator(unitId: String)
    fun onTapEnemyOrAlly(unitId: String)
    fun onDragMoveUpdate(unitId: String, targetCell: SubCell)
    fun onTapGroundCell(cell: SubCell)
}

/**
 * Owns the Google Filament 3D Engine, Epic Kalevala 16x16 (48x48) arena scene,
 * stylized 3D gladiators, drag-to-move ribbons, live LoS ray, Runolaulu ground halos,
 * and smooth WeGo playback animations.
 */
class FilamentArenaController(
    private val textureView: TextureView,
    private val listener: ArenaInteractionListener
) {
    private val choreographer = Choreographer.getInstance()
    private val displayHelper = DisplayHelper(textureView.context)
    private val uiHelper = UiHelper(UiHelper.ContextErrorPolicy.DONT_CHECK)
    val cameraController = ArenaCameraController()
    private var loggedFirstFrame = false

    private lateinit var engine: Engine
    private lateinit var renderer: Renderer
    private lateinit var scene: Scene
    private lateinit var view: View
    private lateinit var camera: Camera
    private lateinit var materials: KalevalaMaterialLibrary
    private var swapChain: SwapChain? = null

    private var skybox: Skybox? = null
    private var indirectLight: IndirectLight? = null
    private val lightEntities = ArrayList<Int>()
    private val staticEntities = ArrayList<Int>()
    private val obstacleEntities = LinkedHashMap<String, List<Int>>()

    // Shared procedural meshes
    private lateinit var unitBoxMesh: FilamentMesh
    private lateinit var tileMesh: FilamentMesh
    private lateinit var cylinderMesh: FilamentMesh
    private lateinit var taperedPillarMesh: FilamentMesh
    private lateinit var ringMesh: FilamentMesh
    private lateinit var quadMesh: FilamentMesh
    private val allMeshes = ArrayList<FilamentMesh>()

    // Dynamic unit visual handles
    private data class UnitVisual(
        val id: String,
        val rootEntity: Int,
        val childEntities: List<Int>,
        val bodyMat: MaterialInstance,
        val runeRingEntity: Int,
        val runeRingMat: MaterialInstance,
        var curWorldX: Float,
        var curWorldZ: Float,
        var curYawDeg: Float
    )
    private val unitVisuals = LinkedHashMap<String, UnitVisual>()

    // Pooled overlay entities (Selection ring, 3x3 subgrid pads, Drag path dots, Destination ring, LoS beam, AoE ring)
    private var selectionRingEntity: Int = 0
    private var reachRingEntity: Int = 0
    private var targetRingEntity: Int = 0
    private var destRingEntity: Int = 0
    private var aoeRingEntity: Int = 0
    private var losBeamEntity: Int = 0
    private lateinit var losBeamMat: MaterialInstance
    private val subGridPadEntities = ArrayList<Int>()
    private val pathNodeEntities = ArrayList<Int>()

    // Current scene state & playback animation state
    private var builtArenaId: String? = null
    private var latestSnapshot: RenderSnapshot? = null
    private var isResumed = false
    private var isDestroyed = false
    private var lastFrameNanos = 0L
    private var elapsedSec = 0f

    // Smooth movement & flash animation state after READY
    private var animTimer = 0f
    private var animDuration = 0f
    private val animPaths = HashMap<String, List<WorldPos>>()
    private val flashUnits = HashSet<String>()

    // Touch gesture tracking
    private var draggingUnitId: String? = null
    private var isOrbitingCamera = false
    private var touchDownX = 0f
    private var touchDownY = 0f
    private var lastTouchX = 0f
    private var lastTouchY = 0f
    private var movedBeyondTap = false
    private var isPinching = false

    private val scaleDetector = ScaleGestureDetector(
        textureView.context,
        object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
            override fun onScaleBegin(detector: ScaleGestureDetector): Boolean {
                isPinching = true
                draggingUnitId = null
                isOrbitingCamera = false
                return true
            }

            override fun onScale(detector: ScaleGestureDetector): Boolean {
                cameraController.zoomBy(detector.scaleFactor)
                return true
            }

            override fun onScaleEnd(detector: ScaleGestureDetector) {
                isPinching = false
            }
        }
    )

    private val frameCallback = object : Choreographer.FrameCallback {
        override fun doFrame(frameTimeNanos: Long) {
            if (!isResumed || isDestroyed) return
            choreographer.postFrameCallback(this)

            val dt = if (lastFrameNanos == 0L) 0.016f else {
                ((frameTimeNanos - lastFrameNanos) / 1_000_000_000.0).toFloat().coerceIn(0.001f, 0.05f)
            }
            lastFrameNanos = frameTimeNanos
            elapsedSec += dt

            updateAnimations(dt)
            cameraController.update(camera, dt)

            val sc = swapChain ?: return
            if (uiHelper.isReadyToRender && renderer.beginFrame(sc, frameTimeNanos)) {
                renderer.render(view)
                renderer.endFrame()
                if (!loggedFirstFrame) {
                    loggedFirstFrame = true
                    Log.i("Kalevala3D", "First Filament 3D frame rendered! viewport=${view.viewport.width}x${view.viewport.height}")
                }
            }
        }
    }

    init {
        ensureFilamentInit()
        initFilament()
        setupTouchHandling()
    }

    private fun initFilament() {
        engine = Engine.create()
        renderer = engine.createRenderer()
        scene = engine.createScene()
        view = engine.createView()

        val isEmulator = isAndroidEmulator()
        val camEntity = EntityManager.get().create()
        camera = engine.createCamera(camEntity)
        if (isEmulator) {
            // Brighter exposure for software SwiftShader path (no ACES post-process gamma curve)
            camera.setExposure(5.6f, 1f / 60f, 200f)
        } else {
            // Balanced Nordic twilight exposure for hardware GPUs (e.g. Galaxy S25 Adreno)
            camera.setExposure(11f, 1f / 100f, 100f)
        }

        view.scene = scene
        view.camera = camera
        val clearOpts = Renderer.ClearOptions()
        clearOpts.clear = true
        clearOpts.setClearColor(0.08, 0.11, 0.17, 1.0)
        renderer.clearOptions = clearOpts
        // SwiftShader software GLES in Android Emulator has a known post-processing LUT bug;
        // keep full ACES post-processing & real-time shadows enabled on physical devices!
        view.isPostProcessingEnabled = !isEmulator
        view.isShadowingEnabled = !isEmulator

        materials = KalevalaMaterialLibrary(engine)

        // Build shared procedural meshes
        unitBoxMesh = ProceduralMeshFactory.createBox(engine, 1f, 1f, 1f).also { allMeshes.add(it) }
        tileMesh = ProceduralMeshFactory.createBox(engine, 1.44f, 0.16f, 1.44f).also { allMeshes.add(it) }
        cylinderMesh = ProceduralMeshFactory.createCylinder(engine, 0.5f, 0.5f, 1f, 14).also { allMeshes.add(it) }
        taperedPillarMesh = ProceduralMeshFactory.createCylinder(engine, 0.55f, 0.40f, 1f, 8).also { allMeshes.add(it) }
        ringMesh = ProceduralMeshFactory.createFlatRing(engine, 0.72f, 1.0f, 24).also { allMeshes.add(it) }
        quadMesh = ProceduralMeshFactory.createFlatQuad(engine, 1f, 1f).also { allMeshes.add(it) }

        setupLightingAndSky()
        setupOverlayPools()

        uiHelper.renderCallback = object : UiHelper.RendererCallback {
            override fun onNativeWindowChanged(surface: Surface) {
                Log.i("Kalevala3D", "onNativeWindowChanged: surface valid=${surface.isValid}")
                swapChain?.let { engine.destroySwapChain(it) }
                swapChain = engine.createSwapChain(surface, uiHelper.swapChainFlags)
                textureView.display?.let { displayHelper.attach(renderer, it) }
            }

            override fun onDetachedFromSurface() {
                displayHelper.detach()
                swapChain?.let {
                    engine.destroySwapChain(it)
                    engine.flushAndWait()
                    swapChain = null
                }
            }

            override fun onResized(width: Int, height: Int) {
                Log.i("Kalevala3D", "onResized: ${width}x${height}")
                view.viewport = Viewport(0, 0, width, height)
                val aspect = width.toDouble() / height.coerceAtLeast(1).toDouble()
                camera.setProjection(45.0, aspect, 0.5, 120.0, Camera.Fov.VERTICAL)
            }
        }
        uiHelper.attachTo(textureView)
    }

    private fun setupLightingAndSky() {
        // Clear color provides deep Nordic twilight sky backdrop (reliable across hardware & emulator)
        skybox = null

        // Soft 3-band spherical harmonics ambient IBL (cool Nordic sky top, warm earth bounce bottom)
        val sh = floatArrayOf(
            0.65f, 0.68f, 0.78f,
            0.10f, 0.12f, 0.18f,
            0.22f, 0.18f, 0.14f,
            0.04f, 0.04f, 0.05f,
            0.0f, 0.0f, 0.0f,
            0.0f, 0.0f, 0.0f,
            0.0f, 0.0f, 0.0f,
            0.0f, 0.0f, 0.0f,
            0.0f, 0.0f, 0.0f
        )
        indirectLight = IndirectLight.Builder()
            .irradiance(3, sh)
            .intensity(42_000f)
            .build(engine)
        scene.indirectLight = indirectLight

        // Main Nordic golden-hour directional sun with crisp shadows
        val sunEntity = EntityManager.get().create()
        LightManager.Builder(LightManager.Type.DIRECTIONAL)
            .color(1.0f, 0.93f, 0.82f)
            .intensity(120_000f)
            .direction(-0.40f, -0.82f, -0.40f)
            .castShadows(true)
            .build(engine, sunEntity)
        scene.addEntity(sunEntity)
        lightEntities.add(sunEntity)

        // Cool rim directional light from the north (-Z) for dramatic silhouettes
        val rimEntity = EntityManager.get().create()
        LightManager.Builder(LightManager.Type.DIRECTIONAL)
            .color(0.62f, 0.82f, 1.0f)
            .intensity(45_000f)
            .direction(0.35f, -0.55f, 0.75f)
            .castShadows(false)
            .build(engine, rimEntity)
        scene.addEntity(rimEntity)
        lightEntities.add(rimEntity)
    }

    private fun setupOverlayPools() {
        val selMat = materials.createOverlayInstance(0xFFF3CA6E, 0.92f)
        selectionRingEntity = createOverlayEntity(ringMesh, selMat)

        val reachMat = materials.createOverlayInstance(0xFF5CE1E6, 0.36f)
        reachRingEntity = createOverlayEntity(ringMesh, reachMat)

        val tgtMat = materials.createOverlayInstance(0xFFE8564A, 0.92f)
        targetRingEntity = createOverlayEntity(ringMesh, tgtMat)

        val destMat = materials.createOverlayInstance(0xFFD9A441, 0.90f)
        destRingEntity = createOverlayEntity(ringMesh, destMat)

        val aoeMat = materials.createOverlayInstance(0xFF5CE1E6, 0.55f)
        aoeRingEntity = createOverlayEntity(ringMesh, aoeMat)

        losBeamMat = materials.createOverlayInstance(0xFF47A86A, 0.85f)
        losBeamEntity = createOverlayEntity(quadMesh, losBeamMat)

        // 9 subtle 3x3 sub-grid pads shown on selected gladiator's current major tile
        val subPadMat = materials.createOverlayInstance(0xFF5CE1E6, 0.24f)
        repeat(9) {
            subGridPadEntities.add(createOverlayEntity(quadMesh, subPadMat))
        }

        // 24 pooled golden path nodes for drag-to-move ribbon
        val pathMat = materials.createOverlayInstance(0xFFF3CA6E, 0.82f)
        repeat(24) {
            pathNodeEntities.add(createOverlayEntity(quadMesh, pathMat))
        }

        hideAllOverlays()
    }

    private fun createOverlayEntity(mesh: FilamentMesh, mat: MaterialInstance): Int {
        val entity = EntityManager.get().create()
        engine.transformManager.create(entity)
        RenderableManager.Builder(1)
            .boundingBox(mesh.boundingBox)
            .geometry(0, RenderableManager.PrimitiveType.TRIANGLES, mesh.vertexBuffer, mesh.indexBuffer, 0, mesh.indexCount)
            .material(0, mat)
            .castShadows(false)
            .receiveShadows(false)
            .build(engine, entity)
        scene.addEntity(entity)
        return entity
    }

    fun applySnapshot(snapshot: RenderSnapshot) {
        val prevArenaId = builtArenaId
        latestSnapshot = snapshot

        if (prevArenaId != snapshot.battleState.arena.id) {
            rebuildArenaGeometry(snapshot.battleState.arena, snapshot.battleState.config)
            builtArenaId = snapshot.battleState.arena.id
            clearUnitVisuals()
        } else {
            syncDestructibleObstacles(snapshot.battleState.arena)
        }

        syncUnitVisuals(snapshot.battleState)
        syncOverlays(snapshot)

        // Focus camera smoothly on selected gladiator when in Behind preset
        if (cameraController.activePreset == ArenaCameraController.Preset.BEHIND_CHARACTER) {
            val sel = snapshot.selectedGladiatorId?.let { snapshot.battleState.gladiatorById(it) }
            if (sel != null) {
                cameraController.focusOn(GridMath.subCellToWorld(sel.position, snapshot.battleState.config), immediate = prevArenaId == null)
            }
        }
    }

    /** Triggers smooth 3D playback for Phase 1 combat flashes & Phase 2 simultaneous sub-grid movement. */
    fun playResolutionAnimation(prevState: BattleState, nextState: BattleState, events: List<BattleEvent>) {
        animPaths.clear()
        flashUnits.clear()

        for (ev in events) {
            when (ev) {
                is BattleEvent.MovementCompleted -> {
                    val pts = ArrayList<WorldPos>(ev.pathTaken.size + 1)
                    pts.add(GridMath.subCellToWorld(ev.from, nextState.config))
                    for (c in ev.pathTaken) {
                        pts.add(GridMath.subCellToWorld(c, nextState.config))
                    }
                    animPaths[ev.unitId] = pts
                }
                is BattleEvent.ChargeMoved -> {
                    animPaths[ev.unitId] = listOf(
                        GridMath.subCellToWorld(ev.from, nextState.config),
                        GridMath.subCellToWorld(ev.to, nextState.config)
                    )
                }
                is BattleEvent.AttackResolved -> {
                    if (ev.hit) flashUnits.add(ev.targetId)
                }
                is BattleEvent.AreaSpellCast -> {
                    flashUnits.addAll(ev.affectedIds)
                }
                else -> Unit
            }
        }

        // Start visuals from previous positions so they glide cleanly to next positions
        for (u in prevState.gladiators) {
            val vis = unitVisuals[u.id] ?: continue
            val startWorld = GridMath.subCellToWorld(u.position, prevState.config)
            vis.curWorldX = startWorld.x
            vis.curWorldZ = startWorld.z
        }

        animTimer = 0f
        animDuration = 0.78f
    }

    fun toggleCameraPreset() {
        val snap = latestSnapshot ?: return
        val focusUnit = snap.selectedGladiatorId?.let { snap.battleState.gladiatorById(it) }
            ?: snap.battleState.aliveGladiators(TeamSide.PLAYER).firstOrNull()
        val focusPos = focusUnit?.let { GridMath.subCellToWorld(it.position, snap.battleState.config) }
            ?: WorldPos(0f, 0f, 0f)

        val next = if (cameraController.activePreset == ArenaCameraController.Preset.BEHIND_CHARACTER) {
            ArenaCameraController.Preset.OVERHEAD
        } else {
            ArenaCameraController.Preset.BEHIND_CHARACTER
        }
        cameraController.applyPreset(next, focusPos)
    }

    private fun rebuildArenaGeometry(arena: ArenaDefinition, config: com.kalevalagladiators.core.config.GameConfig) {
        for (e in staticEntities) {
            scene.remove(e)
            engine.destroyEntity(e)
            EntityManager.get().destroy(e)
        }
        staticEntities.clear()
        obstacleEntities.clear()

        val tm = engine.transformManager
        val floorMatA = materials.createLitInstance(arena.floorColorHex, roughness = 0.88f, metallic = 0.04f)
        val floorMatB = materials.createLitInstance(arena.altFloorColorHex, roughness = 0.90f, metallic = 0.04f)
        val rimMat = materials.createLitInstance(arena.rimColorHex, roughness = 0.80f, metallic = 0.10f)

        val gridW = arena.majorGridWidth
        val gridH = arena.majorGridHeight
        val tileM = config.majorTileMeters
        val halfW = gridW * tileM * 0.5f
        val halfH = gridH * tileM * 0.5f

        // Dynamic gridW x gridH major tiles (e.g. 20x20 => 30m x 30m)
        for (ty in 0 until gridH) {
            for (tx in 0 until gridW) {
                val wx = (tx + 0.5f) * tileM - halfW
                val wz = (ty + 0.5f) * tileM - halfH
                val mat = if ((tx + ty) % 2 == 0) floorMatA else floorMatB
                val ent = spawnLitEntity(tileMesh, mat, receiveShadows = true, castShadows = false)
                val xform = FloatArray(16)
                Matrix.setIdentityM(xform, 0)
                Matrix.translateM(xform, 0, wx, -0.16f, wz)
                tm.setTransform(tm.getInstance(ent), xform)
                staticEntities.add(ent)
            }
        }

        // Arena carved border walls scaled dynamically to arena size
        val wallThick = 0.7f
        val wallSpecs = listOf(
            floatArrayOf(0f, 0f, -(halfH + wallThick * 0.5f), gridW * tileM + wallThick * 2f, 0.95f, wallThick),
            floatArrayOf(0f, 0f, +(halfH + wallThick * 0.5f), gridW * tileM + wallThick * 2f, 0.95f, wallThick),
            floatArrayOf(-(halfW + wallThick * 0.5f), 0f, 0f, wallThick, 0.95f, gridH * tileM),
            floatArrayOf(+(halfW + wallThick * 0.5f), 0f, 0f, wallThick, 0.95f, gridH * tileM)
        )
        for (s in wallSpecs) {
            val ent = spawnLitEntity(unitBoxMesh, rimMat, receiveShadows = true, castShadows = true)
            setEntityTRS(ent, s[0], s[1], s[2], 0f, s[3], s[4], s[5])
            staticEntities.add(ent)
        }

        // 3D Obstacles
        val stoneMat = materials.createLitInstance(0xFF5A6068, roughness = 0.85f, metallic = 0.08f)
        val timberMat = materials.createLitInstance(0xFF6B4A2E, roughness = 0.90f, metallic = 0.02f)
        val iceMat = materials.createLitInstance(0xFF77C8E6, roughness = 0.25f, metallic = 0.15f, emissiveHex = 0xFF3498B8, emissiveIntensity = 0.45f)
        val ironMat = materials.createLitInstance(0xFF424A54, roughness = 0.45f, metallic = 0.35f)
        val emberMat = materials.createLitInstance(0xFFFF8A33, roughness = 0.40f, metallic = 0.0f, emissiveHex = 0xFFFF6A1A, emissiveIntensity = 3.2f)

        val arenaConfig = config.copy(majorGridWidth = gridW, majorGridHeight = gridH)
        for (obs in arena.obstacles) {
            if (obs.destructible && obs.currentHp <= 0) continue
            val center = GridMath.subCellToWorld(obs.majorTile.centerSubCell(config.subCellsPerMajor), arenaConfig)
            val obsParts = ArrayList<Int>()
            when (obs.type) {
                ObstacleType.RUNESTONE_PILLAR -> {
                    val pillar = spawnLitEntity(taperedPillarMesh, stoneMat)
                    setEntityTRS(pillar, center.x, 0f, center.z, 0f, 1.15f, obs.heightMeters, 1.15f)
                    obsParts.add(pillar)

                    val bandMat = materials.createLitInstance(0xFF5CE1E6, roughness = 0.3f, metallic = 0.2f, emissiveHex = 0xFF5CE1E6, emissiveIntensity = 1.6f)
                    val band = spawnLitEntity(cylinderMesh, bandMat, castShadows = false)
                    setEntityTRS(band, center.x, obs.heightMeters * 0.72f, center.z, 0f, 0.95f, 0.14f, 0.95f)
                    obsParts.add(band)
                }
                ObstacleType.BOULDER -> {
                    val rock = spawnLitEntity(taperedPillarMesh, stoneMat)
                    setEntityTRS(rock, center.x, 0f, center.z, 25f, 1.35f, obs.heightMeters * 0.85f, 1.25f)
                    obsParts.add(rock)
                }
                ObstacleType.FELLED_TIMBER -> {
                    val log = spawnLitEntity(unitBoxMesh, timberMat)
                    setEntityTRS(log, center.x, 0f, center.z, 18f, 1.45f, obs.heightMeters * 0.65f, 0.72f)
                    obsParts.add(log)
                }
                ObstacleType.ICE_MONOLITH -> {
                    val ice = spawnLitEntity(taperedPillarMesh, iceMat)
                    setEntityTRS(ice, center.x, 0f, center.z, 15f, 1.15f, obs.heightMeters, 1.15f)
                    obsParts.add(ice)
                }
                ObstacleType.FORGE_ANVIL -> {
                    val anvil = spawnLitEntity(unitBoxMesh, ironMat)
                    setEntityTRS(anvil, center.x, 0f, center.z, 0f, 1.25f, obs.heightMeters * 0.75f, 0.82f)
                    obsParts.add(anvil)
                }
                ObstacleType.BRAZIER -> {
                    val stand = spawnLitEntity(taperedPillarMesh, ironMat)
                    setEntityTRS(stand, center.x, 0f, center.z, 0f, 0.85f, obs.heightMeters * 0.8f, 0.85f)
                    obsParts.add(stand)

                    val flame = spawnLitEntity(cylinderMesh, emberMat, castShadows = false)
                    setEntityTRS(flame, center.x, obs.heightMeters * 0.76f, center.z, 0f, 0.62f, 0.35f, 0.62f)
                    obsParts.add(flame)
                }
            }
            staticEntities.addAll(obsParts)
            obstacleEntities[obs.id] = obsParts
        }
    }

    private fun syncDestructibleObstacles(arena: ArenaDefinition) {
        for (obs in arena.obstacles) {
            if (obs.destructible && obs.currentHp <= 0) {
                obstacleEntities[obs.id]?.forEach { hideEntity(it) }
            }
        }
    }

    private fun syncUnitVisuals(state: BattleState) {
        for (unit in state.gladiators) {
            val vis = unitVisuals.getOrPut(unit.id) { createUnitVisual(unit, state) }
            val targetWorld = GridMath.subCellToWorld(unit.position, state.config)

            // If no active movement animation, snap cleanly to logical position
            if (animDuration <= 0f || unit.id !in animPaths) {
                vis.curWorldX = targetWorld.x
                vis.curWorldZ = targetWorld.z
            }

            // Visual facing (purely stylistic: melee faces target, casters face cast/forward)
            val faceCell = unit.facingTarget ?: SubCell(
                unit.position.x,
                if (unit.team == TeamSide.PLAYER) 0 else state.config.subGridHeight - 1
            )
            val faceWorld = GridMath.subCellToWorld(faceCell, state.config)
            val dx = faceWorld.x - vis.curWorldX
            val dz = faceWorld.z - vis.curWorldZ
            if (hypot(dx.toDouble(), dz.toDouble()) > 0.05) {
                vis.curYawDeg = Math.toDegrees(atan2(dx.toDouble(), dz.toDouble())).toFloat()
            }

            updateUnitTransform(vis, unit)
        }
    }

    private fun createUnitVisual(unit: GladiatorState, state: BattleState): UnitVisual {
        val cls = DefaultContentRegistry.classes[unit.classId]
        val primaryHex = cls?.primaryColorHex ?: 0xFF4A6B89
        val accentHex = cls?.accentColorHex ?: 0xFFD9A441
        val teamHex = if (unit.team == TeamSide.PLAYER) 0xFF4DA3FF else 0xFFE8564A

        val tm = engine.transformManager
        val root = EntityManager.get().create()
        tm.create(root)
        val rootInst = tm.getInstance(root)

        val children = ArrayList<Int>()
        fun attachChild(mesh: FilamentMesh, mat: MaterialInstance, tx: Float, ty: Float, tz: Float, sx: Float, sy: Float, sz: Float, rotZ: Float = 0f): Int {
            val e = spawnLitEntity(mesh, mat)
            val m = FloatArray(16)
            Matrix.setIdentityM(m, 0)
            Matrix.translateM(m, 0, tx, ty, tz)
            if (rotZ != 0f) Matrix.rotateM(m, 0, rotZ, 0f, 0f, 1f)
            Matrix.scaleM(m, 0, sx, sy, sz)
            tm.setTransform(tm.getInstance(e), m)
            tm.setParent(tm.getInstance(e), rootInst)
            children.add(e)
            return e
        }

        val bodyMat = materials.createLitInstance(primaryHex, roughness = 0.55f, metallic = 0.12f)
        val accentMat = materials.createLitInstance(accentHex, roughness = 0.38f, metallic = 0.22f)
        val skinMat = materials.createLitInstance(0xFFE0BA9B, roughness = 0.75f, metallic = 0.0f)
        val teamBaseMat = materials.createLitInstance(teamHex, roughness = 0.40f, metallic = 0.15f, emissiveHex = teamHex, emissiveIntensity = 0.55f)

        // Base plinth ring
        attachChild(cylinderMesh, teamBaseMat, 0f, 0.01f, 0f, 0.88f, 0.11f, 0.88f)
        // Armored torso
        attachChild(cylinderMesh, bodyMat, 0f, 0.12f, 0f, 0.62f, 0.92f, 0.52f)
        // Shoulders / Pauldrons
        attachChild(unitBoxMesh, accentMat, 0f, 0.84f, 0f, 0.76f, 0.22f, 0.42f)
        // Head / Helm
        attachChild(cylinderMesh, skinMat, 0f, 1.06f, 0f, 0.40f, 0.34f, 0.40f)
        attachChild(cylinderMesh, accentMat, 0f, 1.24f, 0f, 0.44f, 0.16f, 0.44f)

        // Class-specific silhouette weapon / gear!
        when (cls?.role) {
            ClassRole.TANK -> {
                // Heavy Kalevala shield on left arm + short sword on right
                attachChild(unitBoxMesh, accentMat, -0.44f, 0.36f, 0.22f, 0.12f, 0.78f, 0.58f)
                attachChild(unitBoxMesh, accentMat, 0.42f, 0.55f, 0.28f, 0.09f, 0.75f, 0.12f, rotZ = -12f)
            }
            ClassRole.MELEE -> {
                if (unit.classId == ClassId.SPEARWARDEN || unit.classId == ClassId.BEAR_BERSERKER) {
                    // Tall 2H Spear / Great-axe silhouette
                    attachChild(cylinderMesh, accentMat, 0.42f, 0.18f, 0.18f, 0.11f, 2.05f, 0.11f, rotZ = -8f)
                    attachChild(unitBoxMesh, accentMat, 0.50f, 1.92f, 0.18f, 0.26f, 0.34f, 0.08f, rotZ = -8f)
                } else {
                    // Dual blades (Blade Skirmisher)
                    attachChild(unitBoxMesh, accentMat, 0.42f, 0.52f, 0.24f, 0.08f, 0.65f, 0.10f, rotZ = -18f)
                    attachChild(unitBoxMesh, accentMat, -0.42f, 0.52f, 0.24f, 0.08f, 0.65f, 0.10f, rotZ = 18f)
                }
            }
            ClassRole.RANGED, ClassRole.RANGED_SUPPORT -> {
                // Bow / Ward staff silhouette
                attachChild(unitBoxMesh, accentMat, -0.40f, 0.38f, 0.22f, 0.09f, 1.25f, 0.14f, rotZ = 10f)
            }
            else -> {
                // Glowing Rune-Singer / Sorcerer / Healer staff with emissive orb!
                val orbMat = materials.createLitInstance(accentHex, roughness = 0.2f, metallic = 0.2f, emissiveHex = accentHex, emissiveIntensity = 2.8f)
                attachChild(cylinderMesh, accentMat, 0.42f, 0.14f, 0.16f, 0.10f, 1.75f, 0.10f)
                attachChild(cylinderMesh, orbMat, 0.42f, 1.88f, 0.16f, 0.32f, 0.30f, 0.32f)
            }
        }

        // Attached Runolaulu ground halo ring (hidden unless unit.activeVerse != null)
        val runeMat = materials.createOverlayInstance(0xFF5CE1E6, 0.78f)
        val runeRing = createOverlayEntity(ringMesh, runeMat)
        tm.setParent(tm.getInstance(runeRing), rootInst)
        children.add(runeRing)

        val world = GridMath.subCellToWorld(unit.position, state.config)
        return UnitVisual(
            id = unit.id,
            rootEntity = root,
            childEntities = children,
            bodyMat = bodyMat,
            runeRingEntity = runeRing,
            runeRingMat = runeMat,
            curWorldX = world.x,
            curWorldZ = world.z,
            curYawDeg = if (unit.team == TeamSide.PLAYER) 180f else 0f
        )
    }

    private fun updateUnitTransform(vis: UnitVisual, unit: GladiatorState) {
        val tm = engine.transformManager
        val m = FloatArray(16)
        Matrix.setIdentityM(m, 0)
        Matrix.translateM(m, 0, vis.curWorldX, 0f, vis.curWorldZ)
        Matrix.rotateM(m, 0, vis.curYawDeg, 0f, 1f, 0f)

        when {
            !unit.isAlive -> {
                // Defeated gladiator lies flat on the arena sand
                Matrix.translateM(m, 0, 0f, 0.14f, 0f)
                Matrix.rotateM(m, 0, 88f, 1f, 0f, 0f)
                Matrix.scaleM(m, 0, 0.85f, 0.85f, 0.85f)
            }
            unit.isKnockedDown -> {
                // Knocked down tilt!
                Matrix.translateM(m, 0, 0f, 0.18f, 0f)
                Matrix.rotateM(m, 0, 65f, 1f, 0f, 0f)
            }
        }
        tm.setTransform(tm.getInstance(vis.rootEntity), m)

        // Update Runolaulu / Mahtisäe ground halo
        val verse = unit.activeVerse
        if (unit.isAlive && verse != null) {
            val scale = 0.72f + verse.verseLevel * 0.25f + sin(elapsedSec * 4f) * 0.06f
            val color = if (verse.verseLevel >= 3) 0xFFF3CA6E else 0xFF5CE1E6
            materials.updateOverlayColor(vis.runeRingMat, color, 0.78f)
            setEntityTRS(vis.runeRingEntity, 0f, 0.04f, 0f, elapsedSec * 35f, scale, 1f, scale)
        } else {
            hideEntity(vis.runeRingEntity)
        }
    }

    private fun syncOverlays(snapshot: RenderSnapshot) {
        hideAllOverlays()
        val state = snapshot.battleState
        val selected = snapshot.selectedGladiatorId?.let { state.gladiatorById(it) }

        if (selected != null && selected.isAlive) {
            val selWorld = GridMath.subCellToWorld(selected.position, state.config)
            setEntityTRS(selectionRingEntity, selWorld.x, 0.05f, selWorld.z, 0f, 0.68f, 1f, 0.68f)

            // Live 3D Weapon / Spell Reach Ring around selected gladiator!
            if (snapshot.selectedAbilityRangeSubCells > 0) {
                val reachMeters = (snapshot.selectedAbilityRangeSubCells * state.config.subCellMeters).coerceAtMost(14f)
                setEntityTRS(reachRingEntity, selWorld.x, 0.032f, selWorld.z, 0f, reachMeters, 1f, reachMeters)
            }

            // Show subtle 3x3 precision sub-grid pads for the selected character's major tile!
            val major = selected.position.toMajorTile(state.config.subCellsPerMajor)
            var idx = 0
            for (dy in 0 until 3) {
                for (dx in 0 until 3) {
                    val sc = SubCell(major.x * 3 + dx, major.y * 3 + dy)
                    val w = GridMath.subCellToWorld(sc, state.config)
                    setEntityTRS(subGridPadEntities[idx++], w.x, 0.025f, w.z, 0f, 0.43f, 1f, 0.43f)
                }
            }
        }

        // Draw drag-to-move path nodes for selected character (or all player paths)
        val selOrder = selected?.let { snapshot.playerOrders[it.id] }
        val path = selOrder?.movePath.orEmpty()
        if (path.isNotEmpty()) {
            val stepStride = (path.size / pathNodeEntities.size.toFloat()).coerceAtLeast(1f)
            var nodeIdx = 0
            var pIdx = 0f
            while (nodeIdx < pathNodeEntities.size && pIdx.toInt() < path.size) {
                val cell = path[pIdx.toInt()]
                val w = GridMath.subCellToWorld(cell, state.config)
                setEntityTRS(pathNodeEntities[nodeIdx], w.x, 0.045f, w.z, 0f, 0.28f, 1f, 0.28f)
                nodeIdx++
                pIdx += stepStride
            }
            val destWorld = GridMath.subCellToWorld(path.last(), state.config)
            setEntityTRS(destRingEntity, destWorld.x, 0.055f, destWorld.z, 0f, 0.56f, 1f, 0.56f)
        }

        // Targeted or inspected unit ring & live 3D Line-of-Sight ray (supports fallen units too!)
        val targetUnit = snapshot.targetedUnitId?.let { state.gladiatorById(it) }
        if (targetUnit != null) {
            val tgtWorld = GridMath.subCellToWorld(targetUnit.position, state.config)
            setEntityTRS(targetRingEntity, tgtWorld.x, 0.055f, tgtWorld.z, 0f, 0.68f, 1f, 0.68f)

            if (targetUnit.isAlive && selected != null && selected.isAlive && selected.id != targetUnit.id) {
                val selWorld = GridMath.subCellToWorld(selected.position, state.config)
                val dx = tgtWorld.x - selWorld.x
                val dz = tgtWorld.z - selWorld.z
                val len = hypot(dx.toDouble(), dz.toDouble()).toFloat()
                if (len > 0.2f) {
                    val midX = (selWorld.x + tgtWorld.x) * 0.5f
                    val midZ = (selWorld.z + tgtWorld.z) * 0.5f
                    val yawDeg = Math.toDegrees(atan2(dx.toDouble(), dz.toDouble())).toFloat()

                    val losColor = when {
                        snapshot.activeLoS == null -> 0xFFD9A441
                        snapshot.activeLoS.visibilityRatio >= 0.95f -> 0xFF47A86A // Clear green
                        snapshot.activeLoS.hasLineOfSight -> 0xFFF3A73E           // Partial cover amber
                        else -> 0xFFE8564A                                         // Blocked / crit-gap crimson
                    }
                    materials.updateOverlayColor(losBeamMat, losColor, 0.85f)
                    setEntityTRS(losBeamEntity, midX, 0.85f, midZ, yawDeg, 0.10f, 1f, len)
                }
            }
        }

        // Ground AoE targeting ring
        val aoeCell = snapshot.targetedGroundCell
        if (aoeCell != null && snapshot.aoeRadiusSubCells > 0) {
            val w = GridMath.subCellToWorld(aoeCell, state.config)
            val radMeters = snapshot.aoeRadiusSubCells * state.config.subCellMeters
            setEntityTRS(aoeRingEntity, w.x, 0.06f, w.z, 0f, radMeters, 1f, radMeters)
        }
    }

    private fun updateAnimations(dt: Float) {
        val snap = latestSnapshot ?: return

        if (animDuration > 0f) {
            animTimer += dt
            val t = (animTimer / animDuration).coerceIn(0f, 1f)

            // Phase 1 flash (first 35%) + Phase 2 simultaneous path glide (remaining 65%)
            val moveT = ((t - 0.25f) / 0.75f).coerceIn(0f, 1f)
            for (u in snap.battleState.gladiators) {
                val vis = unitVisuals[u.id] ?: continue
                val pts = animPaths[u.id]
                if (pts != null && pts.size >= 2) {
                    val segFloat = moveT * (pts.size - 1)
                    val segIdx = segFloat.toInt().coerceIn(0, pts.size - 2)
                    val localT = segFloat - segIdx
                    vis.curWorldX = pts[segIdx].x + (pts[segIdx + 1].x - pts[segIdx].x) * localT
                    vis.curWorldZ = pts[segIdx].z + (pts[segIdx + 1].z - pts[segIdx].z) * localT
                }
                if (u.id in flashUnits && t < 0.45f) {
                    val flashStrength = sin((t / 0.45f) * Math.PI).toFloat() * 2.5f
                    materials.updateLitEmissive(vis.bodyMat, 0xFFFF6644, flashStrength)
                } else {
                    materials.updateLitEmissive(vis.bodyMat, 0xFF000000, 0f)
                }
                updateUnitTransform(vis, u)
            }

            if (t >= 1f) {
                animDuration = 0f
                animPaths.clear()
                flashUnits.clear()
                syncUnitVisuals(snap.battleState)
                syncOverlays(snap)
            }
        } else {
            // Subtle idle pulse on Runolaulu halos
            for (u in snap.battleState.gladiators) {
                if (u.activeVerse != null && u.isAlive) {
                    unitVisuals[u.id]?.let { updateUnitTransform(it, u) }
                }
            }
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun setupTouchHandling() {
        textureView.setOnTouchListener { _, event ->
            scaleDetector.onTouchEvent(event)
            if (isPinching || event.pointerCount > 1) {
                draggingUnitId = null
                isOrbitingCamera = false
                return@setOnTouchListener true
            }

            val snap = latestSnapshot ?: return@setOnTouchListener true
            val w = textureView.width
            val h = textureView.height

            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    touchDownX = event.x
                    touchDownY = event.y
                    lastTouchX = event.x
                    lastTouchY = event.y
                    movedBeyondTap = false
                    draggingUnitId = null
                    isOrbitingCamera = false

                    val floorHit = cameraController.screenToFloor(event.x, event.y, w, h, camera)
                    if (floorHit != null) {
                        val hitFriendly = findNearestUnit(floorHit, snap.battleState, TeamSide.PLAYER, maxRadiusMeters = 1.70f)
                        if (hitFriendly != null) {
                            draggingUnitId = hitFriendly.id
                            listener.onSelectGladiator(hitFriendly.id)
                        } else {
                            isOrbitingCamera = true
                        }
                    } else {
                        isOrbitingCamera = true
                    }
                }

                MotionEvent.ACTION_MOVE -> {
                    val dx = event.x - lastTouchX
                    val dy = event.y - lastTouchY
                    lastTouchX = event.x
                    lastTouchY = event.y
                    if (hypot((event.x - touchDownX).toDouble(), (event.y - touchDownY).toDouble()) > 16.0) {
                        movedBeyondTap = true
                    }

                    val dragId = draggingUnitId
                    if (dragId != null && movedBeyondTap) {
                        val floorHit = cameraController.screenToFloor(event.x, event.y, w, h, camera)
                        if (floorHit != null) {
                            val cell = GridMath.worldToSubCell(floorHit.x, floorHit.z, snap.battleState.config)
                            listener.onDragMoveUpdate(dragId, cell)
                        }
                    } else if (isOrbitingCamera && movedBeyondTap) {
                        cameraController.orbitBy(-dx * 0.35f, dy * 0.25f)
                    }
                }

                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    if (!movedBeyondTap) {
                        val floorHit = cameraController.screenToFloor(event.x, event.y, w, h, camera)
                        if (floorHit != null) {
                            // Prefer alive unit under tap, but ALSO allow tapping fallen/knocked-out gladiators to inspect overkill & injury!
                            val hitUnit = findNearestUnit(floorHit, snap.battleState, teamFilter = null, maxRadiusMeters = 1.40f, includeDefeated = false)
                                ?: findNearestUnit(floorHit, snap.battleState, teamFilter = null, maxRadiusMeters = 1.45f, includeDefeated = true)
                            if (hitUnit != null) {
                                listener.onTapEnemyOrAlly(hitUnit.id)
                            } else {
                                val cell = GridMath.worldToSubCell(floorHit.x, floorHit.z, snap.battleState.config)
                                listener.onTapGroundCell(cell)
                            }
                        }
                    }
                    draggingUnitId = null
                    isOrbitingCamera = false
                }
            }
            true
        }
    }

    private fun findNearestUnit(
        floorPos: WorldPos,
        state: BattleState,
        teamFilter: TeamSide?,
        maxRadiusMeters: Float,
        includeDefeated: Boolean = false
    ): GladiatorState? {
        var best: GladiatorState? = null
        var bestDist = maxRadiusMeters
        val pool = if (includeDefeated) {
            state.gladiators.filter { teamFilter == null || it.team == teamFilter }
        } else {
            state.aliveGladiators(teamFilter)
        }
        for (u in pool) {
            val uw = GridMath.subCellToWorld(u.position, state.config)
            val d = hypot((uw.x - floorPos.x).toDouble(), (uw.z - floorPos.z).toDouble()).toFloat()
            if (d < bestDist) {
                bestDist = d
                best = u
            }
        }
        return best
    }

    private fun spawnLitEntity(
        mesh: FilamentMesh,
        mat: MaterialInstance,
        receiveShadows: Boolean = true,
        castShadows: Boolean = true
    ): Int {
        val entity = EntityManager.get().create()
        engine.transformManager.create(entity)
        RenderableManager.Builder(1)
            .boundingBox(mesh.boundingBox)
            .geometry(0, RenderableManager.PrimitiveType.TRIANGLES, mesh.vertexBuffer, mesh.indexBuffer, 0, mesh.indexCount)
            .material(0, mat)
            .castShadows(castShadows)
            .receiveShadows(receiveShadows)
            .build(engine, entity)
        scene.addEntity(entity)
        return entity
    }

    private fun setEntityTRS(entity: Int, tx: Float, ty: Float, tz: Float, yawDeg: Float, sx: Float, sy: Float, sz: Float) {
        val tm = engine.transformManager
        if (tm.getInstance(entity) == 0) tm.create(entity)
        val inst = tm.getInstance(entity)
        val m = FloatArray(16)
        Matrix.setIdentityM(m, 0)
        Matrix.translateM(m, 0, tx, ty, tz)
        if (yawDeg != 0f) Matrix.rotateM(m, 0, yawDeg, 0f, 1f, 0f)
        Matrix.scaleM(m, 0, sx, sy, sz)
        tm.setTransform(inst, m)
    }

    private fun hideEntity(entity: Int) {
        setEntityTRS(entity, 0f, -50f, 0f, 0f, 0.001f, 0.001f, 0.001f)
    }

    private fun hideAllOverlays() {
        hideEntity(selectionRingEntity)
        hideEntity(reachRingEntity)
        hideEntity(targetRingEntity)
        hideEntity(destRingEntity)
        hideEntity(aoeRingEntity)
        hideEntity(losBeamEntity)
        for (e in subGridPadEntities) hideEntity(e)
        for (e in pathNodeEntities) hideEntity(e)
    }

    private fun clearUnitVisuals() {
        for (v in unitVisuals.values) {
            for (c in v.childEntities) {
                scene.remove(c)
                engine.destroyEntity(c)
                EntityManager.get().destroy(c)
            }
            engine.destroyEntity(v.rootEntity)
            EntityManager.get().destroy(v.rootEntity)
        }
        unitVisuals.clear()
    }

    fun onResume() {
        if (isResumed || isDestroyed) return
        isResumed = true
        lastFrameNanos = 0L
        choreographer.postFrameCallback(frameCallback)
    }

    fun onPause() {
        isResumed = false
        choreographer.removeFrameCallback(frameCallback)
    }

    fun destroy() {
        if (isDestroyed) return
        isDestroyed = true
        onPause()
        uiHelper.detach()

        clearUnitVisuals()
        for (e in staticEntities + lightEntities + subGridPadEntities + pathNodeEntities + listOf(
            selectionRingEntity, reachRingEntity, targetRingEntity, destRingEntity, aoeRingEntity, losBeamEntity
        )) {
            if (e != 0) {
                scene.remove(e)
                engine.destroyEntity(e)
                EntityManager.get().destroy(e)
            }
        }
        staticEntities.clear()
        lightEntities.clear()

        for (mesh in allMeshes) mesh.destroy(engine)
        allMeshes.clear()
        materials.destroy()

        skybox?.let { engine.destroySkybox(it) }
        indirectLight?.let { engine.destroyIndirectLight(it) }
        engine.destroyRenderer(renderer)
        engine.destroyView(view)
        engine.destroyScene(scene)
        engine.destroyCameraComponent(camera.entity)
        EntityManager.get().destroy(camera.entity)
        engine.destroy()
    }

    companion object {
        @Volatile
        private var filamentInitialized = false

        private fun ensureFilamentInit() {
            if (!filamentInitialized) {
                synchronized(this) {
                    if (!filamentInitialized) {
                        Filament.init()
                        filamentInitialized = true
                    }
                }
            }
        }

        private fun isAndroidEmulator(): Boolean {
            return Build.FINGERPRINT.startsWith("generic") ||
                Build.FINGERPRINT.startsWith("unknown") ||
                Build.MODEL.contains("google_sdk") ||
                Build.MODEL.contains("Emulator") ||
                Build.MODEL.contains("Android SDK built for") ||
                Build.HARDWARE.contains("goldfish") ||
                Build.HARDWARE.contains("ranchu") ||
                Build.PRODUCT.contains("sdk_gphone") ||
                Build.PRODUCT.contains("emulator")
        }
    }
}
