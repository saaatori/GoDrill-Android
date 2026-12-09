package com.godrill.app.data.repository

import com.godrill.app.core.database.GoDrillDatabase
import com.godrill.app.core.database.dao.DayCount
import com.godrill.app.core.time.LogicalDayProvider
import com.godrill.app.data.mapper.toDomain
import com.godrill.app.domain.model.Category
import com.godrill.app.domain.model.MasteryLevel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import javax.inject.Inject
import javax.inject.Singleton

data class CategoryMastery(
    val category: Category,
    val total: Int,
    val unlearned: Int,
    val learning: Int,
    val mastered: Int,
)

data class StreakStats(
    val currentStreak: Int,
    val longestStreak: Int,
)

data class OverallStats(
    val totalAttempts: Int,
    val attemptedQuestions: Int,
    val totalQuestions: Int,
    val objectiveAccuracy: Float,
    val todayAttempts: Int,
    val streak: StreakStats,
    val heatmap: Map<Long, Int>,
    val categoryMasteries: List<CategoryMastery>,
)

@Singleton
class StatsRepository @Inject constructor(
    private val db: GoDrillDatabase,
    private val logicalDayProvider: LogicalDayProvider,
) {
    @OptIn(ExperimentalCoroutinesApi::class)
    fun observeOverallStats(): Flow<OverallStats> =
        currentLogicalDayFlow().flatMapLatest { today ->
            observeOverallStatsForDay(today)
        }

    /**
     * 持续输出的“今天”逻辑日：跨过凌晨 4:00 边界后以新的一天重算，
     * 避免打卡、热力图与今日统计停留在昨天。仅在下游收集期间轮询。
     */
    private fun currentLogicalDayFlow(): Flow<Long> = flow {
        while (true) {
            emit(logicalDayProvider.today())
            delay(60_000)
        }
    }

    private fun observeOverallStatsForDay(today: Long): Flow<OverallStats> {
        val countsFlow = combine(
            db.attemptDao().observeTotalCount(),
            db.attemptDao().observeAttemptedQuestionIds(),
            db.attemptDao().observeObjectiveTotal(),
            db.attemptDao().observeObjectiveCorrect(),
            db.attemptDao().observeCountOnDay(today),
        ) { total, attemptedIds, objTotal, objCorrect, todayAttempts ->
            CountsHolder(total, attemptedIds.size, objTotal, objCorrect, todayAttempts)
        }

        val bankFlow = combine(
            db.categoryDao().observeAll(),
            db.questionDao().observeVisible(),
            db.reviewStateDao().observeAll(),
            db.attemptDao().observeDailyCounts(),
        ) { categories, questions, reviewStates, dayCounts ->
            BankHolder(
                categories = categories.map { it.toDomain() },
                questionCategoryPairs = questions.map { it.id to it.categoryId },
                reviewByQuestion = reviewStates.associateBy { it.questionId },
                dayCounts = dayCounts,
            )
        }

        return combine(countsFlow, bankFlow) { counts, bank ->
            val accuracy = if (counts.objTotal == 0) 0f else counts.objCorrect.toFloat() / counts.objTotal
            val heatmap = bank.dayCounts.associate { it.logicalDay to it.count }
            val streak = calculateStreak(bank.dayCounts, today)

            val topCategories = bank.categories.filter { it.parentId == null }
            val childrenByParent = bank.categories.filter { it.parentId != null }.groupBy { it.parentId!! }

            val masteries = topCategories.map { top ->
                val validCatIds = buildSet {
                    add(top.id)
                    childrenByParent[top.id].orEmpty().forEach { add(it.id) }
                }
                val qs = bank.questionCategoryPairs.filter { it.second in validCatIds }
                var unlearned = 0
                var learning = 0
                var mastered = 0
                for ((qid, _) in qs) {
                    val state = bank.reviewByQuestion[qid]
                    when {
                        state == null -> unlearned++
                        state.intervalDays >= 21 -> mastered++
                        else -> learning++
                    }
                }
                CategoryMastery(
                    category = top,
                    total = qs.size,
                    unlearned = unlearned,
                    learning = learning,
                    mastered = mastered,
                )
            }

            OverallStats(
                totalAttempts = counts.total,
                attemptedQuestions = counts.attemptedCount,
                totalQuestions = bank.questionCategoryPairs.size,
                objectiveAccuracy = accuracy,
                todayAttempts = counts.todayAttempts,
                streak = streak,
                heatmap = heatmap,
                categoryMasteries = masteries,
            )
        }
    }

    private fun calculateStreak(dayCounts: List<DayCount>, today: Long): StreakStats {
        val activeDays = dayCounts.filter { it.count > 0 }.map { it.logicalDay }.sorted()
        if (activeDays.isEmpty()) return StreakStats(0, 0)
        val daySet = activeDays.toHashSet()

        // 当前连续打卡（§9.7：今天未打卡则从昨天往前数）
        var current = 0
        var cursor = if (today in daySet) today else today - 1
        while (cursor in daySet) {
            current++
            cursor--
        }

        // 历史最长连续天数
        var longest = 1
        var run = 1
        for (i in 1 until activeDays.size) {
            if (activeDays[i] == activeDays[i - 1] + 1) {
                run++
                if (run > longest) longest = run
            } else {
                run = 1
            }
        }
        return StreakStats(currentStreak = current, longestStreak = longest)
    }

    private data class CountsHolder(
        val total: Int,
        val attemptedCount: Int,
        val objTotal: Int,
        val objCorrect: Int,
        val todayAttempts: Int,
    )

    private data class BankHolder(
        val categories: List<Category>,
        val questionCategoryPairs: List<Pair<String, String>>,
        val reviewByQuestion: Map<String, com.godrill.app.core.database.entity.ReviewStateEntity>,
        val dayCounts: List<DayCount>,
    )
}
