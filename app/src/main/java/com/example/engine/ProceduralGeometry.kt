package com.example.engine

import android.opengl.GLES30
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import java.nio.IntBuffer
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Vertex layout (12 floats = 48 bytes per vertex):
 *  0..2: position (vec3)
 *  3..5: normal   (vec3)
 *  6..7: uv       (vec2)
 *  8..11: tangent (vec4: xyz tangent, w handedness +1/-1)
 */
class GlMesh private constructor(
    val vao: Int,
    val vbo: Int,
    val ibo: Int,
    val indexCount: Int
) {
    fun draw() {
        GLES30.glBindVertexArray(vao)
        GLES30.glDrawElements(GLES30.GL_TRIANGLES, indexCount, GLES30.GL_UNSIGNED_INT, 0)
        GLES30.glBindVertexArray(0)
    }

    fun release() {
        val arr = IntArray(1)
        arr[0] = vao
        GLES30.glDeleteVertexArrays(1, arr, 0)
        arr[0] = vbo
        GLES30.glDeleteBuffers(1, arr, 0)
        arr[0] = ibo
        GLES30.glDeleteBuffers(1, arr, 0)
    }

    companion object {
        const val FLOATS_PER_VERTEX = 12
        const val STRIDE_BYTES = FLOATS_PER_VERTEX * 4

        fun create(vertices: FloatArray, indices: IntArray): GlMesh {
            val vaoArr = IntArray(1)
            val vboArr = IntArray(1)
            val iboArr = IntArray(1)
            GLES30.glGenVertexArrays(1, vaoArr, 0)
            GLES30.glGenBuffers(1, vboArr, 0)
            GLES30.glGenBuffers(1, iboArr, 0)

            val vBuf: FloatBuffer = ByteBuffer.allocateDirect(vertices.size * 4)
                .order(ByteOrder.nativeOrder())
                .asFloatBuffer()
                .put(vertices)
            vBuf.position(0)

            val iBuf: IntBuffer = ByteBuffer.allocateDirect(indices.size * 4)
                .order(ByteOrder.nativeOrder())
                .asIntBuffer()
                .put(indices)
            iBuf.position(0)

            GLES30.glBindVertexArray(vaoArr[0])

            GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, vboArr[0])
            GLES30.glBufferData(GLES30.GL_ARRAY_BUFFER, vertices.size * 4, vBuf, GLES30.GL_STATIC_DRAW)

            GLES30.glBindBuffer(GLES30.GL_ELEMENT_ARRAY_BUFFER, iboArr[0])
            GLES30.glBufferData(GLES30.GL_ELEMENT_ARRAY_BUFFER, indices.size * 4, iBuf, GLES30.GL_STATIC_DRAW)

            // aPos
            GLES30.glEnableVertexAttribArray(0)
            GLES30.glVertexAttribPointer(0, 3, GLES30.GL_FLOAT, false, STRIDE_BYTES, 0)
            // aNormal
            GLES30.glEnableVertexAttribArray(1)
            GLES30.glVertexAttribPointer(1, 3, GLES30.GL_FLOAT, false, STRIDE_BYTES, 3 * 4)
            // aUv
            GLES30.glEnableVertexAttribArray(2)
            GLES30.glVertexAttribPointer(2, 2, GLES30.GL_FLOAT, false, STRIDE_BYTES, 6 * 4)
            // aTangent
            GLES30.glEnableVertexAttribArray(3)
            GLES30.glVertexAttribPointer(3, 4, GLES30.GL_FLOAT, false, STRIDE_BYTES, 8 * 4)

            GLES30.glBindVertexArray(0)
            return GlMesh(vaoArr[0], vboArr[0], iboArr[0], indices.size)
        }
    }
}

class MeshBuilder {
    private val verts = FloatArrayList(1024)
    private val idxs = IntArrayList(1536)

    fun addVertex(
        px: Float, py: Float, pz: Float,
        nx: Float, ny: Float, nz: Float,
        u: Float, v: Float,
        tx: Float = 1f, ty: Float = 0f, tz: Float = 0f, tw: Float = 1f
    ): Int {
        val index = verts.size / GlMesh.FLOATS_PER_VERTEX
        verts.add(px); verts.add(py); verts.add(pz)
        verts.add(nx); verts.add(ny); verts.add(nz)
        verts.add(u); verts.add(v)
        verts.add(tx); verts.add(ty); verts.add(tz); verts.add(tw)
        return index
    }

    fun addTri(a: Int, b: Int, c: Int) {
        idxs.add(a); idxs.add(b); idxs.add(c)
    }

    fun addQuad(a: Int, b: Int, c: Int, d: Int) {
        idxs.add(a); idxs.add(b); idxs.add(c)
        idxs.add(a); idxs.add(c); idxs.add(d)
    }

    fun addBox(cx: Float, cy: Float, cz: Float, sx: Float, sy: Float, sz: Float, uvScale: Float = 1f) {
        val hx = sx * 0.5f
        val hy = sy * 0.5f
        val hz = sz * 0.5f

        // Front (+Z)
        var base = addVertex(cx - hx, cy - hy, cz + hz, 0f, 0f, 1f, 0f, sz * 0f + sy * uvScale, 1f, 0f, 0f, 1f)
        addVertex(cx + hx, cy - hy, cz + hz, 0f, 0f, 1f, sx * uvScale, sy * uvScale, 1f, 0f, 0f, 1f)
        addVertex(cx + hx, cy + hy, cz + hz, 0f, 0f, 1f, sx * uvScale, 0f, 1f, 0f, 0f, 1f)
        addVertex(cx - hx, cy + hy, cz + hz, 0f, 0f, 1f, 0f, 0f, 1f, 0f, 0f, 1f)
        addQuad(base, base + 1, base + 2, base + 3)

        // Back (-Z)
        base = addVertex(cx + hx, cy - hy, cz - hz, 0f, 0f, -1f, 0f, sy * uvScale, -1f, 0f, 0f, 1f)
        addVertex(cx - hx, cy - hy, cz - hz, 0f, 0f, -1f, sx * uvScale, sy * uvScale, -1f, 0f, 0f, 1f)
        addVertex(cx - hx, cy + hy, cz - hz, 0f, 0f, -1f, sx * uvScale, 0f, -1f, 0f, 0f, 1f)
        addVertex(cx + hx, cy + hy, cz - hz, 0f, 0f, -1f, 0f, 0f, -1f, 0f, 0f, 1f)
        addQuad(base, base + 1, base + 2, base + 3)

        // Right (+X)
        base = addVertex(cx + hx, cy - hy, cz + hz, 1f, 0f, 0f, 0f, sy * uvScale, 0f, 0f, -1f, 1f)
        addVertex(cx + hx, cy - hy, cz - hz, 1f, 0f, 0f, sz * uvScale, sy * uvScale, 0f, 0f, -1f, 1f)
        addVertex(cx + hx, cy + hy, cz - hz, 1f, 0f, 0f, sz * uvScale, 0f, 0f, 0f, -1f, 1f)
        addVertex(cx + hx, cy + hy, cz + hz, 1f, 0f, 0f, 0f, 0f, 0f, 0f, -1f, 1f)
        addQuad(base, base + 1, base + 2, base + 3)

        // Left (-X)
        base = addVertex(cx - hx, cy - hy, cz - hz, -1f, 0f, 0f, 0f, sy * uvScale, 0f, 0f, 1f, 1f)
        addVertex(cx - hx, cy - hy, cz + hz, -1f, 0f, 0f, sz * uvScale, sy * uvScale, 0f, 0f, 1f, 1f)
        addVertex(cx - hx, cy + hy, cz + hz, -1f, 0f, 0f, sz * uvScale, 0f, 0f, 0f, 1f, 1f)
        addVertex(cx - hx, cy + hy, cz - hz, -1f, 0f, 0f, 0f, 0f, 0f, 0f, 1f, 1f)
        addQuad(base, base + 1, base + 2, base + 3)

        // Top (+Y)
        base = addVertex(cx - hx, cy + hy, cz + hz, 0f, 1f, 0f, 0f, sz * uvScale, 1f, 0f, 0f, 1f)
        addVertex(cx + hx, cy + hy, cz + hz, 0f, 1f, 0f, sx * uvScale, sz * uvScale, 1f, 0f, 0f, 1f)
        addVertex(cx + hx, cy + hy, cz - hz, 0f, 1f, 0f, sx * uvScale, 0f, 1f, 0f, 0f, 1f)
        addVertex(cx - hx, cy + hy, cz - hz, 0f, 1f, 0f, 0f, 0f, 1f, 0f, 0f, 1f)
        addQuad(base, base + 1, base + 2, base + 3)

        // Bottom (-Y)
        base = addVertex(cx - hx, cy - hy, cz - hz, 0f, -1f, 0f, 0f, sz * uvScale, 1f, 0f, 0f, 1f)
        addVertex(cx + hx, cy - hy, cz - hz, 0f, -1f, 0f, sx * uvScale, sz * uvScale, 1f, 0f, 0f, 1f)
        addVertex(cx + hx, cy - hy, cz + hz, 0f, -1f, 0f, sx * uvScale, 0f, 1f, 0f, 0f, 1f)
        addVertex(cx - hx, cy - hy, cz + hz, 0f, -1f, 0f, 0f, 0f, 1f, 0f, 0f, 1f)
        addQuad(base, base + 1, base + 2, base + 3)
    }

    fun addFrustum(
        cx: Float, bottomY: Float, cz: Float,
        rBottom: Float, rTop: Float, height: Float,
        segments: Int = 16, capTop: Boolean = true, capBottom: Boolean = true,
        uvScaleX: Float = 1f, uvScaleY: Float = 1f
    ) {
        val slopeY = (rBottom - rTop) / height.coerceAtLeast(0.001f)
        val nLen = sqrt(1f + slopeY * slopeY)
        val ny = slopeY / nLen
        val nr = 1f / nLen

        val ringStart = verts.size / GlMesh.FLOATS_PER_VERTEX
        for (i in 0..segments) {
            val t = i.toFloat() / segments.toFloat()
            val a = t * (2f * PI.toFloat())
            val ca = cos(a)
            val sa = sin(a)
            val tx = -sa
            val tz = ca
            addVertex(
                cx + ca * rBottom, bottomY, cz + sa * rBottom,
                ca * nr, ny, sa * nr,
                t * uvScaleX, uvScaleY,
                tx, 0f, tz, 1f
            )
            addVertex(
                cx + ca * rTop, bottomY + height, cz + sa * rTop,
                ca * nr, ny, sa * nr,
                t * uvScaleX, 0f,
                tx, 0f, tz, 1f
            )
        }
        for (i in 0 until segments) {
            val i0 = ringStart + i * 2
            val i1 = i0 + 1
            val i2 = i0 + 2
            val i3 = i0 + 3
            addQuad(i0, i1, i3, i2)
        }

        if (capTop && rTop > 0.001f) {
            val cIdx = addVertex(cx, bottomY + height, cz, 0f, 1f, 0f, 0.5f, 0.5f, 1f, 0f, 0f, 1f)
            for (i in 0 until segments) {
                val a0 = (i.toFloat() / segments) * (2f * PI.toFloat())
                val a1 = ((i + 1).toFloat() / segments) * (2f * PI.toFloat())
                val v0 = addVertex(
                    cx + cos(a0) * rTop, bottomY + height, cz + sin(a0) * rTop,
                    0f, 1f, 0f, 0.5f + cos(a0) * 0.5f, 0.5f + sin(a0) * 0.5f, 1f, 0f, 0f, 1f
                )
                val v1 = addVertex(
                    cx + cos(a1) * rTop, bottomY + height, cz + sin(a1) * rTop,
                    0f, 1f, 0f, 0.5f + cos(a1) * 0.5f, 0.5f + sin(a1) * 0.5f, 1f, 0f, 0f, 1f
                )
                addTri(cIdx, v1, v0)
            }
        }
        if (capBottom && rBottom > 0.001f) {
            val cIdx = addVertex(cx, bottomY, cz, 0f, -1f, 0f, 0.5f, 0.5f, 1f, 0f, 0f, 1f)
            for (i in 0 until segments) {
                val a0 = (i.toFloat() / segments) * (2f * PI.toFloat())
                val a1 = ((i + 1).toFloat() / segments) * (2f * PI.toFloat())
                val v0 = addVertex(
                    cx + cos(a0) * rBottom, bottomY, cz + sin(a0) * rBottom,
                    0f, -1f, 0f, 0.5f + cos(a0) * 0.5f, 0.5f + sin(a0) * 0.5f, 1f, 0f, 0f, 1f
                )
                val v1 = addVertex(
                    cx + cos(a1) * rBottom, bottomY, cz + sin(a1) * rBottom,
                    0f, -1f, 0f, 0.5f + cos(a1) * 0.5f, 0.5f + sin(a1) * 0.5f, 1f, 0f, 0f, 1f
                )
                addTri(cIdx, v0, v1)
            }
        }
    }

    fun addSphere(
        cx: Float, cy: Float, cz: Float,
        rx: Float, ry: Float = rx, rz: Float = rx,
        stacks: Int = 14, slices: Int = 20,
        uvScale: Float = 1f
    ) {
        val base = verts.size / GlMesh.FLOATS_PER_VERTEX
        for (st in 0..stacks) {
            val v = st.toFloat() / stacks
            val phi = v * PI.toFloat()
            val sp = sin(phi)
            val cp = cos(phi)
            for (sl in 0..slices) {
                val u = sl.toFloat() / slices
                val theta = u * (2f * PI.toFloat())
                val ct = cos(theta)
                val stt = sin(theta)
                val nx = sp * ct
                val ny = cp
                val nz = sp * stt
                val tx = -stt
                val tz = ct
                addVertex(
                    cx + nx * rx, cy + ny * ry, cz + nz * rz,
                    nx, ny, nz,
                    u * uvScale, v * uvScale,
                    tx, 0f, tz, 1f
                )
            }
        }
        val row = slices + 1
        for (st in 0 until stacks) {
            for (sl in 0 until slices) {
                val i0 = base + st * row + sl
                val i1 = i0 + 1
                val i2 = i0 + row
                val i3 = i2 + 1
                addQuad(i0, i1, i3, i2)
            }
        }
    }

    fun addGableRoof(width: Float, depth: Float, ridgeHeight: Float, overhang: Float = 0.4f) {
        val hw = width * 0.5f + overhang
        val hd = depth * 0.5f + overhang
        val slopeLen = sqrt(hw * hw + ridgeHeight * ridgeHeight)
        val nx = ridgeHeight / slopeLen
        val ny = hw / slopeLen

        // Left slope (-X)
        var b = addVertex(-hw, 0f, hd, -nx, ny, 0f, 0f, slopeLen * 0.5f, 0f, 0f, -1f, 1f)
        addVertex(-hw, 0f, -hd, -nx, ny, 0f, hd, slopeLen * 0.5f, 0f, 0f, -1f, 1f)
        addVertex(0f, ridgeHeight, -hd, -nx, ny, 0f, hd, 0f, 0f, 0f, -1f, 1f)
        addVertex(0f, ridgeHeight, hd, -nx, ny, 0f, 0f, 0f, 0f, 0f, -1f, 1f)
        addQuad(b, b + 3, b + 2, b + 1)

        // Right slope (+X)
        b = addVertex(hw, 0f, -hd, nx, ny, 0f, 0f, slopeLen * 0.5f, 0f, 0f, 1f, 1f)
        addVertex(hw, 0f, hd, nx, ny, 0f, hd, slopeLen * 0.5f, 0f, 0f, 1f, 1f)
        addVertex(0f, ridgeHeight, hd, nx, ny, 0f, hd, 0f, 0f, 0f, 1f, 1f)
        addVertex(0f, ridgeHeight, -hd, nx, ny, 0f, 0f, 0f, 0f, 0f, 1f, 1f)
        addQuad(b, b + 3, b + 2, b + 1)

        // Front gable triangle (+Z)
        val w0 = width * 0.5f
        val d0 = depth * 0.5f
        val f0 = addVertex(-w0, 0f, d0, 0f, 0f, 1f, 0f, 1f, 1f, 0f, 0f, 1f)
        val f1 = addVertex(w0, 0f, d0, 0f, 0f, 1f, 1f, 1f, 1f, 0f, 0f, 1f)
        val f2 = addVertex(0f, ridgeHeight - 0.1f, d0, 0f, 0f, 1f, 0.5f, 0f, 1f, 0f, 0f, 1f)
        addTri(f0, f1, f2)

        // Back gable triangle (-Z)
        val k0 = addVertex(w0, 0f, -d0, 0f, 0f, -1f, 0f, 1f, -1f, 0f, 0f, 1f)
        val k1 = addVertex(-w0, 0f, -d0, 0f, 0f, -1f, 1f, 1f, -1f, 0f, 0f, 1f)
        val k2 = addVertex(0f, ridgeHeight - 0.1f, -d0, 0f, 0f, -1f, 0.5f, 0f, -1f, 0f, 0f, 1f)
        addTri(k0, k1, k2)
    }

    fun build(): GlMesh = GlMesh.create(verts.toArray(), idxs.toArray())
}

object ProceduralGeometry {
    fun createUnitBox(): GlMesh = MeshBuilder().apply { addBox(0f, 0f, 0f, 1f, 1f, 1f, 1f) }.build()

    fun createUnitCylinder(segments: Int = 18): GlMesh =
        MeshBuilder().apply { addFrustum(0f, 0f, 0f, 0.5f, 0.5f, 1f, segments, true, true, 2f, 1f) }.build()

    fun createUnitCone(segments: Int = 14): GlMesh =
        MeshBuilder().apply { addFrustum(0f, 0f, 0f, 0.5f, 0.01f, 1f, segments, false, true, 2f, 1f) }.build()

    fun createOpenCone(segments: Int = 18): GlMesh =
        MeshBuilder().apply { addFrustum(0f, -1f, 0f, 1f, 0.06f, 1f, segments, false, false, 1f, 1f) }.build()

    fun createUnitSphere(stacks: Int = 14, slices: Int = 20): GlMesh =
        MeshBuilder().apply { addSphere(0f, 0f, 0f, 0.5f, 0.5f, 0.5f, stacks, slices, 1f) }.build()

    fun createSkyDome(radius: Float = 260f): GlMesh {
        val mb = MeshBuilder()
        val stacks = 20
        val slices = 32
        for (st in 0..stacks) {
            val v = st.toFloat() / stacks
            val phi = v * PI.toFloat()
            val sp = sin(phi)
            val cp = cos(phi)
            for (sl in 0..slices) {
                val u = sl.toFloat() / slices
                val theta = u * (2f * PI.toFloat())
                val x = sp * cos(theta)
                val y = cp
                val z = sp * sin(theta)
                mb.addVertex(x * radius, y * radius, z * radius, -x, -y, -z, u, v)
            }
        }
        val row = slices + 1
        for (st in 0 until stacks) {
            for (sl in 0 until slices) {
                val i0 = st * row + sl
                val i1 = i0 + 1
                val i2 = i0 + row
                val i3 = i2 + 1
                // Inward winding
                mb.addQuad(i0, i2, i3, i1)
            }
        }
        return mb.build()
    }

    fun createPlane(width: Float, depth: Float, segX: Int = 1, segZ: Int = 1, uvScaleX: Float = 1f, uvScaleZ: Float = 1f): GlMesh {
        val mb = MeshBuilder()
        val hw = width * 0.5f
        val hd = depth * 0.5f
        for (iz in 0..segZ) {
            val vz = iz.toFloat() / segZ
            val z = -hd + vz * depth
            for (ix in 0..segX) {
                val vx = ix.toFloat() / segX
                val x = -hw + vx * width
                mb.addVertex(x, 0f, z, 0f, 1f, 0f, vx * uvScaleX, vz * uvScaleZ, 1f, 0f, 0f, 1f)
            }
        }
        val row = segX + 1
        for (iz in 0 until segZ) {
            for (ix in 0 until segX) {
                val i0 = iz * row + ix
                val i1 = i0 + 1
                val i2 = i0 + row
                val i3 = i2 + 1
                mb.addQuad(i0, i2, i3, i1)
            }
        }
        return mb.build()
    }

    fun createFrontQuad(width: Float, height: Float, flipV: Boolean = false): GlMesh {
        val mb = MeshBuilder()
        val hw = width * 0.5f
        val hh = height * 0.5f
        val vTop = if (flipV) 1f else 0f
        val vBot = if (flipV) 0f else 1f
        mb.addVertex(-hw, -hh, 0f, 0f, 0f, 1f, 0f, vBot, 1f, 0f, 0f, 1f)
        mb.addVertex(hw, -hh, 0f, 0f, 0f, 1f, 1f, vBot, 1f, 0f, 0f, 1f)
        mb.addVertex(hw, hh, 0f, 0f, 0f, 1f, 1f, vTop, 1f, 0f, 0f, 1f)
        mb.addVertex(-hw, hh, 0f, 0f, 0f, 1f, 0f, vTop, 1f, 0f, 0f, 1f)
        mb.addQuad(0, 1, 2, 3)
        return mb.build()
    }

    fun createDiscQuad(radius: Float, segments: Int = 24): GlMesh {
        val mb = MeshBuilder()
        val c = mb.addVertex(0f, 0f, 0f, 0f, 0f, 1f, 0.5f, 0.5f, 1f, 0f, 0f, 1f)
        for (i in 0 until segments) {
            val a0 = (i.toFloat() / segments) * (2f * PI.toFloat())
            val a1 = ((i + 1).toFloat() / segments) * (2f * PI.toFloat())
            val c0 = cos(a0)
            val s0 = sin(a0)
            val c1 = cos(a1)
            val s1 = sin(a1)
            val v0 = mb.addVertex(c0 * radius, s0 * radius, 0f, 0f, 0f, 1f, 0.5f + c0 * 0.5f, 0.5f - s0 * 0.5f, 1f, 0f, 0f, 1f)
            val v1 = mb.addVertex(c1 * radius, s1 * radius, 0f, 0f, 0f, 1f, 0.5f + c1 * 0.5f, 0.5f - s1 * 0.5f, 1f, 0f, 0f, 1f)
            mb.addTri(c, v0, v1)
        }
        return mb.build()
    }

    fun createGroundRing(innerR: Float, outerR: Float, segments: Int = 32): GlMesh {
        val mb = MeshBuilder()
        for (i in 0..segments) {
            val t = i.toFloat() / segments
            val a = t * (2f * PI.toFloat())
            val ca = cos(a)
            val sa = sin(a)
            mb.addVertex(ca * innerR, 0f, sa * innerR, 0f, 1f, 0f, t, 0f, -sa, 0f, ca, 1f)
            mb.addVertex(ca * outerR, 0f, sa * outerR, 0f, 1f, 0f, t, 1f, -sa, 0f, ca, 1f)
        }
        for (i in 0 until segments) {
            val i0 = i * 2
            mb.addQuad(i0, i0 + 2, i0 + 3, i0 + 1)
        }
        return mb.build()
    }

    fun createGableRoof(width: Float, depth: Float, ridgeHeight: Float, overhang: Float = 0.45f): GlMesh =
        MeshBuilder().apply { addGableRoof(width, depth, ridgeHeight, overhang) }.build()

    fun createOctaStar(): GlMesh {
        val mb = MeshBuilder()
        val points = 5
        val outerR = 0.62f
        val innerR = 0.27f
        val thick = 0.16f

        val frontCenter = mb.addVertex(0f, 0f, thick, 0f, 0f, 1f, 0.5f, 0.5f)
        val backCenter = mb.addVertex(0f, 0f, -thick, 0f, 0f, -1f, 0.5f, 0.5f)
        val ringFront = IntArray(points * 2)
        val ringBack = IntArray(points * 2)
        for (i in 0 until points * 2) {
            val a = (i.toFloat() / (points * 2)) * (2f * PI.toFloat()) + (PI.toFloat() * 0.5f)
            val r = if (i % 2 == 0) outerR else innerR
            val x = cos(a) * r
            val y = sin(a) * r
            ringFront[i] = mb.addVertex(x, y, 0f, x / r * 0.4f, y / r * 0.4f, 0.9f, 0.5f + x, 0.5f + y)
            ringBack[i] = mb.addVertex(x, y, 0f, x / r * 0.4f, y / r * 0.4f, -0.9f, 0.5f + x, 0.5f + y)
        }
        for (i in 0 until points * 2) {
            val n = (i + 1) % (points * 2)
            mb.addTri(frontCenter, ringFront[i], ringFront[n])
            mb.addTri(backCenter, ringBack[n], ringBack[i])
        }
        return mb.build()
    }

    fun createPineCanopy(): GlMesh {
        val mb = MeshBuilder()
        mb.addFrustum(0f, 0.0f, 0f, 2.35f, 0.72f, 2.5f, 12, false, true, 3f, 1f)
        mb.addFrustum(0f, 1.75f, 0f, 1.85f, 0.45f, 2.4f, 12, false, true, 3f, 1f)
        mb.addFrustum(0f, 3.45f, 0f, 1.25f, 0.04f, 2.2f, 12, false, true, 2f, 1f)
        return mb.build()
    }

    fun createBroadleafCanopy(): GlMesh {
        val mb = MeshBuilder()
        mb.addSphere(0f, 0.5f, 0f, 2.25f, 1.95f, 2.15f, 10, 14, 2f)
        mb.addSphere(1.1f, 0.1f, 0.6f, 1.35f, 1.2f, 1.3f, 8, 12, 2f)
        mb.addSphere(-1.05f, 0.15f, -0.5f, 1.4f, 1.2f, 1.35f, 8, 12, 2f)
        mb.addSphere(0.15f, 1.35f, -0.45f, 1.3f, 1.1f, 1.25f, 8, 12, 2f)
        return mb.build()
    }

    fun createTerrainMesh(halfSize: Float, gridCount: Int, heightFn: (Float, Float) -> Float): GlMesh {
        val mb = MeshBuilder()
        val size = halfSize * 2f
        val step = size / gridCount
        val row = gridCount + 1
        val heights = FloatArray(row * row)
        for (iz in 0..gridCount) {
            val z = -halfSize + iz * step
            for (ix in 0..gridCount) {
                val x = -halfSize + ix * step
                heights[iz * row + ix] = heightFn(x, z)
            }
        }
        val twoStep = 2f * step
        for (iz in 0..gridCount) {
            val z = -halfSize + iz * step
            val zm = (iz - 1).coerceAtLeast(0)
            val zp = (iz + 1).coerceAtMost(gridCount)
            for (ix in 0..gridCount) {
                val x = -halfSize + ix * step
                val xm = (ix - 1).coerceAtLeast(0)
                val xp = (ix + 1).coerceAtMost(gridCount)
                val y = heights[iz * row + ix]
                val hL = heights[iz * row + xm]
                val hR = heights[iz * row + xp]
                val hD = heights[zm * row + ix]
                val hU = heights[zp * row + ix]
                val n = GlMath.normalize3(hL - hR, twoStep, hD - hU)
                val t = GlMath.normalize3(twoStep, hR - hL, 0f)
                mb.addVertex(x, y, z, n[0], n[1], n[2], x * 0.12f, z * 0.12f, t[0], t[1], t[2], 1f)
            }
        }
        for (iz in 0 until gridCount) {
            for (ix in 0 until gridCount) {
                val i0 = iz * row + ix
                val i1 = i0 + 1
                val i2 = i0 + row
                val i3 = i2 + 1
                mb.addQuad(i0, i2, i3, i1)
            }
        }
        return mb.build()
    }

    fun createFullscreenQuadWithVbo(): IntArray {
        val data = floatArrayOf(
            // x, y, u, v
            -1f, -1f, 0f, 0f,
             1f, -1f, 1f, 0f,
            -1f,  1f, 0f, 1f,
             1f,  1f, 1f, 1f
        )
        val vaoArr = IntArray(1)
        val vboArr = IntArray(1)
        GLES30.glGenVertexArrays(1, vaoArr, 0)
        GLES30.glGenBuffers(1, vboArr, 0)
        val buf = ByteBuffer.allocateDirect(data.size * 4).order(ByteOrder.nativeOrder()).asFloatBuffer().put(data)
        buf.position(0)
        GLES30.glBindVertexArray(vaoArr[0])
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, vboArr[0])
        GLES30.glBufferData(GLES30.GL_ARRAY_BUFFER, data.size * 4, buf, GLES30.GL_STATIC_DRAW)
        GLES30.glEnableVertexAttribArray(0)
        GLES30.glVertexAttribPointer(0, 2, GLES30.GL_FLOAT, false, 16, 0)
        GLES30.glEnableVertexAttribArray(1)
        GLES30.glVertexAttribPointer(1, 2, GLES30.GL_FLOAT, false, 16, 8)
        GLES30.glBindVertexArray(0)
        return intArrayOf(vaoArr[0], vboArr[0])
    }

    fun createFullscreenQuad(): Int = createFullscreenQuadWithVbo()[0]
}

private class FloatArrayList(initialCapacity: Int) {
    private var data = FloatArray(initialCapacity)
    var size = 0
        private set

    fun add(v: Float) {
        if (size == data.size) {
            data = data.copyOf(data.size * 2)
        }
        data[size++] = v
    }

    fun toArray(): FloatArray = data.copyOf(size)
}

private class IntArrayList(initialCapacity: Int) {
    private var data = IntArray(initialCapacity)
    var size = 0
        private set

    fun add(v: Int) {
        if (size == data.size) {
            data = data.copyOf(data.size * 2)
        }
        data[size++] = v
    }

    fun toArray(): IntArray = data.copyOf(size)
}
