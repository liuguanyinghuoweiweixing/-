package com.family.tutor

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

const val PAPER = "paper"
fun localDay(ts: Long): LocalDate = Instant.ofEpochMilli(ts).atZone(ZoneId.systemDefault()).toLocalDate()

data class Window(val start: LocalDate, val end: LocalDate) {
    operator fun contains(date: LocalDate) = date >= start && date <= end
    override fun toString() = "$start 至 $end"
}

enum class Cycle(val title: String) {
    WEEK("周报"), MONTH("月报");

    fun window(today: LocalDate, back: Int = 0): Window {
        val first = if (this == WEEK) today.minusDays(today.dayOfWeek.value - 1L).minusWeeks(back.toLong())
            else today.withDayOfMonth(1).minusMonths(back.toLong())
        return Window(first, if (back == 0) today else if (this == WEEK) first.plusDays(6) else first.plusMonths(1).minusDays(1))
    }
}

enum class Skill(val label: String, val icon: Int, val child: String, val parent: String, val mode: String? = null) {
    SOLVE("独立解题", R.drawable.skill_idea, "先圈出题目要找的量，再不看解析做一遍。", "让孩子先说出已知条件，再自己做，最后用原题验算。"),
    LISTEN("听辨", R.drawable.skill_phones, "先听清开头音和词尾，再选单词。", "念两个读音相近的词，请孩子找出不同的音。", WordRules.DIM_LISTEN),
    MEANING("认义", R.drawable.skill_book, "遮住中文，试着自己说出词义。", "遮住中文，请孩子先说词义，再用它造一句话。", WordRules.DIM_MEANING),
    SPELL("听音拼写", R.drawable.skill_keys, "按音节慢慢拼，最后对照字母。", "先念词，让孩子分音节拼出，再请孩子自己找不同。", WordRules.DIM_SPELL),
    WRITE("纸笔拼写", R.drawable.skill_pencil, "把易错的词写在纸上，再检查词尾。", "只报读音，等孩子写完再核对，先请孩子圈出不同的字母。", PAPER),
    RECALL("隔天记忆", R.drawable.skill_day, "隔一天，合上词表再听写这些词。", "换一天再报同一组词，看看不看词表还能写对哪些。")
}

data class Count(val good: Int = 0, val total: Int = 0, val days: Int = 0) {
    val ratio get() = if (total > 0) good.toFloat() / total else null
    val text get() = if (total > 0) "$good/$total" else "暂无记录"
}
data class Axis(val skill: Skill, val now: Count, val before: Count) {
    val delta = if (minOf(now.days,before.days) < 2 || minOf(now.total,before.total) < 3) null
        else ((now.ratio!! - before.ratio!!) * 100).roundToInt()
    val trend = when {
        delta == null -> "记录不足"
        delta >= 5 -> "进步"
        delta > -5 -> "基本稳定"
        now.total - now.good < 2 -> "再观察"
        else -> "下降"
    }
}

data class GrowthReport(
    val range: Window, val previous: Window, val axes: List<Axis>,
    val answers: List<Evidence>, val results: List<WordResult>, val names: Map<String,String>,
    val recovered: String?, val focus: Skill, val topic: String?
) {
    val hasData get() = answers.isNotEmpty() || results.isNotEmpty()
    val praise: String get() {
        recovered?.let { return "上次卡住的「$it」，这次你独立做对了！" }
        val up = axes.filter { it.trend == "进步" }.maxByOrNull { it.delta!! }
        if (up != null) return "${up.skill.label}比上期更准了，这次做对了 ${up.now.good} 项。"
        val done = axes.firstOrNull { it.now.good > 0 }
        if (done != null) return "这次在「${done.skill.label}」里，你做对了 ${done.now.good} 项。"
        return if (hasData) "已经有练习记录了，我们从一小步开始。" else "练过再来看，图上会留下你的足迹。"
    }
}

class History(val evidence: List<Evidence>, val words: List<WordResult>, val names: Map<String,String>) {
    fun report(cycle: Cycle, today: LocalDate, back: Int = 0): GrowthReport {
        val range = cycle.window(today,back)
        val previous = cycle.window(today,back+1)
        val attempts = evidence.filter { it.kind == K_QUIZ && localDay(it.ts) in range }
        val results = words.filter { localDay(it.ts) in range }
        val seen = mutableMapOf<Long,LocalDate>()
        val samples = Skill.entries.associateWith { mutableListOf<Pair<LocalDate, Boolean>>() }
        val last = mutableMapOf<String,Boolean>()
        var recovered: String? = null
        for (a in evidence) {
            if (a.kind != K_QUIZ || a.hintTier != MasteryEngine.INDEP || a.aiVerdict == null) continue
            val date = localDay(a.ts)
            if (date > range.end) continue
            val ok = a.aiVerdict >= .5f
            if (date in range && ok && last[a.nodeId] == false) recovered = a.nodeId
            if (!ok && recovered == a.nodeId) recovered = null
            last[a.nodeId] = ok
            samples.getValue(Skill.SOLVE).add(date to ok)
        }
        for (w in words) {
            val date = localDay(w.ts)
            val skill = Skill.entries.find { it.mode == w.mode } ?: continue
            samples.getValue(skill).add(date to w.correct)
            if (w.mode == PAPER) {
                val prior = seen.put(w.wordId,date)
                if (prior != null && prior < date) samples.getValue(Skill.RECALL).add(date to w.correct)
            }
        }
        fun count(s: Skill, span: Window): Count {
            val rows = samples.getValue(s).filter { it.first in span }
            return Count(rows.count { it.second },rows.size,rows.map { it.first }.distinct().size)
        }
        val axes = Skill.entries.map { Axis(it,count(it,range),count(it,previous)) }
        val topic = attempts.asReversed().distinctBy { it.nodeId }.firstOrNull {
            (it.aiVerdict ?: 0f) < .5f || (it.selfReport ?: 1f) < 1f || it.hintTier == MasteryEngine.SOLUTION
        }?.nodeId
        val focus = if (topic != null) Skill.SOLVE else axes.firstOrNull { it.trend == "下降" }?.skill
            ?: axes.filter { it.now.total > it.now.good }.minByOrNull { it.now.ratio!! }?.skill
            ?: if (results.any { it.mode == PAPER }) Skill.RECALL else Skill.SOLVE
        return GrowthReport(range,previous,axes,attempts,results,names,names[recovered],focus,names[topic])
    }
}

suspend fun history() = withContext(Dispatchers.Default) {
    History(App.dao.allEvidence(),App.dao.wordResults(),App.dao.nodes().associate { it.id to it.name })
}

fun dueWords(results: List<WordResult>): Set<Long> {
    val due = linkedMapOf<Long,LocalDate?>()
    for (r in results) {
        if (r.mode != PAPER) continue
        val date = localDay(r.ts)
        if (!r.correct) due[r.wordId] = null
        else if (r.wordId in due) {
            if (due[r.wordId] == null) due[r.wordId] = date
            else if (due[r.wordId] != date) due.remove(r.wordId)
        }
    }
    return due.keys
}
