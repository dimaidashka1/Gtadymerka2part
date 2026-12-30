package com.example

import com.example.engine.DymerkaWorld
import com.example.game.ALL_HEROES
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DymerkaWorldTest {

    @Test
    fun `all four requested heroes are present`() {
        assertEquals(4, ALL_HEROES.size)
        val names = ALL_HEROES.map { it.name }
        assertTrue(names.contains("Діма"))
        assertTrue(names.contains("Артём"))
        assertTrue(names.contains("Каріна"))
        assertTrue(names.contains("Марко"))
    }

    @Test
    fun `village world builds cleanly with 12 stars and valid geometry`() {
        val world = DymerkaWorld.build()
        assertEquals(12, world.stars.size)
        assertTrue("Expected procedural village instances", world.instances.size > 150)
        assertTrue("Expected streetlamps and campfire lights", world.lamps.size >= 15)
        assertTrue("Expected collision obstacles", world.colliders.size > 20)
        for (star in world.stars) {
            assertFalse(star.collected)
            assertTrue(star.baseY.isFinite())
        }
    }

    @Test
    fun `terrain height is always finite along Bogdanivka road`() {
        var z = -40f
        while (z <= 80f) {
            val h = DymerkaWorld.terrainHeight(0f, z)
            assertTrue("Terrain height at z=$z should be finite", h.isFinite())
            z += 4f
        }
    }
}
