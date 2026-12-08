package nl.constantdynamics.tep.rotation

import nl.constantdynamics.tep.sync.SourceId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class RotationTest {
    private val all = Screen.entries.associateWith { 1.0 }

    @Test
    fun `never shows the same screen twice in a row`() {
        val r = Rotation(Random(1))
        var prev: Screen? = null
        repeat(500) {
            val s = r.next(all)!!
            assertNotEquals(prev, s)
            prev = s
        }
    }

    @Test
    fun `prefers another app when there is one`() {
        val r = Rotation(Random(2))
        var prev: Screen? = null
        repeat(300) {
            val s = r.next(all)!!
            if (prev != null) assertNotEquals(prev!!.source, s.source)
            prev = s
        }
    }

    @Test
    fun `a single screen keeps showing`() {
        val r = Rotation(Random(3))
        val one = mapOf(Screen.RACER to 1.0)
        repeat(5) { assertEquals(Screen.RACER, r.next(one)) }
    }

    @Test
    fun `weights steer how often a screen comes by`() {
        val r = Rotation(Random(4))
        val w = mapOf(Screen.RACER to 5.0, Screen.BATTLE to 1.0, Screen.DHD to 1.0)
        val counts = HashMap<Screen, Int>()
        repeat(6000) { counts.merge(r.next(w)!!, 1, Int::plus) }
        // No screen twice in a row caps a heavy screen at about every other turn.
        assertTrue(counts.getValue(Screen.RACER) > counts.getValue(Screen.BATTLE) * 1.6)
        assertTrue(counts.getValue(Screen.RACER) <= 3001)
    }

    @Test
    fun `back and forward walk the same path`() {
        val r = Rotation(Random(5))
        val path = (1..6).map { r.next(all)!! }
        assertEquals(path[4], r.back(all))
        assertEquals(path[3], r.back(all))
        assertEquals(path[4], r.next(all))
        assertEquals(path[5], r.next(all))
    }

    @Test
    fun `back at the start gives nothing`() {
        val r = Rotation(Random(6))
        r.next(all)
        assertNull(r.back(all))
    }

    @Test
    fun `jump replaces the forward history`() {
        val r = Rotation(Random(7))
        repeat(4) { r.next(all) }
        r.back(all)
        assertEquals(Screen.DHD, r.jump(Screen.DHD))
        assertEquals(Screen.DHD, r.current)
    }

    @Test
    fun `app weight is shared over its enabled screens with content`() {
        val w = Rotation.weights(
            mapOf(SourceId.ORBIT to 3, SourceId.HABITRACER to 0, SourceId.HABITBATTLE to 2, SourceId.DHD to 1),
            enabled = { it != Screen.ORBIT_PLAN && it != Screen.ORBIT_NOW },
            hasContent = { it != Screen.DHD },
        )
        assertEquals(mapOf(Screen.ORBIT_TASKS to 1.5, Screen.ORBIT_AGENDA to 1.5, Screen.BATTLE to 2.0), w)
    }
}
