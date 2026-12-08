package com.godrill.app.domain.review

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class Sm2SchedulerTest {

    private val scheduler = Sm2Scheduler()

    @Test
    fun `first successful review sets n=1 interval=1`() {
        val state = scheduler.schedule(
            current = null,
            questionId = "q1",
            quality = 4,
            todayLogicalDay = 100L,
            reviewedAtMillis = 1000L,
        )
        assertEquals(1, state.repetitions)
        assertEquals(1, state.intervalDays)
        assertEquals(101L, state.dueDay)
        assertEquals(0, state.lapses)
        assertEquals(2.5, state.easeFactor, 0.001)
    }

    @Test
    fun `second and third successful reviews follow 6 and round(I * EF)`() {
        val s1 = scheduler.schedule(null, "q1", 4, 100L, 1000L)
        val s2 = scheduler.schedule(s1, "q1", 5, 101L, 2000L)
        assertEquals(2, s2.repetitions)
        assertEquals(6, s2.intervalDays)
        assertEquals(107L, s2.dueDay)
        assertEquals(2.6, s2.easeFactor, 0.001)

        val s3 = scheduler.schedule(s2, "q1", 4, 107L, 3000L)
        assertEquals(3, s3.repetitions)
        assertEquals(16, s3.intervalDays) // round(6 * 2.6) = 16
        assertEquals(123L, s3.dueDay)
    }

    @Test
    fun `failure resets repetitions and interval to 1 and increments lapses`() {
        val s1 = scheduler.schedule(null, "q1", 4, 100L, 1000L)
        val s2 = scheduler.schedule(s1, "q1", 4, 101L, 2000L)
        val failed = scheduler.schedule(s2, "q1", 1, 107L, 3000L)

        assertEquals(0, failed.repetitions)
        assertEquals(1, failed.intervalDays)
        assertEquals(108L, failed.dueDay)
        assertEquals(1, failed.lapses)
    }

    @Test
    fun `ease factor never drops below 1_3`() {
        var state = scheduler.schedule(null, "q1", 1, 100L, 1000L)
        repeat(10) { i ->
            state = scheduler.schedule(state, "q1", 1, 101L + i, 2000L + i)
        }
        assertTrue(state.easeFactor >= 1.3)
        assertEquals(1.3, state.easeFactor, 0.0001)
    }
}
