package com.example.engine

import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

enum class MaterialKind {
    GRASS, ASPHALT, PLASTER, ROOF_TILE, WOOD, COBBLE, METAL, FOLIAGE, SAND, SOLID
}

data class SceneInstance(
    val meshId: String,
    val matKind: MaterialKind,
    val x: Float,
    val y: Float,
    val z: Float,
    val rotY: Float = 0f,
    val sx: Float = 1f,
    val sy: Float = 1f,
    val sz: Float = 1f,
    val colorR: Float = 1f,
    val colorG: Float = 1f,
    val colorB: Float = 1f,
    val metallic: Float = 0f,
    val roughness: Float = 0.72f,
    val emissiveR: Float = 0f,
    val emissiveG: Float = 0f,
    val emissiveB: Float = 0f,
    val normalStrength: Float = 1.0f,
    val windStrength: Float = 0f,
    val uvScaleX: Float = 1f,
    val uvScaleY: Float = 1f
)

data class CircleCollider(val x: Float, val z: Float, val radius: Float)

data class LampPoint(val x: Float, val y: Float, val z: Float, val isCampfire: Boolean = false)

data class StarCollectible(
    val id: Int,
    val x: Float,
    val baseY: Float,
    val z: Float,
    var collected: Boolean = false
)

object DymerkaWorld {
    const val WORLD_RADIUS = 72f
    const val POND_CENTER_X = -26f
    const val POND_CENTER_Z = 18f
    const val POND_RADIUS_X = 14f
    const val POND_RADIUS_Z = 11f
    const val WATER_LEVEL = -0.35f

    const val CAMPFIRE_X = 18f
    const val CAMPFIRE_Z = 19f

    fun terrainHeight(x: Float, z: Float): Float {
        // Gentle flat village center & main road corridor
        val distCenter = sqrt(x * x + z * z)
        val roadMask = GlMath.smoothstep(5.2f, 11.5f, abs(x)) *
            GlMath.smoothstep(4.2f, 10.5f, abs(z))
        val plazaMask = GlMath.smoothstep(13f, 22f, distCenter)
        val flatMask = roadMask * plazaMask

        // Rolling hills rising outside the village center
        val hillBase = (GlMath.fbm2D(x * 0.025f, z * 0.025f, 4, 77) - 0.35f) * 8.5f
        val rimRise = GlMath.smoothstep(48f, 84f, distCenter) * 14f
        var h = (hillBase * 0.42f + rimRise) * flatMask

        // Pond basin depression on the southwest side
        val pdx = (x - POND_CENTER_X) / POND_RADIUS_X
        val pdz = (z - POND_CENTER_Z) / POND_RADIUS_Z
        val pDist = sqrt(pdx * pdx + pdz * pdz)
        if (pDist < 1.35f) {
            val depth = (1f - GlMath.smoothstep(0.58f, 1.25f, pDist)) * 2.1f
            h -= depth
        }
        return h
    }

    fun isInsidePondWater(x: Float, z: Float): Boolean {
        val pdx = (x - POND_CENTER_X) / (POND_RADIUS_X - 1.2f)
        val pdz = (z - POND_CENTER_Z) / (POND_RADIUS_Z - 1.2f)
        return (pdx * pdx + pdz * pdz) < 1f && terrainHeight(x, z) < WATER_LEVEL - 0.08f
    }

    fun landmarkNameAt(x: Float, z: Float): String {
        val dPond = sqrt(GlMath.safeDistanceSq(x, z, POND_CENTER_X, POND_CENTER_Z))
        if (dPond < 17f) return "Димерський ставок"
        val dCamp = sqrt(GlMath.safeDistanceSq(x, z, CAMPFIRE_X, CAMPFIRE_Z))
        if (dCamp < 10f) return "Багаття друзів"
        val dChapel = sqrt(GlMath.safeDistanceSq(x, z, 28f, -24f))
        if (dChapel < 14f) return "Храм Святого Миколая"
        val dShop = sqrt(GlMath.safeDistanceSq(x, z, -20f, -15f))
        if (dShop < 12f) return "Димерка Маркет"
        val dArch = sqrt(GlMath.safeDistanceSq(x, z, 0f, 28f))
        if (dArch < 9f) return "Арка Великої Димерки"
        val dPlaza = sqrt(x * x + z * z)
        if (dPlaza < 15f) return "Центральна площа"
        if (abs(x) < 6f) return "Вулиця Київська"
        if (abs(z) < 6f) return "Вулиця Соборна"
        return "Селище Велика Димерка"
    }

    class BuiltWorld(
        val instances: List<SceneInstance>,
        val colliders: List<CircleCollider>,
        val lamps: List<LampPoint>,
        val stars: MutableList<StarCollectible>
    )

    fun build(): BuiltWorld {
        val items = mutableListOf<SceneInstance>()
        val colliders = mutableListOf<CircleCollider>()
        val lamps = mutableListOf<LampPoint>()

        // 1. Main asphalt cross-streets (Вулиця Київська з Богданівки & Вулиця Соборна)
        items.add(
            SceneInstance("box", MaterialKind.ASPHALT, 0f, 0.03f, 16f, sx = 8.4f, sy = 0.08f, sz = 148f,
                colorR = 0.88f, colorG = 0.89f, colorB = 0.92f, roughness = 0.68f, uvScaleX = 2f, uvScaleY = 34f)
        )
        items.add(
            SceneInstance("box", MaterialKind.ASPHALT, 0f, 0.02f, 0f, sx = 104f, sy = 0.08f, sz = 7.4f,
                colorR = 0.88f, colorG = 0.89f, colorB = 0.92f, roughness = 0.68f, uvScaleX = 24f, uvScaleY = 1.8f)
        )

        // Roadside posts for the БОГДАНІВКА exit sign at the start of the drive
        for (px in listOf(-5.6f, 5.6f)) {
            val gy = terrainHeight(px, 59f)
            items.add(
                SceneInstance("cyl", MaterialKind.METAL, px, gy, 59f, sx = 0.28f, sy = 5.4f, sz = 0.28f,
                    colorR = 0.24f, colorG = 0.28f, colorB = 0.34f, metallic = 0.85f, roughness = 0.35f)
            )
        }

        // Home parking driveway apron beside our cottage (-4.2, 14.2)
        items.add(
            SceneInstance("box", MaterialKind.COBBLE, -7.8f, 0.04f, 13.8f, sx = 6.8f, sy = 0.06f, sz = 5.8f,
                colorR = 0.95f, colorG = 0.92f, colorB = 0.86f, roughness = 0.72f, uvScaleX = 2.5f, uvScaleY = 2.5f)
        )

        // Curbs & dashed center road markings
        for (i in -10..16) {
            val z = i * 4.8f
            if (abs(z) > 10f) {
                items.add(
                    SceneInstance("box", MaterialKind.SOLID, 0f, 0.08f, z, sx = 0.24f, sy = 0.03f, sz = 2.2f,
                        colorR = 0.95f, colorG = 0.92f, colorB = 0.82f, roughness = 0.7f)
                )
            }
        }
        for (i in -10..10) {
            val x = i * 4.8f
            if (abs(x) > 10f) {
                items.add(
                    SceneInstance("box", MaterialKind.SOLID, x, 0.07f, 0f, sx = 2.2f, sy = 0.03f, sz = 0.24f,
                        colorR = 0.95f, colorG = 0.92f, colorB = 0.82f, roughness = 0.7f)
                )
            }
        }

        // 2. Central Cobblestone Square (Центральна площа)
        items.add(
            SceneInstance("cyl", MaterialKind.COBBLE, 0f, 0.00f, 0f, sx = 27f, sy = 0.14f, sz = 27f,
                colorR = 1.0f, colorG = 0.96f, colorB = 0.90f, roughness = 0.62f, uvScaleX = 7f, uvScaleY = 7f)
        )
        // Outer golden stone curb ring
        items.add(
            SceneInstance("cyl", MaterialKind.PLASTER, 0f, -0.02f, 0f, sx = 28.4f, sy = 0.13f, sz = 28.4f,
                colorR = 0.82f, colorG = 0.77f, colorB = 0.68f, roughness = 0.75f)
        )

        // 3. Central Gazebo Rotunda (Альтанка у центрі площі)
        addGazebo(items, colliders, 0f, 0f)

        // 4. Welcome Archway ("ВЕЛИКА ДИМЕРКА") at South entrance
        addWelcomeArch(items, colliders, 0f, 27.5f)

        // 5. Village Shop ("ДИМЕРКА МАРКЕТ") with glowing awning
        addVillageShop(items, colliders, -19.5f, -13.5f, 18f)

        // 6. Stylized St. Nicholas Village Chapel (Храм) with emerald roof & gold dome
        addVillageChapel(items, colliders, 26f, -22f)

        // 7. Authentic Ukrainian Cottages (Хати) along both avenues
        data class HouseSpec(
            val x: Float, val z: Float, val rotY: Float,
            val w: Float, val d: Float, val h: Float,
            val wallR: Float, val wallG: Float, val wallB: Float,
            val roofR: Float, val roofG: Float, val roofB: Float,
            val trimR: Float, val trimG: Float, val trimB: Float
        )
        val houses = listOf(
            HouseSpec(17f, -13f, -90f, 7.6f, 6.2f, 3.6f, 0.97f, 0.95f, 0.89f, 0.68f, 0.25f, 0.18f, 0.18f, 0.48f, 0.82f),
            HouseSpec(-16f, 13f, 90f, 7.2f, 5.8f, 3.5f, 0.96f, 0.92f, 0.82f, 0.22f, 0.36f, 0.48f, 0.90f, 0.72f, 0.22f),
            HouseSpec(16f, 35f, -90f, 7.4f, 6.0f, 3.6f, 0.95f, 0.94f, 0.92f, 0.56f, 0.22f, 0.18f, 0.24f, 0.58f, 0.44f),
            HouseSpec(-15f, 36f, 90f, 6.8f, 5.6f, 3.4f, 0.98f, 0.93f, 0.85f, 0.26f, 0.44f, 0.34f, 0.86f, 0.42f, 0.22f),
            HouseSpec(-34f, -14f, 0f, 7.6f, 6.0f, 3.6f, 0.95f, 0.92f, 0.88f, 0.62f, 0.24f, 0.20f, 0.20f, 0.52f, 0.78f),
            HouseSpec(36f, 14f, 180f, 7.8f, 6.2f, 3.7f, 0.96f, 0.96f, 0.90f, 0.26f, 0.32f, 0.42f, 0.88f, 0.66f, 0.22f),
            HouseSpec(-14f, -35f, 90f, 7.0f, 5.8f, 3.5f, 0.96f, 0.90f, 0.82f, 0.66f, 0.28f, 0.18f, 0.22f, 0.52f, 0.72f),
            HouseSpec(14f, -36f, -90f, 7.5f, 6.0f, 3.6f, 0.94f, 0.95f, 0.92f, 0.22f, 0.42f, 0.38f, 0.86f, 0.46f, 0.24f),
            HouseSpec(-42f, -32f, 25f, 6.8f, 5.6f, 3.4f, 0.97f, 0.94f, 0.88f, 0.60f, 0.22f, 0.20f, 0.25f, 0.56f, 0.80f),
            HouseSpec(42f, 32f, -145f, 7.4f, 6.0f, 3.5f, 0.95f, 0.91f, 0.84f, 0.26f, 0.34f, 0.44f, 0.84f, 0.62f, 0.24f)
        )
        for (h in houses) {
            addUkrainianHouse(items, colliders, h.x, h.z, h.rotY, h.w, h.d, h.h,
                h.wallR, h.wallG, h.wallB, h.roofR, h.roofG, h.roofB, h.trimR, h.trimG, h.trimB)
        }

        // 8. Campfire Gathering Circle (Багаття друзів)
        addCampfireSpot(items, colliders, lamps, CAMPFIRE_X, CAMPFIRE_Z)

        // 9. Wooden Pier & Rowboat on the Village Pond (Димерський ставок)
        addPondPierAndBoat(items, colliders)

        // 10. Village Streetlamps casting warm real point lights & volumetric cones
        val lampCoords = listOf(
            -6.2f to 10.5f, 6.2f to 10.5f,
            -6.2f to -10.5f, 6.2f to -10.5f,
            -10.5f to 5.4f, 10.5f to 5.4f,
            -10.5f to -5.4f, 10.5f to -5.4f,
            -6.2f to 24f, 6.2f to 24f,
            -6.2f to -24f, 6.2f to -24f,
            -26f to 5.2f, 26f to 5.2f,
            -26f to -5.2f, 26f to -5.2f
        )
        for ((lx, lz) in lampCoords) {
            addStreetlamp(items, colliders, lamps, lx, lz)
        }

        // 11. Organic Pine & Oak/Birch Trees + Bushes framing the village
        val treeSpots = mutableListOf<Triple<Float, Float, Boolean>>() // x, z, isPine
        // Ring of lush forest around village
        for (i in 0 until 46) {
            val angle = (i.toFloat() / 46f) * (2f * Math.PI.toFloat())
            val r = 46f + (GlMath.hash2D(i, 12, 333) * 16f)
            val tx = cos(angle) * r
            val tz = sin(angle) * r
            if (abs(tx) < 7f || abs(tz) < 7f) continue
            treeSpots.add(Triple(tx, tz, i % 3 != 0))
        }
        // Scenic interior park & pond trees
        val parkTrees = listOf(
            Triple(-16f, 24f, false), Triple(-34f, 6f, true), Triple(-40f, 18f, true),
            Triple(-35f, 30f, false), Triple(-19f, 31f, true),
            Triple(25f, 10f, false), Triple(28f, 26f, true), Triple(12f, 24f, false),
            Triple(23f, 28f, true), Triple(34f, -10f, false), Triple(36f, -31f, true),
            Triple(18f, -26f, true), Triple(-29f, -24f, true), Triple(-10f, -22f, false),
            Triple(10f, -18f, false), Triple(-28f, -4f, false), Triple(11f, 15f, false),
            Triple(-11f, 17f, true), Triple(30f, 18f, false), Triple(-38f, -4f, true),
            Triple(-18f, 44f, true), Triple(22f, 42f, true), Triple(-24f, -42f, true),
            Triple(26f, -42f, true), Triple(38f, 4f, false), Triple(-42f, 28f, true)
        )
        treeSpots.addAll(parkTrees)

        for ((idx, spot) in treeSpots.withIndex()) {
            val (tx, tz, isPine) = spot
            val gy = terrainHeight(tx, tz)
            if (gy < WATER_LEVEL + 0.15f) continue
            val sc = 0.85f + GlMath.hash2D(idx, 99, 511) * 0.65f
            if (isPine) {
                items.add(
                    SceneInstance("cyl", MaterialKind.WOOD, tx, gy - 0.2f, tz, sx = 0.55f * sc, sy = 3.2f * sc, sz = 0.55f * sc,
                        colorR = 0.42f, colorG = 0.28f, colorB = 0.18f, roughness = 0.88f)
                )
                val greenVar = GlMath.hash2D(idx, 41, 77) * 0.12f
                items.add(
                    SceneInstance("pine", MaterialKind.FOLIAGE, tx, gy + 1.8f * sc, tz,
                        rotY = idx * 37f, sx = 1.05f * sc, sy = 1.15f * sc, sz = 1.05f * sc,
                        colorR = 0.14f + greenVar * 0.4f, colorG = 0.36f + greenVar, colorB = 0.20f,
                        roughness = 0.86f, windStrength = 0.7f)
                )
            } else {
                items.add(
                    SceneInstance("cyl", MaterialKind.WOOD, tx, gy - 0.2f, tz, sx = 0.6f * sc, sy = 3.4f * sc, sz = 0.6f * sc,
                        colorR = if (idx % 4 == 0) 0.86f else 0.46f,
                        colorG = if (idx % 4 == 0) 0.84f else 0.31f,
                        colorB = if (idx % 4 == 0) 0.78f else 0.20f,
                        roughness = 0.85f)
                )
                val isAutumn = idx % 5 == 0
                items.add(
                    SceneInstance("oak", MaterialKind.FOLIAGE, tx, gy + 3.4f * sc, tz,
                        rotY = idx * 53f, sx = 1.05f * sc, sy = 1.0f * sc, sz = 1.05f * sc,
                        colorR = if (isAutumn) 0.78f else 0.26f,
                        colorG = if (isAutumn) 0.56f else 0.52f,
                        colorB = if (isAutumn) 0.16f else 0.20f,
                        roughness = 0.84f, windStrength = 0.9f)
                )
            }
            colliders.add(CircleCollider(tx, tz, 0.55f * sc))
        }

        // Cozy flower/bush clusters around the square
        val bushAngles = listOf(22f, 68f, 112f, 158f, 202f, 248f, 292f, 338f)
        for ((i, deg) in bushAngles.withIndex()) {
            val rad = deg * GlMath.DEG_TO_RAD
            val bx = cos(rad) * 12.2f
            val bz = sin(rad) * 12.2f
            val gy = terrainHeight(bx, bz)
            items.add(
                SceneInstance("sphere", MaterialKind.FOLIAGE, bx, gy + 0.55f, bz,
                    sx = 1.6f, sy = 1.15f, sz = 1.6f,
                    colorR = 0.24f, colorG = 0.56f, colorB = 0.24f, roughness = 0.85f, windStrength = 0.45f)
            )
            items.add(
                SceneInstance("sphere", MaterialKind.SOLID, bx + 0.35f, gy + 0.88f, bz + 0.25f,
                    sx = 0.36f, sy = 0.36f, sz = 0.36f,
                    colorR = if (i % 2 == 0) 1.0f else 0.95f,
                    colorG = if (i % 2 == 0) 0.78f else 0.36f,
                    colorB = if (i % 2 == 0) 0.22f else 0.44f,
                    roughness = 0.6f)
            )
        }

        // 12. Collectible Golden Stars of Velyka Dymerka (12 iconic spots!)
        val starCoords = listOf(
            0f to 5.5f,          // Center gazebo
            0f to 22.0f,         // Welcome arch
            -14.5f to -11.5f,    // Dymerka Market
            22.0f to -17.0f,     // Village Chapel
            18.0f to 15.0f,      // Campfire circle
            -17.0f to 17.8f,     // Pond pier
            -27.5f to 27.5f,     // Across pond shore
            0f to -28.0f,        // North avenue
            29.0f to 0f,         // East Soborna street
            -32.0f to 0f,        // West Soborna street
            12.0f to -30.0f,     // North cottages
            -10.0f to 36.0f      // South cottages
        )
        val stars = starCoords.mapIndexed { idx, (sx, sz) ->
            val gy = maxOf(terrainHeight(sx, sz), WATER_LEVEL + 0.5f)
            StarCollectible(id = idx, x = sx, baseY = gy + 1.55f, z = sz)
        }.toMutableList()

        return BuiltWorld(items, colliders, lamps, stars)
    }

    private fun addGazebo(items: MutableList<SceneInstance>, colliders: MutableList<CircleCollider>, x: Float, z: Float) {
        val y = terrainHeight(x, z) + 0.06f
        // Raised stone platform
        items.add(
            SceneInstance("cyl", MaterialKind.PLASTER, x, y, z, sx = 8.4f, sy = 0.42f, sz = 8.4f,
                colorR = 0.90f, colorG = 0.87f, colorB = 0.80f, roughness = 0.7f)
        )
        // 6 white columns
        for (i in 0 until 6) {
            val a = (i.toFloat() / 6f) * (2f * Math.PI.toFloat())
            val cx = x + cos(a) * 3.4f
            val cz = z + sin(a) * 3.4f
            items.add(
                SceneInstance("cyl", MaterialKind.PLASTER, cx, y + 0.4f, cz, sx = 0.42f, sy = 3.8f, sz = 0.42f,
                    colorR = 0.97f, colorG = 0.95f, colorB = 0.90f, roughness = 0.6f)
            )
            colliders.add(CircleCollider(cx, cz, 0.35f))
        }
        // Ornamental roof cone + gleaming gold finial
        items.add(
            SceneInstance("cone", MaterialKind.ROOF_TILE, x, y + 4.15f, z, sx = 9.2f, sy = 2.6f, sz = 9.2f,
                colorR = 0.16f, colorG = 0.42f, colorB = 0.62f, metallic = 0.25f, roughness = 0.42f)
        )
        items.add(
            SceneInstance("sphere", MaterialKind.METAL, x, y + 6.85f, z, sx = 0.72f, sy = 0.72f, sz = 0.72f,
                colorR = 1.0f, colorG = 0.82f, colorB = 0.26f, metallic = 0.95f, roughness = 0.18f,
                emissiveR = 0.45f, emissiveG = 0.30f, emissiveB = 0.05f)
        )
        // Glowing central lantern hanging inside gazebo
        items.add(
            SceneInstance("sphere", MaterialKind.SOLID, x, y + 3.4f, z, sx = 0.58f, sy = 0.58f, sz = 0.58f,
                colorR = 1.0f, colorG = 0.86f, colorB = 0.52f, roughness = 0.2f,
                emissiveR = 1.4f, emissiveG = 0.95f, emissiveB = 0.38f)
        )
    }

    private fun addWelcomeArch(items: MutableList<SceneInstance>, colliders: MutableList<CircleCollider>, x: Float, z: Float) {
        val y = terrainHeight(x, z)
        // Two massive stone & timber pillars flanking main road
        for (side in listOf(-4.8f, 4.8f)) {
            items.add(
                SceneInstance("box", MaterialKind.PLASTER, x + side, y + 2.8f, z, sx = 0.95f, sy = 5.6f, sz = 0.95f,
                    colorR = 0.95f, colorG = 0.93f, colorB = 0.88f, roughness = 0.75f)
            )
            items.add(
                SceneInstance("box", MaterialKind.METAL, x + side, y + 5.75f, z, sx = 1.25f, sy = 0.32f, sz = 1.25f,
                    colorR = 0.16f, colorG = 0.32f, colorB = 0.52f, metallic = 0.6f, roughness = 0.35f)
            )
            colliders.add(CircleCollider(x + side, z, 0.7f))
        }
        // Crossbeam
        items.add(
            SceneInstance("box", MaterialKind.WOOD, x, y + 5.5f, z, sx = 11.2f, sy = 0.62f, sz = 0.75f,
                colorR = 0.42f, colorG = 0.26f, colorB = 0.16f, roughness = 0.7f)
        )
        // Lantern globes on arch pillars
        for (side in listOf(-4.8f, 4.8f)) {
            items.add(
                SceneInstance("sphere", MaterialKind.SOLID, x + side, y + 6.2f, z, sx = 0.52f, sy = 0.52f, sz = 0.52f,
                    colorR = 1f, colorG = 0.88f, colorB = 0.55f,
                    emissiveR = 1.6f, emissiveG = 1.05f, emissiveB = 0.40f)
            )
        }
    }

    private fun addVillageShop(
        items: MutableList<SceneInstance>,
        colliders: MutableList<CircleCollider>,
        x: Float, z: Float, rotY: Float
    ) {
        val y = terrainHeight(x, z)
        items.add(
            SceneInstance("box", MaterialKind.PLASTER, x, y + 2.3f, z, rotY = rotY, sx = 10.6f, sy = 4.6f, sz = 6.8f,
                colorR = 0.96f, colorG = 0.90f, colorB = 0.82f, roughness = 0.8f)
        )
        // Warm terracotta sloped roof
        items.add(
            SceneInstance("box", MaterialKind.ROOF_TILE, x, y + 4.85f, z, rotY = rotY, sx = 11.6f, sy = 0.75f, sz = 7.8f,
                colorR = 0.58f, colorG = 0.20f, colorB = 0.22f, roughness = 0.5f)
        )
        // Striped front awning + glowing showcase windows
        val rad = rotY * GlMath.DEG_TO_RAD
        val fwdX = sin(rad)
        val fwdZ = cos(rad)
        items.add(
            SceneInstance("box", MaterialKind.SOLID, x + fwdX * 3.8f, y + 3.05f, z + fwdZ * 3.8f, rotY = rotY,
                sx = 9.4f, sy = 0.25f, sz = 1.4f, colorR = 0.82f, colorG = 0.24f, colorB = 0.26f, roughness = 0.6f)
        )
        for (ox in listOf(-2.6f, 2.6f)) {
            val wx = x + ox * cos(rad) + fwdX * 3.45f
            val wz = z - ox * sin(rad) + fwdZ * 3.45f
            items.add(
                SceneInstance("box", MaterialKind.SOLID, wx, y + 1.65f, wz, rotY = rotY,
                    sx = 2.6f, sy = 1.75f, sz = 0.14f,
                    colorR = 1.0f, colorG = 0.86f, colorB = 0.55f,
                    emissiveR = 1.25f, emissiveG = 0.86f, emissiveB = 0.36f)
            )
        }
        colliders.add(CircleCollider(x, z, 5.2f))
    }

    private fun addVillageChapel(
        items: MutableList<SceneInstance>,
        colliders: MutableList<CircleCollider>,
        x: Float, z: Float
    ) {
        val y = terrainHeight(x, z)
        // Base nave
        items.add(
            SceneInstance("box", MaterialKind.PLASTER, x, y + 3.4f, z, sx = 9.2f, sy = 6.8f, sz = 9.2f,
                colorR = 0.98f, colorG = 0.97f, colorB = 0.94f, roughness = 0.72f)
        )
        // Octagonal drum tower
        items.add(
            SceneInstance("cyl", MaterialKind.PLASTER, x, y + 6.6f, z, sx = 5.4f, sy = 4.6f, sz = 5.4f,
                colorR = 0.98f, colorG = 0.97f, colorB = 0.93f, roughness = 0.68f)
        )
        // Emerald green roof trim
        items.add(
            SceneInstance("cone", MaterialKind.ROOF_TILE, x, y + 6.75f, z, sx = 12.2f, sy = 1.8f, sz = 12.2f,
                colorR = 0.14f, colorG = 0.48f, colorB = 0.38f, metallic = 0.32f, roughness = 0.38f)
        )
        // Gleaming metallic gold cupola dome!
        items.add(
            SceneInstance("sphere", MaterialKind.METAL, x, y + 12.0f, z, sx = 4.6f, sy = 4.2f, sz = 4.6f,
                colorR = 1.0f, colorG = 0.80f, colorB = 0.24f, metallic = 0.96f, roughness = 0.16f,
                emissiveR = 0.32f, emissiveG = 0.22f, emissiveB = 0.04f)
        )
        // Spire cross
        items.add(
            SceneInstance("cyl", MaterialKind.METAL, x, y + 13.8f, z, sx = 0.22f, sy = 3.2f, sz = 0.22f,
                colorR = 1.0f, colorG = 0.86f, colorB = 0.32f, metallic = 0.98f, roughness = 0.14f,
                emissiveR = 0.55f, emissiveG = 0.42f, emissiveB = 0.12f)
        )
        items.add(
            SceneInstance("box", MaterialKind.METAL, x, y + 16.0f, z, sx = 1.35f, sy = 0.22f, sz = 0.22f,
                colorR = 1.0f, colorG = 0.86f, colorB = 0.32f, metallic = 0.98f, roughness = 0.14f,
                emissiveR = 0.55f, emissiveG = 0.42f, emissiveB = 0.12f)
        )
        // Glowing arched windows
        for (a in listOf(0f, 90f, 180f, 270f)) {
            val rad = a * GlMath.DEG_TO_RAD
            val wx = x + sin(rad) * 4.65f
            val wz = z + cos(rad) * 4.65f
            items.add(
                SceneInstance("box", MaterialKind.SOLID, wx, y + 3.8f, wz, rotY = a, sx = 1.4f, sy = 2.6f, sz = 0.16f,
                    colorR = 1.0f, colorG = 0.88f, colorB = 0.55f,
                    emissiveR = 1.1f, emissiveG = 0.78f, emissiveB = 0.32f)
            )
        }
        colliders.add(CircleCollider(x, z, 5.4f))
    }

    private fun addUkrainianHouse(
        items: MutableList<SceneInstance>,
        colliders: MutableList<CircleCollider>,
        x: Float, z: Float, rotY: Float,
        w: Float, d: Float, h: Float,
        wallR: Float, wallG: Float, wallB: Float,
        roofR: Float, roofG: Float, roofB: Float,
        trimR: Float, trimG: Float, trimB: Float
    ) {
        val y = terrainHeight(x, z)
        // Whitewashed mazanka walls
        items.add(
            SceneInstance("box", MaterialKind.PLASTER, x, y + h * 0.5f, z, rotY = rotY, sx = w, sy = h, sz = d,
                colorR = wallR, colorG = wallG, colorB = wallB, roughness = 0.84f, uvScaleX = 2f, uvScaleY = 1.2f)
        )
        // Colored base foundation plinth
        items.add(
            SceneInstance("box", MaterialKind.PLASTER, x, y + 0.35f, z, rotY = rotY, sx = w + 0.18f, sy = 0.7f, sz = d + 0.18f,
                colorR = trimR * 0.75f, colorG = trimG * 0.75f, colorB = trimB * 0.75f, roughness = 0.82f)
        )
        // Gable roof
        items.add(
            SceneInstance("gable_roof", MaterialKind.ROOF_TILE, x, y + h - 0.05f, z, rotY = rotY,
                sx = w, sy = 2.45f, sz = d, colorR = roofR, colorG = roofG, colorB = roofB, roughness = 0.54f)
        )
        val rad = rotY * GlMath.DEG_TO_RAD
        val fwdX = sin(rad)
        val fwdZ = cos(rad)
        val rightX = cos(rad)
        val rightZ = -sin(rad)

        // Chimney
        items.add(
            SceneInstance("box", MaterialKind.PLASTER, x - rightX * (w * 0.22f) - fwdX * 0.8f, y + h + 1.85f,
                z - rightZ * (w * 0.22f) - fwdZ * 0.8f, rotY = rotY, sx = 0.75f, sy = 1.8f, sz = 0.75f,
                colorR = 0.65f, colorG = 0.34f, colorB = 0.26f, roughness = 0.85f)
        )
        // Warm glowing front windows + timber shutters
        for (ox in listOf(-w * 0.27f, w * 0.27f)) {
            val wx = x + rightX * ox + fwdX * (d * 0.5f + 0.04f)
            val wz = z + rightZ * ox + fwdZ * (d * 0.5f + 0.04f)
            items.add(
                SceneInstance("box", MaterialKind.SOLID, wx, y + h * 0.55f, wz, rotY = rotY,
                    sx = 1.25f, sy = 1.15f, sz = 0.14f,
                    colorR = 1.0f, colorG = 0.85f, colorB = 0.52f,
                    emissiveR = 1.1f, emissiveG = 0.72f, emissiveB = 0.28f)
            )
            // Trim frame
            items.add(
                SceneInstance("box", MaterialKind.WOOD, wx - fwdX * 0.03f, y + h * 0.55f, wz - fwdZ * 0.03f, rotY = rotY,
                    sx = 1.48f, sy = 1.38f, sz = 0.12f, colorR = trimR, colorG = trimG, colorB = trimB, roughness = 0.7f)
            )
        }
        // Wooden front door
        val dx = x + fwdX * (d * 0.5f + 0.05f)
        val dz = z + fwdZ * (d * 0.5f + 0.05f)
        items.add(
            SceneInstance("box", MaterialKind.WOOD, dx, y + 1.1f, dz, rotY = rotY,
                sx = 1.2f, sy = 2.2f, sz = 0.16f, colorR = 0.42f, colorG = 0.26f, colorB = 0.16f, roughness = 0.72f)
        )
        // Side fence segments
        val fLen = w * 0.9f
        items.add(
            SceneInstance("box", MaterialKind.WOOD, x + fwdX * (d * 0.5f + 2.4f) - rightX * 2.2f, y + 0.55f,
                z + fwdZ * (d * 0.5f + 2.4f) - rightZ * 2.2f, rotY = rotY,
                sx = fLen * 0.45f, sy = 1.05f, sz = 0.16f, colorR = 0.56f, colorG = 0.40f, colorB = 0.24f, roughness = 0.85f)
        )
        items.add(
            SceneInstance("box", MaterialKind.WOOD, x + fwdX * (d * 0.5f + 2.4f) + rightX * 2.2f, y + 0.55f,
                z + fwdZ * (d * 0.5f + 2.4f) + rightZ * 2.2f, rotY = rotY,
                sx = fLen * 0.45f, sy = 1.05f, sz = 0.16f, colorR = 0.56f, colorG = 0.40f, colorB = 0.24f, roughness = 0.85f)
        )

        colliders.add(CircleCollider(x, z, maxOf(w, d) * 0.52f))
    }

    private fun addCampfireSpot(
        items: MutableList<SceneInstance>,
        colliders: MutableList<CircleCollider>,
        lamps: MutableList<LampPoint>,
        x: Float, z: Float
    ) {
        val y = terrainHeight(x, z)
        // Stone ring
        for (i in 0 until 8) {
            val a = (i.toFloat() / 8f) * (2f * Math.PI.toFloat())
            items.add(
                SceneInstance("sphere", MaterialKind.COBBLE, x + cos(a) * 1.1f, y + 0.2f, z + sin(a) * 1.1f,
                    sx = 0.65f, sy = 0.48f, sz = 0.58f, colorR = 0.62f, colorG = 0.60f, colorB = 0.56f, roughness = 0.88f)
            )
        }
        // Crossed firewood logs
        for (rot in listOf(0f, 60f, 120f)) {
            items.add(
                SceneInstance("box", MaterialKind.WOOD, x, y + 0.25f, z, rotY = rot, sx = 1.85f, sy = 0.26f, sz = 0.26f,
                    colorR = 0.36f, colorG = 0.22f, colorB = 0.12f, roughness = 0.9f)
            )
        }
        // Glowing flame core
        items.add(
            SceneInstance("cone", MaterialKind.SOLID, x, y + 0.35f, z, sx = 0.95f, sy = 1.45f, sz = 0.95f,
                colorR = 1.0f, colorG = 0.68f, colorB = 0.18f,
                emissiveR = 2.4f, emissiveG = 1.15f, emissiveB = 0.22f)
        )
        // Wooden benches around the campfire
        for (i in 0 until 3) {
            val a = i * 120f + 25f
            val rad = a * GlMath.DEG_TO_RAD
            val bx = x + sin(rad) * 3.8f
            val bz = z + cos(rad) * 3.8f
            val by = terrainHeight(bx, bz)
            items.add(
                SceneInstance("box", MaterialKind.WOOD, bx, by + 0.45f, bz, rotY = a, sx = 2.6f, sy = 0.24f, sz = 0.62f,
                    colorR = 0.58f, colorG = 0.38f, colorB = 0.22f, roughness = 0.78f)
            )
            items.add(
                SceneInstance("box", MaterialKind.WOOD, bx - cos(rad) * 0.9f, by + 0.22f, bz + sin(rad) * 0.9f,
                    rotY = a, sx = 0.26f, sy = 0.44f, sz = 0.55f, colorR = 0.38f, colorG = 0.24f, colorB = 0.14f)
            )
            items.add(
                SceneInstance("box", MaterialKind.WOOD, bx + cos(rad) * 0.9f, by + 0.22f, bz - sin(rad) * 0.9f,
                    rotY = a, sx = 0.26f, sy = 0.44f, sz = 0.55f, colorR = 0.38f, colorG = 0.24f, colorB = 0.14f)
            )
        }
        colliders.add(CircleCollider(x, z, 1.3f))
        lamps.add(LampPoint(x, y + 1.3f, z, isCampfire = true))
    }

    private fun addPondPierAndBoat(items: MutableList<SceneInstance>, colliders: MutableList<CircleCollider>) {
        // Sandy beach accent
        items.add(
            SceneInstance("cyl", MaterialKind.SAND, POND_CENTER_X, WATER_LEVEL - 0.12f, POND_CENTER_Z,
                sx = POND_RADIUS_X * 2.05f, sy = 0.16f, sz = POND_RADIUS_Z * 2.05f,
                colorR = 0.92f, colorG = 0.84f, colorB = 0.66f, roughness = 0.92f, uvScaleX = 6f, uvScaleY = 6f)
        )
        // Wooden pier extending from east bank into the pond
        val pierX = POND_CENTER_X + 11.2f
        val pierZ = POND_CENTER_Z
        items.add(
            SceneInstance("box", MaterialKind.WOOD, pierX, WATER_LEVEL + 0.55f, pierZ,
                sx = 8.4f, sy = 0.22f, sz = 2.6f, colorR = 0.60f, colorG = 0.42f, colorB = 0.24f, roughness = 0.8f)
        )
        for (px in listOf(pierX - 3.6f, pierX, pierX + 3.6f)) {
            for (pz in listOf(pierZ - 1.1f, pierZ + 1.1f)) {
                items.add(
                    SceneInstance("cyl", MaterialKind.WOOD, px, WATER_LEVEL - 0.8f, pz,
                        sx = 0.28f, sy = 1.95f, sz = 0.28f, colorR = 0.36f, colorG = 0.24f, colorB = 0.14f)
                )
            }
        }
        // Cute wooden rowboat floating nearby
        val boatX = POND_CENTER_X + 1.5f
        val boatZ = POND_CENTER_Z - 1.2f
        items.add(
            SceneInstance("box", MaterialKind.WOOD, boatX, WATER_LEVEL + 0.18f, boatZ, rotY = 22f,
                sx = 3.2f, sy = 0.48f, sz = 1.35f, colorR = 0.52f, colorG = 0.24f, colorB = 0.16f, roughness = 0.7f)
        )
        items.add(
            SceneInstance("box", MaterialKind.WOOD, boatX, WATER_LEVEL + 0.38f, boatZ, rotY = 22f,
                sx = 0.5f, sy = 0.12f, sz = 1.25f, colorR = 0.76f, colorG = 0.58f, colorB = 0.34f, roughness = 0.75f)
        )
        // Cattails / reeds around shore
        for (i in 0 until 14) {
            val a = i * (2f * Math.PI.toFloat() / 14f)
            val rx = POND_CENTER_X + cos(a) * (POND_RADIUS_X - 0.9f)
            val rz = POND_CENTER_Z + sin(a) * (POND_RADIUS_Z - 0.9f)
            if (abs(rz - pierZ) < 2.8f && rx > POND_CENTER_X) continue
            items.add(
                SceneInstance("cyl", MaterialKind.FOLIAGE, rx, WATER_LEVEL - 0.1f, rz,
                    sx = 0.22f, sy = 1.45f, sz = 0.22f, colorR = 0.30f, colorG = 0.50f, colorB = 0.22f, windStrength = 1.1f)
            )
        }
        // Keep colliders clear of the pier walk area
        colliders.add(CircleCollider(boatX, boatZ, 1.4f))
    }

    private fun addStreetlamp(
        items: MutableList<SceneInstance>,
        colliders: MutableList<CircleCollider>,
        lamps: MutableList<LampPoint>,
        x: Float, z: Float
    ) {
        val y = terrainHeight(x, z)
        items.add(
            SceneInstance("cyl", MaterialKind.METAL, x, y, z, sx = 0.24f, sy = 4.9f, sz = 0.24f,
                colorR = 0.18f, colorG = 0.21f, colorB = 0.26f, metallic = 0.85f, roughness = 0.38f)
        )
        items.add(
            SceneInstance("cyl", MaterialKind.METAL, x, y, z, sx = 0.52f, sy = 0.65f, sz = 0.52f,
                colorR = 0.16f, colorG = 0.19f, colorB = 0.24f, metallic = 0.85f, roughness = 0.42f)
        )
        items.add(
            SceneInstance("sphere", MaterialKind.SOLID, x, y + 5.15f, z, sx = 0.62f, sy = 0.62f, sz = 0.62f,
                colorR = 1.0f, colorG = 0.90f, colorB = 0.62f, roughness = 0.15f,
                emissiveR = 1.9f, emissiveG = 1.35f, emissiveB = 0.55f)
        )
        colliders.add(CircleCollider(x, z, 0.35f))
        lamps.add(LampPoint(x, y + 5.05f, z, isCampfire = false))
    }
}
