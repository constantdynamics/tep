package nl.constantdynamics.ffeerder

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDateTime

class RemindersTest {
    private val eight = 8 * 60

    @Test fun laterTodayOnAWorkingDay() {
        // Thursday 10 December 2026, 07:00.
        assertEquals(LocalDateTime.of(2026, 12, 10, 8, 0), Reminders.next(LocalDateTime.of(2026, 12, 10, 7, 0), eight))
    }

    @Test fun tomorrowOnceTheTimeHasPassed() {
        assertEquals(LocalDateTime.of(2026, 12, 11, 8, 0), Reminders.next(LocalDateTime.of(2026, 12, 10, 8, 0), eight))
    }

    @Test fun skipsTheWeekend() {
        // Friday after the reminder, Saturday and Sunday: Monday.
        assertEquals(LocalDateTime.of(2026, 12, 14, 8, 0), Reminders.next(LocalDateTime.of(2026, 12, 11, 9, 0), eight))
        assertEquals(LocalDateTime.of(2026, 12, 14, 8, 0), Reminders.next(LocalDateTime.of(2026, 12, 12, 7, 0), eight))
        assertEquals(LocalDateTime.of(2026, 12, 14, 7, 30), Reminders.next(LocalDateTime.of(2026, 12, 13, 22, 0), 7 * 60 + 30))
    }
}
