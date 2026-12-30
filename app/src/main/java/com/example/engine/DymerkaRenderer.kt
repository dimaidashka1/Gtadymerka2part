package com.example.engine

import android.content.Context
import android.opengl.GLES30
import android.opengl.GLSurfaceView
import android.util.Log
import com.example.game.ALL_HEROES
import com.example.game.CameraMode
import com.example.game.DialogueLine
import com.example.game.GameHudState
import com.example.game.GamePhase
import com.example.game.GraphicsSettings
import com.example.game.HairStyle
import com.example.game.HeroId
import com.example.game.HeroSpec
import com.example.game.RadarDot
import com.example.game.TimeOfDayPreset
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

private data class HeroEntity(
    val spec: HeroSpec,
    var x: Float,
    var y: Float,
    var z: Float,
    var vy: Float = 0f,
    var yawDeg: Float = 180f,
    var onGround: Boolean = true,
    var animPhase: Float = 0f,
    var speed: Float = 0f,
    var aiTargetX: Float = x,
    var aiTargetZ: Float = z,
    var aiWaitTimer: Float = 0f,
    var aiWaypointIndex: Int = 0
)

private data class LightingMood(
    val sunDir: FloatArray,
    val sunColor: FloatArray,
    val sunIntensity: Float,
    val zenithColor: FloatArray,
    val horizonColor: FloatArray,
    val skyAmbient: FloatArray,
    val groundAmbient: FloatArray,
    val fogColor: FloatArray,
    val fogSunColor: FloatArray,
    val fogDensity: Float,
    val lampIntensity: Float,
    val starFactor: Float,
    val cloudStrength: Float,
    val exposure: Float,
    val isNight: Boolean
)

class DymerkaRenderer(
    context: Context,
    private val onArrivedHome: () -> Unit,
    private val onHudUpdate: (GameHudState) -> Unit
) : GLSurfaceView.Renderer {

    private val appContext = context.applicationContext

    @Volatile var phase: GamePhase = GamePhase.MENU
    @Volatile var activeHeroId: HeroId = HeroId.DIMA
    @Volatile var graphics: GraphicsSettings = GraphicsSettings()
    @Volatile var joystickX: Float = 0f
    @Volatile var joystickY: Float = 0f
    @Volatile var isSprinting: Boolean = false

    private val jumpRequested = AtomicBoolean(false)
    private val dashRequested = AtomicBoolean(false)
    private val resetStarsRequested = AtomicBoolean(false)
    private val startIntroRequested = AtomicBoolean(false)
    private val skipIntroRequested = AtomicBoolean(false)
    private val advanceDialogueRequested = AtomicBoolean(false)
    private val returnMenuRequested = AtomicBoolean(false)
    private val retryInitRequested = AtomicBoolean(false)
    private val dismissErrorRequested = AtomicBoolean(false)
    private val pendingHeroSwitch = AtomicReference<HeroId?>(null)

    private var introTime = 0f
    private val introDuration = 8.4f
    private var dialogueIndex = 0
    private var dialogueTimer = 0f
    private val dialogueLineDuration = 3.2f
    private var arrivalChimeFired = false

    // Family car state (rides from Bogdanivka z=+64 -> home driveway -7.6, 13.8)
    private var carX = 0f
    private var carZ = 64f
    private var carYawDeg = 180f // facing -Z toward Velyka Dymerka
    private var wheelSpinDeg = 0f

    private val arrivalDialogues = listOf(
        DialogueLine(HeroId.DIMA, "Діма", "Нарешті ми вдома, у Великій Димерці!"),
        DialogueLine(HeroId.ARTEM, "Артём", "Ура! Наконец-то без цього Стаса!"),
        DialogueLine(HeroId.KARINA, "Каріна", "Класно доїхали з Богданівки! Погнали гуляти!"),
        DialogueLine(HeroId.MARKO, "Марко", "Дивіться, тут 12 зірок — зберемо всі!")
    )

    private var dashTimer = 0f
    private var dashCooldown = 0f
    private var dustEmitTimer = 0f

    // Camera state
    @Volatile private var camYawDeg = 0f
    @Volatile private var camPitchDeg = 20f
    @Volatile private var camDistance = 9.5f
    private var smoothCamX = 0f
    private var smoothCamY = 10f
    private var smoothCamZ = 24f
    private var smoothLookX = 0f
    private var smoothLookY = 2.5f
    private var smoothLookZ = 5f

    // GL objects
    private var shaders: ShaderBank? = null
    private var partialMaterials: ProceduralPbrTextures.PartialMaterials? = null
    private var textures: TextureBank? = null
    private var meshes: Map<String, GlMesh> = emptyMap()
    private val postProcess = PostProcessPipeline()
    private val particles = ParticleSystem(560)
    private val world: DymerkaWorld.BuiltWorld
    private val heroEntities: List<HeroEntity>

    // Reusable matrices
    private val projMat = FloatArray(16)
    private val viewMat = FloatArray(16)
    private val viewProjMat = FloatArray(16)
    private val modelMat = FloatArray(16)
    private val camPos = FloatArray(3)
    private val pointPos = FloatArray(6 * 3)
    private val pointCol = FloatArray(6 * 3)
    private val pointInt = FloatArray(6)

    // Timing & FPS
    private var viewportW = 1
    private var viewportH = 1
    private var lastFrameNs = System.nanoTime()
    private var elapsedTime = 0f
    private var hudEmitAccum = 0f
    private var frameCounter = 0
    private var fpsTimer = 0f
    private var currentFps = 60
    private var glErrorMsg: String? = null

    private val aiWaypoints = listOf(
        -5.5f to 8.5f, 5.5f to 8.5f, 0f to 16f,
        15f to 16f, -15f to 12f, -12f to -8f,
        12f to -8f, 18f to 22f, -18f to 18f
    )

    init {
        world = DymerkaWorld.build()
        heroEntities = ALL_HEROES.mapIndexed { idx, spec ->
            val (hx, hz) = homeSpotForHero(idx)
            val hy = DymerkaWorld.terrainHeight(hx, hz)
            HeroEntity(
                spec = spec,
                x = hx, y = hy, z = hz,
                yawDeg = 180f,
                aiTargetX = aiWaypoints[(idx * 2) % aiWaypoints.size].first,
                aiTargetZ = aiWaypoints[(idx * 2) % aiWaypoints.size].second,
                aiWaypointIndex = (idx * 2) % aiWaypoints.size
            )
        }
    }

    private fun homeSpotForHero(idx: Int): Pair<Float, Float> = when (idx) {
        0 -> -2.8f to 13.0f  // Діма
        1 -> -1.4f to 14.4f  // Артём
        2 -> -3.8f to 15.6f  // Каріна
        else -> -2.2f to 16.4f // Марко
    }

    fun canOrbitCamera(): Boolean = phase == GamePhase.PLAYING

    fun requestStartIntro() { startIntroRequested.set(true) }
    fun requestSkipIntro() { skipIntroRequested.set(true) }
    fun requestAdvanceDialogue() { advanceDialogueRequested.set(true) }
    fun requestReturnToMenu() { returnMenuRequested.set(true) }
    fun requestRetryInit() { retryInitRequested.set(true) }
    fun requestDismissError() {
        glErrorMsg = null
        dismissErrorRequested.set(true)
    }
    fun requestJump() { jumpRequested.set(true) }
    fun requestDash() { dashRequested.set(true) }
    fun requestResetStars() { resetStarsRequested.set(true) }
    fun requestSwitchHero(id: HeroId) {
        activeHeroId = id
        pendingHeroSwitch.set(id)
    }

    fun addCameraOrbit(dx: Float, dy: Float) {
        camYawDeg = (camYawDeg - dx * 0.28f) % 360f
        camPitchDeg = (camPitchDeg + dy * 0.20f).coerceIn(8f, 58f)
    }

    fun addCameraZoom(scaleFactor: Float) {
        if (scaleFactor > 0.1f) {
            camDistance = (camDistance / scaleFactor).coerceIn(5.0f, 22.0f)
        }
    }

    fun cycleCameraMode() {
        val modes = CameraMode.values()
        val next = modes[(graphics.cameraMode.ordinal + 1) % modes.size]
        graphics = graphics.copy(cameraMode = next)
    }

    // 0=clear, 1=shaders, 2=meshes+particles, 3=PBR materials, 4=signs+portraits, 5=postProcess, 6=ready
    @Volatile private var initStage = 0

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        // Keep onSurfaceCreated ultra-fast so SurfaceSyncGroup never times out on frame 1!
        // Reset ALL GL handles from any previous EGL context to avoid black screens on resume/rotation.
        GLES30.glEnable(GLES30.GL_DEPTH_TEST)
        GLES30.glDepthFunc(GLES30.GL_LEQUAL)
        GLES30.glEnable(GLES30.GL_CULL_FACE)
        GLES30.glCullFace(GLES30.GL_BACK)
        GLES30.glClearColor(0.08f, 0.14f, 0.24f, 1f)
        shaders = null
        partialMaterials = null
        textures = null
        meshes = emptyMap()
        postProcess.resetForNewContext()
        particles.resetForNewContext()
        initStage = 0
        glErrorMsg = null
        lastFrameNs = System.nanoTime()
    }

    private fun runInitStep() {
        try {
            when (initStage) {
                1 -> {
                    shaders = ShaderPrograms.createAll()
                    initStage = 2
                }
                2 -> {
                    particles.initGl()
                    val meshMap = HashMap<String, GlMesh>()
                    meshMap["box"] = ProceduralGeometry.createUnitBox()
                    meshMap["cyl"] = ProceduralGeometry.createUnitCylinder(14)
                    meshMap["cone"] = ProceduralGeometry.createUnitCone(12)
                    meshMap["vol_cone"] = ProceduralGeometry.createOpenCone(14)
                    meshMap["sphere"] = ProceduralGeometry.createUnitSphere(10, 14)
                    meshMap["sky"] = ProceduralGeometry.createSkyDome(260f)
                    meshMap["terrain"] = ProceduralGeometry.createTerrainMesh(96f, 44) { x, z ->
                        DymerkaWorld.terrainHeight(x, z)
                    }
                    meshMap["water"] = ProceduralGeometry.createPlane(
                        DymerkaWorld.POND_RADIUS_X * 2.15f,
                        DymerkaWorld.POND_RADIUS_Z * 2.15f,
                        16, 14, 1f, 1f
                    )
                    meshMap["gable_roof"] = ProceduralGeometry.createGableRoof(1f, 1f, 1f, 0.08f)
                    meshMap["pine"] = ProceduralGeometry.createPineCanopy()
                    meshMap["oak"] = ProceduralGeometry.createBroadleafCanopy()
                    meshMap["star"] = ProceduralGeometry.createOctaStar()
                    meshMap["sign_quad"] = ProceduralGeometry.createFrontQuad(1f, 1f, flipV = false)
                    meshMap["portrait_disc"] = ProceduralGeometry.createDiscQuad(0.5f, 20)
                    meshMap["ground_ring"] = ProceduralGeometry.createGroundRing(0.68f, 0.90f, 24)
                    meshes = meshMap
                    initStage = 3
                }
                3 -> {
                    partialMaterials = ProceduralPbrTextures.loadMaterialsOnly()
                    initStage = 4
                }
                4 -> {
                    val mats = partialMaterials ?: ProceduralPbrTextures.loadMaterialsOnly()
                    textures = ProceduralPbrTextures.loadSignsAndPortraits(appContext, mats)
                    partialMaterials = null
                    initStage = 5
                }
                5 -> {
                    postProcess.init(viewportW, viewportH)
                    glErrorMsg = null
                    lastFrameNs = System.nanoTime()
                    initStage = 6
                }
            }
        } catch (t: Throwable) {
            Log.e("DymerkaRenderer", "GL init failed at stage $initStage", t)
            glErrorMsg = t.message ?: "Помилка OpenGL ES 3.0"
            initStage = -1
        }
    }

    override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) {
        viewportW = width.coerceAtLeast(1)
        viewportH = height.coerceAtLeast(1)
        GLES30.glViewport(0, 0, viewportW, viewportH)
        val aspect = viewportW.toFloat() / viewportH.toFloat()
        GlMath.perspective(projMat, 56f, aspect, 0.25f, 360f)
        if (initStage == 6) {
            postProcess.init(viewportW, viewportH)
        }
    }

    override fun onDrawFrame(gl: GL10?) {
        val nowNs = System.nanoTime()
        val dt = ((nowNs - lastFrameNs) / 1_000_000_000.0).toFloat().coerceIn(0.001f, 0.05f)
        lastFrameNs = nowNs
        elapsedTime += dt

        if (dismissErrorRequested.compareAndSet(true, false)) {
            glErrorMsg = null
        }
        if (retryInitRequested.compareAndSet(true, false)) {
            shaders = null
            partialMaterials = null
            textures = null
            meshes = emptyMap()
            postProcess.resetForNewContext()
            particles.resetForNewContext()
            glErrorMsg = null
            initStage = 0
        }

        // Always process phase transitions so tapping PLAY never stalls during warmup or after GL error.
        handlePhaseRequests(dt)

        if (initStage == 0) {
            GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT or GLES30.GL_DEPTH_BUFFER_BIT)
            initStage = 1
            emitHud()
            return
        }
        if (initStage in 1..5) {
            GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT or GLES30.GL_DEPTH_BUFFER_BIT)
            runInitStep()
            emitHud()
            return
        }
        if (initStage < 0) {
            GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT or GLES30.GL_DEPTH_BUFFER_BIT)
            hudEmitAccum += dt
            if (hudEmitAccum >= 0.1f) {
                hudEmitAccum = 0f
                emitHud()
            }
            return
        }

        val sh = shaders
        val tx = textures
        if (sh == null || tx == null || meshes.isEmpty()) {
            GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT or GLES30.GL_DEPTH_BUFFER_BIT)
            emitHud()
            return
        }

        frameCounter++
        fpsTimer += dt
        if (fpsTimer >= 0.6f) {
            currentFps = (frameCounter / fpsTimer).toInt().coerceIn(1, 120)
            frameCounter = 0
            fpsTimer = 0f
        }

        try {
            updateHeroes(dt)
            updateCamera(dt)

            val mood = currentLightingMood(graphics.timeOfDay)
            updatePointLights(mood)

            val directOut = !postProcess.ready
            postProcess.beginScene()

            drawSky(sh, mood, directOut)
            drawTerrainAndWorld(sh, tx, mood, directOut)
            drawSignboards(sh, tx, mood, directOut)
            drawFamilyCar(sh, tx, mood, directOut)

            // During the road trip, heroes are inside the car; they step out right upon arriving home!
            if (phase != GamePhase.DRIVING_INTRO) {
                drawHeroes(sh, tx, mood, directOut)
            }

            drawStars(sh, tx, mood, directOut)
            drawWater(sh, mood, directOut)

            if (graphics.volumetricLights) {
                drawVolumetricLights(sh, mood, directOut)
            }
            if (graphics.gpuParticles) {
                particles.updateAndDraw(dt, elapsedTime, viewProjMat, viewportH, sh.particle, mood.isNight, directOut)
            }

            postProcess.endAndComposite(sh, graphics, mood.exposure)
        } catch (t: Throwable) {
            Log.e("DymerkaRenderer", "Render frame error", t)
            glErrorMsg = t.message ?: "Помилка рендерингу 3D"
        }

        hudEmitAccum += dt
        if (hudEmitAccum >= 0.066f) {
            hudEmitAccum = 0f
            emitHud()
        }
    }

    private fun handlePhaseRequests(dt: Float) {
        if (returnMenuRequested.compareAndSet(true, false)) {
            phase = GamePhase.MENU
            carX = -7.6f
            carZ = 13.8f
            carYawDeg = 250f
            placeHeroesAtHome()
        }
        if (startIntroRequested.compareAndSet(true, false)) {
            phase = GamePhase.DRIVING_INTRO
            introTime = 0f
            dialogueIndex = 0
            dialogueTimer = 0f
            arrivalChimeFired = false
            carX = 0f
            carZ = 65f
            carYawDeg = 180f
            smoothCamX = 8f
            smoothCamY = 4.6f
            smoothCamZ = 73f
        }
        if (skipIntroRequested.compareAndSet(true, false) && phase == GamePhase.DRIVING_INTRO) {
            introTime = introDuration
        }
        if (advanceDialogueRequested.compareAndSet(true, false) && phase == GamePhase.ARRIVAL_DIALOGUE) {
            dialogueIndex++
            dialogueTimer = 0f
            if (dialogueIndex >= arrivalDialogues.size) {
                phase = GamePhase.PLAYING
            }
        }
        if (resetStarsRequested.compareAndSet(true, false)) {
            for (s in world.stars) s.collected = false
        }
        pendingHeroSwitch.getAndSet(null)?.let { newId ->
            val h = heroEntities[newId.index]
            particles.emitBurst(h.x, h.y + 1.2f, h.z, h.spec.accentRgb[0], h.spec.accentRgb[1], h.spec.accentRgb[2], 32, 4.2f)
        }

        // Drive cutscene update: Богданівка (z=65) -> Welcome Arch (z=27.5) -> Home driveway (-7.6, 13.8)
        if (phase == GamePhase.DRIVING_INTRO) {
            introTime += dt
            val t = (introTime / introDuration).coerceIn(0f, 1f)

            val prevX = carX
            val prevZ = carZ
            if (t < 0.78f) {
                // Cruise down the road straight toward Velyka Dymerka welcome arch
                val u = t / 0.78f
                val eased = u * (1f - 0.14f * (1f - u))
                carX = 0f
                carZ = GlMath.lerp(65f, 16.5f, eased)
                carYawDeg = 180f
            } else {
                // Gently turn left and pull right up onto the cobblestone driveway in front of home!
                val u = GlMath.smoothstep(0.78f, 1.0f, t)
                carX = GlMath.lerp(0f, -7.6f, u)
                carZ = GlMath.lerp(16.5f, 13.8f, u)
                carYawDeg = GlMath.lerp(180f, 250f, u)
            }

            val moved = sqrt(GlMath.safeDistanceSq(carX, carZ, prevX, prevZ))
            wheelSpinDeg = (wheelSpinDeg + moved * 125f) % 360f

            // Tire dust plume during the road trip
            dustEmitTimer -= dt
            if (dustEmitTimer <= 0f && moved > 0.01f) {
                dustEmitTimer = 0.045f
                val rearRad = carYawDeg * GlMath.DEG_TO_RAD
                val rx = carX - sin(rearRad) * 2.1f
                val rz = carZ - cos(rearRad) * 2.1f
                particles.emitDust(rx + 0.7f, DymerkaWorld.terrainHeight(rx, rz), rz, 0.90f, 0.80f, 0.62f)
                particles.emitDust(rx - 0.7f, DymerkaWorld.terrainHeight(rx, rz), rz, 0.90f, 0.80f, 0.62f)
            }

            if (t >= 1f) {
                carX = -7.6f
                carZ = 13.8f
                carYawDeg = 250f
                placeHeroesAtHome()
                phase = GamePhase.ARRIVAL_DIALOGUE
                dialogueIndex = 0
                dialogueTimer = 0f
                if (!arrivalChimeFired) {
                    arrivalChimeFired = true
                    // Celebratory welcome burst + triggers descending "тинь-тинь-тинь" music fade-out!
                    particles.emitBurst(-2.4f, 2.2f, 14.5f, 1.0f, 0.84f, 0.30f, 44, 5.2f)
                    onArrivedHome()
                }
            }
        } else if (phase == GamePhase.ARRIVAL_DIALOGUE) {
            dialogueTimer += dt
            if (dialogueTimer >= dialogueLineDuration) {
                dialogueTimer = 0f
                dialogueIndex++
                if (dialogueIndex >= arrivalDialogues.size) {
                    phase = GamePhase.PLAYING
                }
            }
        } else if (phase == GamePhase.MENU) {
            carX = -7.6f
            carZ = 13.8f
            carYawDeg = 250f
        }
    }

    private fun placeHeroesAtHome() {
        heroEntities.forEachIndexed { idx, hero ->
            val (hx, hz) = homeSpotForHero(idx)
            hero.x = hx
            hero.z = hz
            hero.y = DymerkaWorld.terrainHeight(hx, hz)
            hero.vy = 0f
            hero.speed = 0f
            hero.onGround = true
            hero.yawDeg = 18f // Facing gently toward the arrival camera & village center
        }
    }

    private fun updateHeroes(dt: Float) {
        if (phase != GamePhase.PLAYING) {
            // Subtle breathing/idle animation during menu & arrival dialogue
            for (h in heroEntities) {
                h.animPhase += dt * 1.4f
            }
            return
        }

        val active = heroEntities[activeHeroId.index]
        if (dashCooldown > 0f) dashCooldown = (dashCooldown - dt).coerceAtLeast(0f)
        if (dashTimer > 0f) dashTimer = (dashTimer - dt).coerceAtLeast(0f)

        val jx = joystickX
        val jy = joystickY
        val mag = sqrt(jx * jx + jy * jy).coerceAtMost(1f)

        if (dashRequested.compareAndSet(true, false) && dashCooldown <= 0f) {
            dashTimer = 0.28f
            dashCooldown = 1.6f
            particles.emitBurst(
                active.x, active.y + 0.8f, active.z,
                active.spec.accentRgb[0], active.spec.accentRgb[1], active.spec.accentRgb[2],
                18, 3.8f
            )
        }

        if (mag > 0.08f) {
            val yawRad = camYawDeg * GlMath.DEG_TO_RAD
            val fwdX = -sin(yawRad)
            val fwdZ = -cos(yawRad)
            val rightX = cos(yawRad)
            val rightZ = -sin(yawRad)

            val moveX = rightX * jx + fwdX * (-jy)
            val moveZ = rightZ * jx + fwdZ * (-jy)
            val len = sqrt(moveX * moveX + moveZ * moveZ).coerceAtLeast(0.001f)
            val nx = moveX / len
            val nz = moveZ / len

            val baseSpeed = if (isSprinting) active.spec.sprintSpeed else active.spec.walkSpeed
            val targetSpeed = baseSpeed * mag * (if (dashTimer > 0f) 1.75f else 1f)
            active.speed = GlMath.lerp(active.speed, targetSpeed, (dt * 12f).coerceAtMost(1f))

            val resolved = resolveCollisions(active.x + nx * active.speed * dt, active.z + nz * active.speed * dt, 0.55f)
            active.x = resolved[0]
            active.z = resolved[1]

            active.yawDeg = GlMath.dampAngleDeg(active.yawDeg, atan2(nx, nz) * GlMath.RAD_TO_DEG, 11f, dt)
            active.animPhase += dt * (4.5f + active.speed * 0.9f)

            dustEmitTimer -= dt
            if (active.onGround && (isSprinting || dashTimer > 0f) && dustEmitTimer <= 0f) {
                dustEmitTimer = 0.06f
                particles.emitDust(
                    active.x, active.y, active.z,
                    if (dashTimer > 0f) active.spec.accentRgb[0] else 0.85f,
                    if (dashTimer > 0f) active.spec.accentRgb[1] else 0.78f,
                    if (dashTimer > 0f) active.spec.accentRgb[2] else 0.62f
                )
            }
        } else {
            active.speed = GlMath.lerp(active.speed, 0f, (dt * 10f).coerceAtMost(1f))
            if (dashTimer > 0f) {
                val yawRad = active.yawDeg * GlMath.DEG_TO_RAD
                val res = resolveCollisions(active.x + sin(yawRad) * 14f * dt, active.z + cos(yawRad) * 14f * dt, 0.55f)
                active.x = res[0]
                active.z = res[1]
            }
        }

        if (jumpRequested.compareAndSet(true, false) && active.onGround) {
            active.vy = active.spec.jumpVelocity
            active.onGround = false
            particles.emitDust(active.x, active.y, active.z)
        }

        applyVerticalPhysics(active, dt)

        for (star in world.stars) {
            if (star.collected) continue
            val d2 = GlMath.safeDistanceSq(active.x, active.z, star.x, star.z)
            if (d2 < 2.3f * 2.3f && kotlin.math.abs((active.y + 1.1f) - star.baseY) < 2.4f) {
                star.collected = true
                particles.emitBurst(star.x, star.baseY, star.z, 1.0f, 0.85f, 0.25f, 48, 6.2f)
            }
        }

        for (hero in heroEntities) {
            if (hero.spec.id == activeHeroId) continue
            if (hero.aiWaitTimer > 0f) {
                hero.aiWaitTimer -= dt
                hero.speed = GlMath.lerp(hero.speed, 0f, (dt * 6f).coerceAtMost(1f))
                applyVerticalPhysics(hero, dt)
                continue
            }
            val dx = hero.aiTargetX - hero.x
            val dz = hero.aiTargetZ - hero.z
            val dist = sqrt(dx * dx + dz * dz)
            if (dist < 1.3f) {
                hero.aiWaitTimer = 1.6f + (hero.spec.id.index * 0.6f)
                hero.aiWaypointIndex = (hero.aiWaypointIndex + 1 + hero.spec.id.index) % aiWaypoints.size
                val wp = aiWaypoints[hero.aiWaypointIndex]
                hero.aiTargetX = wp.first
                hero.aiTargetZ = wp.second
            } else {
                val nx = dx / dist
                val nz = dz / dist
                hero.speed = GlMath.lerp(hero.speed, 2.5f, (dt * 6f).coerceAtMost(1f))
                val res = resolveCollisions(hero.x + nx * hero.speed * dt, hero.z + nz * hero.speed * dt, 0.55f)
                hero.x = res[0]
                hero.z = res[1]
                hero.yawDeg = GlMath.dampAngleDeg(hero.yawDeg, atan2(nx, nz) * GlMath.RAD_TO_DEG, 5f, dt)
                hero.animPhase += dt * 5.8f
            }
            applyVerticalPhysics(hero, dt)
        }
    }

    private fun applyVerticalPhysics(hero: HeroEntity, dt: Float) {
        val groundH = DymerkaWorld.terrainHeight(hero.x, hero.z)
        val onPier = hero.x in (DymerkaWorld.POND_CENTER_X + 6.9f)..(DymerkaWorld.POND_CENTER_X + 15.6f) &&
            hero.z in (DymerkaWorld.POND_CENTER_Z - 1.5f)..(DymerkaWorld.POND_CENTER_Z + 1.5f)
        val floorY = if (onPier) DymerkaWorld.WATER_LEVEL + 0.66f else maxOf(groundH, DymerkaWorld.WATER_LEVEL - 0.1f)

        if (!hero.onGround || hero.y > floorY + 0.05f) {
            hero.vy -= 21.5f * dt
            hero.y += hero.vy * dt
        }
        if (hero.y <= floorY) {
            hero.y = floorY
            hero.vy = 0f
            hero.onGround = true
        }
    }

    private fun resolveCollisions(x: Float, z: Float, radius: Float): FloatArray {
        var rx = x.coerceIn(-DymerkaWorld.WORLD_RADIUS + 14f, DymerkaWorld.WORLD_RADIUS - 14f)
        var rz = z.coerceIn(-DymerkaWorld.WORLD_RADIUS + 14f, DymerkaWorld.WORLD_RADIUS - 14f)
        for (c in world.colliders) {
            val dx = rx - c.x
            val dz = rz - c.z
            val minD = c.radius + radius
            val d2 = dx * dx + dz * dz
            if (d2 < minD * minD && d2 > 1e-6f) {
                val d = sqrt(d2)
                val push = minD - d
                rx += (dx / d) * push
                rz += (dz / d) * push
            }
        }
        // Keep hero cleanly outside the parked family car
        val cdx = rx - carX
        val cdz = rz - carZ
        val cMin = 2.6f
        val cd2 = cdx * cdx + cdz * cdz
        if (cd2 < cMin * cMin && cd2 > 1e-5f) {
            val d = sqrt(cd2)
            rx += (cdx / d) * (cMin - d)
            rz += (cdz / d) * (cMin - d)
        }
        return floatArrayOf(rx, rz)
    }

    private fun updateCamera(dt: Float) {
        val active = heroEntities[activeHeroId.index]
        val targetCamX: Float
        val targetCamY: Float
        val targetCamZ: Float
        val targetLookX: Float
        val targetLookY: Float
        val targetLookZ: Float

        when (phase) {
            GamePhase.MENU -> {
                val a = elapsedTime * 0.16f + 0.5f
                targetCamX = sin(a) * 26f
                targetCamY = 10.5f + sin(elapsedTime * 0.35f) * 1.1f
                targetCamZ = cos(a) * 26f + 6f
                targetLookX = 0f
                targetLookY = 2.4f
                targetLookZ = 5f
            }
            GamePhase.DRIVING_INTRO -> {
                val t = (introTime / introDuration).coerceIn(0f, 1f)
                // Dynamic movie-like camera sweeping from low-side hero angle -> arch reveal -> driveway arrival
                val sideOffset = if (t < 0.45f) 6.4f else GlMath.lerp(6.4f, -4.8f, GlMath.smoothstep(0.45f, 0.90f, t))
                val backOffset = if (t < 0.65f) 8.4f else GlMath.lerp(8.4f, 6.2f, GlMath.smoothstep(0.65f, 1.0f, t))
                targetCamX = carX + sideOffset
                targetCamY = DymerkaWorld.terrainHeight(carX, carZ) + (if (t < 0.4f) 3.4f else 4.6f)
                targetCamZ = carZ + backOffset
                targetLookX = carX
                targetLookY = DymerkaWorld.terrainHeight(carX, carZ) + 1.4f
                targetLookZ = carZ - 3.5f
            }
            GamePhase.ARRIVAL_DIALOGUE -> {
                // Warm group shot framing all 4 friends + parked car right outside home!
                val speaker = heroEntities[arrivalDialogues.getOrNull(dialogueIndex)?.heroId?.index ?: 0]
                targetCamX = GlMath.lerp(-1.2f, speaker.x + 1.8f, 0.35f)
                targetCamY = 3.2f
                targetCamZ = 21.8f
                targetLookX = GlMath.lerp(-2.8f, speaker.x, 0.4f)
                targetLookY = 1.65f
                targetLookZ = 14.4f
            }
            GamePhase.PLAYING -> {
                when (graphics.cameraMode) {
                    CameraMode.THIRD_PERSON -> {
                        val yawR = camYawDeg * GlMath.DEG_TO_RAD
                        val pitchR = camPitchDeg * GlMath.DEG_TO_RAD
                        val horiz = cos(pitchR) * camDistance
                        targetCamX = active.x + sin(yawR) * horiz
                        targetCamZ = active.z + cos(yawR) * horiz
                        targetCamY = maxOf(
                            active.y + 1.8f + sin(pitchR) * camDistance,
                            DymerkaWorld.terrainHeight(targetCamX, targetCamZ) + 1.2f
                        )
                        targetLookX = active.x
                        targetLookY = active.y + 1.65f
                        targetLookZ = active.z
                    }
                    CameraMode.CINEMATIC -> {
                        val yawR = (camYawDeg + sin(elapsedTime * 0.25f) * 10f) * GlMath.DEG_TO_RAD
                        targetCamX = active.x + sin(yawR) * 13.5f
                        targetCamZ = active.z + cos(yawR) * 13.5f
                        targetCamY = active.y + 4.4f
                        targetLookX = active.x
                        targetLookY = active.y + 1.9f
                        targetLookZ = active.z
                    }
                    CameraMode.DRONE -> {
                        val yawR = camYawDeg * GlMath.DEG_TO_RAD
                        targetCamX = active.x + sin(yawR) * 18f
                        targetCamZ = active.z + cos(yawR) * 18f
                        targetCamY = active.y + 17f
                        targetLookX = active.x
                        targetLookY = active.y + 0.8f
                        targetLookZ = active.z
                    }
                }
            }
        }

        val k = (1f - kotlin.math.exp(-5.8f * dt))
        smoothCamX = GlMath.lerp(smoothCamX, targetCamX, k)
        smoothCamY = GlMath.lerp(smoothCamY, targetCamY, k)
        smoothCamZ = GlMath.lerp(smoothCamZ, targetCamZ, k)
        smoothLookX = GlMath.lerp(smoothLookX, targetLookX, k)
        smoothLookY = GlMath.lerp(smoothLookY, targetLookY, k)
        smoothLookZ = GlMath.lerp(smoothLookZ, targetLookZ, k)

        camPos[0] = smoothCamX
        camPos[1] = smoothCamY
        camPos[2] = smoothCamZ

        GlMath.lookAt(viewMat, smoothCamX, smoothCamY, smoothCamZ, smoothLookX, smoothLookY, smoothLookZ)
        GlMath.multiply(viewProjMat, projMat, viewMat)
    }

    private var activePointLightCount = 0

    private fun updatePointLights(mood: LightingMood) {
        val focusX = if (phase == GamePhase.DRIVING_INTRO) carX else heroEntities[activeHeroId.index].x
        val focusZ = if (phase == GamePhase.DRIVING_INTRO) carZ else heroEntities[activeHeroId.index].z
        val sorted = world.lamps.sortedBy {
            GlMath.safeDistanceSq(it.x, it.z, focusX, focusZ)
        }.take(6)
        activePointLightCount = sorted.size
        val flicker = 0.90f + 0.14f * sin(elapsedTime * 11.5f) * cos(elapsedTime * 7.2f)
        for (i in sorted.indices) {
            val l = sorted[i]
            pointPos[i * 3] = l.x
            pointPos[i * 3 + 1] = l.y
            pointPos[i * 3 + 2] = l.z
            if (l.isCampfire) {
                pointCol[i * 3] = 1.0f; pointCol[i * 3 + 1] = 0.56f; pointCol[i * 3 + 2] = 0.18f
                pointInt[i] = (mood.lampIntensity * 1.65f + 1.8f) * flicker
            } else {
                pointCol[i * 3] = 1.0f; pointCol[i * 3 + 1] = 0.80f; pointCol[i * 3 + 2] = 0.45f
                pointInt[i] = mood.lampIntensity
            }
        }
    }

    private fun drawSky(sh: ShaderBank, mood: LightingMood, directOut: Boolean) {
        val skyMesh = meshes["sky"] ?: return
        GLES30.glDepthMask(false)
        GLES30.glDisable(GLES30.GL_CULL_FACE)
        sh.sky.use()
        sh.sky.setMat4("uViewProj", viewProjMat)
        sh.sky.setVec3("uCameraPos", camPos)
        sh.sky.setVec3("uSunDir", mood.sunDir)
        sh.sky.setVec3("uZenithColor", mood.zenithColor)
        sh.sky.setVec3("uHorizonColor", mood.horizonColor)
        sh.sky.setVec3("uSunColor", mood.sunColor)
        sh.sky.setFloat("uTime", elapsedTime)
        sh.sky.setFloat("uStarFactor", mood.starFactor)
        sh.sky.setFloat("uCloudStrength", mood.cloudStrength)
        sh.sky.setInt("uDirectOutput", if (directOut) 1 else 0)
        skyMesh.draw()
        GLES30.glEnable(GLES30.GL_CULL_FACE)
        GLES30.glDepthMask(true)
    }

    private fun bindGlobalPbrUniforms(sh: GlProgram, mood: LightingMood, directOut: Boolean) {
        sh.use()
        sh.setMat4("uViewProj", viewProjMat)
        sh.setFloat("uTime", elapsedTime)
        sh.setVec3("uCameraPos", camPos)
        sh.setVec3("uSunDir", mood.sunDir)
        sh.setVec3("uSunColor", mood.sunColor)
        sh.setFloat("uSunIntensity", mood.sunIntensity)
        sh.setVec3("uSkyAmbient", mood.skyAmbient)
        sh.setVec3("uGroundAmbient", mood.groundAmbient)
        sh.setVec3("uFogColor", mood.fogColor)
        sh.setVec3("uFogSunColor", mood.fogSunColor)
        sh.setFloat("uFogDensity", mood.fogDensity)
        sh.setInt("uDirectOutput", if (directOut) 1 else 0)
        sh.setInt("uAlbedoMap", 0)
        sh.setInt("uNormalMap", 1)
        sh.setInt("uOrmMap", 2)

        val lCount = sh.loc("uPointLightCount")
        if (lCount >= 0) GLES30.glUniform1i(lCount, activePointLightCount)
        val lPos = sh.loc("uPointLightPos[0]").takeIf { it >= 0 } ?: sh.loc("uPointLightPos")
        if (lPos >= 0) GLES30.glUniform3fv(lPos, 6, pointPos, 0)
        val lCol = sh.loc("uPointLightColor[0]").takeIf { it >= 0 } ?: sh.loc("uPointLightColor")
        if (lCol >= 0) GLES30.glUniform3fv(lCol, 6, pointCol, 0)
        val lInt = sh.loc("uPointLightIntensity[0]").takeIf { it >= 0 } ?: sh.loc("uPointLightIntensity")
        if (lInt >= 0) GLES30.glUniform1fv(lInt, 6, pointInt, 0)
    }

    private fun bindMaterial(sh: GlProgram, tx: TextureBank, kind: MaterialKind) {
        val mat = when (kind) {
            MaterialKind.GRASS -> tx.grass
            MaterialKind.ASPHALT -> tx.asphalt
            MaterialKind.PLASTER -> tx.plaster
            MaterialKind.ROOF_TILE -> tx.roofTile
            MaterialKind.WOOD -> tx.wood
            MaterialKind.COBBLE -> tx.cobble
            MaterialKind.METAL -> tx.metal
            MaterialKind.FOLIAGE -> tx.foliage
            MaterialKind.SAND -> tx.sand
            MaterialKind.SOLID -> null
        }
        GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, mat?.albedoTex ?: tx.whiteTex)
        GLES30.glActiveTexture(GLES30.GL_TEXTURE1)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, mat?.normalTex ?: tx.flatNormalTex)
        GLES30.glActiveTexture(GLES30.GL_TEXTURE2)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, mat?.ormTex ?: tx.whiteTex)
    }

    private fun drawTerrainAndWorld(sh: ShaderBank, tx: TextureBank, mood: LightingMood, directOut: Boolean) {
        val pbr = sh.pbr
        bindGlobalPbrUniforms(pbr, mood, directOut)

        meshes["terrain"]?.let { terrain ->
            bindMaterial(pbr, tx, MaterialKind.GRASS)
            GlMath.setIdentity(modelMat)
            pbr.setMat4("uModel", modelMat)
            pbr.setVec2("uUvScale", 1.2f, 1.2f)
            pbr.setVec3("uBaseColor", 1.0f, 1.02f, 0.94f)
            pbr.setVec3("uEmissive", 0f, 0f, 0f)
            pbr.setFloat("uMetallic", 0f)
            pbr.setFloat("uRoughness", 0.88f)
            pbr.setFloat("uNormalStrength", 1.15f)
            pbr.setFloat("uWindStrength", 0f)
            terrain.draw()
        }

        var lastKind: MaterialKind? = null
        val emissiveScale = if (mood.isNight) 1.65f else 0.78f
        for (inst in world.instances) {
            val mesh = meshes[inst.meshId] ?: continue
            if (inst.matKind != lastKind) {
                bindMaterial(pbr, tx, inst.matKind)
                lastKind = inst.matKind
            }
            GlMath.setIdentity(modelMat)
            GlMath.translate(modelMat, inst.x, inst.y, inst.z)
            if (inst.rotY != 0f) GlMath.rotateY(modelMat, inst.rotY)
            GlMath.scale(modelMat, inst.sx, inst.sy, inst.sz)
            pbr.setMat4("uModel", modelMat)
            pbr.setVec2("uUvScale", inst.uvScaleX, inst.uvScaleY)
            pbr.setVec3("uBaseColor", inst.colorR, inst.colorG, inst.colorB)
            pbr.setVec3("uEmissive", inst.emissiveR * emissiveScale, inst.emissiveG * emissiveScale, inst.emissiveB * emissiveScale)
            pbr.setFloat("uMetallic", inst.metallic)
            pbr.setFloat("uRoughness", inst.roughness)
            pbr.setFloat("uNormalStrength", inst.normalStrength)
            pbr.setFloat("uWindStrength", inst.windStrength)
            mesh.draw()
        }
    }

    private fun drawFamilyCar(sh: ShaderBank, tx: TextureBank, mood: LightingMood, directOut: Boolean) {
        val box = meshes["box"] ?: return
        val cyl = meshes["cyl"] ?: return
        val sphere = meshes["sphere"] ?: return
        val pbr = sh.pbr
        bindGlobalPbrUniforms(pbr, mood, directOut)
        bindMaterial(pbr, tx, MaterialKind.METAL)
        pbr.setVec2("uUvScale", 1f, 1f)
        pbr.setFloat("uWindStrength", 0f)

        val gy = DymerkaWorld.terrainHeight(carX, carZ)
        val bounce = if (phase == GamePhase.DRIVING_INTRO) sin(elapsedTime * 18f) * 0.03f else 0f

        fun carPart(
            mesh: GlMesh, lx: Float, ly: Float, lz: Float,
            sx: Float, sy: Float, sz: Float,
            r: Float, g: Float, b: Float,
            metal: Float = 0.72f, rough: Float = 0.25f,
            er: Float = 0f, eg: Float = 0f, eb: Float = 0f,
            spinX: Float = 0f, rotZ: Float = 0f
        ) {
            GlMath.setIdentity(modelMat)
            GlMath.translate(modelMat, carX, gy + bounce, carZ)
            GlMath.rotateY(modelMat, carYawDeg)
            GlMath.translate(modelMat, lx, ly, lz)
            if (spinX != 0f) GlMath.rotateX(modelMat, spinX)
            if (rotZ != 0f) GlMath.rotateZ(modelMat, rotZ)
            if (mesh === cyl && rotZ != 0f) GlMath.translate(modelMat, 0f, -0.5f * sy, 0f)
            GlMath.scale(modelMat, sx, sy, sz)
            pbr.setMat4("uModel", modelMat)
            pbr.setVec3("uBaseColor", r, g, b)
            pbr.setVec3("uEmissive", er, eg, eb)
            pbr.setFloat("uMetallic", metal)
            pbr.setFloat("uRoughness", rough)
            mesh.draw()
        }

        // Glossy family SUV / Crossover chassis (metallic sky-teal!)
        carPart(box, 0f, 0.86f, 0f, 2.08f, 0.88f, 4.35f, 0.14f, 0.56f, 0.74f, 0.80f, 0.22f)
        // Upper cabin
        carPart(box, 0f, 1.62f, -0.22f, 1.84f, 0.74f, 2.55f, 0.18f, 0.62f, 0.80f, 0.78f, 0.22f)
        // Windshield & tinted glass band
        carPart(box, 0f, 1.60f, -0.22f, 1.88f, 0.48f, 2.60f, 0.12f, 0.18f, 0.26f, 0.90f, 0.10f)
        // Roof rack rails
        carPart(box, -0.68f, 2.05f, -0.35f, 0.10f, 0.10f, 1.95f, 0.82f, 0.86f, 0.90f, 0.9f, 0.2f)
        carPart(box, 0.68f, 2.05f, -0.35f, 0.10f, 0.10f, 1.95f, 0.82f, 0.86f, 0.90f, 0.9f, 0.2f)
        // Bumpers
        carPart(box, 0f, 0.52f, 2.20f, 2.12f, 0.26f, 0.24f, 0.16f, 0.18f, 0.22f, 0.4f, 0.5f)
        carPart(box, 0f, 0.52f, -2.20f, 2.12f, 0.26f, 0.24f, 0.16f, 0.18f, 0.22f, 0.4f, 0.5f)

        // Bright warm headlights (+Z front in local car coords)
        val hGlow = if (phase == GamePhase.DRIVING_INTRO || mood.isNight) 2.2f else 0.7f
        for (hx in listOf(-0.72f, 0.72f)) {
            carPart(sphere, hx, 0.92f, 2.18f, 0.34f, 0.24f, 0.16f, 1f, 0.96f, 0.82f, 0.1f, 0.1f, hGlow, hGlow * 0.9f, hGlow * 0.55f)
            // Red taillights
            carPart(box, hx, 0.96f, -2.18f, 0.42f, 0.20f, 0.12f, 1f, 0.18f, 0.14f, 0.1f, 0.2f, 1.6f, 0.12f, 0.08f)
        }

        // 4 spinning tires + metallic rims
        val wheelCoords = listOf(-1.05f to 1.32f, 1.05f to 1.32f, -1.05f to -1.32f, 1.05f to -1.32f)
        for ((wx, wz) in wheelCoords) {
            carPart(cyl, wx, 0.42f, wz, 0.82f, 0.34f, 0.82f, 0.12f, 0.13f, 0.14f, 0.05f, 0.85f, spinX = wheelSpinDeg, rotZ = 90f)
            carPart(cyl, wx + if (wx > 0) 0.14f else -0.14f, 0.42f, wz, 0.48f, 0.16f, 0.48f, 0.88f, 0.90f, 0.94f, 0.95f, 0.20f, spinX = wheelSpinDeg, rotZ = 90f)
        }
    }

    private fun drawSignboards(sh: ShaderBank, tx: TextureBank, mood: LightingMood, directOut: Boolean) {
        val quad = meshes["sign_quad"] ?: return
        val pbr = sh.pbr
        bindGlobalPbrUniforms(pbr, mood, directOut)
        GLES30.glDisable(GLES30.GL_CULL_FACE)

        GLES30.glActiveTexture(GLES30.GL_TEXTURE1)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, tx.flatNormalTex)
        GLES30.glActiveTexture(GLES30.GL_TEXTURE2)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, tx.whiteTex)

        // Welcome archway sign ("ВЕЛИКА ДИМЕРКА")
        GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, tx.archSignTex)
        GlMath.setIdentity(modelMat)
        GlMath.translate(modelMat, 0f, DymerkaWorld.terrainHeight(0f, 27.5f) + 6.45f, 27.5f)
        GlMath.scale(modelMat, 8.6f, 2.5f, 1f)
        pbr.setMat4("uModel", modelMat)
        pbr.setVec2("uUvScale", 1f, 1f)
        pbr.setVec3("uBaseColor", 1f, 1f, 1f)
        pbr.setVec3("uEmissive", 0.35f, 0.30f, 0.22f)
        pbr.setFloat("uMetallic", 0.1f)
        pbr.setFloat("uRoughness", 0.45f)
        pbr.setFloat("uWindStrength", 0f)
        quad.draw()

        // Bogdanivka departure signboard at z=59 ("БОГДАНІВКА • ДО ВЕЛИКОЇ ДИМЕРКИ")
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, tx.bogdanivkaSignTex)
        GlMath.setIdentity(modelMat)
        GlMath.translate(modelMat, 0f, DymerkaWorld.terrainHeight(0f, 59f) + 5.2f, 59f)
        GlMath.scale(modelMat, 9.8f, 2.8f, 1f)
        pbr.setMat4("uModel", modelMat)
        pbr.setVec3("uEmissive", 0.38f, 0.32f, 0.20f)
        quad.draw()

        // Village shop sign ("ДИМЕРКА МАРКЕТ")
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, tx.shopSignTex)
        GlMath.setIdentity(modelMat)
        GlMath.translate(modelMat, -18.3f, DymerkaWorld.terrainHeight(-19.5f, -13.5f) + 4.15f, -9.85f)
        GlMath.rotateY(modelMat, 18f)
        GlMath.scale(modelMat, 6.2f, 1.7f, 1f)
        pbr.setMat4("uModel", modelMat)
        pbr.setVec3("uEmissive", 0.42f, 0.32f, 0.20f)
        quad.draw()

        GLES30.glEnable(GLES30.GL_CULL_FACE)
    }

    private fun drawHeroes(sh: ShaderBank, tx: TextureBank, mood: LightingMood, directOut: Boolean) {
        val box = meshes["box"] ?: return
        val cyl = meshes["cyl"] ?: return
        val sphere = meshes["sphere"] ?: return
        val disc = meshes["portrait_disc"] ?: return
        val ring = meshes["ground_ring"] ?: return
        val pbr = sh.pbr

        for (hero in heroEntities) {
            val s = hero.spec
            val hScale = s.heightScale
            val walkAmp = (hero.speed / 7.5f).coerceIn(0f, 1.25f)
            val swing = sin(hero.animPhase) * 34f * walkAmp
            val bob = if (hero.onGround) kotlin.math.abs(cos(hero.animPhase)) * 0.08f * walkAmp else 0.12f

            if (phase == GamePhase.PLAYING && hero.spec.id == activeHeroId) {
                bindGlobalPbrUniforms(pbr, mood, directOut)
                bindMaterial(pbr, tx, MaterialKind.SOLID)
                GlMath.setIdentity(modelMat)
                GlMath.translate(modelMat, hero.x, hero.y + 0.06f, hero.z)
                val pulse = 1.0f + 0.08f * sin(elapsedTime * 5.0f)
                GlMath.scale(modelMat, pulse, 1f, pulse)
                pbr.setMat4("uModel", modelMat)
                pbr.setVec2("uUvScale", 1f, 1f)
                pbr.setVec3("uBaseColor", s.accentRgb)
                pbr.setVec3("uEmissive", s.accentRgb[0] * 1.4f, s.accentRgb[1] * 1.4f, s.accentRgb[2] * 1.4f)
                pbr.setFloat("uWindStrength", 0f)
                GLES30.glDisable(GLES30.GL_CULL_FACE)
                ring.draw()
                GLES30.glEnable(GLES30.GL_CULL_FACE)
            }

            bindGlobalPbrUniforms(pbr, mood, directOut)
            bindMaterial(pbr, tx, MaterialKind.SOLID)
            pbr.setVec2("uUvScale", 1f, 1f)
            pbr.setVec3("uEmissive", 0f, 0f, 0f)
            pbr.setFloat("uMetallic", 0.05f)
            pbr.setFloat("uRoughness", 0.62f)
            pbr.setFloat("uWindStrength", 0f)

            val baseY = hero.y + bob

            fun drawPart(
                mesh: GlMesh, lx: Float, ly: Float, lz: Float,
                sx: Float, sy: Float, sz: Float, rgb: FloatArray,
                pivotSwingDeg: Float = 0f, pivotY: Float = 0f, emissiveBoost: Float = 0f
            ) {
                GlMath.setIdentity(modelMat)
                GlMath.translate(modelMat, hero.x, baseY, hero.z)
                GlMath.rotateY(modelMat, hero.yawDeg)
                GlMath.scale(modelMat, hScale, hScale, hScale)
                if (pivotSwingDeg != 0f) {
                    GlMath.translate(modelMat, lx, pivotY, lz)
                    GlMath.rotateX(modelMat, pivotSwingDeg)
                    GlMath.translate(modelMat, 0f, ly - pivotY, 0f)
                } else {
                    GlMath.translate(modelMat, lx, ly, lz)
                }
                GlMath.scale(modelMat, sx, sy, sz)
                pbr.setMat4("uModel", modelMat)
                pbr.setVec3("uBaseColor", rgb)
                if (emissiveBoost > 0f) {
                    pbr.setVec3("uEmissive", rgb[0] * emissiveBoost, rgb[1] * emissiveBoost, rgb[2] * emissiveBoost)
                } else {
                    pbr.setVec3("uEmissive", 0f, 0f, 0f)
                }
                mesh.draw()
            }

            drawPart(box, -0.17f, 0.42f, 0f, 0.24f, 0.68f, 0.24f, s.pantsRgb, swing, 0.78f)
            drawPart(box, 0.17f, 0.42f, 0f, 0.24f, 0.68f, 0.24f, s.pantsRgb, -swing, 0.78f)
            drawPart(box, -0.17f, 0.11f, 0.08f, 0.25f, 0.18f, 0.36f, s.shoesRgb, swing, 0.78f)
            drawPart(box, 0.17f, 0.11f, 0.08f, 0.25f, 0.18f, 0.36f, s.shoesRgb, -swing, 0.78f)
            drawPart(box, 0f, 1.12f, 0f, 0.64f, 0.74f, 0.36f, s.shirtRgb)
            drawPart(box, 0f, 1.16f, -0.22f, 0.44f, 0.48f, 0.16f, s.accentRgb, emissiveBoost = 0.18f)
            drawPart(box, -0.44f, 1.12f, 0f, 0.20f, 0.66f, 0.20f, s.shirtRgb, -swing * 0.9f, 1.42f)
            drawPart(box, 0.44f, 1.12f, 0f, 0.20f, 0.66f, 0.20f, s.shirtRgb, swing * 0.9f, 1.42f)
            drawPart(sphere, -0.44f, 0.78f, 0f, 0.21f, 0.21f, 0.21f, s.skinRgb, -swing * 0.9f, 1.42f)
            drawPart(sphere, 0.44f, 0.78f, 0f, 0.21f, 0.21f, 0.21f, s.skinRgb, swing * 0.9f, 1.42f)
            drawPart(sphere, 0f, 1.84f, 0f, 0.68f, 0.70f, 0.64f, s.skinRgb)

            when (s.hairStyle) {
                HairStyle.BANGS_BROWN -> {
                    drawPart(sphere, 0f, 1.97f, -0.06f, 0.72f, 0.56f, 0.68f, s.hairRgb)
                    drawPart(box, 0f, 2.08f, 0.24f, 0.54f, 0.16f, 0.18f, s.hairRgb)
                }
                HairStyle.SHORT_DARK -> {
                    drawPart(sphere, 0f, 1.98f, -0.04f, 0.72f, 0.54f, 0.68f, s.hairRgb)
                }
                HairStyle.CURLY_BLONDE_TAILS -> {
                    drawPart(sphere, 0f, 1.98f, -0.06f, 0.74f, 0.56f, 0.70f, s.hairRgb)
                    drawPart(sphere, -0.42f, 1.78f, -0.10f, 0.34f, 0.52f, 0.34f, s.hairRgb)
                    drawPart(sphere, 0.42f, 1.78f, -0.10f, 0.34f, 0.52f, 0.34f, s.hairRgb)
                    drawPart(sphere, -0.46f, 1.50f, -0.12f, 0.26f, 0.32f, 0.26f, s.hairRgb)
                    drawPart(sphere, 0.46f, 1.50f, -0.12f, 0.26f, 0.32f, 0.26f, s.hairRgb)
                    drawPart(cyl, -0.34f, 1.92f, -0.06f, 0.18f, 0.10f, 0.18f, s.accentRgb)
                    drawPart(cyl, 0.34f, 1.92f, -0.06f, 0.18f, 0.10f, 0.18f, s.accentRgb)
                }
                HairStyle.SWEPT_LIGHT_BROWN -> {
                    drawPart(sphere, 0f, 2.00f, -0.05f, 0.71f, 0.52f, 0.66f, s.hairRgb)
                    drawPart(box, 0.12f, 2.13f, 0.22f, 0.42f, 0.15f, 0.18f, s.hairRgb)
                }
            }

            tx.heroPortraits[s.id]?.let { pTex ->
                sh.portrait.use()
                sh.portrait.setMat4("uViewProj", viewProjMat)
                sh.portrait.setVec3("uCameraPos", camPos)
                sh.portrait.setVec3("uSunColor", mood.sunColor)
                sh.portrait.setVec3("uAmbient", mood.skyAmbient)
                sh.portrait.setVec3("uRingColor", s.accentRgb)
                sh.portrait.setInt("uDirectOutput", if (directOut) 1 else 0)
                GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
                GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, pTex)
                sh.portrait.setInt("uPortrait", 0)

                GlMath.setIdentity(modelMat)
                GlMath.translate(modelMat, hero.x, baseY, hero.z)
                GlMath.rotateY(modelMat, hero.yawDeg)
                GlMath.scale(modelMat, hScale, hScale, hScale)
                GlMath.translate(modelMat, 0f, 1.84f, 0.34f)
                GlMath.scale(modelMat, 0.62f, 0.62f, 1f)
                sh.portrait.setMat4("uModel", modelMat)
                disc.draw()
            }
        }
    }

    private fun drawStars(sh: ShaderBank, tx: TextureBank, mood: LightingMood, directOut: Boolean) {
        val starMesh = meshes["star"] ?: return
        val pbr = sh.pbr
        bindGlobalPbrUniforms(pbr, mood, directOut)
        bindMaterial(pbr, tx, MaterialKind.METAL)
        GLES30.glDisable(GLES30.GL_CULL_FACE)
        for (star in world.stars) {
            if (star.collected) continue
            val bobY = star.baseY + sin(elapsedTime * 3.0f + star.id) * 0.25f
            GlMath.setIdentity(modelMat)
            GlMath.translate(modelMat, star.x, bobY, star.z)
            GlMath.rotateY(modelMat, elapsedTime * 88f + star.id * 40f)
            val pulse = 1.0f + 0.10f * sin(elapsedTime * 4.5f + star.id)
            GlMath.scale(modelMat, pulse, pulse, pulse)
            pbr.setMat4("uModel", modelMat)
            pbr.setVec2("uUvScale", 1f, 1f)
            pbr.setVec3("uBaseColor", 1.0f, 0.86f, 0.22f)
            pbr.setVec3("uEmissive", 1.9f, 1.35f, 0.25f)
            pbr.setFloat("uMetallic", 0.95f)
            pbr.setFloat("uRoughness", 0.15f)
            pbr.setFloat("uWindStrength", 0f)
            starMesh.draw()
        }
        GLES30.glEnable(GLES30.GL_CULL_FACE)
    }

    private fun drawWater(sh: ShaderBank, mood: LightingMood, directOut: Boolean) {
        val waterMesh = meshes["water"] ?: return
        GLES30.glEnable(GLES30.GL_BLEND)
        GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE_MINUS_SRC_ALPHA)
        sh.water.use()
        GlMath.setIdentity(modelMat)
        GlMath.translate(modelMat, DymerkaWorld.POND_CENTER_X, DymerkaWorld.WATER_LEVEL, DymerkaWorld.POND_CENTER_Z)
        sh.water.setMat4("uModel", modelMat)
        sh.water.setMat4("uViewProj", viewProjMat)
        sh.water.setFloat("uTime", elapsedTime)
        sh.water.setVec3("uCameraPos", camPos)
        sh.water.setVec3("uSunDir", mood.sunDir)
        sh.water.setVec3("uSunColor", mood.sunColor)
        sh.water.setVec3("uSkyColor", mood.zenithColor)
        sh.water.setVec3("uHorizonColor", mood.horizonColor)
        sh.water.setVec3("uFogColor", mood.fogColor)
        sh.water.setFloat("uFogDensity", mood.fogDensity)
        sh.water.setInt("uDirectOutput", if (directOut) 1 else 0)
        waterMesh.draw()
        GLES30.glDisable(GLES30.GL_BLEND)
    }

    private fun drawVolumetricLights(sh: ShaderBank, mood: LightingMood, directOut: Boolean) {
        val cone = meshes["vol_cone"] ?: return
        GLES30.glEnable(GLES30.GL_BLEND)
        GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE)
        GLES30.glDepthMask(false)
        GLES30.glDisable(GLES30.GL_CULL_FACE)

        sh.volumetric.use()
        sh.volumetric.setMat4("uViewProj", viewProjMat)
        sh.volumetric.setVec3("uCameraPos", camPos)
        sh.volumetric.setInt("uDirectOutput", if (directOut) 1 else 0)

        // Car volumetric headlight beams slicing ahead during the drive intro!
        if (phase == GamePhase.DRIVING_INTRO) {
            val gy = DymerkaWorld.terrainHeight(carX, carZ)
            for (hx in listOf(-0.72f, 0.72f)) {
                GlMath.setIdentity(modelMat)
                GlMath.translate(modelMat, carX, gy + 0.9f, carZ)
                GlMath.rotateY(modelMat, carYawDeg)
                GlMath.translate(modelMat, hx, 0f, 2.2f)
                GlMath.rotateX(modelMat, 90f)
                GlMath.scale(modelMat, 1.4f, 9.0f, 1.4f)
                sh.volumetric.setMat4("uModel", modelMat)
                sh.volumetric.setVec3("uColor", 1.0f, 0.92f, 0.68f)
                sh.volumetric.setFloat("uIntensity", 0.30f)
                cone.draw()
            }
        }

        val lampConeIntensity = if (mood.isNight) 0.42f else 0.16f
        for (l in world.lamps) {
            GlMath.setIdentity(modelMat)
            if (l.isCampfire) {
                GlMath.translate(modelMat, l.x, l.y + 4.8f, l.z)
                GlMath.scale(modelMat, 3.6f, 5.2f, 3.6f)
                sh.volumetric.setVec3("uColor", 1.0f, 0.55f, 0.18f)
                sh.volumetric.setFloat("uIntensity", 0.28f)
            } else {
                GlMath.translate(modelMat, l.x, l.y, l.z)
                GlMath.scale(modelMat, 2.8f, 4.9f, 2.8f)
                sh.volumetric.setVec3("uColor", 1.0f, 0.80f, 0.42f)
                sh.volumetric.setFloat("uIntensity", lampConeIntensity)
            }
            sh.volumetric.setMat4("uModel", modelMat)
            cone.draw()
        }

        if (!mood.isNight) {
            val raySpots = listOf(-8f to -4f, 6f to 2f, 18f to -14f, -20f to 16f)
            for ((rx, rz) in raySpots) {
                GlMath.setIdentity(modelMat)
                GlMath.translate(modelMat, rx, 26f, rz)
                GlMath.rotateZ(modelMat, 24f)
                GlMath.rotateX(modelMat, -18f)
                GlMath.scale(modelMat, 5.6f, 32f, 5.6f)
                sh.volumetric.setMat4("uModel", modelMat)
                sh.volumetric.setVec3("uColor", mood.sunColor)
                sh.volumetric.setFloat("uIntensity", 0.11f)
                cone.draw()
            }
        }

        GLES30.glEnable(GLES30.GL_CULL_FACE)
        GLES30.glDepthMask(true)
        GLES30.glDisable(GLES30.GL_BLEND)
    }

    private fun currentLightingMood(preset: TimeOfDayPreset): LightingMood = when (preset) {
        TimeOfDayPreset.MORNING -> LightingMood(
            sunDir = GlMath.normalize3(0.65f, 0.42f, -0.62f),
            sunColor = floatArrayOf(1.00f, 0.88f, 0.72f), sunIntensity = 2.65f,
            zenithColor = floatArrayOf(0.24f, 0.52f, 0.88f), horizonColor = floatArrayOf(0.96f, 0.82f, 0.70f),
            skyAmbient = floatArrayOf(0.45f, 0.56f, 0.74f), groundAmbient = floatArrayOf(0.24f, 0.22f, 0.18f),
            fogColor = floatArrayOf(0.86f, 0.79f, 0.74f), fogSunColor = floatArrayOf(1.00f, 0.88f, 0.68f),
            fogDensity = 0.0085f, lampIntensity = 1.2f, starFactor = 0f, cloudStrength = 0.72f, exposure = 1.12f, isNight = false
        )
        TimeOfDayPreset.DAY -> LightingMood(
            sunDir = GlMath.normalize3(0.38f, 0.82f, 0.44f),
            sunColor = floatArrayOf(1.00f, 0.97f, 0.90f), sunIntensity = 3.15f,
            zenithColor = floatArrayOf(0.18f, 0.48f, 0.92f), horizonColor = floatArrayOf(0.66f, 0.82f, 0.96f),
            skyAmbient = floatArrayOf(0.50f, 0.62f, 0.80f), groundAmbient = floatArrayOf(0.26f, 0.28f, 0.20f),
            fogColor = floatArrayOf(0.68f, 0.82f, 0.95f), fogSunColor = floatArrayOf(0.98f, 0.95f, 0.84f),
            fogDensity = 0.0062f, lampIntensity = 0.5f, starFactor = 0f, cloudStrength = 0.82f, exposure = 1.05f, isNight = false
        )
        TimeOfDayPreset.GOLDEN_HOUR -> LightingMood(
            sunDir = GlMath.normalize3(-0.72f, 0.26f, -0.64f),
            sunColor = floatArrayOf(1.00f, 0.64f, 0.30f), sunIntensity = 3.10f,
            zenithColor = floatArrayOf(0.16f, 0.28f, 0.58f), horizonColor = floatArrayOf(1.00f, 0.56f, 0.30f),
            skyAmbient = floatArrayOf(0.42f, 0.38f, 0.56f), groundAmbient = floatArrayOf(0.24f, 0.16f, 0.12f),
            fogColor = floatArrayOf(0.84f, 0.52f, 0.36f), fogSunColor = floatArrayOf(1.00f, 0.72f, 0.38f),
            fogDensity = 0.0092f, lampIntensity = 3.6f, starFactor = 0.22f, cloudStrength = 0.80f, exposure = 1.18f, isNight = false
        )
        TimeOfDayPreset.NIGHT -> LightingMood(
            sunDir = GlMath.normalize3(-0.45f, 0.58f, -0.68f),
            sunColor = floatArrayOf(0.45f, 0.60f, 0.95f), sunIntensity = 1.05f,
            zenithColor = floatArrayOf(0.03f, 0.05f, 0.14f), horizonColor = floatArrayOf(0.08f, 0.13f, 0.26f),
            skyAmbient = floatArrayOf(0.14f, 0.20f, 0.36f), groundAmbient = floatArrayOf(0.06f, 0.07f, 0.10f),
            fogColor = floatArrayOf(0.06f, 0.09f, 0.18f), fogSunColor = floatArrayOf(0.18f, 0.24f, 0.44f),
            fogDensity = 0.0110f, lampIntensity = 6.2f, starFactor = 1.0f, cloudStrength = 0.38f, exposure = 1.38f, isNight = true
        )
    }

    private fun emitHud() {
        val active = heroEntities[activeHeroId.index]
        val collected = world.stars.count { it.collected }
        val progress = (introTime / introDuration).coerceIn(0f, 1f)
        val subtitle = when {
            progress < 0.38f -> "Виїжджаємо з Богданівки..."
            progress < 0.76f -> "Їдемо до Великої Димерки!"
            else -> "Під'їжджаємо до нашого дому..."
        }
        val activeDlg = if (phase == GamePhase.ARRIVAL_DIALOGUE) {
            arrivalDialogues.getOrNull(dialogueIndex)
        } else null

        onHudUpdate(
            GameHudState(
                phase = phase,
                started = phase == GamePhase.PLAYING,
                activeHero = activeHeroId,
                starsCollected = collected,
                totalStars = world.stars.size,
                allStarsCollected = collected == world.stars.size,
                playerX = active.x,
                playerZ = active.z,
                playerYawDeg = active.yawDeg,
                landmarkName = DymerkaWorld.landmarkNameAt(active.x, active.z),
                introProgress = progress,
                introSubtitle = subtitle,
                activeDialogue = activeDlg,
                graphics = graphics,
                dashCooldownRatio = (dashCooldown / 1.6f).coerceIn(0f, 1f),
                radarHeroes = heroEntities.map { h ->
                    RadarDot(h.x, h.z, h.spec.accentColor, isHero = true, isActive = h.spec.id == activeHeroId)
                },
                radarStars = world.stars.filter { !it.collected }.map { s ->
                    RadarDot(s.x, s.z, androidx.compose.ui.graphics.Color(0xFFFFD54F), isHero = false)
                },
                fpsEstimate = currentFps,
                isSceneReady = (initStage == 6),
                glError = glErrorMsg
            )
        )
    }
}
