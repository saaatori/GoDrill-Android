package com.godrill.app.data.seed

import com.godrill.app.data.bank.QuestionBankDto
import com.godrill.app.data.bank.toDomain
import com.godrill.app.domain.model.DataSource
import com.godrill.app.domain.model.QuestionType
import com.godrill.app.domain.validator.QuestionValidator
import kotlinx.serialization.json.Json
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 种子题库质量门禁（对应需求 §4.4 与 §8.1）：
 * - 全部题目通过 QuestionValidator 的 S1–S10 校验
 * - 每个一级分类至少 20 题
 * - 六种题型均存在且比例大致符合 6:3:1（客观 : 问答 : 场景）
 */
class SeedBankTest {

    private val json = Json { ignoreUnknownKeys = true }
    private val validator = QuestionValidator()

    private fun loadBank(): QuestionBankDto {
        val file = sequenceOf(
            File("src/main/assets/seed/bank.json"),
            File("app/src/main/assets/seed/bank.json"),
        ).firstOrNull { it.exists() } ?: error("seed bank.json not found")
        return json.decodeFromString<QuestionBankDto>(file.readText())
    }

    @Test
    fun `seed bank passes full S1-S10 validation`() {
        val bank = loadBank()
        val questions = bank.questions.map { it.toDomain(DataSource.BUILTIN, 0L) }
        val errors = validator.validateBatch(
            categoryIdsInFile = bank.categories.map { it.id },
            existingCategoryIdsInDb = emptySet(),
            questions = questions,
        )
        assertTrue("种子题库存在校验错误：${errors.take(5)}", errors.isEmpty())
    }

    @Test
    fun `each top-level category has at least 20 questions`() {
        val bank = loadBank()
        val childrenByParent = bank.categories.filter { it.parentId != null }.groupBy { it.parentId!! }
        val tops = bank.categories.filter { it.parentId == null }
        assertTrue("一级分类数量应为 14，实际 ${tops.size}", tops.size == 14)
        for (top in tops) {
            val validIds = setOf(top.id) + childrenByParent[top.id].orEmpty().map { it.id }
            val count = bank.questions.count { it.categoryId in validIds }
            assertTrue("分类 ${top.id} 只有 $count 道题（要求 ≥20）", count >= 20)
        }
    }

    @Test
    fun `question types are present with roughly balanced ratio`() {
        val bank = loadBank()
        val byType = bank.questions.groupingBy { QuestionType.valueOf(it.type) }.eachCount()
        QuestionType.entries.forEach { type ->
            assertTrue("题型 $type 缺失", (byType[type] ?: 0) > 0)
        }
        val total = bank.questions.size
        val objective = byType.filterKeys { it.isObjective }.values.sum()
        val shortAnswer = byType[QuestionType.SHORT_ANSWER] ?: 0
        val scenario = byType[QuestionType.SCENARIO] ?: 0
        assertTrue(
            "客观题占比 ${(objective * 100) / total}% 不在 50%–70% 区间",
            objective * 100 in (total * 50)..(total * 70),
        )
        assertTrue(
            "问答题占比 ${(shortAnswer * 100) / total}% 不在 20%–40% 区间",
            shortAnswer * 100 in (total * 20)..(total * 40),
        )
        assertTrue("场景题占比过高：$scenario/$total", scenario * 100 <= total * 20)
    }

    @Test
    fun `bank version is bumped to 2 for incremental merge`() {
        val bank = loadBank()
        assertTrue("bankVersion 应 ≥2，实际 ${bank.bankVersion}", (bank.bankVersion ?: 0) >= 2)
    }
}
