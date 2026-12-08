package com.godrill.app.domain.review

import com.godrill.app.domain.model.ReviewState
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.max
import kotlin.math.roundToInt

interface ReviewScheduler {
    fun schedule(
        current: ReviewState?,
        questionId: String,
        quality: Int,
        todayLogicalDay: Long,
        reviewedAtMillis: Long,
    ): ReviewState
}

/**
 * SM-2 调度实现（§9.1）。
 */
@Singleton
class Sm2Scheduler @Inject constructor() : ReviewScheduler {

    override fun schedule(
        current: ReviewState?,
        questionId: String,
        quality: Int,
        todayLogicalDay: Long,
        reviewedAtMillis: Long,
    ): ReviewState {
        val base = current ?: ReviewState(
            questionId = questionId,
            repetitions = 0,
            easeFactor = INITIAL_EASE_FACTOR,
            intervalDays = 0,
            dueDay = todayLogicalDay,
            lapses = 0,
            lastReviewedAt = 0L,
        )

        val q = quality.coerceIn(0, 5)
        val newRepetitions: Int
        val newInterval: Int
        val newLapses: Int

        if (q < 3) {
            newRepetitions = 0
            newInterval = 1
            newLapses = base.lapses + 1
        } else {
            newRepetitions = base.repetitions + 1
            newInterval = when (newRepetitions) {
                1 -> 1
                2 -> 6
                else -> (base.intervalDays * base.easeFactor).roundToInt().coerceAtLeast(1)
            }
            newLapses = base.lapses
        }

        val diff = 5 - q
        val newEaseFactor = max(
            MIN_EASE_FACTOR,
            base.easeFactor + (0.1 - diff * (0.08 + diff * 0.02)),
        )

        return base.copy(
            repetitions = newRepetitions,
            easeFactor = newEaseFactor,
            intervalDays = newInterval,
            dueDay = todayLogicalDay + newInterval,
            lapses = newLapses,
            lastReviewedAt = reviewedAtMillis,
        )
    }

    companion object {
        const val INITIAL_EASE_FACTOR = 2.5
        const val MIN_EASE_FACTOR = 1.3
    }
}
