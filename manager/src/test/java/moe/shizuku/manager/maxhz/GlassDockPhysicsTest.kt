package moe.shizuku.manager.maxhz

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GlassDockPhysicsTest {

    @Test
    fun nearestDockSlot_mapsCentersAndClampsEdges() {
        val start = 10f
        val slot = 100f
        for (i in 0 until 5) {
            assertEquals(i, nearestDockSlot(start + slot * i + slot / 2f, start, slot, 5))
        }
        assertEquals(0, nearestDockSlot(-500f, start, slot, 5))
        assertEquals(4, nearestDockSlot(5_000f, start, slot, 5))
        assertEquals(0, nearestDockSlot(300f, start, slot, 1))
        assertEquals(0, nearestDockSlot(300f, start, 0f, 5))
    }

    @Test
    fun rubberBandClamp_identityInsideBounds() {
        assertEquals(50f, rubberBandClamp(50f, 0f, 100f, 40f), 0f)
        assertEquals(0f, rubberBandClamp(0f, 0f, 100f, 40f), 0f)
        assertEquals(100f, rubberBandClamp(100f, 0f, 100f, 40f), 0f)
    }

    @Test
    fun rubberBandClamp_dampedAndMonotonicOutsideBounds() {
        val maxPull = 40f
        val a = rubberBandClamp(120f, 0f, 100f, maxPull)
        val b = rubberBandClamp(200f, 0f, 100f, maxPull)
        val c = rubberBandClamp(10_000f, 0f, 100f, maxPull)
        assertTrue(a > 100f && b > a && c > b)
        assertTrue(c - 100f < maxPull)
        val l = rubberBandClamp(-10_000f, 0f, 100f, maxPull)
        assertTrue(l < 0f && -l < maxPull)
    }

    @Test
    fun liquidVelocityStretch_boundedAndSymmetric() {
        assertEquals(0f, liquidVelocityStretch(0f, 1f), 0f)
        assertEquals(0f, liquidVelocityStretch(5_000f, 0f), 0f)
        val fast = liquidVelocityStretch(1_000_000f, 1f)
        assertTrue(fast <= 0.28f + 1e-6f && fast > 0f)
        assertEquals(liquidVelocityStretch(1_200f, 1f), liquidVelocityStretch(-1_200f, 1f), 1e-6f)
    }
}
