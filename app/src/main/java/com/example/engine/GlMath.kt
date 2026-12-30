package com.example.engine

import android.opengl.Matrix
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.sin
import kotlin.math.sqrt

object GlMath {
    const val DEG_TO_RAD = (Math.PI / 180.0).toFloat()
    const val RAD_TO_DEG = (180.0 / Math.PI).toFloat()

    fun normalize3(x: Float, y: Float, z: Float): FloatArray {
        val len = sqrt(x * x + y * y + z * z)
        return if (len > 1e-6f) floatArrayOf(x / len, y / len, z / len) else floatArrayOf(0f, 1f, 0f)
    }

    fun normalize3InPlace(v: FloatArray, offset: Int = 0) {
        val x = v[offset]
        val y = v[offset + 1]
        val z = v[offset + 2]
        val len = sqrt(x * x + y * y + z * z)
        if (len > 1e-6f) {
            val inv = 1f / len
            v[offset] = x * inv
            v[offset + 1] = y * inv
            v[offset + 2] = z * inv
        }
    }

    fun setIdentity(m: FloatArray) = Matrix.setIdentityM(m, 0)

    fun translate(m: FloatArray, x: Float, y: Float, z: Float) = Matrix.translateM(m, 0, x, y, z)

    fun rotateY(m: FloatArray, deg: Float) = Matrix.rotateM(m, 0, deg, 0f, 1f, 0f)

    fun rotateX(m: FloatArray, deg: Float) = Matrix.rotateM(m, 0, deg, 1f, 0f, 0f)

    fun rotateZ(m: FloatArray, deg: Float) = Matrix.rotateM(m, 0, deg, 0f, 0f, 1f)

    fun scale(m: FloatArray, x: Float, y: Float, z: Float) = Matrix.scaleM(m, 0, x, y, z)

    fun multiply(out: FloatArray, a: FloatArray, b: FloatArray) = Matrix.multiplyMM(out, 0, a, 0, b, 0)

    fun perspective(out: FloatArray, fovYDeg: Float, aspect: Float, near: Float, far: Float) {
        Matrix.perspectiveM(out, 0, fovYDeg, aspect, near, far)
    }

    fun lookAt(
        out: FloatArray,
        eyeX: Float, eyeY: Float, eyeZ: Float,
        centerX: Float, centerY: Float, centerZ: Float,
        upX: Float = 0f, upY: Float = 1f, upZ: Float = 0f
    ) {
        Matrix.setLookAtM(out, 0, eyeX, eyeY, eyeZ, centerX, centerY, centerZ, upX, upY, upZ)
    }

    fun lerp(a: Float, b: Float, t: Float): Float = a + (b - a) * t

    fun clamp(v: Float, min: Float, max: Float): Float = v.coerceIn(min, max)

    fun smoothstep(edge0: Float, edge1: Float, x: Float): Float {
        val t = clamp((x - edge0) / (edge1 - edge0), 0f, 1f)
        return t * t * (3f - 2f * t)
    }

    fun hash2D(ix: Int, iy: Int, seed: Int = 1337): Float {
        var n = ix * 374761393 + iy * 668265263 + seed * 1442695041
        n = (n xor (n shr 13)) * 1274126177
        n = n xor (n shr 16)
        return ((n and 0x7fffffff).toFloat() / 2147483647f)
    }

    fun valueNoise2D(x: Float, y: Float, seed: Int = 1337): Float {
        val ix = floor(x).toInt()
        val iy = floor(y).toInt()
        val fx = x - ix
        val fy = y - iy
        val u = fx * fx * (3f - 2f * fx)
        val v = fy * fy * (3f - 2f * fy)
        val a = hash2D(ix, iy, seed)
        val b = hash2D(ix + 1, iy, seed)
        val c = hash2D(ix, iy + 1, seed)
        val d = hash2D(ix + 1, iy + 1, seed)
        return lerp(lerp(a, b, u), lerp(c, d, u), v)
    }

    fun tileableNoise2D(x: Float, y: Float, period: Int, seed: Int = 1337): Float {
        val ix0 = ((floor(x).toInt() % period) + period) % period
        val iy0 = ((floor(y).toInt() % period) + period) % period
        val ix1 = (ix0 + 1) % period
        val iy1 = (iy0 + 1) % period
        val fx = x - floor(x)
        val fy = y - floor(y)
        val u = fx * fx * (3f - 2f * fx)
        val v = fy * fy * (3f - 2f * fy)
        val a = hash2D(ix0, iy0, seed)
        val b = hash2D(ix1, iy0, seed)
        val c = hash2D(ix0, iy1, seed)
        val d = hash2D(ix1, iy1, seed)
        return lerp(lerp(a, b, u), lerp(c, d, u), v)
    }

    fun tileableFbm(u: Float, v: Float, baseFreq: Int, octaves: Int, seed: Int): Float {
        var sum = 0f
        var amp = 0.5f
        var norm = 0f
        var freq = baseFreq
        for (i in 0 until octaves) {
            sum += amp * tileableNoise2D(u * freq, v * freq, freq, seed + i * 97)
            norm += amp
            amp *= 0.5f
            freq *= 2
        }
        return if (norm > 0f) sum / norm else 0f
    }

    fun fbm2D(x: Float, z: Float, octaves: Int = 4, seed: Int = 42): Float {
        var sum = 0f
        var amp = 0.5f
        var norm = 0f
        var freq = 1f
        for (i in 0 until octaves) {
            sum += amp * valueNoise2D(x * freq, z * freq, seed + i * 31)
            norm += amp
            amp *= 0.5f
            freq *= 2.02f
        }
        return if (norm > 0f) sum / norm else 0f
    }

    fun angleDiffDeg(target: Float, current: Float): Float {
        var diff = (target - current) % 360f
        if (diff > 180f) diff -= 360f
        if (diff < -180f) diff += 360f
        return diff
    }

    fun dampAngleDeg(current: Float, target: Float, lambda: Float, dt: Float): Float {
        val diff = angleDiffDeg(target, current)
        val factor = 1f - kotlin.math.exp(-lambda * dt)
        return current + diff * factor
    }

    fun colorBlend(a: FloatArray, b: FloatArray, t: Float, out: FloatArray) {
        out[0] = lerp(a[0], b[0], t)
        out[1] = lerp(a[1], b[1], t)
        out[2] = lerp(a[2], b[2], t)
    }

    fun sinPulse(time: Float, speed: Float, phase: Float = 0f): Float {
        return 0.5f + 0.5f * sin(time * speed + phase)
    }

    fun safeDistanceSq(x1: Float, z1: Float, x2: Float, z2: Float): Float {
        val dx = x1 - x2
        val dz = z1 - z2
        return dx * dx + dz * dz
    }

    fun isNearZero(v: Float): Boolean = abs(v) < 1e-5f
}
