package com.example.engine

import android.opengl.GLES30
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/**
 * Dynamic GPU point-sprite particle engine (position, RGBA color, size).
 * Renders campfire embers, ambient golden fireflies/pollen, hero sprint dust,
 * hero swap shimmer, and golden star collection explosions!
 */
class ParticleSystem(private val maxParticles: Int = 520) {
    private val rng = Random(2026)
    private val floatsPerVertex = 8 // x,y,z, r,g,b,a, size
    private val vertexData = FloatArray(maxParticles * floatsPerVertex)

    private val px = FloatArray(maxParticles)
    private val py = FloatArray(maxParticles)
    private val pz = FloatArray(maxParticles)
    private val vx = FloatArray(maxParticles)
    private val vy = FloatArray(maxParticles)
    private val vz = FloatArray(maxParticles)
    private val cr = FloatArray(maxParticles)
    private val cg = FloatArray(maxParticles)
    private val cb = FloatArray(maxParticles)
    private val life = FloatArray(maxParticles)
    private val maxLife = FloatArray(maxParticles)
    private val size = FloatArray(maxParticles)
    private val kind = IntArray(maxParticles) // 0=ambient firefly, 1=ember, 2=dust/burst

    private var activeCount = 0
    private var cursor = 0
    private var vao = 0
    private var vbo = 0
    private val buffer: FloatBuffer = ByteBuffer.allocateDirect(vertexData.size * 4)
        .order(ByteOrder.nativeOrder())
        .asFloatBuffer()

    fun resetForNewContext() {
        vao = 0
        vbo = 0
        activeCount = 0
        cursor = 0
    }

    fun initGl() {
        activeCount = 0
        cursor = 0
        val vaos = IntArray(1)
        val vbos = IntArray(1)
        GLES30.glGenVertexArrays(1, vaos, 0)
        GLES30.glGenBuffers(1, vbos, 0)
        vao = vaos[0]
        vbo = vbos[0]

        GLES30.glBindVertexArray(vao)
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, vbo)
        GLES30.glBufferData(GLES30.GL_ARRAY_BUFFER, vertexData.size * 4, null, GLES30.GL_DYNAMIC_DRAW)

        val stride = floatsPerVertex * 4
        GLES30.glEnableVertexAttribArray(0)
        GLES30.glVertexAttribPointer(0, 3, GLES30.GL_FLOAT, false, stride, 0)
        GLES30.glEnableVertexAttribArray(1)
        GLES30.glVertexAttribPointer(1, 4, GLES30.GL_FLOAT, false, stride, 3 * 4)
        GLES30.glEnableVertexAttribArray(2)
        GLES30.glVertexAttribPointer(2, 1, GLES30.GL_FLOAT, false, stride, 7 * 4)
        GLES30.glBindVertexArray(0)

        // Pre-seed ambient golden fireflies / pollen drifting around the village
        for (i in 0 until 160) {
            spawnAmbient(DymerkaWorld.CAMPFIRE_X * 0f, 0f)
        }
        // Pre-seed campfire embers
        for (i in 0 until 60) {
            spawnEmber()
        }
    }

    private fun nextSlot(): Int {
        val idx = cursor
        cursor = (cursor + 1) % maxParticles
        if (activeCount < maxParticles) activeCount++
        return idx
    }

    private fun spawnAmbient(centerX: Float, centerZ: Float) {
        val i = nextSlot()
        val angle = rng.nextFloat() * 6.28318f
        val r = 4f + rng.nextFloat() * 34f
        px[i] = centerX + cos(angle) * r
        pz[i] = centerZ + sin(angle) * r
        py[i] = DymerkaWorld.terrainHeight(px[i], pz[i]) + 0.8f + rng.nextFloat() * 6.5f
        vx[i] = (rng.nextFloat() - 0.5f) * 0.45f
        vy[i] = (rng.nextFloat() - 0.35f) * 0.30f
        vz[i] = (rng.nextFloat() - 0.5f) * 0.45f
        cr[i] = 1.0f
        cg[i] = 0.82f + rng.nextFloat() * 0.16f
        cb[i] = 0.32f + rng.nextFloat() * 0.25f
        maxLife[i] = 5f + rng.nextFloat() * 6f
        life[i] = rng.nextFloat() * maxLife[i]
        size[i] = 22f + rng.nextFloat() * 24f
        kind[i] = 0
    }

    private fun spawnEmber() {
        val i = nextSlot()
        val a = rng.nextFloat() * 6.28318f
        val r = rng.nextFloat() * 0.45f
        px[i] = DymerkaWorld.CAMPFIRE_X + cos(a) * r
        pz[i] = DymerkaWorld.CAMPFIRE_Z + sin(a) * r
        py[i] = DymerkaWorld.terrainHeight(px[i], pz[i]) + 0.55f + rng.nextFloat() * 0.5f
        vx[i] = (rng.nextFloat() - 0.5f) * 0.7f
        vy[i] = 1.35f + rng.nextFloat() * 2.1f
        vz[i] = (rng.nextFloat() - 0.5f) * 0.7f
        cr[i] = 1.0f
        cg[i] = 0.38f + rng.nextFloat() * 0.45f
        cb[i] = 0.08f
        maxLife[i] = 1.4f + rng.nextFloat() * 1.9f
        life[i] = rng.nextFloat() * maxLife[i]
        size[i] = 16f + rng.nextFloat() * 22f
        kind[i] = 1
    }

    fun emitBurst(x: Float, y: Float, z: Float, r: Float, g: Float, b: Float, count: Int = 36, speed: Float = 5.2f) {
        for (k in 0 until count) {
            val i = nextSlot()
            val theta = rng.nextFloat() * 6.28318f
            val phi = rng.nextFloat() * 3.14159f
            val sp = (0.35f + rng.nextFloat() * 0.85f) * speed
            px[i] = x
            py[i] = y
            pz[i] = z
            vx[i] = cos(theta) * sin(phi) * sp
            vy[i] = (0.4f + 0.8f * kotlin.math.abs(cos(phi))) * sp
            vz[i] = sin(theta) * sin(phi) * sp
            cr[i] = r
            cg[i] = g
            cb[i] = b
            maxLife[i] = 0.75f + rng.nextFloat() * 0.9f
            life[i] = maxLife[i]
            size[i] = 28f + rng.nextFloat() * 34f
            kind[i] = 2
        }
    }

    fun emitDust(x: Float, y: Float, z: Float, r: Float = 0.88f, g: Float = 0.80f, b: Float = 0.64f) {
        val i = nextSlot()
        px[i] = x + (rng.nextFloat() - 0.5f) * 0.45f
        py[i] = y + 0.12f
        pz[i] = z + (rng.nextFloat() - 0.5f) * 0.45f
        vx[i] = (rng.nextFloat() - 0.5f) * 0.9f
        vy[i] = 0.6f + rng.nextFloat() * 0.8f
        vz[i] = (rng.nextFloat() - 0.5f) * 0.9f
        cr[i] = r
        cg[i] = g
        cb[i] = b
        maxLife[i] = 0.55f + rng.nextFloat() * 0.45f
        life[i] = maxLife[i]
        size[i] = 24f + rng.nextFloat() * 18f
        kind[i] = 2
    }

    fun updateAndDraw(
        dt: Float,
        time: Float,
        viewProj: FloatArray,
        screenHeight: Int,
        shader: GlProgram,
        isNight: Boolean,
        directOutput: Boolean = false
    ) {
        if (vao == 0 || vbo == 0) return
        var out = 0
        var drawCount = 0
        for (i in 0 until activeCount) {
            life[i] -= dt
            if (life[i] <= 0f) {
                if (kind[i] == 0) {
                    val angle = rng.nextFloat() * 6.28318f
                    val r = 4f + rng.nextFloat() * 34f
                    px[i] = cos(angle) * r
                    pz[i] = sin(angle) * r
                    py[i] = DymerkaWorld.terrainHeight(px[i], pz[i]) + 0.8f + rng.nextFloat() * 6.0f
                    life[i] = maxLife[i]
                } else if (kind[i] == 1) {
                    val a = rng.nextFloat() * 6.28318f
                    val r = rng.nextFloat() * 0.45f
                    px[i] = DymerkaWorld.CAMPFIRE_X + cos(a) * r
                    pz[i] = DymerkaWorld.CAMPFIRE_Z + sin(a) * r
                    py[i] = DymerkaWorld.terrainHeight(px[i], pz[i]) + 0.55f
                    vx[i] = (rng.nextFloat() - 0.5f) * 0.7f
                    vy[i] = 1.4f + rng.nextFloat() * 2.0f
                    vz[i] = (rng.nextFloat() - 0.5f) * 0.7f
                    life[i] = maxLife[i]
                } else {
                    continue
                }
            }
            px[i] += vx[i] * dt
            py[i] += vy[i] * dt
            pz[i] += vz[i] * dt
            if (kind[i] == 1) {
                vx[i] += sin(time * 3f + i) * 0.4f * dt
            } else if (kind[i] == 2) {
                vy[i] -= 4.2f * dt
            } else {
                py[i] += sin(time * 1.4f + i * 0.7f) * 0.25f * dt
            }

            val ratio = (life[i] / maxLife[i]).coerceIn(0f, 1f)
            val alpha = if (kind[i] == 0) {
                val base = if (isNight) 0.95f else 0.55f
                sin(ratio * 3.14159f) * base
            } else {
                ratio
            }

            vertexData[out++] = px[i]
            vertexData[out++] = py[i]
            vertexData[out++] = pz[i]
            vertexData[out++] = cr[i] * (if (kind[i] == 1) 1.8f else 1.25f)
            vertexData[out++] = cg[i] * (if (kind[i] == 1) 1.4f else 1.15f)
            vertexData[out++] = cb[i]
            vertexData[out++] = alpha
            vertexData[out++] = size[i]
            drawCount++
        }

        if (drawCount == 0) return

        buffer.position(0)
        buffer.put(vertexData, 0, drawCount * floatsPerVertex)
        buffer.position(0)

        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, vbo)
        GLES30.glBufferSubData(GLES30.GL_ARRAY_BUFFER, 0, drawCount * floatsPerVertex * 4, buffer)

        shader.use()
        shader.setMat4("uViewProj", viewProj)
        shader.setFloat("uPointScale", screenHeight * 0.34f)
        shader.setInt("uDirectOutput", if (directOutput) 1 else 0)

        GLES30.glEnable(GLES30.GL_BLEND)
        GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE)
        GLES30.glDepthMask(false)

        GLES30.glBindVertexArray(vao)
        GLES30.glDrawArrays(GLES30.GL_POINTS, 0, drawCount)
        GLES30.glBindVertexArray(0)

        GLES30.glDepthMask(true)
        GLES30.glDisable(GLES30.GL_BLEND)
    }

    fun release() {
        val arr = IntArray(1)
        arr[0] = vao
        GLES30.glDeleteVertexArrays(1, arr, 0)
        arr[0] = vbo
        GLES30.glDeleteBuffers(1, arr, 0)
    }
}
