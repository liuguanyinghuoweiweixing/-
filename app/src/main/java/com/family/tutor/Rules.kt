package com.family.tutor

import kotlinx.serialization.json.Json
import kotlinx.serialization.encodeToString
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.random.Random

const val DAY_MS = 86_400_000L
const val K_QUIZ = "quiz"
const val K_SEED_GAP = "seed_gap"
const val K_MIGRATION = "migration"

val GRADES = listOf("七上", "七下", "八上", "八下", "九上", "九下", "高一上", "高一下", "高二上", "高二下", "高三上", "高三下")
fun gradeIndex(g: String): Int = GRADES.indexOf(g).let { if (it < 0) 99 else it }

val appJson = Json { ignoreUnknownKeys = true; isLenient = true; encodeDefaults = true }

fun parseIds(s: String?): List<String> =
    runCatching { appJson.decodeFromString<List<String>>(s ?: "[]") }.getOrDefault(emptyList())

fun idsJson(list: List<String>): String = appJson.encodeToString(list)

/** 掌握度引擎（需求 3.1 V1.1）。纯 Kotlin，可单测。 */
object MasteryEngine {
    const val INDEP = "indep"
    const val HINTED = "hinted"
    const val SOLUTION = "solution"

    fun starFactor(d0: Int): Float = when (d0) {
        1 -> 0.85f; 2 -> 0.92f; 3 -> 1.0f; 4 -> 1.08f; 5 -> 1.15f; else -> 1.0f
    }

    fun alpha(nQuiz: Int): Float = (0.35f / (1f + 0.5f * nQuiz)).coerceIn(0.1f, 0.35f)

    fun hintCost(tier: String): Float = when (tier) {
        INDEP -> 1.0f; HINTED -> 0.7f; SOLUTION -> 0.4f; else -> 1.0f
    }

    fun evidenceScore(aiVerdict: Boolean, selfReport: Float, hintTier: String, d0: Int): Float {
        val b = 0.7f * (if (aiVerdict) 1f else 0f) + 0.3f * selfReport
        return min(1f, b * hintCost(hintTier) * starFactor(d0))
    }

    /** 一次真实作答（普通或复习）对状态的影响。 */
    fun applyQuiz(
        state: MasteryState,
        ts: Long,
        aiVerdict: Boolean,
        selfReport: Float,
        hintTier: String,
        d0: Int,
        isReview: Boolean
    ): MasteryState {
        var s = state
        if (isReview && !aiVerdict) {
            // 复习失败：M×0.65，不叠加其他扣分
            s = s.copy(
                m = max(0f, s.m * 0.65f),
                gradStreak = 0,
                gradFirstIndepTs = null,
                graduatedAt = null
            )
        } else {
            val e = evidenceScore(aiVerdict, selfReport, hintTier, d0)
            val a = alpha(s.nQuiz)
            var m = s.m + a * (e - s.m)
            if (hintTier == INDEP && aiVerdict) {
                val first = s.gradFirstIndepTs
                val streak = s.gradStreak + 1
                val startTs = if (s.gradStreak == 0 || first == null) ts else first
                val span = ((ts - startTs) / DAY_MS).toInt()
                m = m
                s = s.copy(
                    m = m,
                    gradStreak = streak,
                    gradFirstIndepTs = startTs,
                    gradSpanDays = span,
                    graduatedAt = if (streak >= 3 && span >= 14) ts else s.graduatedAt
                )
            } else {
                s = s.copy(m = m, gradStreak = 0, gradFirstIndepTs = null)
            }
        }
        // 计数与封顶
        val n = s.nQuiz + 1
        var gapOpen = s.seedGapOpen
        val realSinceGap = n - s.seedGapBaseQuizCount
        if (gapOpen && (realSinceGap >= 2 || ts - (s.seedGapTs ?: ts) >= 28 * DAY_MS)) gapOpen = false
        var mOut = s.m
        if (gapOpen) mOut = min(mOut, 0.5f)
        return s.copy(
            m = mOut,
            nQuiz = n,
            seedGapOpen = gapOpen,
            lastHintTier = hintTier,
            lastQuizTs = ts
        )
    }

    /** 初始缺口：立即封顶，并从此刻开始累计两条真实作答。 */
    fun applySeedGap(state: MasteryState, ts: Long): MasteryState =
        state.copy(
            m = min(state.m, 0.5f), seedGapOpen = true, seedGapTs = ts,
            seedGapBaseQuizCount = state.nQuiz
        )

    /** 由证据流水全量重放（用于迁移后与对账）。 */
    fun replay(nodeId: String, evidences: List<Evidence>, asOf: Long? = null): MasteryState {
        var st = MasteryState(nodeId = nodeId)
        for (e in evidences.filter { it.nodeId == nodeId }.sortedWith(compareBy<Evidence> { it.ts }.thenBy { it.id })) {
            when (e.kind) {
                K_SEED_GAP -> st = applySeedGap(st, e.ts)
                K_QUIZ, K_MIGRATION -> {
                    val verdict = (e.aiVerdict ?: 0f) >= 0.5f
                    val review = e.source == "review"
                    st = applyQuiz(
                        st, e.ts, verdict, e.selfReport ?: 0f, e.hintTier ?: INDEP,
                        (e.d0 ?: 3f).roundToInt(), review
                    )
                    st = if (review) {
                        if (verdict) IntervalScheduler.scheduleOnSuccess(st, e.ts) else IntervalScheduler.scheduleOnFail(st, e.ts)
                    } else if (st.dueDate == null) {
                        st.copy(
                            dueDate = e.ts + 2 * DAY_MS,
                            fsrsS = if (st.fsrsS <= 0f) 1f else st.fsrsS,
                            fsrsIntervalDays = if (st.fsrsIntervalDays <= 0f) 2f else st.fsrsIntervalDays
                        )
                    } else st
                }
            }
        }
        if (asOf != null && st.seedGapOpen && asOf - (st.seedGapTs ?: asOf) >= 28 * DAY_MS) {
            st = st.copy(seedGapOpen = false)
        }
        return st
    }
}

/** MVP 自定义复习间隔启发式；字段沿用旧 schema 名称，算法本身不是标准 FSRS。 */
object IntervalScheduler {
    fun scheduleOnSuccess(state: MasteryState, now: Long): MasteryState {
        val interval = if (state.fsrsS <= 0f) 1f else min(180f, state.fsrsS * 2.1f)
        return state.copy(
            fsrsS = interval,
            fsrsD = max(3f, state.fsrsD - 0.2f),
            fsrsIntervalDays = interval,
            dueDate = now + (interval * DAY_MS).toLong(),
            lastReviewAt = now
        )
    }

    fun scheduleOnFail(state: MasteryState, now: Long): MasteryState {
        val interval = max(0.5f, state.fsrsS * 0.3f)
        return state.copy(
            fsrsS = interval,
            fsrsD = min(9f, state.fsrsD + 0.6f),
            fsrsIntervalDays = interval,
            dueDate = now + DAY_MS,
            lastReviewAt = now
        )
    }
}

/** 英语单词规则：L0–L3 档位 + 三个子项（认义 / 听辨 / 拼写）。 */
object WordRules {
    const val DIM_MEANING = "meaning"
    const val DIM_LISTEN = "listen"
    const val DIM_SPELL = "spell"

    fun norm(s: String): String = s.trim().lowercase().replace('’', '\'')

    fun applyAnswer(state: WordDimState, correct: Boolean, now: Long, replays: Int): WordDimState {
        // 重听只计次数，不降低本次作答证据。
        val tier = MasteryEngine.INDEP
        val self = if (correct) 1f else 0f
        val e = MasteryEngine.evidenceScore(correct, self, tier, d0 = 2)
        val a = MasteryEngine.alpha(state.n)
        var m = state.m + a * (e - state.m)
        var streak = state.gradStreak
        var firstTs = state.gradFirstTs
        var span = state.gradSpanDays
        var graduated = state.graduatedAt
        if (correct && replays == 0) {
            if (streak == 0 || firstTs == null) firstTs = now
            streak += 1
            span = ((now - (firstTs ?: now)) / DAY_MS).toInt()
            if (streak >= 3 && span >= 14) graduated = now
        } else if (!correct) {
            streak = 0; firstTs = null; graduated = null
        }
        val oldS = state.fsrsS
        val interval = if (correct) (if (oldS <= 0f) 1f else min(180f, oldS * 2.1f)) else max(0.5f, oldS * 0.3f)
        val dNew = if (correct) max(3f, state.fsrsD - 0.2f) else min(9f, state.fsrsD + 0.6f)
        return state.copy(
            m = m, n = state.n + 1, replays = state.replays + replays,
            gradStreak = streak, gradSpanDays = span, gradFirstTs = firstTs, graduatedAt = graduated,
            fsrsS = interval, fsrsD = dNew,
            dueDate = now + ((if (correct) interval else 1f) * DAY_MS).toLong()
        )
    }

    fun levelOf(meaning: Float, listen: Float, spell: Float): Int {
        val m = meaning >= 0.5f
        val l = listen >= 0.5f
        val s = spell >= 0.5f
        return when {
            !m -> 0
            !l -> 1
            !s -> 2
            else -> 3
        }
    }

    /** 当前维度到期的词优先；不足时按最近到期时间补齐，保证一次最多十题。 */
    fun selectWords(
        words: List<VocabWord>, dims: List<WordDimState>, dim: String,
        now: Long, limit: Int = 10
    ): List<VocabWord> {
        if (limit <= 0) return emptyList()
        val byWord = dims.filter { it.dim == dim }.associateBy { it.wordId }
        val due = words.filter { (byWord[it.id]?.dueDate ?: 0L) <= now }.sortedBy { it.id }
        val future = words.filter { (byWord[it.id]?.dueDate ?: 0L) > now }
            .sortedWith(compareBy<VocabWord>({ byWord[it.id]?.dueDate ?: Long.MAX_VALUE }, { it.id }))
        return (due + future).take(limit)
    }
}

/** 周场组卷：题位上限、60/40 分配、每节点 1~2 题、交错。 */
object SessionBuilder {
    const val MAX_WEEK = 12
    const val DUE_RATIO = 0.6f

    fun questionsForNode(
        nodeId: String,
        state: MasteryState?,
        lastWasFail: Boolean,
        questions: List<Question>
    ): List<Question> {
        val all = questions.filter { parseIds(it.nodeIds).contains(nodeId) }
        val orig = all.filter { it.source != "variant" }.maxByOrNull { it.createdAt }
        val variants = if (lastWasFail) {
            all.filter { it.source == "variant" }.sortedByDescending { it.createdAt }
        } else {
            all.filter { it.source == "variant" }.sortedBy { it.createdAt }
        }
        val out = ArrayList<Question>()
        orig?.let { out.add(it) }
        out.addAll(variants.take(2))
        if (out.isEmpty()) all.maxByOrNull { it.createdAt }?.let { out.add(it) }
        return out
    }

    fun buildWeeklySession(
        now: Long,
        masteries: List<MasteryState>,
        questions: List<Question>,
        evidences: List<Evidence>
    ): List<Long> {
        val dueSeats = (MAX_WEEK * DUE_RATIO).roundToInt()          // 12*0.6 = 7
        val freshSeats = MAX_WEEK - dueSeats                         // 5
        val lastEvByNode = evidences.filter { it.kind == K_QUIZ }.groupBy { it.nodeId }
            .mapValues { it.value.maxByOrNull { e -> e.ts } }

        val due = masteries.filter {
            it.nQuiz > 0 && it.graduatedAt == null && (it.dueDate ?: 0L) <= now
        }.sortedWith(compareBy({ it.dueDate ?: 0L }, { it.m }))

        val dueIds = due.map { it.nodeId }.toSet()
        val weekStart = now - 7 * DAY_MS
        val fresh = masteries.filter {
            it.nodeId !in dueIds && evidences.any { e -> e.kind == K_QUIZ && e.nodeId == it.nodeId && e.ts >= weekStart && e.ts <= now }
        }.sortedBy { it.m }

        val picked = LinkedHashSet<Long>()
        val ordered = ArrayList<Pair<MasteryState, Question>>()

        fun take(cands: List<MasteryState>, seats: Int) {
            var used = 0
            for (n in cands) {
                if (used >= seats) break
                val lastFail = lastEvByNode[n.nodeId]?.let {
                    it.reviewFail || it.hintTier == MasteryEngine.SOLUTION
                } ?: false
                for (q in questionsForNode(n.nodeId, n, lastFail, questions)) {
                    if (used >= seats) break
                    if (picked.add(q.id)) {
                        ordered.add(n to q); used++
                    }
                }
            }
        }

        take(due, dueSeats)
        take(fresh, freshSeats)
        // 递补：某类不足用另一类剩余候选补满
        if (picked.size < MAX_WEEK) take(due + fresh, MAX_WEEK - picked.size)

        val shuffled = ordered.shuffled(Random(now.toInt()))
        // 同节点题不相邻
        val out = ArrayList<Pair<MasteryState, Question>>(shuffled)
        for (i in 1 until out.size) {
            if (out[i].first.nodeId == out[i - 1].first.nodeId) {
                for (j in i + 1 until out.size) {
                    if (out[j].first.nodeId != out[i - 1].first.nodeId) {
                        val t = out[i]; out[i] = out[j]; out[j] = t; break
                    }
                }
            }
        }
        return out.map { it.second.id }
    }
}

/** 首版变式：仅 6 个代数节点，参数化模板（可机器验算）。 */
object VariantTemplates {
    val enabledNodeIds = setOf(
        "M-7A-010",  // 有理数加减混合运算
        "M-7A-014",  // 去括号（括号前是负号）
        "M-7A-020",  // 合并同类项
        "M-7B-008",  // 解一元一次方程
        "M-8A-002",  // 平方差公式
        "M-9A-005"   // 直接开平方法
    )

    fun generate(nodeId: String, now: Long, rnd: Random = Random(now)): Question? {
        val stem: String
        val answer: Int
        val d0: Int
        when (nodeId) {
            "M-7A-010" -> {
                val a = rnd.nextInt(3, 20); val b = rnd.nextInt(2, 15); val c = rnd.nextInt(2, 12)
                stem = "计算：(-$a) + $b - (-$c) 的值。"
                answer = -a + b + c; d0 = 2
            }
            "M-7A-014" -> {
                val a = rnd.nextInt(5, 20); val b = rnd.nextInt(2, 10); val c = rnd.nextInt(1, 9)
                stem = "计算：$a - ($b - $c) 的值。"
                answer = a - (b - c); d0 = 2
            }
            "M-7A-020" -> {
                val a = rnd.nextInt(2, 8); val b = rnd.nextInt(2, 8); val c = rnd.nextInt(1, 6)
                stem = "化简 ${a}x + ${b}x - ${c}x 的结果中，x 的系数是多少？"
                answer = a + b - c; d0 = 1
            }
            "M-7B-008" -> {
                val x = rnd.nextInt(1, 10); val a = rnd.nextInt(2, 7); val b = rnd.nextInt(1, 15)
                stem = "解方程：${a}x + $b = ${a * x + b}，则 x = ？"
                answer = x; d0 = 3
            }
            "M-8A-002" -> {
                val a = rnd.nextInt(2, 10)
                stem = "计算：(x + $a)(x - $a) 展开后的常数项是多少？"
                answer = -a * a; d0 = 3
            }
            "M-9A-005" -> {
                val a = rnd.nextInt(2, 13)
                stem = "方程 x² = ${a * a} 的正数解是多少？"
                answer = a; d0 = 2
            }
            else -> return null
        }
        return Question(
            subject = "math",
            stemText = stem,
            answerText = answer.toString(),
            type = "fill",
            difficultyD0 = d0,
            nodeIds = idsJson(listOf(nodeId)),
            source = "variant",
            qcStatus = "passed",
            templateId = "T-$nodeId",
            createdAt = now
        )
    }
}

/** 答案归一化比对（数值容差 / 选项字母 / 文本）。 */
object AnswerGrader {
    fun gradeFill(input: String, answer: String): Boolean {
        val a = input.trim()
        val b = answer.trim()
        if (a.isEmpty()) return false
        val na = a.toDoubleOrNull(); val nb = b.toDoubleOrNull()
        if (na != null && nb != null) return kotlin.math.abs(na - nb) <= 1e-6
        return a.equals(b, ignoreCase = true)
    }
}

fun allowedMethods(scopes: List<MethodScope>, unlocks: List<MethodUnlock>, grade: String): Set<String> {
    val out = HashSet<String>()
    for (s in scopes) if (gradeIndex(s.gradeBand) <= gradeIndex(grade)) out.add(s.method)
    for (u in unlocks) if (u.state != "locked") out.add(u.method)
    return out
}
