package com.example.engine

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.opengl.GLES30
import android.opengl.GLUtils
import androidx.core.graphics.createBitmap
import com.example.game.ALL_HEROES
import com.example.game.HeroId
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

class PbrMaterial(
    val albedoTex: Int,
    val normalTex: Int,
    val ormTex: Int,      // R = AO, G = Roughness, B = Metallic
    val defaultMetallic: Float = 0f,
    val defaultRoughness: Float = 0.7f
)

class TextureBank(
    val grass: PbrMaterial,
    val asphalt: PbrMaterial,
    val plaster: PbrMaterial,
    val roofTile: PbrMaterial,
    val wood: PbrMaterial,
    val cobble: PbrMaterial,
    val metal: PbrMaterial,
    val foliage: PbrMaterial,
    val sand: PbrMaterial,
    val whiteTex: Int,
    val flatNormalTex: Int,
    val archSignTex: Int,
    val shopSignTex: Int,
    val bogdanivkaSignTex: Int,
    val heroPortraits: Map<HeroId, Int>
)

object ProceduralPbrTextures {
    private const val TEX_SIZE = 64

    class PartialMaterials(
        val grass: PbrMaterial,
        val asphalt: PbrMaterial,
        val plaster: PbrMaterial,
        val roofTile: PbrMaterial,
        val wood: PbrMaterial,
        val cobble: PbrMaterial,
        val metal: PbrMaterial,
        val foliage: PbrMaterial,
        val sand: PbrMaterial,
        val whiteTex: Int,
        val flatNormalTex: Int
    )

    fun loadMaterialsOnly(): PartialMaterials = PartialMaterials(
        whiteTex = createSolidTexture(255, 255, 255, 255),
        flatNormalTex = createSolidTexture(128, 128, 255, 255),
        grass = buildGrassMaterial(),
        asphalt = buildAsphaltMaterial(),
        plaster = buildPlasterMaterial(),
        roofTile = buildRoofTileMaterial(),
        wood = buildWoodMaterial(),
        cobble = buildCobbleMaterial(),
        metal = buildMetalMaterial(),
        foliage = buildFoliageMaterial(),
        sand = buildSandMaterial()
    )

    fun loadSignsAndPortraits(context: Context, mats: PartialMaterials): TextureBank {
        val archSign = createVillageSignTexture(
            "ВЕЛИКА ДИМЕРКА",
            "ДИМЕРКА 3D • ЧАСТИНА 2",
            bgTop = 0xFF1A3A5C.toInt(),
            bgBottom = 0xFF0E2238.toInt(),
            accent = 0xFFFFC15E.toInt()
        )
        val shopSign = createVillageSignTexture(
            "ДИМЕРКА МАРКЕТ",
            "КАВА • ВИПІЧКА • СВЯТО",
            bgTop = 0xFF4A1F2E.toInt(),
            bgBottom = 0xFF28121B.toInt(),
            accent = 0xFFFFD166.toInt()
        )
        val bogdanivkaSign = createVillageSignTexture(
            "БОГДАНІВКА",
            "ДО ВЕЛИКОЇ ДИМЕРКИ • 3 КМ",
            bgTop = 0xFF1D4E3E.toInt(),
            bgBottom = 0xFF0E2920.toInt(),
            accent = 0xFFFFE066.toInt()
        )

        val portraits = mutableMapOf<HeroId, Int>()
        for (hero in ALL_HEROES) {
            portraits[hero.id] = loadDrawableTexture(context, hero.portraitRes)
        }

        return TextureBank(
            grass = mats.grass,
            asphalt = mats.asphalt,
            plaster = mats.plaster,
            roofTile = mats.roofTile,
            wood = mats.wood,
            cobble = mats.cobble,
            metal = mats.metal,
            foliage = mats.foliage,
            sand = mats.sand,
            whiteTex = mats.whiteTex,
            flatNormalTex = mats.flatNormalTex,
            archSignTex = archSign,
            shopSignTex = shopSign,
            bogdanivkaSignTex = bogdanivkaSign,
            heroPortraits = portraits
        )
    }

    fun loadAll(context: Context): TextureBank =
        loadSignsAndPortraits(context, loadMaterialsOnly())

    private fun buildGrassMaterial(): PbrMaterial {
        val albedo = IntArray(TEX_SIZE * TEX_SIZE)
        val height = FloatArray(TEX_SIZE * TEX_SIZE)
        val orm = IntArray(TEX_SIZE * TEX_SIZE)
        for (y in 0 until TEX_SIZE) {
            val v = y.toFloat() / TEX_SIZE
            for (x in 0 until TEX_SIZE) {
                val u = x.toFloat() / TEX_SIZE
                val n1 = GlMath.tileableFbm(u, v, 4, 4, 11)
                val n2 = GlMath.tileableFbm(u, v, 16, 2, 23)
                val blade = GlMath.tileableNoise2D(u * 48f, v * 12f, 48, 37)
                val h = n1 * 0.45f + n2 * 0.35f + blade * 0.20f
                val i = y * TEX_SIZE + x
                height[i] = h

                val warmMix = GlMath.smoothstep(0.45f, 0.85f, n1)
                val r = GlMath.lerp(48f, 116f, n2 * 0.6f + warmMix * 0.4f) + (blade - 0.5f) * 20f
                val g = GlMath.lerp(92f, 168f, n1 * 0.6f + blade * 0.4f)
                val b = GlMath.lerp(36f, 68f, n2 * 0.7f + warmMix * 0.3f)
                albedo[i] = rgb(r, g, b)

                val ao = GlMath.lerp(185f, 255f, h)
                val rough = GlMath.lerp(225f, 175f, n2)
                orm[i] = rgb(ao, rough, 0f)
            }
        }
        return PbrMaterial(
            albedoTex = uploadBitmap(albedo),
            normalTex = uploadBitmap(heightToNormal(height, 2.2f)),
            ormTex = uploadBitmap(orm),
            defaultMetallic = 0f,
            defaultRoughness = 0.88f
        )
    }

    private fun buildAsphaltMaterial(): PbrMaterial {
        val albedo = IntArray(TEX_SIZE * TEX_SIZE)
        val height = FloatArray(TEX_SIZE * TEX_SIZE)
        val orm = IntArray(TEX_SIZE * TEX_SIZE)
        for (y in 0 until TEX_SIZE) {
            val v = y.toFloat() / TEX_SIZE
            for (x in 0 until TEX_SIZE) {
                val u = x.toFloat() / TEX_SIZE
                val coarse = GlMath.tileableFbm(u, v, 8, 3, 101)
                val grit = GlMath.tileableNoise2D(u * 40f, v * 40f, 40, 211)
                val patch = GlMath.tileableFbm(u, v, 4, 2, 307)
                val h = coarse * 0.4f + grit * 0.6f
                val i = y * TEX_SIZE + x
                height[i] = h

                val base = GlMath.lerp(56f, 92f, coarse) + (grit - 0.5f) * 26f + (patch - 0.5f) * 14f
                albedo[i] = rgb(base * 0.96f, base * 0.97f, base * 1.03f)

                val ao = GlMath.lerp(190f, 255f, h)
                val rough = GlMath.lerp(215f, 130f, patch * grit)
                orm[i] = rgb(ao, rough, 0f)
            }
        }
        return PbrMaterial(
            albedoTex = uploadBitmap(albedo),
            normalTex = uploadBitmap(heightToNormal(height, 1.8f)),
            ormTex = uploadBitmap(orm),
            defaultMetallic = 0.02f,
            defaultRoughness = 0.72f
        )
    }

    private fun buildPlasterMaterial(): PbrMaterial {
        val albedo = IntArray(TEX_SIZE * TEX_SIZE)
        val height = FloatArray(TEX_SIZE * TEX_SIZE)
        val orm = IntArray(TEX_SIZE * TEX_SIZE)
        for (y in 0 until TEX_SIZE) {
            val v = y.toFloat() / TEX_SIZE
            for (x in 0 until TEX_SIZE) {
                val u = x.toFloat() / TEX_SIZE
                val stucco = GlMath.tileableFbm(u, v, 6, 4, 409)
                val grain = GlMath.tileableNoise2D(u * 32f, v * 32f, 32, 503)
                val h = stucco * 0.65f + grain * 0.35f
                val i = y * TEX_SIZE + x
                height[i] = h

                val lum = GlMath.lerp(215f, 248f, h)
                albedo[i] = rgb(lum, lum * 0.97f, lum * 0.92f)

                val ao = GlMath.lerp(210f, 255f, h)
                val rough = GlMath.lerp(230f, 190f, stucco)
                orm[i] = rgb(ao, rough, 0f)
            }
        }
        return PbrMaterial(
            albedoTex = uploadBitmap(albedo),
            normalTex = uploadBitmap(heightToNormal(height, 1.4f)),
            ormTex = uploadBitmap(orm),
            defaultMetallic = 0f,
            defaultRoughness = 0.85f
        )
    }

    private fun buildRoofTileMaterial(): PbrMaterial {
        val albedo = IntArray(TEX_SIZE * TEX_SIZE)
        val height = FloatArray(TEX_SIZE * TEX_SIZE)
        val orm = IntArray(TEX_SIZE * TEX_SIZE)
        val cols = 8f
        val rows = 6f
        for (y in 0 until TEX_SIZE) {
            val v = y.toFloat() / TEX_SIZE
            val rowF = v * rows
            val rowIdx = rowF.toInt()
            val rowLocal = rowF - rowIdx
            for (x in 0 until TEX_SIZE) {
                val u = x.toFloat() / TEX_SIZE
                val colF = u * cols + if (rowIdx % 2 == 1) 0.5f else 0f
                val colLocal = colF - kotlin.math.floor(colF)
                val arch = sin(colLocal * PI.toFloat()).coerceAtLeast(0f)
                val overlap = GlMath.smoothstep(0f, 0.14f, rowLocal)
                val weather = GlMath.tileableFbm(u, v, 8, 3, 601)
                val h = arch * 0.65f * overlap + weather * 0.18f
                val i = y * TEX_SIZE + x
                height[i] = h

                val shade = GlMath.lerp(150f, 240f, h) * GlMath.lerp(0.85f, 1.05f, weather)
                albedo[i] = rgb(shade, shade * 0.95f, shade * 0.92f)

                val ao = GlMath.lerp(130f, 255f, overlap * (0.4f + 0.6f * arch))
                val rough = GlMath.lerp(175f, 105f, arch * weather)
                orm[i] = rgb(ao, rough, 25f)
            }
        }
        return PbrMaterial(
            albedoTex = uploadBitmap(albedo),
            normalTex = uploadBitmap(heightToNormal(height, 3.0f)),
            ormTex = uploadBitmap(orm),
            defaultMetallic = 0.08f,
            defaultRoughness = 0.55f
        )
    }

    private fun buildWoodMaterial(): PbrMaterial {
        val albedo = IntArray(TEX_SIZE * TEX_SIZE)
        val height = FloatArray(TEX_SIZE * TEX_SIZE)
        val orm = IntArray(TEX_SIZE * TEX_SIZE)
        for (y in 0 until TEX_SIZE) {
            val v = y.toFloat() / TEX_SIZE
            for (x in 0 until TEX_SIZE) {
                val u = x.toFloat() / TEX_SIZE
                val plank = (u * 4f) - kotlin.math.floor(u * 4f)
                val seam = GlMath.smoothstep(0f, 0.05f, plank) * GlMath.smoothstep(1f, 0.95f, plank)
                val warp = GlMath.tileableFbm(u, v, 4, 3, 701) * 0.35f
                val rings = 0.5f + 0.5f * sin((u * 26f + warp * 12f) * PI.toFloat())
                val grain = GlMath.tileableNoise2D(u * 24f, v * 8f, 24, 719)
                val h = (rings * 0.5f + grain * 0.3f) * seam + 0.1f
                val i = y * TEX_SIZE + x
                height[i] = h

                val r = GlMath.lerp(92f, 166f, h) * GlMath.lerp(0.55f, 1f, seam)
                val g = GlMath.lerp(62f, 118f, h) * GlMath.lerp(0.55f, 1f, seam)
                val b = GlMath.lerp(36f, 72f, h) * GlMath.lerp(0.55f, 1f, seam)
                albedo[i] = rgb(r, g, b)

                val ao = GlMath.lerp(110f, 255f, seam * (0.65f + 0.35f * rings))
                val rough = GlMath.lerp(220f, 150f, rings)
                orm[i] = rgb(ao, rough, 0f)
            }
        }
        return PbrMaterial(
            albedoTex = uploadBitmap(albedo),
            normalTex = uploadBitmap(heightToNormal(height, 2.4f)),
            ormTex = uploadBitmap(orm),
            defaultMetallic = 0f,
            defaultRoughness = 0.78f
        )
    }

    private fun buildCobbleMaterial(): PbrMaterial {
        val albedo = IntArray(TEX_SIZE * TEX_SIZE)
        val height = FloatArray(TEX_SIZE * TEX_SIZE)
        val orm = IntArray(TEX_SIZE * TEX_SIZE)
        val cols = 6f
        val rows = 6f
        for (y in 0 until TEX_SIZE) {
            val v = y.toFloat() / TEX_SIZE
            val ry = v * rows
            val rowIdx = ry.toInt()
            val ly = ry - rowIdx
            for (x in 0 until TEX_SIZE) {
                val u = x.toFloat() / TEX_SIZE
                val rx = u * cols + if (rowIdx % 2 == 1) 0.5f else 0f
                val colIdx = kotlin.math.floor(rx).toInt()
                val lx = rx - colIdx
                val dx = abs(lx - 0.5f) * 2f
                val dy = abs(ly - 0.5f) * 2f
                val stone = (1f - GlMath.smoothstep(0.68f, 0.94f, maxOf(dx, dy)))
                val tint = GlMath.hash2D(colIdx % 6, rowIdx % 6, 809)
                val fine = GlMath.tileableNoise2D(u * 28f, v * 28f, 28, 821)
                val h = stone * (0.7f + 0.2f * fine)
                val i = y * TEX_SIZE + x
                height[i] = h

                val base = GlMath.lerp(115f, 198f, stone * (0.55f + 0.35f * tint) + fine * 0.12f)
                albedo[i] = rgb(base * 1.03f, base * 0.98f, base * 0.92f)

                val ao = GlMath.lerp(110f, 255f, stone)
                val rough = GlMath.lerp(220f, 128f, stone * fine)
                orm[i] = rgb(ao, rough, 0f)
            }
        }
        return PbrMaterial(
            albedoTex = uploadBitmap(albedo),
            normalTex = uploadBitmap(heightToNormal(height, 3.2f)),
            ormTex = uploadBitmap(orm),
            defaultMetallic = 0f,
            defaultRoughness = 0.65f
        )
    }

    private fun buildMetalMaterial(): PbrMaterial {
        val albedo = IntArray(TEX_SIZE * TEX_SIZE)
        val height = FloatArray(TEX_SIZE * TEX_SIZE)
        val orm = IntArray(TEX_SIZE * TEX_SIZE)
        for (y in 0 until TEX_SIZE) {
            val v = y.toFloat() / TEX_SIZE
            for (x in 0 until TEX_SIZE) {
                val u = x.toFloat() / TEX_SIZE
                val brush = GlMath.tileableNoise2D(u * 6f, v * 48f, 48, 907)
                val smudge = GlMath.tileableFbm(u, v, 4, 3, 919)
                val h = brush * 0.5f + smudge * 0.5f
                val i = y * TEX_SIZE + x
                height[i] = h

                val lum = GlMath.lerp(190f, 240f, h)
                albedo[i] = rgb(lum, lum, lum)
                val rough = GlMath.lerp(55f, 125f, smudge)
                orm[i] = rgb(245f, rough, 235f)
            }
        }
        return PbrMaterial(
            albedoTex = uploadBitmap(albedo),
            normalTex = uploadBitmap(heightToNormal(height, 0.9f)),
            ormTex = uploadBitmap(orm),
            defaultMetallic = 0.88f,
            defaultRoughness = 0.30f
        )
    }

    private fun buildFoliageMaterial(): PbrMaterial {
        val albedo = IntArray(TEX_SIZE * TEX_SIZE)
        val height = FloatArray(TEX_SIZE * TEX_SIZE)
        val orm = IntArray(TEX_SIZE * TEX_SIZE)
        for (y in 0 until TEX_SIZE) {
            val v = y.toFloat() / TEX_SIZE
            for (x in 0 until TEX_SIZE) {
                val u = x.toFloat() / TEX_SIZE
                val cluster = GlMath.tileableFbm(u, v, 8, 3, 1009)
                val leaf = GlMath.tileableNoise2D(u * 32f, v * 32f, 32, 1021)
                val h = cluster * 0.6f + leaf * 0.4f
                val i = y * TEX_SIZE + x
                height[i] = h

                val r = GlMath.lerp(150f, 235f, h)
                val g = GlMath.lerp(180f, 250f, h)
                val b = GlMath.lerp(145f, 215f, h)
                albedo[i] = rgb(r, g, b)

                val ao = GlMath.lerp(135f, 255f, h)
                orm[i] = rgb(ao, 200f, 0f)
            }
        }
        return PbrMaterial(
            albedoTex = uploadBitmap(albedo),
            normalTex = uploadBitmap(heightToNormal(height, 2.4f)),
            ormTex = uploadBitmap(orm),
            defaultMetallic = 0f,
            defaultRoughness = 0.82f
        )
    }

    private fun buildSandMaterial(): PbrMaterial {
        val albedo = IntArray(TEX_SIZE * TEX_SIZE)
        val height = FloatArray(TEX_SIZE * TEX_SIZE)
        val orm = IntArray(TEX_SIZE * TEX_SIZE)
        for (y in 0 until TEX_SIZE) {
            val v = y.toFloat() / TEX_SIZE
            for (x in 0 until TEX_SIZE) {
                val u = x.toFloat() / TEX_SIZE
                val ripple = 0.5f + 0.5f * sin((v * 10f + GlMath.tileableFbm(u, v, 4, 2, 1103) * 2.2f) * 2f * PI.toFloat())
                val grain = GlMath.tileableNoise2D(u * 40f, v * 40f, 40, 1117)
                val h = ripple * 0.6f + grain * 0.4f
                val i = y * TEX_SIZE + x
                height[i] = h

                albedo[i] = rgb(
                    GlMath.lerp(178f, 224f, h),
                    GlMath.lerp(152f, 198f, h),
                    GlMath.lerp(106f, 146f, h)
                )
                orm[i] = rgb(GlMath.lerp(205f, 255f, h), 228f, 0f)
            }
        }
        return PbrMaterial(
            albedoTex = uploadBitmap(albedo),
            normalTex = uploadBitmap(heightToNormal(height, 1.5f)),
            ormTex = uploadBitmap(orm),
            defaultMetallic = 0f,
            defaultRoughness = 0.90f
        )
    }

    private fun heightToNormal(height: FloatArray, strength: Float): IntArray {
        val out = IntArray(TEX_SIZE * TEX_SIZE)
        for (y in 0 until TEX_SIZE) {
            val ym = (y - 1 + TEX_SIZE) % TEX_SIZE
            val yp = (y + 1) % TEX_SIZE
            for (x in 0 until TEX_SIZE) {
                val xm = (x - 1 + TEX_SIZE) % TEX_SIZE
                val xp = (x + 1) % TEX_SIZE
                val hL = height[y * TEX_SIZE + xm]
                val hR = height[y * TEX_SIZE + xp]
                val hD = height[ym * TEX_SIZE + x]
                val hU = height[yp * TEX_SIZE + x]
                var nx = (hL - hR) * strength
                var ny = (hD - hU) * strength
                var nz = 1f
                val inv = 1f / sqrt(nx * nx + ny * ny + nz * nz)
                nx *= inv; ny *= inv; nz *= inv
                out[y * TEX_SIZE + x] = rgb(
                    (nx * 0.5f + 0.5f) * 255f,
                    (ny * 0.5f + 0.5f) * 255f,
                    (nz * 0.5f + 0.5f) * 255f
                )
            }
        }
        return out
    }

    private fun createVillageSignTexture(
        title: String,
        subtitle: String,
        bgTop: Int,
        bgBottom: Int,
        accent: Int
    ): Int {
        val w = 512
        val h = 160
        val bmp = createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)

        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(0f, 0f, 0f, h.toFloat(), bgTop, bgBottom, Shader.TileMode.CLAMP)
        }
        c.drawRoundRect(RectF(6f, 6f, w - 6f, h - 6f), 20f, 20f, bgPaint)

        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 6f
            color = accent
        }
        c.drawRoundRect(RectF(10f, 10f, w - 10f, h - 10f), 16f, 16f, borderPaint)

        // Ukrainian ribbon accent strip
        val bluePaint = Paint().apply { color = 0xFF005BBB.toInt() }
        val yellowPaint = Paint().apply { color = 0xFFFFD500.toInt() }
        c.drawRect(30f, 24f, w - 30f, 31f, bluePaint)
        c.drawRect(30f, 31f, w - 30f, 38f, yellowPaint)

        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textSize = 46f
        }
        c.drawText(title, w * 0.5f, 95f, titlePaint)

        val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = accent
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textSize = 22f
            letterSpacing = 0.08f
        }
        c.drawText(subtitle, w * 0.5f, 132f, subPaint)

        val tex = uploadBitmapObject(bmp, clampEdge = true)
        bmp.recycle()
        return tex
    }

    private fun loadDrawableTexture(context: Context, resId: Int): Int {
        val opts = BitmapFactory.Options().apply {
            inScaled = false
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val decoded = BitmapFactory.decodeResource(context.resources, resId, opts)
            ?: return createSolidTexture(230, 210, 195, 255)
        val bmp = if (decoded.config != Bitmap.Config.ARGB_8888) {
            decoded.copy(Bitmap.Config.ARGB_8888, false).also { decoded.recycle() }
        } else {
            decoded
        }
        val tex = uploadBitmapObject(bmp, clampEdge = true)
        bmp.recycle()
        return tex
    }

    private fun createSolidTexture(r: Int, g: Int, b: Int, a: Int): Int {
        val bmp = createBitmap(2, 2, Bitmap.Config.ARGB_8888)
        bmp.eraseColor(Color.argb(a, r, g, b))
        val tex = uploadBitmapObject(bmp, clampEdge = false)
        bmp.recycle()
        return tex
    }

    private fun uploadBitmap(pixels: IntArray): Int {
        val bmp = Bitmap.createBitmap(pixels, TEX_SIZE, TEX_SIZE, Bitmap.Config.ARGB_8888)
        val tex = uploadBitmapObject(bmp, clampEdge = false)
        bmp.recycle()
        return tex
    }

    private fun uploadBitmapObject(bmp: Bitmap, clampEdge: Boolean): Int {
        val texIds = IntArray(1)
        GLES30.glGenTextures(1, texIds, 0)
        val id = texIds[0]
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, id)
        GLES30.glPixelStorei(GLES30.GL_UNPACK_ALIGNMENT, 1)
        val wrap = if (clampEdge) GLES30.GL_CLAMP_TO_EDGE else GLES30.GL_REPEAT
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_S, wrap)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_T, wrap)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_LINEAR_MIPMAP_LINEAR)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_LINEAR)
        GLUtils.texImage2D(GLES30.GL_TEXTURE_2D, 0, bmp, 0)
        GLES30.glGenerateMipmap(GLES30.GL_TEXTURE_2D)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, 0)
        return id
    }

    private fun rgb(r: Float, g: Float, b: Float): Int {
        val ri = r.toInt().coerceIn(0, 255)
        val gi = g.toInt().coerceIn(0, 255)
        val bi = b.toInt().coerceIn(0, 255)
        return (0xFF shl 24) or (ri shl 16) or (gi shl 8) or bi
    }
}
