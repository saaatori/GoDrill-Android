package com.godrill.app.core.time

import java.time.Clock
import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId
import javax.inject.Inject
import javax.inject.Singleton

/**
 * 逻辑日计算：以本地时间凌晨 04:00 为分界，04:00 之前归入前一个自然日（§9.5）。
 */
@Singleton
class LogicalDayProvider @Inject constructor(
    private val clock: Clock,
) {
    fun today(zone: ZoneId = clock.zone): Long = logicalDay(clock.instant(), zone)

    fun logicalDay(instant: Instant, zone: ZoneId = clock.zone): Long {
        val ldt = instant.atZone(zone).toLocalDateTime()
        val date = if (ldt.toLocalTime().isBefore(DAY_BOUNDARY)) {
            ldt.toLocalDate().minusDays(1)
        } else {
            ldt.toLocalDate()
        }
        return date.toEpochDay()
    }

    fun nowMillis(): Long = clock.millis()

    companion object {
        val DAY_BOUNDARY: LocalTime = LocalTime.of(4, 0)
    }
}
