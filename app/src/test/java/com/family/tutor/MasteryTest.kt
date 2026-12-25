package com.family.tutor

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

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
    fun answerGraderNormalizesNumbers() {
        assertTrue(AnswerGrader.gradeFill(" 4 ", "4"))
        assertTrue(AnswerGrader.gradeFill("-16", "-16"))
        assertFalse(AnswerGrader.gradeFill("4", "5"))
        assertFalse(AnswerGrader.gradeFill("", "4"))
    }
}
