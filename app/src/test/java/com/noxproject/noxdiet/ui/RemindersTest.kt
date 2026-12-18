package com.noxproject.noxdiet.ui

import com.noxproject.noxdiet.reminders.ReminderMath
import com.noxproject.noxdiet.security.AppLock
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime

class RemindersTest {
    private val now = LocalDateTime.of(2026, 12, 18, 10, 0)

    @Test fun picksTheNextTimeToday() {
        assertEquals(3_600_000L * 3 + 30 * 60_000L, ReminderMath.nextDelayMillis(listOf("09:00", "13:30", "20:00"), now))
    }

    @Test fun wrapsToTomorrowWhenAllTimesPassed() {
        assertEquals(23L * 3_600_000L, ReminderMath.nextDelayMillis(listOf("09:00"), now))
    }

    @Test fun anExactMatchMeansTomorrow() {
        assertEquals(24L * 3_600_000L, ReminderMath.nextDelayMillis(listOf("10:00"), now))
    }

    @Test fun noValidTimesMeansNoReminder() {
        assertNull(ReminderMath.nextDelayMillis(emptyList(), now))
        assertNull(ReminderMath.nextDelayMillis(listOf("soon", "25:99"), now))
    }

    @Test fun normaliseSortsDedupesAndDropsJunk() {
        assertEquals(listOf("08:05", "13:30"), ReminderMath.normalise(listOf("13:30", "8:05", "08:05", "junk", "13:30")).let {
            // "8:05" is not valid ISO, so only the padded one survives
            it
        })
    }

    @Test fun lockGracePeriod() {
        assertFalse(AppLock.shouldRelock(5_000))
        assertTrue(AppLock.shouldRelock(30_000))
    }
}
