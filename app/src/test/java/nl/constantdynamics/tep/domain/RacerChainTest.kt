package nl.constantdynamics.tep.domain

import nl.constantdynamics.tep.racer.NudgeStage
import nl.constantdynamics.tep.racer.Nudges
import nl.constantdynamics.tep.racer.RacerChains
import nl.constantdynamics.tep.racer.RacerChains.Schedule
import nl.constantdynamics.tep.racer.RacerChains.Streak
import nl.constantdynamics.tep.racer.RacerStopwatch
import nl.constantdynamics.tep.racer.StreakChain
import nl.constantdynamics.tep.racer.StreakUnit
import nl.constantdynamics.tep.racer.UsualTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneOffset

/** HabitRacer 2.8 on Tep: streaks from the synced docs, the usual time, the stages of the day and the chains. */
class RacerChainTest {
    private val zone = ZoneOffset.UTC
    private val today = LocalDate.parse("2026-12-08") // a Tuesday

    private fun date(s: String) = LocalDate.parse(s)
    private fun dates(vararg s: String) = s.map { LocalDate.parse(it) }
    private fun ts(date: LocalDate, h: Int, m: Int) = date.atTime(h, m).toInstant(zone).toEpochMilli()

    // ---- streaks ---------------------------------------------------------------------------------------------------

    @Test
    fun `a daily streak lives through an open today, at risk, and breaks on a missed day`() {
        val three = dates("2026-12-05", "2026-12-06", "2026-12-07")
        assertEquals(Streak(3, StreakUnit.DAYS, atRisk = true), RacerChains.streak(Schedule.Daily, three, today))
        assertEquals(Streak(4, StreakUnit.DAYS, atRisk = false), RacerChains.streak(Schedule.Daily, three + today, today))
        assertEquals(Streak(0, StreakUnit.DAYS, atRisk = false), RacerChains.streak(Schedule.Daily, dates("2026-12-05", "2026-12-06"), today))
        assertEquals(Streak(0, StreakUnit.DAYS, atRisk = false), RacerChains.streak(Schedule.Daily, emptyList(), today))
        // A check-in after today does not count yet.
        assertEquals(Streak(3, StreakUnit.DAYS, atRisk = true), RacerChains.streak(Schedule.Daily, three + date("2026-12-09"), today))
    }

    @Test
    fun `on fixed weekdays a rest day never breaks the streak and never adds to it`() {
        val mwf = Schedule.SpecificDays(setOf(DayOfWeek.MONDAY, DayOfWeek.WEDNESDAY, DayOfWeek.FRIDAY))
        // Wed 2, Fri 4, Sun 6 (a rest day) and Mon 7.
        val done = dates("2026-12-02", "2026-12-04", "2026-12-06", "2026-12-07")
        // Tuesday rests: alive, not at risk.
        assertEquals(Streak(3, StreakUnit.DAYS, atRisk = false), RacerChains.streak(mwf, done, today))
        // Wednesday is planned and still open: at risk.
        assertEquals(Streak(3, StreakUnit.DAYS, atRisk = true), RacerChains.streak(mwf, done, date("2026-12-09")))
        // Friday 4 missed: only Monday counts.
        assertEquals(Streak(1, StreakUnit.DAYS, atRisk = false), RacerChains.streak(mwf, dates("2026-12-02", "2026-12-07"), today))
    }

    @Test
    fun `x keer per week counts weeks, and is at risk only once the week gets tight`() {
        val three = Schedule.TimesPerWeek(3)
        // The week of 23 November and the week of 30 November had three each; this week none yet.
        val done = dates("2026-11-24", "2026-11-25", "2026-11-27", "2026-12-01", "2026-12-03", "2026-12-05")
        assertEquals(Streak(2, StreakUnit.WEEKS, atRisk = false), RacerChains.streak(three, done, today))
        // Friday with none this week: three needed, three days left.
        assertEquals(Streak(2, StreakUnit.WEEKS, atRisk = true), RacerChains.streak(three, done, date("2026-12-11")))
        // This week reached three: it counts.
        val more = done + dates("2026-12-08", "2026-12-09", "2026-12-10")
        assertEquals(Streak(3, StreakUnit.WEEKS, atRisk = false), RacerChains.streak(three, more, date("2026-12-11")))
        // Last week missed: broken.
        assertEquals(Streak(0, StreakUnit.WEEKS, atRisk = false), RacerChains.streak(three, done.take(3), today))
        // Once a week: at risk only on Sunday.
        val once = Schedule.TimesPerWeek(1)
        assertEquals(Streak(1, StreakUnit.WEEKS, atRisk = false), RacerChains.streak(once, dates("2026-12-02"), date("2026-12-12")))
        assertEquals(Streak(1, StreakUnit.WEEKS, atRisk = true), RacerChains.streak(once, dates("2026-12-02"), date("2026-12-13")))
    }

    // ---- usual time ------------------------------------------------------------------------------------------------

    @Test
    fun `the usual time is the median of the check-ins of the 30 days before today, made on their own day`() {
        fun on(daysAgo: Long, h: Int, m: Int) = today.minusDays(daysAgo) to ts(today.minusDays(daysAgo), h, m)
        val five = mapOf(on(1, 7, 40), on(2, 7, 0), on(3, 7, 20), on(4, 7, 10), on(30, 7, 30))
        assertEquals(LocalTime.of(7, 20), UsualTime.of(five, today, zone))
        // An even number: the mean of the middle two, in whole minutes (07:20 and 07:31 make 07:25:30, so 07:25).
        val six = mapOf(on(1, 7, 0), on(2, 7, 10), on(3, 7, 20), on(4, 7, 31), on(5, 7, 40), on(6, 7, 50))
        assertEquals(LocalTime.of(7, 25), UsualTime.of(six, today, zone))
        // Today, a day more than 30 days ago and one filled in the next morning do not count: four left.
        val counted = five - today.minusDays(30)
        val others = mapOf(
            today to ts(today, 6, 0),
            today.minusDays(31) to ts(today.minusDays(31), 6, 0),
            today.minusDays(5) to ts(today.minusDays(4), 6, 0),
        )
        assertNull(UsualTime.of(counted + others, today, zone))
    }

    // ---- stages and cracks -----------------------------------------------------------------------------------------

    @Test
    fun `the stages follow the time of day, the last chance from 22 00`() {
        assertEquals(LocalTime.of(22, 0), Nudges.lastChanceFrom())
        assertEquals(NudgeStage.FRIENDLY, Nudges.stageAt(LocalTime.of(11, 59)))
        assertEquals(NudgeStage.COMMENTATOR, Nudges.stageAt(LocalTime.NOON))
        assertEquals(NudgeStage.COMMENTATOR, Nudges.stageAt(LocalTime.of(17, 59)))
        assertEquals(NudgeStage.STRICT, Nudges.stageAt(LocalTime.of(18, 0)))
        assertEquals(NudgeStage.STRICT, Nudges.stageAt(LocalTime.of(21, 59)))
        assertEquals(NudgeStage.LAST_CHANCE, Nudges.stageAt(LocalTime.of(22, 0)))
        // Quiet hours that start after midnight leave the last chance at 23:00.
        val late = RacerStopwatch.QuietHours(LocalTime.of(0, 30), LocalTime.of(7, 0))
        assertEquals(LocalTime.of(23, 0), Nudges.lastChanceFrom(late))
    }

    @Test
    fun `the last bead cracks while the streak is at risk, not before the usual time`() {
        val atRisk = Streak(12, StreakUnit.DAYS, atRisk = true)
        val usual = LocalTime.of(9, 15)
        fun crack(time: String, usualTime: LocalTime? = usual) =
            Nudges.chain(atRisk, doneToday = false, stopwatch = false, usual = usualTime, time = LocalTime.parse(time)).crack
        assertNull(crack("09:14"))
        assertEquals(NudgeStage.FRIENDLY, crack("09:15"))
        assertEquals(NudgeStage.COMMENTATOR, crack("13:00"))
        assertEquals(NudgeStage.STRICT, crack("19:00"))
        assertEquals(NudgeStage.LAST_CHANCE, crack("22:30"))
        // No usual time: cracked as soon as it is at risk.
        assertEquals(NudgeStage.FRIENDLY, crack("08:00", usualTime = null))
        // Done today, not at risk, a stopwatch habit or no streak: no crack.
        val late = LocalTime.of(22, 30)
        assertEquals(StreakChain(12, StreakUnit.DAYS, null), Nudges.chain(atRisk, doneToday = true, stopwatch = false, usual = usual, time = late))
        assertEquals(StreakChain(12, StreakUnit.DAYS, null), Nudges.chain(atRisk.copy(atRisk = false), false, false, usual, late))
        assertNull(Nudges.chain(atRisk, doneToday = false, stopwatch = true, usual = usual, time = late).crack)
        val none = Nudges.chain(Streak(0, StreakUnit.WEEKS, atRisk = false), false, false, null, late)
        assertTrue(none.isEmpty)
        assertNull(none.crack)
    }

    // ---- the chains next to the circuit ----------------------------------------------------------------------------

    private fun habit(id: String, name: String, order: Int, vararg f: Pair<String, Any?>) = doc(
        id, "name" to name, "type" to "BOOLEAN", "isArchived" to false, "frequency" to "DAILY",
        "createdAt" to ts(today.minusDays(60), 8, 0), "sortOrder" to order, *f,
    )

    private fun checkIn(habit: String, date: LocalDate, h: Int, m: Int, completed: Boolean = true) =
        doc("$habit-$date", "habitId" to habit, "date" to date.toString(), "completed" to completed, "timestamp" to ts(date, h, m))

    private val chainDocs = docs(
        "habits" to listOf(
            habit("med", "Mediteren", 1),
            habit("lez", "Lezen", 2),
            habit("wat", "Water drinken", 3),
            habit("zwe", "Zwemmen", 4, "frequency" to "WEEKLY", "timesPerWeek" to 1),
            habit("fit", "Fietsen", 5, "frequency" to "SPECIFIC_DAYS", "days" to listOf(1, 3, 5)),
            habit("sw", "Niet roken", 6, "type" to "STOPWATCH", "runningSince" to ts(today.minusDays(9), 21, 0)),
            habit("old", "Oud", 7, "isArchived" to true),
            habit("new", "Nieuw", 8, "type" to "QUANTIFIABLE"),
        ),
        "entries" to buildList {
            // Mediteren: three days at 07:00, too few for a usual time.
            (1L..3L).forEach { add(checkIn("med", today.minusDays(it), 7, 0)) }
            // Lezen: five days at 21:00, its usual time.
            (1L..5L).forEach { add(checkIn("lez", today.minusDays(it), 21, 0)) }
            // Water drinken: seven days, today included.
            (0L..6L).forEach { add(checkIn("wat", today.minusDays(it), 8, 0)) }
            // Zwemmen, once a week: the two Wednesdays before; this week none yet, which is fine on a Tuesday.
            add(checkIn("zwe", date("2026-11-25"), 10, 0))
            add(checkIn("zwe", date("2026-12-02"), 10, 0))
            // Fietsen on Monday, Wednesday and Friday: Friday and Monday; Tuesday rests.
            add(checkIn("fit", date("2026-12-04"), 18, 0))
            add(checkIn("fit", date("2026-12-07"), 18, 0))
            add(checkIn("old", today.minusDays(1), 9, 0))
            add(checkIn("old", today.minusDays(2), 9, 0))
            // A value that does not complete the habit (0 of "more is better") is no check-in.
            add(checkIn("new", today.minusDays(1), 9, 0, completed = false))
        },
    )

    @Test
    fun `the chains of the habits with a live streak, most at risk first`() {
        val noon = RacerChains.of(chainDocs, today.atTime(12, 0), zone)
        // Mediteren is cracked (no usual time); then the longest streaks; Zwemmen and Fietsen tie at 2 and keep the app's order.
        assertEquals(listOf("med", "wat", "lez", "zwe", "fit"), noon.map { it.habitId })
        assertEquals(StreakChain(3, StreakUnit.DAYS, NudgeStage.COMMENTATOR), noon[0].chain)
        assertEquals(StreakChain(7, StreakUnit.DAYS, null), noon[1].chain)
        assertEquals(StreakChain(5, StreakUnit.DAYS, null), noon[2].chain)
        assertEquals(StreakChain(2, StreakUnit.WEEKS, null), noon[3].chain)
        assertEquals(StreakChain(2, StreakUnit.DAYS, null), noon[4].chain)
        assertEquals("Mediteren", noon[0].name)
        // 19:00: Lezen is still before its usual 21:00.
        val evening = RacerChains.of(chainDocs, today.atTime(19, 0), zone)
        assertEquals(listOf("med", "wat", "lez", "zwe", "fit"), evening.map { it.habitId })
        assertEquals(NudgeStage.STRICT, evening[0].chain.crack)
        assertNull(evening[2].chain.crack)
        // 22:10, the last chance: both cracked as far as it goes, the longer streak first.
        val last = RacerChains.of(chainDocs, today.atTime(22, 10), zone)
        assertEquals(listOf("lez", "med", "wat", "zwe", "fit"), last.map { it.habitId })
        assertEquals(listOf(NudgeStage.LAST_CHANCE, NudgeStage.LAST_CHANCE, null, null, null), last.map { it.chain.crack })
    }
}
