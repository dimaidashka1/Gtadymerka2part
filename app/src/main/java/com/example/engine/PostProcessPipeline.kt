package com.example.engine

import android.opengl.GLES30
import android.util.Log
import com.example.game.ColorGradePreset
import com.example.game.GraphicsSettings

/**
 * Multi-pass HDR-like Post-Processing Pipeline:
 *  Pass 1: Scene FBO (full-res color + depth renderbuffer)
 *  Pass 2: Bright-Pass extraction (half-res)
 *  Pass 3: Ping-Pong Separable Gaussian Blur (2 H/V iterations for silky bloom)
 *  Pass 4: Composite + ACES Filmic Tone Mapping + Live Color Grading + Vignette
 */
class PostProcessPipeline {
    private var width = 0
    private var height = 0
    private var bloomW = 0
    private var bloomH = 0

    private var sceneFbo = 0
    private var sceneColorTex = 0
    private var sceneDepthRb = 0

    private var brightFbo = 0
    private var brightTex = 0
    private var pingFbo = 0
    private var pingTex = 0
    private var pongFbo = 0
    private var pongTex = 0

    private var quadVao = 0
    var ready = false
        private set

    fun resetForNewContext() {
        sceneFbo = 0; brightFbo = 0; pingFbo = 0; pongFbo = 0
        sceneColorTex = 0; brightTex = 0; pingTex = 0; pongTex = 0
        sceneDepthRb = 0
        quadVao = 0
        quadVbo = 0
        width = 0
        height = 0
        bloomW = 0
        bloomH = 0
        ready = false
    }

    private var quadVbo = 0

    fun init(w: Int, h: Int) {
        if (quadVao == 0) {
            val pair = ProceduralGeometry.createFullscreenQuadWithVbo()
            quadVao = pair[0]
            quadVbo = pair[1]
        }
        val tw = w.coerceAtLeast(16)
        val th = h.coerceAtLeast(16)
        if (width == tw && height == th && ready) return
        releaseTargets()

        width = tw
        height = th
        bloomW = (width / 2).coerceAtLeast(8)
        bloomH = (height / 2).coerceAtLeast(8)

        val scenePair = createColorDepthFbo(width, height)
        sceneFbo = scenePair[0]
        sceneColorTex = scenePair[1]
        sceneDepthRb = scenePair[2]

        val bPair = createColorFbo(bloomW, bloomH)
        brightFbo = bPair[0]; brightTex = bPair[1]

        val p1Pair = createColorFbo(bloomW, bloomH)
        pingFbo = p1Pair[0]; pingTex = p1Pair[1]

        val p2Pair = createColorFbo(bloomW, bloomH)
        pongFbo = p2Pair[0]; pongTex = p2Pair[1]

        ready = (sceneFbo != 0 && brightFbo != 0 && pingFbo != 0 && pongFbo != 0)
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, 0)
    }

    fun beginScene() {
        if (ready) {
            GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, sceneFbo)
            GLES30.glViewport(0, 0, width, height)
        } else {
            GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, 0)
            GLES30.glViewport(0, 0, width, height)
        }
        GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT or GLES30.GL_DEPTH_BUFFER_BIT)
    }

    fun endAndComposite(shaders: ShaderBank, settings: GraphicsSettings, exposure: Float) {
        if (!ready || quadVao == 0) return

        GLES30.glDisable(GLES30.GL_DEPTH_TEST)
        GLES30.glDisable(GLES30.GL_BLEND)
        GLES30.glBindVertexArray(quadVao)

        val bloomStrength = settings.bloomIntensity.coerceIn(0f, 1.5f)
        var bloomResultTex = brightTex

        if (bloomStrength > 0.01f) {
            // Pass 2: Bright-pass extraction
            GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, brightFbo)
            GLES30.glViewport(0, 0, bloomW, bloomH)
            shaders.brightPass.use()
            GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
            GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, sceneColorTex)
            shaders.brightPass.setInt("uScene", 0)
            shaders.brightPass.setFloat("uThreshold", 0.72f)
            GLES30.glDrawArrays(GLES30.GL_TRIANGLE_STRIP, 0, 4)

            // Pass 3: Separable Gaussian Blur (2 passes for wide soft bloom)
            shaders.blur.use()
            shaders.blur.setInt("uImage", 0)
            var readTex = brightTex
            val texelX = 1.6f / bloomW.toFloat()
            val texelY = 1.6f / bloomH.toFloat()
            for (pass in 0 until 2) {
                val radiusScale = if (pass == 0) 1.0f else 2.15f
                // Horizontal -> ping
                GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, pingFbo)
                GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, readTex)
                shaders.blur.setVec2("uDirection", texelX * radiusScale, 0f)
                GLES30.glDrawArrays(GLES30.GL_TRIANGLE_STRIP, 0, 4)
                // Vertical -> pong
                GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, pongFbo)
                GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, pingTex)
                shaders.blur.setVec2("uDirection", 0f, texelY * radiusScale)
                GLES30.glDrawArrays(GLES30.GL_TRIANGLE_STRIP, 0, 4)
                readTex = pongTex
            }
            bloomResultTex = pongTex
        }

        // Pass 4: Composite + ACES Tone Mapping + Color Grading + Vignette -> Screen
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, 0)
        GLES30.glViewport(0, 0, width, height)
        GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT)

        val grade = gradeParams(settings.colorGrade)
        shaders.composite.use()
        GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, sceneColorTex)
        shaders.composite.setInt("uScene", 0)

        GLES30.glActiveTexture(GLES30.GL_TEXTURE1)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, bloomResultTex)
        shaders.composite.setInt("uBloom", 1)

        shaders.composite.setFloat("uBloomStrength", bloomStrength * 0.95f)
        shaders.composite.setFloat("uExposure", exposure)
        shaders.composite.setFloat("uContrast", grade.contrast)
        shaders.composite.setFloat("uSaturation", grade.saturation)
        shaders.composite.setVec3("uLift", grade.liftR, grade.liftG, grade.liftB)
        shaders.composite.setVec3("uGain", grade.gainR, grade.gainG, grade.gainB)
        shaders.composite.setFloat("uVignette", if (settings.vignetteEnabled) 0.34f else 0.0f)

        GLES30.glDrawArrays(GLES30.GL_TRIANGLE_STRIP, 0, 4)
        GLES30.glBindVertexArray(0)
        GLES30.glEnable(GLES30.GL_DEPTH_TEST)
    }

    private data class GradeParams(
        val contrast: Float,
        val saturation: Float,
        val liftR: Float, val liftG: Float, val liftB: Float,
        val gainR: Float, val gainG: Float, val gainB: Float
    )

    private fun gradeParams(preset: ColorGradePreset): GradeParams = when (preset) {
        ColorGradePreset.GOLDEN -> GradeParams(
            contrast = 1.07f, saturation = 1.18f,
            liftR = 0.015f, liftG = 0.005f, liftB = -0.010f,
            gainR = 1.07f, gainG = 1.01f, gainB = 0.90f
        )
        ColorGradePreset.CINEMA -> GradeParams(
            contrast = 1.14f, saturation = 1.06f,
            liftR = -0.015f, liftG = 0.005f, liftB = 0.025f,
            gainR = 1.08f, gainG = 0.99f, gainB = 0.92f
        )
        ColorGradePreset.NATURE -> GradeParams(
            contrast = 1.05f, saturation = 1.24f,
            liftR = 0.0f, liftG = 0.01f, liftB = 0.0f,
            gainR = 0.98f, gainG = 1.05f, gainB = 0.97f
        )
        ColorGradePreset.NEON -> GradeParams(
            contrast = 1.16f, saturation = 1.32f,
            liftR = 0.015f, liftG = -0.01f, liftB = 0.045f,
            gainR = 1.06f, gainG = 0.96f, gainB = 1.12f
        )
    }

    private fun createColorDepthFbo(w: Int, h: Int): IntArray {
        val fbos = IntArray(1)
        val texs = IntArray(1)
        val rbs = IntArray(1)
        GLES30.glGenFramebuffers(1, fbos, 0)
        GLES30.glGenTextures(1, texs, 0)
        GLES30.glGenRenderbuffers(1, rbs, 0)

        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, texs[0])
        GLES30.glTexImage2D(GLES30.GL_TEXTURE_2D, 0, GLES30.GL_RGBA8, w, h, 0, GLES30.GL_RGBA, GLES30.GL_UNSIGNED_BYTE, null)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_LINEAR)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_LINEAR)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_S, GLES30.GL_CLAMP_TO_EDGE)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_T, GLES30.GL_CLAMP_TO_EDGE)

        GLES30.glBindRenderbuffer(GLES30.GL_RENDERBUFFER, rbs[0])
        GLES30.glRenderbufferStorage(GLES30.GL_RENDERBUFFER, GLES30.GL_DEPTH_COMPONENT24, w, h)

        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, fbos[0])
        GLES30.glFramebufferTexture2D(GLES30.GL_FRAMEBUFFER, GLES30.GL_COLOR_ATTACHMENT0, GLES30.GL_TEXTURE_2D, texs[0], 0)
        GLES30.glFramebufferRenderbuffer(GLES30.GL_FRAMEBUFFER, GLES30.GL_DEPTH_ATTACHMENT, GLES30.GL_RENDERBUFFER, rbs[0])

        var status = GLES30.glCheckFramebufferStatus(GLES30.GL_FRAMEBUFFER)
        if (status != GLES30.GL_FRAMEBUFFER_COMPLETE) {
            GLES30.glBindRenderbuffer(GLES30.GL_RENDERBUFFER, rbs[0])
            GLES30.glRenderbufferStorage(GLES30.GL_RENDERBUFFER, GLES30.GL_DEPTH_COMPONENT16, w, h)
            GLES30.glFramebufferRenderbuffer(GLES30.GL_FRAMEBUFFER, GLES30.GL_DEPTH_ATTACHMENT, GLES30.GL_RENDERBUFFER, rbs[0])
            status = GLES30.glCheckFramebufferStatus(GLES30.GL_FRAMEBUFFER)
        }
        if (status != GLES30.GL_FRAMEBUFFER_COMPLETE) {
            Log.e("PostProcess", "Scene FBO incomplete: $status")
            GLES30.glDeleteFramebuffers(1, fbos, 0)
            GLES30.glDeleteTextures(1, texs, 0)
            GLES30.glDeleteRenderbuffers(1, rbs, 0)
            return intArrayOf(0, 0, 0)
        }
        return intArrayOf(fbos[0], texs[0], rbs[0])
    }

    private fun createColorFbo(w: Int, h: Int): IntArray {
        val fbos = IntArray(1)
        val texs = IntArray(1)
        GLES30.glGenFramebuffers(1, fbos, 0)
        GLES30.glGenTextures(1, texs, 0)

        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, texs[0])
        GLES30.glTexImage2D(GLES30.GL_TEXTURE_2D, 0, GLES30.GL_RGBA8, w, h, 0, GLES30.GL_RGBA, GLES30.GL_UNSIGNED_BYTE, null)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_LINEAR)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_LINEAR)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_S, GLES30.GL_CLAMP_TO_EDGE)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_T, GLES30.GL_CLAMP_TO_EDGE)

        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, fbos[0])
        GLES30.glFramebufferTexture2D(GLES30.GL_FRAMEBUFFER, GLES30.GL_COLOR_ATTACHMENT0, GLES30.GL_TEXTURE_2D, texs[0], 0)

        val status = GLES30.glCheckFramebufferStatus(GLES30.GL_FRAMEBUFFER)
        if (status != GLES30.GL_FRAMEBUFFER_COMPLETE) {
            Log.e("PostProcess", "Bloom FBO incomplete: $status")
            GLES30.glDeleteFramebuffers(1, fbos, 0)
            GLES30.glDeleteTextures(1, texs, 0)
            return intArrayOf(0, 0)
        }
        return intArrayOf(fbos[0], texs[0])
    }

    private fun releaseTargets() {
        val f = IntArray(4) { i -> when (i) { 0 -> sceneFbo; 1 -> brightFbo; 2 -> pingFbo; else -> pongFbo } }
        GLES30.glDeleteFramebuffers(4, f, 0)
        val t = IntArray(4) { i -> when (i) { 0 -> sceneColorTex; 1 -> brightTex; 2 -> pingTex; else -> pongTex } }
        GLES30.glDeleteTextures(4, t, 0)
        if (sceneDepthRb != 0) GLES30.glDeleteRenderbuffers(1, intArrayOf(sceneDepthRb), 0)
        sceneFbo = 0; brightFbo = 0; pingFbo = 0; pongFbo = 0
        sceneColorTex = 0; brightTex = 0; pingTex = 0; pongTex = 0
        sceneDepthRb = 0
        ready = false
    }
}
