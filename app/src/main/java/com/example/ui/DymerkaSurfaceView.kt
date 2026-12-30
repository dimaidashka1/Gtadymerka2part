package com.example.ui

import android.annotation.SuppressLint
import android.content.Context
import android.opengl.GLSurfaceView
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import com.example.engine.DymerkaRenderer
import javax.microedition.khronos.egl.EGL10
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.egl.EGLDisplay

@SuppressLint("ViewConstructor")
class DymerkaSurfaceView(
    context: Context,
    val renderer: DymerkaRenderer
) : GLSurfaceView(context) {

    private var lastX = 0f
    private var lastY = 0f
    private var dragging = false
    private val scaleDetector = ScaleGestureDetector(
        context,
        object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
            override fun onScale(detector: ScaleGestureDetector): Boolean {
                renderer.addCameraZoom(detector.scaleFactor)
                return true
            }
        }
    )

    init {
        setEGLContextClientVersion(3)
        setEGLConfigChooser(SafeEglConfigChooser())
        preserveEGLContextOnPause = true
        setRenderer(renderer)
        renderMode = RENDERMODE_CONTINUOUSLY
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        scaleDetector.onTouchEvent(event)
        if (!renderer.canOrbitCamera()) return true

        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                lastX = event.x
                lastY = event.y
                dragging = true
            }
            MotionEvent.ACTION_MOVE -> {
                if (dragging && event.pointerCount == 1 && !scaleDetector.isInProgress) {
                    val dx = event.x - lastX
                    val dy = event.y - lastY
                    renderer.addCameraOrbit(dx, dy)
                    lastX = event.x
                    lastY = event.y
                } else if (event.pointerCount > 1) {
                    dragging = false
                }
            }
            MotionEvent.ACTION_POINTER_UP -> {
                dragging = false
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                dragging = false
            }
        }
        return true
    }

    /**
     * Resilient EGLConfigChooser ensuring reliable ES 3.0 startup across hardware GPUs and emulators.
     * Prioritizes ES3-renderable configs (RGBA8+D24 -> RGBA8+D16 -> RGB8+D16 -> RGB565+D16 -> any ES3)
     * so eglCreateContext(version=3) never crashes with EGL_BAD_CONFIG / EGL_BAD_MATCH.
     */
    private class SafeEglConfigChooser : EGLConfigChooser {
        override fun chooseConfig(egl: EGL10, display: EGLDisplay): EGLConfig {
            val es3Bit = 0x0040 // EGL_OPENGL_ES3_BIT_KHR
            val attempts = listOf(
                intArrayOf(
                    EGL10.EGL_RED_SIZE, 8, EGL10.EGL_GREEN_SIZE, 8, EGL10.EGL_BLUE_SIZE, 8, EGL10.EGL_ALPHA_SIZE, 8,
                    EGL10.EGL_DEPTH_SIZE, 24, EGL10.EGL_STENCIL_SIZE, 0,
                    EGL10.EGL_RENDERABLE_TYPE, es3Bit,
                    EGL10.EGL_NONE
                ),
                intArrayOf(
                    EGL10.EGL_RED_SIZE, 8, EGL10.EGL_GREEN_SIZE, 8, EGL10.EGL_BLUE_SIZE, 8, EGL10.EGL_ALPHA_SIZE, 8,
                    EGL10.EGL_DEPTH_SIZE, 16, EGL10.EGL_STENCIL_SIZE, 0,
                    EGL10.EGL_RENDERABLE_TYPE, es3Bit,
                    EGL10.EGL_NONE
                ),
                intArrayOf(
                    EGL10.EGL_RED_SIZE, 8, EGL10.EGL_GREEN_SIZE, 8, EGL10.EGL_BLUE_SIZE, 8,
                    EGL10.EGL_DEPTH_SIZE, 16,
                    EGL10.EGL_RENDERABLE_TYPE, es3Bit,
                    EGL10.EGL_NONE
                ),
                intArrayOf(
                    EGL10.EGL_RED_SIZE, 5, EGL10.EGL_GREEN_SIZE, 6, EGL10.EGL_BLUE_SIZE, 5,
                    EGL10.EGL_DEPTH_SIZE, 16,
                    EGL10.EGL_RENDERABLE_TYPE, es3Bit,
                    EGL10.EGL_NONE
                ),
                intArrayOf(
                    EGL10.EGL_DEPTH_SIZE, 16,
                    EGL10.EGL_RENDERABLE_TYPE, es3Bit,
                    EGL10.EGL_NONE
                ),
                // Final fallback: enumerate ES2+ configs and pick one supporting ES3 if advertised
                intArrayOf(
                    EGL10.EGL_RED_SIZE, 8, EGL10.EGL_GREEN_SIZE, 8, EGL10.EGL_BLUE_SIZE, 8,
                    EGL10.EGL_DEPTH_SIZE, 16,
                    EGL10.EGL_RENDERABLE_TYPE, 4, // EGL_OPENGL_ES2_BIT
                    EGL10.EGL_NONE
                ),
                intArrayOf(
                    EGL10.EGL_DEPTH_SIZE, 16,
                    EGL10.EGL_NONE
                ),
                intArrayOf(EGL10.EGL_NONE)
            )

            val numConfig = IntArray(1)
            val attrVal = IntArray(1)
            for (spec in attempts) {
                if (!egl.eglChooseConfig(display, spec, null, 0, numConfig) || numConfig[0] <= 0) {
                    continue
                }
                val count = numConfig[0].coerceAtMost(32)
                val configs = arrayOfNulls<EGLConfig>(count)
                if (!egl.eglChooseConfig(display, spec, configs, count, numConfig) || numConfig[0] <= 0) {
                    continue
                }
                val actual = numConfig[0].coerceAtMost(count)
                var best: EGLConfig? = null
                var bestScore = Int.MIN_VALUE
                for (i in 0 until actual) {
                    val cfg = configs[i] ?: continue
                    val r = getAttr(egl, display, cfg, EGL10.EGL_RED_SIZE, attrVal)
                    val g = getAttr(egl, display, cfg, EGL10.EGL_GREEN_SIZE, attrVal)
                    val b = getAttr(egl, display, cfg, EGL10.EGL_BLUE_SIZE, attrVal)
                    val a = getAttr(egl, display, cfg, EGL10.EGL_ALPHA_SIZE, attrVal)
                    val d = getAttr(egl, display, cfg, EGL10.EGL_DEPTH_SIZE, attrVal)
                    val renderable = getAttr(egl, display, cfg, EGL10.EGL_RENDERABLE_TYPE, attrVal)
                    val hasEs3 = (renderable and es3Bit) != 0
                    val score = (if (hasEs3) 10000 else 0) +
                        (if (d >= 24) 500 else if (d >= 16) 250 else 0) +
                        (r + g + b + a)
                    if (score > bestScore) {
                        bestScore = score
                        best = cfg
                    }
                }
                best?.let { return it }
            }
            throw IllegalStateException("No compatible OpenGL ES EGLConfig available on this device")
        }

        private fun getAttr(
            egl: EGL10,
            display: EGLDisplay,
            config: EGLConfig,
            attr: Int,
            out: IntArray
        ): Int = if (egl.eglGetConfigAttrib(display, config, attr, out)) out[0] else 0
    }
}
