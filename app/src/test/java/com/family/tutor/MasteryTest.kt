package com.family.tutor

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import com.family.tutor.ui.theme.AccentTheme
import com.family.tutor.ui.theme.ChromeDark
import com.family.tutor.ui.theme.ChromeLight

/** 掌握度 V1.1 五组算例 + 复习失败 + 初始缺口 + 重放一致性。 */
class MasteryTest {

    private val d = 0.005f

    @Test
    fun example1_newNodeIndependentCorrect() {
        val s = MasteryEngine.applyQuiz(
            MasteryState("n"), ts = 1_000L, aiVerdict = true, selfReport = 1f,
            hintTier = MasteryEngine.INDEP, d0 = 3, isReview = false
        )
        assertEquals(0.35f, s.m, d)
        assertEquals(1, s.gradStreak)
        assertEquals(1, s.nQuiz)
    }

    @Test
    fun example2_hintedCorrectDoesNotAdvanceStreak() {
        val s1 = MasteryEngine.applyQuiz(MasteryState("n"), 1_000L, true, 1f, MasteryEngine.INDEP, 3, false)
        val s2 = MasteryEngine.applyQuiz(s1, 2_000L, true, 0.5f, MasteryEngine.HINTED, 3, false)
        assertEquals(0.407f, s2.m, d)
        assertEquals(0, s2.gradStreak)
        assertEquals(2, s2.nQuiz)
    }

    @Test
    fun example3_solutionCorrectWeakEvidence() {
        val s1 = MasteryEngine.applyQuiz(MasteryState("n"), 1_000L, true, 1f, MasteryEngine.INDEP, 3, false)
        val s2 = MasteryEngine.applyQuiz(s1, 2_000L, true, 0.5f, MasteryEngine.HINTED, 3, false)
        val s3 = MasteryEngine.applyQuiz(s2, 3_000L, true, 1f, MasteryEngine.SOLUTION, 4, false)
        assertEquals(0.4115f, s3.m, d)
        assertEquals(0, s3.gradStreak)
    }

    @Test
    fun example4_reviewFailMultiplies065() {
        val st = MasteryState("n", m = 0.80f, nQuiz = 5, gradStreak = 2, gradFirstIndepTs = 1L)
        val s = MasteryEngine.applyQuiz(st, 10_000L, aiVerdict = false, selfReport = 0f, hintTier = MasteryEngine.INDEP, d0 = 3, isReview = true)
        assertEquals(0.52f, s.m, d)
        assertEquals(0, s.gradStreak)
    }

    @Test
    fun example5_seedGapCapAndRelease() {
        var st = MasteryState("n")
        st = MasteryEngine.applySeedGap(st, 100L)
        val s1 = MasteryEngine.applyQuiz(st, 1_000L, true, 1f, MasteryEngine.INDEP, 3, false)
        assertEquals(0.35f, s1.m, d)
        assertTrue(s1.seedGapOpen)
        // 第 2 条真实作答后解除（第 2 条使它变化前先判断 n>=2）
        val s2 = MasteryEngine.applyQuiz(s1, 2_000L, true, 0.5f, MasteryEngine.HINTED, 3, false)
        assertFalse(s2.seedGapOpen)
        assertEquals(0.407f, s2.m, d)
    }

    @Test
    fun seedGapCountsOnlyAnswersAfterItAndCapsExistingMasteryImmediately() {
        val before = MasteryState("n", m = 0.82f, nQuiz = 7)
        var st = MasteryEngine.applySeedGap(before, 100L)
        assertEquals(0.5f, st.m, d)
        assertEquals(7, st.seedGapBaseQuizCount)
        st = MasteryEngine.applyQuiz(st, 200L, true, 1f, MasteryEngine.INDEP, 3, false)
        assertTrue(st.seedGapOpen)
        assertEquals(0.5f, st.m, d)
        st = MasteryEngine.applyQuiz(st, 300L, true, 1f, MasteryEngine.INDEP, 3, false)
        assertFalse(st.seedGapOpen)
        assertEquals(9, st.nQuiz)
        assertTrue(st.m > 0.5f)
    }

    @Test
    fun seedGapExpiresAfter28DaysEvenWithoutAnotherAnswer() {
        val openedAt = 1_000L
        val events = listOf(Evidence(ts = openedAt, kind = K_SEED_GAP, nodeId = "n"))
        assertTrue(MasteryEngine.replay("n", events, openedAt + 27 * DAY_MS).seedGapOpen)
        assertFalse(MasteryEngine.replay("n", events, openedAt + 28 * DAY_MS).seedGapOpen)
    }

    @Test
    fun graduationNeedsThreeIndependentAcross14Days() {
        val base = 1_000_000L
        var st = MasteryState("n")
        st = MasteryEngine.applyQuiz(st, base, true, 1f, MasteryEngine.INDEP, 3, false)
        st = MasteryEngine.applyQuiz(st, base + 5 * DAY_MS, true, 1f, MasteryEngine.INDEP, 3, false)
        assertEquals(2, st.gradStreak)
        assertEquals(null, st.graduatedAt)
        st = MasteryEngine.applyQuiz(st, base + 15 * DAY_MS, true, 1f, MasteryEngine.INDEP, 3, false)
        assertEquals(3, st.gradStreak)
        assertEquals(base + 15 * DAY_MS, st.graduatedAt)
    }

    @Test
    fun replayMatchesSequential() {
        val evs = listOf(
            Evidence(ts = 1, kind = K_QUIZ, nodeId = "n", aiVerdict = 1f, selfReport = 1f, hintTier = MasteryEngine.INDEP, d0 = 3f, source = "normal"),
            Evidence(ts = 2, kind = K_QUIZ, nodeId = "n", aiVerdict = 1f, selfReport = 0.5f, hintTier = MasteryEngine.HINTED, d0 = 3f, source = "normal"),
            Evidence(ts = 3, kind = K_QUIZ, nodeId = "n", aiVerdict = 0f, selfReport = 0f, hintTier = MasteryEngine.INDEP, d0 = 3f, source = "review", reviewFail = true)
        )
        var seq = MasteryState("n")
        for (e in evs) {
            seq = MasteryEngine.applyQuiz(
                seq, e.ts, (e.aiVerdict ?: 0f) >= 0.5f, e.selfReport ?: 0f,
                e.hintTier ?: MasteryEngine.INDEP, (e.d0 ?: 3f).toInt(), e.source == "review"
            )
        }
        val rep = MasteryEngine.replay("n", evs)
        assertEquals(seq.m, rep.m, 1e-5f)
        assertEquals(seq.nQuiz, rep.nQuiz)
        assertEquals(seq.gradStreak, rep.gradStreak)
    }

    @Test
    fun replayRebuildsReviewSchedulingAsWellAsMastery() {
        val evs = listOf(
            Evidence(ts = 100L, kind = K_QUIZ, nodeId = "n", aiVerdict = 1f, selfReport = 1f, hintTier = MasteryEngine.INDEP, d0 = 3f),
            Evidence(ts = 3 * DAY_MS, kind = K_QUIZ, nodeId = "n", aiVerdict = 1f, selfReport = 1f, hintTier = MasteryEngine.INDEP, d0 = 3f, source = "review"),
            Evidence(ts = 5 * DAY_MS, kind = K_QUIZ, nodeId = "n", aiVerdict = 0f, selfReport = 0f, hintTier = MasteryEngine.INDEP, d0 = 3f, source = "review", reviewFail = true)
        )
        var seq = MasteryState("n")
        for (e in evs) {
            val verdict = (e.aiVerdict ?: 0f) >= 0.5f
            seq = MasteryEngine.applyQuiz(seq, e.ts, verdict, e.selfReport ?: 0f, e.hintTier ?: MasteryEngine.INDEP, (e.d0 ?: 3f).toInt(), e.source == "review")
            seq = when {
                e.source == "review" && verdict -> IntervalScheduler.scheduleOnSuccess(seq, e.ts)
                e.source == "review" -> IntervalScheduler.scheduleOnFail(seq, e.ts)
                seq.dueDate == null -> seq.copy(dueDate = e.ts + 2 * DAY_MS, fsrsS = 1f, fsrsIntervalDays = 2f)
                else -> seq
            }
        }
        val replayed = MasteryEngine.replay("n", evs)
        assertEquals(seq.m, replayed.m, 1e-5f)
        assertEquals(seq.fsrsS, replayed.fsrsS, 1e-5f)
        assertEquals(seq.fsrsD, replayed.fsrsD, 1e-5f)
        assertEquals(seq.dueDate, replayed.dueDate)
        assertEquals(seq.lastReviewAt, replayed.lastReviewAt)
    }

    @Test
    fun migrationDerivedEvidenceIsIncludedInReplay() {
        val moved = Evidence(
            id = 12, ts = 20L, kind = K_MIGRATION, nodeId = "child", derivedFromId = 3,
            aiVerdict = 1f, selfReport = 1f, hintTier = MasteryEngine.INDEP, d0 = 3f
        )
        val state = MasteryEngine.replay("child", listOf(moved))
        assertEquals(1, state.nQuiz)
        assertEquals(0.35f, state.m, d)
    }

    @Test
    fun listeningAgainDoesNotReduceEvidenceButStillCountsReplays() {
        val state = WordRules.applyAnswer(WordDimState("1|listen", 1L, WordRules.DIM_LISTEN), true, 100L, 3)
        assertEquals(0.322f, state.m, d)
        assertEquals(3, state.replays)
        assertEquals(0, state.gradStreak) // 重听不扣 M，但不算独立毕业次数。
    }

    @Test
    fun wordLevelsFollowMeaningListenSpellLadder() {
        assertEquals(0, WordRules.levelOf(0f, 1f, 1f))
        assertEquals(0, WordRules.levelOf(0f, 0f, 1f))
        assertEquals(1, WordRules.levelOf(1f, 0f, 1f))
        assertEquals(2, WordRules.levelOf(1f, 1f, 0f))
        assertEquals(3, WordRules.levelOf(1f, 1f, 1f))
    }

    @Test
    fun dueWordsAreFilteredByCurrentDimensionAndFutureDueDatesFillThePool() {
        val words = (1L..12L).map { VocabWord(id = it, word = "w$it", wordNorm = "w$it", firstBatchId = 1L, createdAt = it) }
        val dims = listOf(
            WordDimState("1|spell", 1, WordRules.DIM_SPELL, dueDate = 500L),
            WordDimState("2|spell", 2, WordRules.DIM_SPELL, dueDate = 2_000L),
            WordDimState("1|meaning", 1, WordRules.DIM_MEANING, dueDate = 2_000L)
        )
        val selected = WordRules.selectWords(words, dims, WordRules.DIM_SPELL, now = 1_000L, limit = 10)
        assertEquals(10, selected.size)
        assertTrue(selected.any { it.id == 1L })
        assertTrue(selected.none { it.id == 2L }) // filled only after all due words
        assertEquals(2L, WordRules.selectWords(words.take(2), dims, WordRules.DIM_MEANING, 1_000L, 1).first().id)
    }

    @Test
    fun weeklyNodePackKeepsOriginalAndAtMostTwoDistinctVariants() {
        val questions = listOf(
            Question(id = 1, subject = "math", stemText = "original", nodeIds = idsJson(listOf("n")), source = "photo", createdAt = 10L),
            Question(id = 2, subject = "math", stemText = "variant 1", nodeIds = idsJson(listOf("n")), source = "variant", createdAt = 20L),
            Question(id = 3, subject = "math", stemText = "variant 2", nodeIds = idsJson(listOf("n")), source = "variant", createdAt = 30L),
            Question(id = 4, subject = "math", stemText = "variant 3", nodeIds = idsJson(listOf("n")), source = "variant", createdAt = 40L)
        )
        val selected = SessionBuilder.questionsForNode(
            "n", MasteryState("n", lastReviewAt = 5L), lastWasFail = true, questions = questions
        )
        assertEquals(3, selected.size)
        assertEquals(1L, selected.first().id)
        assertEquals(setOf(3L, 4L), selected.drop(1).map { it.id }.toSet())
    }

    @Test
    fun problemNodeResolverRejectsUnknownAndCrossSubjectIdsWithoutFallback() {
        val candidates = listOf(
            KnowledgeNode("m", "math", "代数", "方程", "七上"),
            KnowledgeNode("e", "english", "词法", "名词", "七上")
        )
        assertEquals(listOf("m"), ProblemNodeResolver.validIds(listOf("bad", "e", "m", "m"), "math", candidates))
        assertEquals(emptyList<String>(), ProblemNodeResolver.validIds(listOf("bad", "m"), "english", candidates))
    }

    @Test
    fun weeklySessionKeyChangesAtLocalCalendarWeekBoundary() {
        val zone = ZoneId.systemDefault()
        val sunday = LocalDate.of(2026, 12, 27).atTime(LocalTime.NOON).atZone(zone).toInstant().toEpochMilli()
        val monday = LocalDate.of(2026, 12, 28).atTime(LocalTime.NOON).atZone(zone).toInstant().toEpochMilli()
        assertEquals(Repo.currentWeeklyKey(sunday), Repo.currentWeeklyKey(sunday + 60_000L))
        assertNotEquals(Repo.currentWeeklyKey(sunday), Repo.currentWeeklyKey(monday))
    }

    @Test
    fun composeDesignTokensContainAllSevenLightAndDarkThemes() {
        val themes = AccentTheme.values().toSet()
        assertEquals(7, themes.size)
        assertEquals(themes, ChromeLight.keys)
        assertEquals(themes, ChromeDark.keys)
    }

    @Test
    fun parentPinHashIsSaltedAndLegacyHashesCanBeUpgraded() {
        val encoded = ParentPinHasher.hash("5028")
        assertTrue(ParentPinHasher.verify("5028", encoded))
        assertFalse(ParentPinHasher.verify("5029", encoded))
        assertTrue(ParentPinHasher.needsUpgrade(encoded).not())
        val legacy = java.security.MessageDigest.getInstance("SHA-256")
            .digest("1234".toByteArray()).joinToString("") { "%02x".format(it) }
        assertTrue(ParentPinHasher.verify("1234", legacy))
        assertTrue(ParentPinHasher.needsUpgrade(legacy))
    }

    @Test
    fun reportUsesPeriodBoundaryForMasteryAndActivityCounts() {
        val now = 20 * DAY_MS
        val nodes = mapOf(
            "old" to KnowledgeNode("old", "math", "m", "旧节点", "七上"),
            "new" to KnowledgeNode("new", "math", "m", "新节点", "七上")
        )
        val evidence = listOf(
            Evidence(ts = 1L, kind = K_QUIZ, nodeId = "old", aiVerdict = 1f, selfReport = 1f, hintTier = MasteryEngine.INDEP, d0 = 3f),
            Evidence(ts = now - 2 * DAY_MS, kind = K_QUIZ, nodeId = "old", aiVerdict = 1f, selfReport = 1f, hintTier = MasteryEngine.INDEP, d0 = 3f),
            Evidence(ts = now - DAY_MS, kind = K_QUIZ, nodeId = "new", aiVerdict = 1f, selfReport = 1f, hintTier = MasteryEngine.INDEP, d0 = 3f)
        )
        val week = ReportCalculator.calculate(7, now, nodes, evidence)
        assertEquals(2, week.quizCount)
        assertEquals(1, week.newNodes)
        val oldRow = week.rows.first { it.nodeId == "old" }
        assertEquals(1, oldRow.nQuiz)
        assertEquals(0.35f, oldRow.prev, d)
        assertTrue(oldRow.m > oldRow.prev)
        val month = ReportCalculator.calculate(30, now, nodes, evidence)
        assertEquals(3, month.quizCount)
        assertEquals(2, month.newNodes)
    }

    @Test
    fun answerGraderNormalizesNumbers() {
        assertTrue(AnswerGrader.gradeFill(" 4 ", "4"))
        assertTrue(AnswerGrader.gradeFill("-16", "-16"))
        assertFalse(AnswerGrader.gradeFill("4", "5"))
        assertFalse(AnswerGrader.gradeFill("", "4"))
    }
}
