package com.godrill.app.core.time

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime

class LogicalDayProviderTest {

    @Test
    fun `03_59 belongs to previous day and 04_00 belongs to current day`() {
        val zone = ZoneId.of("Asia/Shanghai")
        val before = ZonedDateTime.of(2026, 12, 8, 3, 59, 59, 0, zone).toInstant()
        val atBoundary = ZonedDateTime.of(2026, 12, 8, 4, 0, 0, 0, zone).toInstant()

        val provider = LogicalDayProvider(Clock.fixed(atBoundary, zone))

        assertEquals(LocalDate.of(2026, 12, 7).toEpochDay(), provider.logicalDay(before, zone))
        assertEquals(LocalDate.of(2026, 12, 8).toEpochDay(), provider.logicalDay(atBoundary, zone))
    }

    @Test
    fun `respects different timezones for same instant`() {
        // 2026-12-08 01:00 UTC = 09:00 Asia/Shanghai (Dec 8), 20:00 America/New_York (Dec 7)
        val instant = Instant.parse("2026-12-08T01:00:00Z")
        val provider = LogicalDayProvider(Clock.fixed(instant, ZoneId.of("UTC")))

        assertEquals(
            LocalDate.of(2026, 12, 8).toEpochDay(),
            provider.logicalDay(instant, ZoneId.of("Asia/Shanghai")),
        )
        assertEquals(
            LocalDate.of(2026, 12, 7).toEpochDay(),
            provider.logicalDay(instant, ZoneId.of("America/New_York")),
        )
    }

    @Test
    fun `handles DST spring-forward boundary accurately`() {
        // America/New_York springs forward on 2026-03-08 at 02:00 -> 03:00
        val zone = ZoneId.of("America/New_York")
        val at0330 = ZonedDateTime.of(2026, 3, 8, 3, 30, 0, 0, zone).toInstant()
        val at0400 = ZonedDateTime.of(2026, 3, 8, 4, 0, 0, 0, zone).toInstant()
        val provider = LogicalDayProvider(Clock.fixed(at0400, zone))

        assertEquals(LocalDate.of(2026, 3, 7).toEpochDay(), provider.logicalDay(at0330, zone))
        assertEquals(LocalDate.of(2026, 3, 8).toEpochDay(), provider.logicalDay(at0400, zone))
    }
}
