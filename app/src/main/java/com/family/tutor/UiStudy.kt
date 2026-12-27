package com.family.tutor

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
fun MistakeBookScreen(nav: Nav) {
    var questions by remember { mutableStateOf(listOf<Question>()) }
    var nodeNames by remember { mutableStateOf(mapOf<String, String>()) }
    var mastery by remember { mutableStateOf(mapOf<String, MasteryState>()) }
    var openId by remember { mutableStateOf<Long?>(null) }
    var visibleCount by remember { mutableIntStateOf(40) }

    LaunchedEffect(Unit) {
        questions = App.dao.allQuestions()
        nodeNames = App.dao.nodes().associate { it.id to it.name }
        mastery = App.dao.allMastery().associateBy { it.nodeId }
    }

    Page("错题集", nav) {
        Text("拍过的题都会入库（含做对的）。这里显示的是孩子的过程状态，不是分数。", fontSize = 12.sp, color = CMuted)
        Spacer(Modifier.height(8.dp))
        if (questions.isEmpty()) {
            Card2 { Text("还没有题目。去首页拍一道吧。", fontSize = 14.sp, color = CMuted) }
        }
        for (q in questions.take(visibleCount)) {
            val nodes = parseIds(q.nodeIds)
            val primary = nodes.firstOrNull().orEmpty()
            val st = mastery[primary]
            val label = when {
                st == null || st.nQuiz == 0 -> "未测"
                st.graduatedAt != null -> "已掌握"
                st.gradStreak > 0 -> "连续独立做对 ${st.gradStreak} 次"
                else -> "待攻克"
            }
            Card2(Modifier.padding(bottom = 8.dp)) {
                Text(
                    q.stemText.ifBlank { "（拍照题，点开看详情）" }.let { if (it.length > 70) it.take(70) + "…" else it },
                    fontSize = 14.sp, color = CInk, fontWeight = FontWeight.Medium
                )
                Text(
                    "${if (q.subject == "math") "数学" else "英语"} · 难度 ${"★".repeat(q.difficultyD0)} · ${nodes.joinToString("、") { nodeNames[it] ?: it }} · 状态：$label" + if (st?.seedGapOpen == true) " · 含初始缺口" else "",
                    fontSize = 12.sp, color = CMuted, modifier = Modifier.padding(top = 4.dp)
                )
                Row(Modifier.padding(top = 4.dp)) {
                    TextButton(onClick = { openId = if (openId == q.id) null else q.id }) {
                        Text(if (openId == q.id) "收起" else "查看", fontSize = 13.sp)
                    }
                }
                if (openId == q.id) {
                    if (q.answerText.isNotBlank()) Text("参考答案：${q.answerText}", fontSize = 13.sp, color = CInk)
                    Text("来源：${q.source} · 时间：${fmtTime(q.createdAt)}", fontSize = 12.sp, color = CMuted)
                    q.imagePath?.let {
                        Thumb(it, Modifier.padding(top = 6.dp))
                        Text("照片保存在本机：${it.substringAfterLast('/')}", fontSize = 12.sp, color = CMuted)
                    }
                }
            }
        }
        if (questions.size > visibleCount) {
            OutlinedButton(onClick = { visibleCount += 40 }, modifier = Modifier.fillMaxWidth()) {
                Text("继续显示（${minOf(40, questions.size - visibleCount)} 条；共 ${questions.size} 条）")
            }
        }
    }
}

@Composable
fun ReviewScreen(nav: Nav) {
    val scope = rememberCoroutineScope()
    val weeklyKey = remember { Repo.currentWeeklyKey() }
    var phase by remember { mutableStateOf("loading") }
    var err by remember { mutableStateOf("") }
    var qids by remember { mutableStateOf(listOf<Long>()) }
    var idx by remember { mutableStateOf(0) }
    var current by remember { mutableStateOf<Question?>(null) }
    var input by remember { mutableStateOf("") }
    var feedback by remember { mutableStateOf("") }
    var showAnswer by remember { mutableStateOf(false) }
    var doneCount by remember { mutableStateOf(0) }
    var correctCount by remember { mutableStateOf(0) }
    var busy by remember { mutableStateOf(false) }

    suspend fun loadCurrent() {
        val qid = qids.getOrNull(idx) ?: return
        current = App.dao.question(qid)
        input = ""; showAnswer = false
    }

    suspend fun record(success: Boolean) {
        if (busy || phase!="running") return
        val q = current ?: return
        val node = parseIds(q.nodeIds).firstOrNull() ?: return
        busy = true
        try {
            Repo.saveQuizEvidence(
                nodeId = node, questionId = q.id, attemptId = null,
                aiVerdict = success, selfReport = if (success) 1f else 0f,
                hintTier = MasteryEngine.INDEP, d0 = q.difficultyD0,
                isReview = true, reviewFail = !success, weeklyKey = weeklyKey
            )
            doneCount += 1
            if (success) correctCount += 1
            val topic = App.dao.node(node)?.name ?: "这道题"
            feedback = if (success) "你独立完成了「$topic」！试着讲一下关键步骤。"
                else "「$topic」还差一步。先对照题目检查条件，再自己做一次。"
            if (idx == qids.lastIndex) Repo.consumeWeekly(weeklyKey)
            phase = "feedback"
        } catch (e: Exception) {
            err = e.message ?: "保存失败"
        } finally { busy = false }
    }

    LaunchedEffect(Unit) {
        try {
            qids = Repo.buildWeekly()
            if (qids.isEmpty()) { phase = "empty" } else { phase = "running"; loadCurrent() }
        } catch (e: Exception) {
            err = e.message ?: "组卷失败"; phase = "empty"
        }
    }

    Page("本周复习", nav) {
        when (phase) {
            "loading" -> CircularProgressIndicator(Modifier.size(26.dp))
            "empty" -> Card2 {
                Text(if (err.isNotBlank()) err else "本周没有要复习的内容。到期项与新学的内容会在周末组成一场周场。", fontSize = 14.sp, color = CInk)
                Spacer(Modifier.height(8.dp))
                Btn("返回", primary = false) { nav.pop() }
            }
            "feedback" -> Card2 {
                Text(feedback, color=CPrimary,fontWeight=FontWeight.Bold)
                current?.answerText?.takeIf { it.isNotBlank() }?.let { Text("参考答案：$it") }
                Btn(if (idx == qids.lastIndex) "本轮收获" else "下一题",enabled=!busy) {
                    if (idx == qids.lastIndex) phase="finished" else scope.launch {
                        busy=true
                        try { idx++; loadCurrent(); feedback=""; phase="running" } finally { busy=false }
                    }
                }
            }
            "finished" -> Card2 {
                Text("这场复习完成了", fontWeight = FontWeight.Bold, color = CPrimary, fontSize = 17.sp)
                Text("共 ${doneCount} 题 · 独立做对 ${correctCount} 题", fontSize = 14.sp, color = CInk, modifier = Modifier.padding(top = 6.dp))
                Text("下一步：去我的成长，看看这周的变化。", fontSize = 12.sp, color = CMuted, modifier = Modifier.padding(top = 4.dp))
                Spacer(Modifier.height(10.dp))
                Btn("查看成长") { nav.push("growth") }
                Btn("返回首页", false) { nav.home() }
            }
            else -> {
                val q = current
                if (q == null) {
                    CircularProgressIndicator(Modifier.size(24.dp))
                } else {
                    Text("第 ${idx + 1} / ${qids.size} 题 · 闭卷·尽量不看笔记" + (if (q.source == "variant") " · 变式题" else " · 原题回炉"),
                        fontSize = 13.sp, color = CMuted)
                    Spacer(Modifier.height(8.dp))
                    Card2 {
                        Text(q.stemText.ifBlank { "（原题：请对照照片/纸质题闭卷重做）" }, fontSize = 16.sp, color = CInk, lineHeight = 24.sp)
                        Text("难度 ${"★".repeat(q.difficultyD0)}", fontSize = 12.sp, color = CMuted, modifier = Modifier.padding(top = 6.dp))
                    }
                    if (feedback.isNotBlank()) Text(feedback, color = CInk, fontSize = 13.sp, modifier = Modifier.padding(top = 6.dp))
                    Spacer(Modifier.height(10.dp))
                    if (q.source == "variant" && q.answerText.isNotBlank()) {
                        Card2 {
                            Text("在下面填出答案（只填数值）", fontWeight = FontWeight.Bold, color = CPrimary)
                            OutlinedTextField(
                                value = input, onValueChange = { input = it },
                                label = { Text("答案") }, singleLine = true,
                                modifier = Modifier.fillMaxWidth().padding(top = 4.dp)
                            )
                            Spacer(Modifier.height(8.dp))
                            Btn("提交", enabled = input.isNotBlank() && !busy) {
                                scope.launch { record(AnswerGrader.gradeFill(input, q.answerText)) }
                            }
                        }
                    } else {
                        Card2 {
                            Text("闭卷重做后自评（复习时只给 1 轮提示；这里用自评记证据）", fontSize = 13.sp, color = CMuted)
                            if (showAnswer && q.answerText.isNotBlank()) {
                                Text("参考答案：${q.answerText}", fontSize = 14.sp, color = CInk, modifier = Modifier.padding(top = 6.dp))
                            }
                            Spacer(Modifier.height(8.dp))
                            Btn("我独立做对了", enabled = !busy) { scope.launch { record(true) } }
                            Spacer(Modifier.height(6.dp))
                            Btn("我做错了 / 用了解析", primary = false, enabled = !busy) { scope.launch { record(false) } }
                            Spacer(Modifier.height(6.dp))
                            TextButton(onClick = { showAnswer = !showAnswer }) { Text(if (showAnswer) "隐藏参考答案" else "做完后查看参考答案", fontSize = 13.sp) }
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Text("说明：复习包优先出到期知识点的原题或变式题；复习失败会按规则缩短间隔并扣减掌握度。", fontSize = 12.sp, color = CMuted)
                }
            }
        }
    }
}

@Composable
fun ParentScreen(nav: Nav) {
    val scope = rememberCoroutineScope()
    var pinHash by remember { mutableStateOf("") }
    var unlocked by remember { mutableStateOf(false) }
    var pin1 by remember { mutableStateOf("") }
    var pin2 by remember { mutableStateOf("") }
    var err by remember { mutableStateOf("") }
    var failures by remember { mutableIntStateOf(0) }
    var lockedUntil by remember { mutableLongStateOf(0L) }
    var verifying by remember { mutableStateOf(false) }
    var ready by remember { mutableStateOf(false) }
    var cycle by remember { mutableStateOf(Cycle.WEEK) }
    var back by remember { mutableIntStateOf(0) }
    var details by remember { mutableStateOf(false) }
    var summary by remember { mutableStateOf<GrowthReport?>(null) }
    var unread by remember { mutableStateOf(emptyList<Cycle>()) }
    val days = if (cycle == Cycle.WEEK) 7 else 30
    var data by remember { mutableStateOf<ReportData?>(null) }
    var evList by remember { mutableStateOf(listOf<Evidence>()) }
    var shown by remember { mutableIntStateOf(25) }

    var nodeNames by remember { mutableStateOf(mapOf<String, String>()) }
    var comment by remember { mutableStateOf("") }
    var loadingReport by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        pinHash = Prefs.parentPinHash()
        failures = App.dao.setting("parent_pin_failures")?.toIntOrNull() ?: 0
        lockedUntil = App.dao.setting("parent_pin_locked_until")?.toLongOrNull() ?: 0L
        ready=true
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP) {
                unlocked = false
                pin1 = ""; pin2 = ""
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    suspend fun verifyParentPin() {
        val now = System.currentTimeMillis()
        if (now < lockedUntil) {
            err = "尝试次数过多，请 ${((lockedUntil - now + 999) / 1000)} 秒后再试"
            return
        }
        verifying = true
        try {
            val valid = withContext(Dispatchers.Default) { ParentPinHasher.verify(pin1, pinHash) }
            if (valid) {
                if (ParentPinHasher.needsUpgrade(pinHash)) {
                    pinHash = withContext(Dispatchers.Default) { ParentPinHasher.hash(pin1) }
                    Prefs.set("parent_pin", pinHash)
                }
                failures = 0; lockedUntil = 0L
                Prefs.set("parent_pin_failures", "0")
                Prefs.set("parent_pin_locked_until", "0")
                unlocked = lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED); err = ""; pin1 = ""
            } else {
                failures += 1
                if (failures >= 5) {
                    lockedUntil = now + 60_000L
                    failures = 0
                    Prefs.set("parent_pin_failures", "0")
                    Prefs.set("parent_pin_locked_until", lockedUntil.toString())
                    err = "PIN 不正确，已暂停 60 秒"
                } else {
                    Prefs.set("parent_pin_failures", failures.toString())
                    err = "PIN 不正确（还可尝试 ${5 - failures} 次）"
                }
            }
        } finally { verifying = false }
    }

    LaunchedEffect(unlocked, cycle, back) {
        if (!unlocked) { summary=null; comment=""; return@LaunchedEffect }
        details=false; shown=25; loadingReport=true; comment=""; data=null
        try {
            val h=history()
            val today=LocalDate.now()
            val current=withContext(Dispatchers.Default) { h.report(cycle,today,back) }
            summary=current
            if (back==1) Prefs.set("read_$cycle",current.range.end.toString())
            unread=Cycle.entries.filter { c ->
                val last=h.report(c,today,1)
                last.hasData && App.dao.setting("read_$c") != last.range.end.toString()
            }
            val zone=ZoneId.systemDefault()
            val since=current.range.start.atStartOfDay(zone).toInstant().toEpochMilli()
            val until=current.range.end.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()-1
            val nodes=App.dao.nodes().associateBy { it.id }
            data=withContext(Dispatchers.Default) {
                ReportCalculator.calculate(days,until,nodes,h.evidence,since)
            }
            evList=h.evidence.filter { it.ts in since..until }.asReversed()
            nodeNames=h.names
        } finally { loadingReport=false }
    }

    Page("家长模式", nav) {
        if (!ready) { CircularProgressIndicator(); return@Page }
        if (!unlocked) {
            Card2 {
                Text("家长验证", fontWeight = FontWeight.Bold, color = CPrimary, fontSize = 16.sp)
                Text("孩子看不到这个页面里的分数。请设置 / 输入家长 PIN。", fontSize = 12.sp, color = CMuted, modifier = Modifier.padding(top = 4.dp))
                if (pinHash.isBlank()) {
                    Text("首次使用：设置 4~6 位数字 PIN", fontSize = 13.sp, color = CInk, modifier = Modifier.padding(top = 8.dp))
                    OutlinedTextField(value = pin1, onValueChange = { pin1 = it.filter { c -> c.isDigit() }.take(6) }, label = { Text("设置 PIN") }, singleLine = true, visualTransformation = PasswordVisualTransformation(), modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = pin2, onValueChange = { pin2 = it.filter { c -> c.isDigit() }.take(6) }, label = { Text("再输一次") }, singleLine = true, visualTransformation = PasswordVisualTransformation(), modifier = Modifier.fillMaxWidth().padding(top = 4.dp))
                    Spacer(Modifier.height(8.dp))
                    Btn(if (verifying) "正在保存…" else "保存并进入", enabled = !verifying) {
                        if (pin1.length in 4..6 && pin1 == pin2) {
                            scope.launch {
                                verifying = true
                                try {
                                    pinHash = withContext(Dispatchers.Default) { ParentPinHasher.hash(pin1) }
                                    Prefs.set("parent_pin", pinHash)
                                    unlocked = lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED); err = ""; pin1 = ""; pin2 = ""
                                } catch (e: Exception) { err = e.message ?: "PIN 保存失败" }
                                finally { verifying = false }
                            }
                        } else err = "两次输入不一致，或长度不在 4~6 位"
                    }
                } else {
                    OutlinedTextField(value = pin1, onValueChange = { pin1 = it.filter { c -> c.isDigit() }.take(6) }, label = { Text("输入家长 PIN") }, singleLine = true, visualTransformation = PasswordVisualTransformation(), modifier = Modifier.fillMaxWidth().padding(top = 8.dp))
                    Spacer(Modifier.height(8.dp))
                    Btn(if (verifying) "正在验证…" else "进入家长模式", enabled = !verifying) { scope.launch { verifyParentPin() } }
                }
                if (err.isNotBlank()) Text(err, color = CWarn, fontSize = 13.sp, modifier = Modifier.padding(top = 6.dp))
            }
        } else {
            Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                Cycle.entries.forEach { c ->
                    Btn(c.title,primary=c==cycle,modifier=Modifier.weight(1f)) { cycle=c;back=0 }
                }
            }
            Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween) {
                TextButton(onClick={back=1-back}) {
                    Text(if(back==1) "回到本期" else if(cycle==Cycle.WEEK) "查看上周" else "查看上月")
                }
                TextButton(onClick={unlocked=false}) { Text("锁定") }
            }
            unread.forEach { c ->
                Btn("有新${c.title} · 查看上一期",false) { cycle=c;back=1 }
            }
            ReportAlerts()
            ParentPending()
            val d = data
            if (loadingReport || d == null) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                    Text("正在生成本地报告…", modifier = Modifier.padding(start = 8.dp), fontSize = 13.sp, color = CMuted)
                }
            } else {
                summary?.let { FamilyReport(it) }
                Btn(if(details) "收起明细" else "查看知识点与答题明细",false) { details=!details }
                if (!details) return@Page
                Card2 {
                    Text("掌握度（0～100，仅供家长；档位：<40 薄弱 / 40–69 中等 / ≥70 熟练）", fontWeight = FontWeight.Bold, color = CPrimary, fontSize = 14.sp)
                    if (d.rows.isEmpty()) Text("暂无数据", fontSize = 13.sp, color = CMuted, modifier = Modifier.padding(top = 4.dp))
                    for (r in d.rows) {
                        val band = when { r.m < 0.4f -> "薄弱"; r.m < 0.7f -> "中等"; else -> "熟练" }
                        val arrow = when { r.m > r.prev + 0.01f -> "↑"; r.m < r.prev - 0.01f -> "↓"; else -> "→" }
                        Text("${if (r.subject == "math") "[数]" else "[英]"} ${r.name}：${(r.m * 100).toInt()}（$band）$arrow" + (if (r.seedGap) " · 含初始缺口" else "") + (if (r.graduated) " · 已掌握" else ""),
                            fontSize = 13.sp, color = CInk, modifier = Modifier.padding(top = 3.dp))
                    }
                }
                Spacer(Modifier.height(8.dp))
                Card2 {
                    Text("薄弱点 Top（按掌握度从低到高）", fontWeight = FontWeight.Bold, color = CPrimary, fontSize = 14.sp)
                    for (r in d.weakTop.take(5)) {
                        Text("· ${r.name} — ${(r.m * 100).toInt()} 分（本期 ${r.nQuiz} 条证据${if (r.graduated) "，已掌握" else ""}）", fontSize = 13.sp, color = CInk, modifier = Modifier.padding(top = 2.dp))
                    }
                    if (d.weakTop.isEmpty()) Text("暂无", fontSize = 13.sp, color = CMuted)
                }
                Spacer(Modifier.height(8.dp))
                Card2 {
                    Text("卡点分布（AI 打标的主错因）", fontWeight = FontWeight.Bold, color = CPrimary, fontSize = 14.sp)
                    if (d.causeDist.isEmpty()) Text("暂无", fontSize = 13.sp, color = CMuted)
                    for ((c, n) in d.causeDist) Text("· $c：$n 条", fontSize = 13.sp, color = CInk)
                }
                Spacer(Modifier.height(8.dp))
                Card2 {
                    Text("自评校准与隐性缺口", fontWeight = FontWeight.Bold, color = CPrimary, fontSize = 14.sp)
                    val diff = d.selfAvg - d.aiAvg
                    val calTxt = when { diff > 0.15 -> "偏乐观：孩子自评高于 AI 判定（容易以为自己会）"; diff < -0.15 -> "偏保守：孩子自评低于 AI 判定（信心不足）"; else -> "基本一致" }
                    Text("自评均值 ${"%.2f".format(d.selfAvg)} · AI 判定均值 ${"%.2f".format(d.aiAvg)} → $calTxt", fontSize = 13.sp, color = CInk, modifier = Modifier.padding(top = 4.dp))
                    if (d.hiddenGaps.isNotEmpty()) {
                        Text("隐性缺口（主观觉得难，客观难度不高）：", fontSize = 13.sp, color = CWarn, modifier = Modifier.padding(top = 6.dp))
                        for ((n, s) in d.hiddenGaps.take(5)) Text("· $n（$s）", fontSize = 13.sp, color = CInk)
                    } else Text("隐性缺口：暂无", fontSize = 13.sp, color = CMuted, modifier = Modifier.padding(top = 4.dp))
                }
                Spacer(Modifier.height(8.dp))
                Card2 {
                    Text("证据流水（每分怎么算的，按时间倒序）", fontWeight = FontWeight.Bold, color = CPrimary, fontSize = 14.sp)
                    Text("格式：时间 · 知识点 · 作答结果 / 自评 / 提示档 / 难度 / α / M 前→后", fontSize = 11.sp, color = CMuted)
                    if (evList.isEmpty()) Text("暂无证据", fontSize = 13.sp, color = CMuted, modifier = Modifier.padding(top = 4.dp))
                    for (e in evList.take(shown)) {
                        val nm = nodeNames[e.nodeId] ?: e.nodeId
                        val kind = when (e.kind) { K_SEED_GAP -> "初始缺题（缺口）" else -> "作答" }
                        val line = if (e.kind == K_SEED_GAP) {
                            "${fmtTime(e.ts)} · $nm · $kind（不写数值证据，封顶 0.5）"
                        } else {
                            "${fmtTime(e.ts)} · $nm · ${if (e.source == "review") "复习" else "作答"} · 结果 ${if ((e.aiVerdict ?: 0f) >= 0.5f) "对" else "错"} / 自评 ${e.selfReport ?: 0f} / ${e.hintTier ?: "-"} / ${e.d0 ?: 0f}★ / α ${"%.2f".format(e.alpha ?: 0f)} / ${"%.2f".format(e.mBefore ?: 0f)}→${"%.2f".format(e.mAfter ?: 0f)}${if (e.reviewFail) " / 复习失败" else ""}"
                        }
                        Text(line, fontSize = 11.sp, color = CInk, modifier = Modifier.padding(top = 3.dp))
                    }
                    if(shown<evList.size) Btn("加载更早记录",false) { shown+=25 }
                }
                Spacer(Modifier.height(8.dp))
                Card2 {
                    Text("公式说明（当前生效口径 V1.1）", fontWeight = FontWeight.Bold, color = CPrimary, fontSize = 14.sp)
                    Text(
                        "1) 基础分 B = 0.7×AI 判定 + 0.3×孩子自评（懂了 1 / 半懂 0.5 / 不会 0）。\n" +
                            "2) 证据分 E = min(1, B × 提示代价 × 难度系数)；提示代价：独立 1.0、靠提示 0.7、看过完整解析 0.4；难度系数：1★0.85 / 2★0.92 / 3★1.0 / 4★1.08 / 5★1.15。\n" +
                            "3) 普通更新 M ← M + α(E−M)，α = 0.35÷(1+0.5×已有证据数)，最低 0.1。\n" +
                            "4) 复习失败：M ← M×0.65（单次最多降 35%），不叠加其他扣分。\n" +
                            "5) 初始建档错题：只立「初始缺口」，不写数值证据，该知识点 M 封顶 0.5；2 条真实作答或 28 天后解除。\n" +
                            "6) 毕业：连续 3 次、首末间隔 ≥14 天、闭卷无提示独立做对；靠提示或看过解析不计入。\n" +
                            "7) 分数 0～1 对应 0～100；不是考试分，是掌握度。",
                        fontSize = 12.sp, color = CInk, lineHeight = 18.sp, modifier = Modifier.padding(top = 4.dp)
                    )
                }
                Spacer(Modifier.height(8.dp))
                Card2 {
                    Text("AI 文字点评（需联网）", fontWeight = FontWeight.Bold, color = CPrimary, fontSize = 14.sp)
                    if (comment.isNotBlank()) Text(comment, fontSize = 13.sp, color = CInk, modifier = Modifier.padding(vertical = 4.dp))
                    Btn("生成点评（本次 ${if (days == 7) "周报" else "月报"} 数据）", primary = false) {
                        scope.launch {
                            try {
                                val txt = "周期${summary?.range}；作答${d.quizCount}次；掌握度：" + d.rows.joinToString("；") { "${it.name} ${(it.m * 100).toInt()}分" } +
                                    "；错因：" + d.causeDist.joinToString("；") { "${it.first}${it.second}" } +
                                    "；自评均值${"%.2f".format(d.selfAvg)}；AI判定均值${"%.2f".format(d.aiAvg)}"
                                comment = Ai.reportComment(txt)
                            } catch (e: Exception) { comment = e.message ?: "生成失败" }
                        }
                    }
                }
            }
        }
    }
}
