package app.fugueti.launcher.tv.system

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Duration
import java.time.ZonedDateTime

class UpdateScheduleTest {
    private val now = ZonedDateTime.parse("2026-12-23T15:00:00-03:00")
    private fun ago(d: Duration) = now.minus(d).toInstant().toEpochMilli()

    @Test fun checkedToday_tomorrowAtTen() =
        assertEquals(ZonedDateTime.parse("2026-12-24T10:00:00-03:00"), Updates.nextCheck(now, ago(Duration.ofHours(5)), 0))

    @Test fun missedForDays_withinAMinute() =
        assertEquals(now.plusMinutes(1), Updates.nextCheck(now, ago(Duration.ofDays(3)), 0))

    @Test fun failedJustNow_anHourLater() =
        assertEquals(now.plusMinutes(61), Updates.nextCheck(now, 0, ago(Duration.ZERO)))

    @Test fun failedAWhileAgo_doesNotWaitAgain() =
        assertEquals(now.plusMinutes(1), Updates.nextCheck(now, 0, ago(Duration.ofHours(2))))

    /** The TV's clock was wrong when the check failed. */
    @Test fun failedInTheFuture_isIgnored() =
        assertEquals(now.plusMinutes(1), Updates.nextCheck(now, 0, now.plusYears(1).toInstant().toEpochMilli()))
}
