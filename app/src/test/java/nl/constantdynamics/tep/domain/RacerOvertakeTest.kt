package nl.constantdynamics.tep.domain

import nl.constantdynamics.tep.racer.CircuitCar
import nl.constantdynamics.tep.racer.CircuitCarKind
import nl.constantdynamics.tep.racer.CircuitDayView
import nl.constantdynamics.tep.racer.CircuitOvertake
import nl.constantdynamics.tep.racer.CircuitRelation
import nl.constantdynamics.tep.racer.CircuitSector
import nl.constantdynamics.tep.racer.CircuitView
import nl.constantdynamics.tep.racer.CircuitWeekView
import nl.constantdynamics.tep.racer.PlaceColor
import nl.constantdynamics.tep.racer.PlaceColors
import nl.constantdynamics.tep.racer.RacerCircuit
import nl.constantdynamics.tep.racer.SectorColor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

/** HabitRacer 2.8 on Tep: the overtakes of the day view, the jumps they bring, and the colour of your place. */
class RacerOvertakeTest {
    private val zone = ZoneOffset.UTC
    private val today = LocalDate.parse("2026-12-08") // a Tuesday
    private val yesterday = today.minusDays(1)

    private fun ts(date: LocalDate, h: Int, m: Int) = date.atTime(h, m).toInstant(zone).toEpochMilli()
    private fun at(h: Int, m: Int): Instant = today.atTime(h, m).toInstant(zone)

    /** Daily habits a, b and c, created [createdDaysAgo] days ago, with check-ins (habit, date, hour to minute). */
    private fun racer(createdDaysAgo: Long, vararg entries: Triple<String, LocalDate, Pair<Int, Int>>) = docs(
        "habits" to listOf("a", "b", "c").mapIndexed { i, id ->
            doc(id, "name" to id, "type" to "BOOLEAN", "isArchived" to false, "frequency" to "DAILY", "createdAt" to ts(today.minusDays(createdDaysAgo), 5, 0), "sortOrder" to i + 1)
        },
        "entries" to entries.mapIndexed { i, (h, d, t) ->
            doc("e$i", "habitId" to h, "date" to d.toString(), "completed" to true, "timestamp" to ts(d, t.first, t.second))
        },
    )

    /** Yesterday: 06:30, 08:00 and 11:00. Today: 07:00, then [more]. Created 20 days ago, so every ghost drives. */
    private fun race(vararg more: Triple<String, LocalDate, Pair<Int, Int>>) = racer(
        20,
        Triple("a", yesterday, 6 to 30), Triple("b", yesterday, 8 to 0), Triple("c", yesterday, 11 to 0),
        Triple("a", today, 7 to 0), *more,
    )

    @Test
    fun `every moment a ghost gets ahead is an overtake, also when it passes you again`() {
        val view = RacerCircuit.day(race(Triple("b", today, 8 to 30)), today.atTime(12, 0), zone)
        // Gisteren passes you at 06:30, you pass it back at 07:00, it passes again at 08:00, you at 08:30, it at 11:00.
        // Beste dag is yesterday too. The average (yesterday over 20 days) is 0,05 at 06:30: "0,1", ahead of your 0.
        assertEquals(
            listOf(
                CircuitOvertake(CircuitCarKind.YESTERDAY, at(6, 30)),
                CircuitOvertake(CircuitCarKind.BEST_DAY, at(6, 30)),
                CircuitOvertake(CircuitCarKind.AVERAGE_30, at(6, 30)),
                CircuitOvertake(CircuitCarKind.YESTERDAY, at(8, 0)),
                CircuitOvertake(CircuitCarKind.BEST_DAY, at(8, 0)),
                CircuitOvertake(CircuitCarKind.YESTERDAY, at(11, 0)),
                CircuitOvertake(CircuitCarKind.BEST_DAY, at(11, 0)),
            ),
            view.overtakes,
        )
        // The standings are as before: Gisteren and Beste dag 3, you 2, the average 0,15, Vorige week nothing.
        fun car(kind: CircuitCarKind) = view.cars.first { it.kind == kind }
        assertEquals(3.0, car(CircuitCarKind.YESTERDAY).progress, 0.0)
        assertEquals(CircuitRelation.AHEAD, car(CircuitCarKind.BEST_DAY).relation)
        assertEquals(0.15, car(CircuitCarKind.AVERAGE_30).progress, 1e-9)
        assertEquals(CircuitRelation.BEHIND, car(CircuitCarKind.AVERAGE_30).relation)
        assertEquals(0.0, car(CircuitCarKind.LAST_WEEK).progress, 0.0)
        assertEquals(3, view.position)
    }

    @Test
    fun `moments still to come assume you check in nothing more`() {
        // 07:30, one done: Gisteren will be ahead at 08:00 and stays ahead.
        val view = RacerCircuit.day(race(), today.atTime(7, 30), zone)
        val yesterdays = view.overtakes.filter { it.kind == CircuitCarKind.YESTERDAY }.map { it.at }
        assertEquals(listOf(at(6, 30), at(8, 0)), yesterdays)
    }

    @Test
    fun `the average gets ahead only when it is ahead to one decimal`() {
        // 25 days of a at 06:00, b once at 09:00 and once at 10:00: the average is 1, then 26/25 = 1,04, then 1,08.
        val entries = (1L..25L).map { Triple("a", today.minusDays(it), 6 to 0) } +
            listOf(Triple("b", today.minusDays(3), 9 to 0), Triple("b", today.minusDays(5), 10 to 0), Triple("a", today, 7 to 0))
        val d = racer(25, *entries.toTypedArray())
        val view = RacerCircuit.day(d, today.atTime(12, 0), zone)
        // Ahead of your 0 at 06:00; 1,04 against your 1 is "1,0" against "1": level, not ahead; 1,08 is "1,1".
        assertEquals(listOf(at(6, 0), at(10, 0)), view.overtakes.filter { it.kind == CircuitCarKind.AVERAGE_30 }.map { it.at })
        val average = view.cars.first { it.kind == CircuitCarKind.AVERAGE_30 }
        assertEquals(CircuitRelation.AHEAD, average.relation)
        assertEquals(0.1, average.gap, 1e-9)
        // At 09:30 the standings call it level, as the overtakes do.
        val level = RacerCircuit.day(d, today.atTime(9, 30), zone).cars.first { it.kind == CircuitCarKind.AVERAGE_30 }
        assertEquals(1.04, level.progress, 1e-9)
        assertEquals(CircuitRelation.BEHIND, level.relation)
        assertEquals(0.0, level.gap, 0.0)
    }

    @Test
    fun `a ghost that passed you in the last 20 minutes and is still ahead brings the race screen`() {
        val d = race()
        fun jumps(h: Int, m: Int) = RacerCircuit.day(d, today.atTime(h, m), zone).let { RacerCircuit.jumps(it, at(h, m)) }
        // 08:15: Gisteren and Beste dag passed you at 08:00; the overtakes of 06:30 are too old.
        val expected = listOf(CircuitOvertake(CircuitCarKind.YESTERDAY, at(8, 0)), CircuitOvertake(CircuitCarKind.BEST_DAY, at(8, 0)))
        assertEquals(expected, jumps(8, 15))
        assertEquals(expected, jumps(8, 20))
        assertEquals(emptyList<CircuitOvertake>(), jumps(8, 21))
        // 07:30: the overtake of 08:00 is still to come; nothing jumps yet.
        val early = RacerCircuit.day(d, today.atTime(7, 30), zone)
        assertTrue(CircuitOvertake(CircuitCarKind.YESTERDAY, at(8, 0)) in early.overtakes)
        assertEquals(emptyList<CircuitOvertake>(), RacerCircuit.jumps(early, at(7, 30)))
    }

    @Test
    fun `no jump for a ghost you have passed back since`() {
        // You checked in again at 08:10: Gisteren's overtake of 08:00 happened, but it is level with you now.
        val view = RacerCircuit.day(race(Triple("b", today, 8 to 10)), today.atTime(8, 15), zone)
        assertTrue(CircuitOvertake(CircuitCarKind.YESTERDAY, at(8, 0)) in view.overtakes)
        assertEquals(CircuitRelation.BEHIND, view.cars.first { it.kind == CircuitCarKind.YESTERDAY }.relation)
        assertEquals(emptyList<CircuitOvertake>(), RacerCircuit.jumps(view, at(8, 15)))
    }

    private val ghostKinds = listOf(CircuitCarKind.YESTERDAY, CircuitCarKind.LAST_WEEK, CircuitCarKind.BEST_DAY, CircuitCarKind.AVERAGE_30)
    private fun lap(n: Int) = (1..n).map { CircuitSector("h$it", "Gewoonte $it", "", 0xFFE0A526, false, SectorColor.NONE, null) }

    /** A field of [size] cars with you at [position] with [progress]; every ghost has done 1. */
    private fun cars(position: Int, size: Int, progress: Double): List<CircuitCar> {
        var ghost = 0
        return (1..size).map { p ->
            if (p == position) {
                CircuitCar(CircuitCarKind.YOU, progress, p, CircuitRelation.YOU, 0.0)
            } else {
                CircuitCar(ghostKinds[ghost++], 1.0, p, if (p < position) CircuitRelation.AHEAD else CircuitRelation.BEHIND, 0.0)
            }
        }
    }

    private fun day(position: Int, size: Int, progress: Double = 1.0, sectors: Int = 3): CircuitView =
        CircuitDayView(today, lap(sectors), cars(position, size, progress), null, Instant.EPOCH)

    @Test
    fun `the place colour runs from purple at P1 to red at the last place`() {
        assertEquals(PlaceColor.entries.toList(), (1..5).map { PlaceColors.of(day(it, 5)) })
        assertEquals(listOf(PlaceColor.PURPLE, PlaceColor.GREEN, PlaceColor.ORANGE, PlaceColor.RED), (1..4).map { PlaceColors.of(day(it, 4)) })
        assertEquals(listOf(PlaceColor.PURPLE, PlaceColor.YELLOW, PlaceColor.RED), (1..3).map { PlaceColors.of(day(it, 3)) })
        assertEquals(listOf(PlaceColor.PURPLE, PlaceColor.RED), (1..2).map { PlaceColors.of(day(it, 2)) })
        // The week view has its own: P2 of 4.
        assertEquals(PlaceColor.GREEN, PlaceColors.of(CircuitWeekView(today, lap(3), cars(2, 4, 1.5), null, Instant.EPOCH, lap = 2)))
    }

    @Test
    fun `no place colour when there is nothing to rank`() {
        // No ghosts, a rest day, or nobody started (you lead with nothing done).
        assertNull(PlaceColors.of(day(1, 1)))
        assertNull(PlaceColors.of(day(2, 3, sectors = 0)))
        assertNull(PlaceColors.of(day(1, 5, progress = 0.0)))
        // Not started while a ghost has: that is a place, the last one.
        assertEquals(PlaceColor.RED, PlaceColors.of(day(2, 2, progress = 0.0)))
    }

    @Test
    fun `the race worked out from the docs gets the colour of your place`() {
        // P3 of 5 (Gisteren and Beste dag ahead): yellow.
        assertEquals(PlaceColor.YELLOW, PlaceColors.of(RacerCircuit.day(race(Triple("b", today, 8 to 30)), today.atTime(12, 0), zone)))
        // Before anyone started: the plain ground.
        assertNull(PlaceColors.of(RacerCircuit.day(racer(20), today.atTime(5, 0), zone)))
    }
}
