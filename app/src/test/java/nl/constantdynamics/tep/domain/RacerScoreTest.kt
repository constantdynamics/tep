package nl.constantdynamics.tep.domain

import nl.constantdynamics.tep.racer.CircuitCarKind
import nl.constantdynamics.tep.racer.CircuitDayView
import nl.constantdynamics.tep.racer.CircuitTexts
import nl.constantdynamics.tep.racer.RacerCircuit
import nl.constantdynamics.tep.racer.SectorColor
import nl.constantdynamics.tep.racer.SectorScoring
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

/** HabitRacer 2.10 on Tep: sector scores by place or against your measure, with stopwatch habits on the circuit. */
class RacerScoreTest {
    private val zone = ZoneOffset.UTC
    private val today = LocalDate.parse("2026-12-08") // a Tuesday
    private val yesterday = today.minusDays(1)

    private fun at(date: LocalDate, h: Int, m: Int = 0): Instant = date.atTime(h, m).toInstant(zone)
    private fun ts(date: LocalDate, h: Int, m: Int = 0) = at(date, h, m).toEpochMilli()

    private fun meta(score: String?) = doc("app", "app" to "habitracer", "format" to 3, "circuitScore" to score)

    /** A daily measurable habit created 20 days ago with values (date to value) checked in at 08:00. */
    private fun measured(score: String, direction: String, vararg values: Pair<LocalDate, Double?>) = docs(
        "meta" to listOf(meta(score)),
        "habits" to listOf(
            doc("v", "name" to "Push-ups", "type" to "QUANTIFIABLE", "direction" to direction, "isArchived" to false, "frequency" to "DAILY", "createdAt" to ts(today.minusDays(20), 5), "sortOrder" to 1),
        ),
        "entries" to values.mapIndexed { i, (d, v) ->
            doc("e$i", "habitId" to "v", "date" to d.toString(), "completed" to true, "quantityValue" to v, "timestamp" to ts(d, 8))
        },
    )

    /** A daily count-up stopwatch habit created 100 days ago, with its ended attempts and the one that runs. */
    private fun stopwatch(score: String, ended: List<Pair<Instant, Instant>>, runningSince: Instant?, quiet: Pair<String, String>? = null) = docs(
        "meta" to listOf(meta(score)),
        "habits" to listOf(
            doc(
                "s", "name" to "Niet roken", "type" to "STOPWATCH", "isArchived" to false, "frequency" to "DAILY",
                "createdAt" to ts(today.minusDays(100), 5), "sortOrder" to 1,
                "stopwatch" to mapOf("mode" to "COUNT_UP", "targetMinutes" to null, "quietHours" to quiet?.let { mapOf("start" to it.first, "end" to it.second) }),
                "runningSince" to runningSince?.toEpochMilli(),
                "endedAttempts" to ended.map { mapOf("startedAt" to it.first.toEpochMilli(), "endedAt" to it.second.toEpochMilli()) },
            ),
        ),
    )

    private fun CircuitDayView.car(kind: CircuitCarKind) = cars.first { it.kind == kind }

    // region Setting

    @Test
    fun `the setting comes from the meta doc, an app before 2_10 scores against its measure`() {
        assertEquals(SectorScoring.PLACE, RacerCircuit.scoring(docs("meta" to listOf(meta("PLACE")))))
        assertEquals(SectorScoring.MEASURE, RacerCircuit.scoring(docs("meta" to listOf(meta("MEASURE")))))
        assertEquals(SectorScoring.MEASURE, RacerCircuit.scoring(docs("meta" to listOf(doc("app", "app" to "habitracer", "format" to 2)))))
        assertEquals(SectorScoring.MEASURE, RacerCircuit.scoring(docs()))
        // A value Tep does not know yet: the app's default.
        assertEquals(SectorScoring.PLACE, RacerCircuit.scoring(docs("meta" to listOf(meta("SOMETHING_NEW")))))
    }

    @Test
    fun `place score - P1 is a whole sector, the last place none, the places between in equal steps`() {
        assertEquals(1.0, RacerCircuit.placeScore(1, 1), 0.0)
        assertEquals(1.0, RacerCircuit.placeScore(1, 22), 0.0)
        assertEquals(0.0, RacerCircuit.placeScore(22, 22), 0.0)
        assertEquals(12.0 / 21, RacerCircuit.placeScore(10, 22), 1e-12)
        assertEquals(0.5, RacerCircuit.placeScore(2, 3), 0.0)
    }

    // endregion

    // region Values

    @Test
    fun `a value fills its sector by its place among the values before today, a ghost leaves itself out`() {
        // 4, 6 and 8 before today; today 5 is P3 of 4: a third. Yesterday's 8 is P1 among 4 and 6: a whole sector.
        val d = measured("PLACE", "MAXIMIZE", today.minusDays(3) to 4.0, today.minusDays(2) to 6.0, yesterday to 8.0, today to 5.0)
        val view = RacerCircuit.day(d, today.atTime(12, 0), zone)
        assertEquals(1.0 / 3, view.you.progress, 1e-12)
        assertEquals(1.0, view.car(CircuitCarKind.YESTERDAY).progress, 1e-12)
        // Beste dag is the day with the highest score: yesterday (6 scores a half, 4 nothing).
        assertEquals(yesterday, view.car(CircuitCarKind.BEST_DAY).day)
        // The average: 1,5 over the 20 days since the habit exists.
        assertEquals(1.5 / 20, view.car(CircuitCarKind.AVERAGE_30).progress, 1e-12)
        assertEquals("P3 / 5", CircuitTexts.position(view))
        assertEquals("0,3 van 1", CircuitTexts.progress(view.you, view))
        assertEquals("+0,7 sector", CircuitTexts.gap(view.car(CircuitCarKind.YESTERDAY), view))
    }

    @Test
    fun `minder is beter counts the lower values as better`() {
        val d = measured("PLACE", "MINIMIZE", today.minusDays(3) to 4.0, today.minusDays(2) to 6.0, yesterday to 8.0, today to 5.0)
        // Only 4 is better than 5: P2 of 4.
        assertEquals(2.0 / 3, RacerCircuit.day(d, today.atTime(12, 0), zone).you.progress, 1e-12)
    }

    @Test
    fun `a first value and a check-in without a number are whole sectors`() {
        assertEquals(1.0, RacerCircuit.day(measured("PLACE", "MAXIMIZE", today to 5.0), today.atTime(12, 0), zone).you.progress, 0.0)
        val noNumber = measured("PLACE", "MAXIMIZE", yesterday to 8.0, today to null)
        assertEquals(1.0, RacerCircuit.day(noNumber, today.atTime(12, 0), zone).you.progress, 0.0)
    }

    @Test
    fun `against the measure a value is compared with the average before today, up to one and a half sector`() {
        val d = measured("MEASURE", "MAXIMIZE", today.minusDays(3) to 4.0, today.minusDays(2) to 6.0, yesterday to 8.0, today to 5.0)
        val view = RacerCircuit.day(d, today.atTime(12, 0), zone)
        assertEquals(5.0 / 6, view.you.progress, 1e-12)
        assertEquals(8.0 / 6, view.car(CircuitCarKind.YESTERDAY).progress, 1e-12)
        val record = measured("MEASURE", "MAXIMIZE", yesterday to 2.0, today to 10.0)
        assertEquals(RacerCircuit.MAX_SECTOR, RacerCircuit.day(record, today.atTime(12, 0), zone).you.progress, 0.0)
    }

    @Test
    fun `the week counts the scored share of each day`() {
        // Tuesday. Before today: 4, 6, 8 and Monday's 5, which is P3 of 4 among the others: a third of Monday's lap.
        val monday = today.minusDays(1)
        val values = arrayOf(today.minusDays(12) to 4.0, today.minusDays(11) to 6.0, today.minusDays(10) to 8.0, monday to 5.0)
        assertEquals(1.0 / 3, RacerCircuit.week(measured("PLACE", "MAXIMIZE", *values), today.atTime(9, 0), zone).you.progress, 1e-12)
        assertEquals(5.0 / 5.75, RacerCircuit.week(measured("MEASURE", "MAXIMIZE", *values), today.atTime(9, 0), zone).you.progress, 1e-12)
    }

    // endregion

    // region Stopwatch

    /** 21 attempts of 1 to 21 hours long ago, and one running since yesterday 23:30: P10 of 22 at noon. */
    private fun twentyTwo(score: String) = stopwatch(
        score,
        (1..21).map { k -> at(today.minusDays(70L + k), 6).let { it to it.plusSeconds(k * 3600L) } },
        at(yesterday, 23, 30),
    )

    @Test
    fun `P10 of 22 attempts fills 12 of 21 of its sector and moves on a step at each attempt it passes`() {
        val d = twentyTwo("PLACE")
        fun youAt(h: Int, m: Int) = RacerCircuit.day(d, today.atTime(h, m), zone).you.progress
        // 12,5 hours at noon: 9 attempts are longer.
        assertEquals(12.0 / 21, youAt(12, 0), 1e-12)
        assertEquals(13.0 / 21, youAt(13, 0), 1e-12)
        // At 13:30 it is as long as the attempt of 14 hours: the tie goes to it.
        assertEquals(14.0 / 21, youAt(13, 30), 1e-12)
        assertEquals(1.0, youAt(21, 0), 0.0)
        val view = RacerCircuit.day(d, today.atTime(12, 0), zone)
        assertEquals("0,6 van 1", CircuitTexts.progress(view.you, view))
        // It runs since yesterday, so its sector counts from midnight.
        assertEquals(at(today, 0), view.sectors.single().doneAt)
    }

    @Test
    fun `a stopwatch sector is green longer than the average attempt, purple longer than every one`() {
        val d = twentyTwo("PLACE")
        fun colour(h: Int) = RacerCircuit.day(d, today.atTime(h, 0), zone).sectors.single().color
        // The average is 11 hours, the longest 21.
        assertEquals(SectorColor.YELLOW, colour(10))
        assertEquals(SectorColor.GREEN, colour(12))
        assertEquals(SectorColor.PURPLE, colour(22))
    }

    @Test
    fun `against the measure an attempt is compared with the longest that ended before today`() {
        assertEquals(12.5 / 21, RacerCircuit.day(twentyTwo("MEASURE"), today.atTime(12, 0), zone).you.progress, 1e-12)
    }

    @Test
    fun `the hours that do not count are left out of every attempt`() {
        // 22:00 to 07:00 does not count: since yesterday 23:30 that is 5 hours at noon, against 3 and 6 hours.
        val d = stopwatch(
            "PLACE",
            listOf(at(today.minusDays(50), 8) to at(today.minusDays(50), 14), at(today.minusDays(40), 8) to at(today.minusDays(40), 11)),
            at(yesterday, 23, 30),
            quiet = "22:00" to "07:00",
        )
        assertEquals(0.5, RacerCircuit.day(d, today.atTime(12, 0), zone).you.progress, 1e-12)
    }

    @Test
    fun `a ghost's attempt is not its own opponent, and it overtakes you the moment it passes one`() {
        // 2 and 4 hours long ago, yesterday 08:00 to 14:00 (6 hours); today one runs since 09:00.
        val d = stopwatch(
            "PLACE",
            listOf(
                at(today.minusDays(50), 8) to at(today.minusDays(50), 10),
                at(today.minusDays(40), 8) to at(today.minusDays(40), 12),
                at(yesterday, 8) to at(yesterday, 14),
            ),
            at(today, 9),
        )
        val view = RacerCircuit.day(d, today.atTime(12, 0), zone)
        // You: 3 hours, P3 of 4. Yesterday by noon: 4 hours among the 2 and 4 of before, P1 of 3.
        assertEquals(1.0 / 3, view.you.progress, 1e-12)
        assertEquals(1.0, view.car(CircuitCarKind.YESTERDAY).progress, 1e-12)
        // Yesterday passed the attempt of 2 hours at 10:00, when you had none behind you.
        assertEquals(at(today, 10), view.overtakes.first { it.kind == CircuitCarKind.YESTERDAY }.at)
        assertEquals(1, view.overtakes.count { it.kind == CircuitCarKind.YESTERDAY })
    }

    // endregion
}
