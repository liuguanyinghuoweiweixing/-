package com.family.tutor

import java.time.LocalDate
import java.time.ZoneId
import org.junit.Assert.*
import org.junit.Test

class GrowthTest {
    private val today = LocalDate.of(2026,12,27)
    private fun ts(days:Int) = today.plusDays(days.toLong()).atTime(12,0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
    private fun word(days:Int,ok:Boolean,mode:String=PAPER) =
        WordResult(ts=ts(days),wordId=4,mode=mode,correct=ok,session="a",via="自己核对")

    @Test fun calendarPeriods() {
        assertEquals(Window(LocalDate.parse("2024-02-01"),LocalDate.parse("2024-02-29")),
            Cycle.MONTH.window(LocalDate.parse("2024-03-01"),1))
        assertEquals(Window(LocalDate.parse("2026-12-28"),LocalDate.parse("2027-01-03")),
            Cycle.WEEK.window(LocalDate.parse("2027-01-04"),1))
        assertEquals(today,Cycle.MONTH.window(today).end)
    }

    @Test fun oneSlipIsNotRegression() {
        assertEquals("再观察",Axis(Skill.WRITE,Count(5,6,2),Count(6,6,2)).trend)
        assertEquals("记录不足",Axis(Skill.WRITE,Count(1,6,1),Count(6,6,2)).trend)
        assertEquals("下降",Axis(Skill.WRITE,Count(2,6,2),Count(6,6,2)).trend)
        assertNull(Count().ratio)
    }

    @Test fun auxiliaryDoesNotGraduatePaperWords() {
        val rows=listOf(word(-10,false),word(-8,true),word(-8,true),word(-4,true,WordRules.DIM_SPELL))
        assertEquals(setOf(4L),dueWords(rows))
        assertTrue(dueWords(rows+word(0,true)).isEmpty())
        assertEquals(setOf(4L),dueWords(rows+word(-1,false)+word(0,true)))
    }

    @Test fun recallUsesOnlyFirstAttemptOnAnotherDay() {
        val rows=listOf(word(-8,true),word(-2,false),word(-2,true),word(-1,true),word(0,true,WordRules.DIM_LISTEN))
        val r=History(emptyList(),rows,emptyMap()).report(Cycle.WEEK,today)
        assertEquals(Count(1,2,2),r.axes.single { it.skill==Skill.RECALL }.now)
        assertEquals(Count(2,3,2),r.axes.single { it.skill==Skill.WRITE }.now)
        assertEquals(Count(1,1,1),r.axes.single { it.skill==Skill.LISTEN }.now)
    }

    @Test fun guidedAndSelfReportedAreNotIndependent() {
        val e=Evidence(ts=ts(-3),nodeId="a",hintTier=MasteryEngine.INDEP,aiVerdict=0f)
        val r=History(listOf(e,e.copy(hintTier=MasteryEngine.SOLUTION,aiVerdict=1f),
            e.copy(ts=ts(0),aiVerdict=1f)), emptyList(),mapOf("a" to "去括号")).report(Cycle.WEEK,today)
        assertEquals(Count(1,2,2),r.axes[0].now)
        assertEquals("去括号",r.recovered)
    }

    @Test fun wordListKeepsAllSources() {
        val rows=mergeWords(listOf(Draft("Quiet","","1"),Draft("quiet","安静","2")))
        assertEquals(1,rows.size)
        assertEquals("1、2",rows.single().source)
        assertEquals("安静",rows.single().meaning)
        assertFalse(validEnglish("qu?et"))
    }

    @Test fun speechDoesNotAdvanceOnReadyOrSlowRepeat() {
        assertEquals("begin",VoiceCommandListener.parseCommand("准备好了"))
        assertEquals("slow",VoiceCommandListener.parseCommand("慢一点再来一遍"))
        assertEquals("next",VoiceCommandListener.parseCommand("OK"))
    }
}
