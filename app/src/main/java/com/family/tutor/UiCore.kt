package com.family.tutor

import android.graphics.BitmapFactory
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import kotlinx.coroutines.launch
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

// ---------- 主题色 ----------
val CInk = Color(0xFF1F2430)
val CPrimary = Color(0xFF2F4F7F)
val CAccent = Color(0xFF0B7285)
val CBg = Color(0xFFF3F6FA)
val CCard = Color(0xFFFFFFFF)
val CBorder = Color(0xFFC9D3E0)
val CMuted = Color(0xFF5B6472)
val COk = Color(0xFF1E7A46)
val CWarn = Color(0xFFB35C00)

data class Route(val name: String)

class Nav {
    var stack by mutableStateOf(listOf(Route("home")))
    fun push(n: String) { stack = stack + Route(n) }
    fun pop() { if (stack.size > 1) stack = stack.dropLast(1) }
    fun home() { stack = listOf(Route("home")) }
}

object Session {
    var studyMode: String = "blank"
    var problemPath: String? = null
    var draftPath: String? = null
    var batchId: Long? = null
    var dictMode: String = WordRules.DIM_SPELL
    var dictOrder: String = "list"
}

fun fmtTime(ts: Long): String = SimpleDateFormat("MM-dd HH:mm", Locale.CHINA).format(Date(ts))

// ---------- 小组件 ----------
@Composable
fun Btn(text: String, primary: Boolean = true, enabled: Boolean = true, modifier: Modifier = Modifier, onClick: () -> Unit) {
    if (primary) {
        Button(onClick = onClick, enabled = enabled, modifier = modifier.fillMaxWidth(), shape = RoundedCornerShape(10.dp)) {
            Text(text, fontSize = 16.sp)
        }
    } else {
        OutlinedButton(onClick = onClick, enabled = enabled, modifier = modifier.fillMaxWidth(), shape = RoundedCornerShape(10.dp)) {
            Text(text, fontSize = 16.sp, color = CPrimary)
        }
    }
}

@Composable
fun Card2(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(CCard, RoundedCornerShape(12.dp))
            .border(1.dp, CBorder, RoundedCornerShape(12.dp))
            .padding(14.dp),
        content = content
    )
}

@Composable
fun Page(title: String, nav: Nav, scroll: Boolean = true, content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxSize().background(CBg)) {
        Row(
            Modifier.fillMaxWidth().background(CPrimary).padding(horizontal = 10.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("‹ 返回", color = Color.White, fontSize = 16.sp, modifier = Modifier.clickable {
                if (nav.stack.size > 1) nav.pop() else nav.home()
            }.padding(6.dp))
            Text(title, color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 10.dp))
        }
        val base = Modifier.fillMaxSize().padding(14.dp)
        Column(if (scroll) base.verticalScroll(rememberScrollState()) else base) {
            content()
        }
    }
}

@Composable
fun Thumb(path: String?, modifier: Modifier = Modifier) {
    if (path == null) return
    val bmp = remember(path) { runCatching { BitmapFactory.decodeFile(path) }.getOrNull() }
    if (bmp != null) {
        Image(
            bitmap = bmp.asImageBitmap(), contentDescription = null,
            modifier = modifier.height(170.dp).fillMaxWidth().border(1.dp, CBorder, RoundedCornerShape(8.dp)),
            contentScale = ContentScale.Crop
        )
    }
}

@Composable
fun SelfReportRow(value: Float, onChange: (Float) -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        val opts = listOf(1f to "懂了", 0.5f to "半懂", 0f to "不会")
        for ((v, label) in opts) {
            val sel = value == v
            if (sel) Button(onClick = { onChange(v) }, modifier = Modifier.weight(1f)) { Text(label) }
            else OutlinedButton(onClick = { onChange(v) }, modifier = Modifier.weight(1f)) { Text(label) }
        }
    }
}

// ---------- 根 ----------
@Composable
fun TutorApp() {
    val nav = remember { Nav() }
    BackHandler(enabled = nav.stack.size > 1) { nav.pop() }
    val ctx = LocalContext.current
    var ready by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        App.init(ctx)
        Repo.seedIfNeeded()
        ready = true
        if (Prefs.grade().isBlank()) nav.push("settings")
    }

    MaterialTheme {
        Surface(Modifier.fillMaxSize(), color = CBg) {
            if (!ready) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            } else {
                when (nav.stack.last().name) {
                    "home" -> HomeScreen(nav)
                    "settings" -> SettingsScreen(nav)
                    "capture" -> CaptureScreen(nav)
                    "guide" -> GuideScreen(nav)
                    "mistakes" -> MistakeBookScreen(nav)
                    "review" -> ReviewScreen(nav)
                    "parent" -> ParentScreen(nav)
                    "vocab" -> VocabScreen(nav)
                    "dictation" -> DictationScreen(nav)
                    else -> HomeScreen(nav)
                }
            }
        }
    }
}

@Composable
fun HomeScreen(nav: Nav) {
    val ctx = LocalContext.current
    var grade by remember { mutableStateOf("") }
    var nodes by remember { mutableStateOf(0) }
    var mistakes by remember { mutableStateOf(0) }
    var due by remember { mutableStateOf(0) }
    var words by remember { mutableStateOf(0) }

    LaunchedEffect(Unit) {
        grade = Prefs.grade()
        nodes = App.dao.nodeCount()
        mistakes = App.dao.allQuestions().size
        val now = System.currentTimeMillis()
        due = App.dao.allMastery().count { it.nQuiz > 0 && it.graduatedAt == null && (it.dueDate ?: 0L) <= now }
        words = App.dao.wordCount()
    }

    Column(
        Modifier.fillMaxSize().background(CBg).verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text("学习辅导", fontSize = 26.sp, fontWeight = FontWeight.Bold, color = CPrimary)
        Text("当前学段：${grade.ifBlank { "未设置" }} · 知识点 $nodes · 错题 $mistakes · 待复习 $due · 单词 $words",
            fontSize = 13.sp, color = CMuted)

        Card2 {
            Text("数学", fontWeight = FontWeight.Bold, color = CPrimary, fontSize = 15.sp)
            Spacer(Modifier.height(8.dp))
            Btn("拍一道还没做的题") { Session.studyMode = "blank"; nav.push("capture") }
            Spacer(Modifier.height(8.dp))
            Btn("我做过了，帮我看看", primary = false) { Session.studyMode = "attempted"; nav.push("capture") }
        }
        Card2 {
            Text("复习与记录", fontWeight = FontWeight.Bold, color = CPrimary, fontSize = 15.sp)
            Spacer(Modifier.height(8.dp))
            Btn("本周复习（周场）", primary = false) { nav.push("review") }
            Spacer(Modifier.height(8.dp))
            Btn("错题集", primary = false) { nav.push("mistakes") }
        }
        Card2 {
            Text("英语与家长", fontWeight = FontWeight.Bold, color = CPrimary, fontSize = 15.sp)
            Spacer(Modifier.height(8.dp))
            Btn("英语听写", primary = false) { nav.push("vocab") }
            Spacer(Modifier.height(8.dp))
            Btn("家长模式", primary = false) { nav.push("parent") }
            Spacer(Modifier.height(8.dp))
            Btn("设置", primary = false) { nav.push("settings") }
        }
        Text("说明：拍照解题与讲解需要联网（DeepSeek）；听写、看错题、做已缓存的复习题可离线。",
            fontSize = 12.sp, color = CMuted, modifier = Modifier.padding(top = 6.dp))
    }
}

@Composable
fun SettingsScreen(nav: Nav) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var grade by remember { mutableStateOf("") }
    var key by remember { mutableStateOf("") }
    var savedMsg by remember { mutableStateOf("") }
    var showKey by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        grade = Prefs.grade()
        key = Prefs.apiKey()
    }

    Page("设置", nav) {
        Card2 {
            Text("当前学段（必选一次，决定能用哪些方法）", fontWeight = FontWeight.Bold, color = CPrimary)
            Spacer(Modifier.height(8.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                for (g in GRADES) {
                    val sel = grade == g
                    val m = Modifier.weight(1f)
                    if (sel) Button(onClick = { grade = g }, modifier = m, contentPadding = PaddingValues(2.dp)) { Text(g, fontSize = 13.sp) }
                    else OutlinedButton(onClick = { grade = g }, modifier = m, contentPadding = PaddingValues(2.dp)) { Text(g, fontSize = 13.sp) }
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        Card2 {
            Text("DeepSeek API Key（自带 Key）", fontWeight = FontWeight.Bold, color = CPrimary)
            Text("只保存在本机；保存后仅显示末 4 位。加密只能防误看，不能抵御已取得设备控制权的人，请勿共用。",
                fontSize = 12.sp, color = CMuted, modifier = Modifier.padding(vertical = 4.dp))
            OutlinedTextField(
                value = key, onValueChange = { key = it },
                label = { Text(if (showKey) "API Key" else "API Key（隐藏）") },
                singleLine = true,
                visualTransformation = if (showKey) androidx.compose.ui.text.input.VisualTransformation.None else PasswordVisualTransformation(),
                modifier = Modifier.fillMaxWidth()
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(checked = showKey, onCheckedChange = { showKey = it })
                Text("显示输入内容", fontSize = 13.sp)
            }
            Btn("保存设置") {
                scope.launch {
                    if (grade.isNotBlank()) Prefs.set("grade", grade)
                    if (key.isNotBlank()) Prefs.set("api_key", key.trim())
                    savedMsg = "已保存" + if (key.isNotBlank()) "（Key 末 4 位：${key.trim().takeLast(4)}）" else ""
                }
            }
            Spacer(Modifier.height(6.dp))
            OutlinedButton(onClick = { scope.launch { Prefs.set("api_key", ""); key = ""; savedMsg = "已清除本机 Key" } }, modifier = Modifier.fillMaxWidth()) {
                Text("清除本机 Key")
            }
            if (savedMsg.isNotBlank()) Text(savedMsg, color = COk, fontSize = 13.sp, modifier = Modifier.padding(top = 6.dp))
        }
        Spacer(Modifier.height(10.dp))
        Card2 {
            Text("关于", fontWeight = FontWeight.Bold, color = CPrimary)
            Text("学习辅导 v0.1（M1–M3）。数据只存在本机；拍照解题时题目照片会发送至 DeepSeek 用于识别与讲解。",
                fontSize = 13.sp, color = CMuted, modifier = Modifier.padding(top = 4.dp))
            Text("已配置 Key：${if (key.isBlank()) "否" else "是（末4位 ${key.takeLast(4)}）"}", fontSize = 13.sp, color = CMuted)
        }
    }
}

@Composable
fun CaptureScreen(nav: Nav) {
    val ctx = LocalContext.current
    val mode = Session.studyMode
    var problemPath by remember { mutableStateOf<String?>(null) }
    var draftPath by remember { mutableStateOf<String?>(null) }
    var pendingProblem by remember { mutableStateOf<File?>(null) }
    var pendingDraft by remember { mutableStateOf<File?>(null) }

    val takeProblem = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        if (ok) problemPath = pendingProblem?.absolutePath
    }
    val pickProblem = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        if (uri != null) problemPath = Files.copyUri(ctx, uri)
    }
    val takeDraft = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        if (ok) draftPath = pendingDraft?.absolutePath
    }
    val pickDraft = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        if (uri != null) draftPath = Files.copyUri(ctx, uri)
    }

    fun shoot(isProblem: Boolean) {
        val f = Files.newPhotoFile(ctx)
        if (isProblem) pendingProblem = f else pendingDraft = f
        val uri = FileProvider.getUriForFile(ctx, ctx.packageName + ".fileprovider", f)
        if (isProblem) takeProblem.launch(uri) else takeDraft.launch(uri)
    }

    Page(if (mode == "blank") "拍一道还没做的题" else "我做过了，帮我看看", nav) {
        Text(
            if (mode == "blank") "拍下题干（不要拍自己的过程）。AI 会先给一条最小提示，你再一步步做。"
            else "拍下题干和你写在题上的过程；如果过程写在草稿纸上，再补拍一张草稿。草稿有多题时请只框出本题后再拍。",
            fontSize = 14.sp, color = CInk
        )
        Spacer(Modifier.height(10.dp))
        Card2 {
            Text("题目照片", fontWeight = FontWeight.Bold, color = CPrimary)
            Thumb(problemPath, Modifier.padding(vertical = 6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { shoot(true) }, modifier = Modifier.weight(1f)) { Text("拍照") }
                OutlinedButton(onClick = { pickProblem.launch("image/*") }, modifier = Modifier.weight(1f)) { Text("从相册选") }
            }
        }
        if (mode == "attempted") {
            Spacer(Modifier.height(10.dp))
            Card2 {
                Text("草稿纸照片（可选）", fontWeight = FontWeight.Bold, color = CPrimary)
                Thumb(draftPath, Modifier.padding(vertical = 6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { shoot(false) }, modifier = Modifier.weight(1f)) { Text("拍草稿") }
                    OutlinedButton(onClick = { pickDraft.launch("image/*") }, modifier = Modifier.weight(1f)) { Text("从相册选") }
                }
            }
        }
        Spacer(Modifier.height(14.dp))
        Btn("开始分析（照片将发送至 DeepSeek 识别）", enabled = problemPath != null) {
            Session.problemPath = problemPath
            Session.draftPath = if (mode == "attempted") draftPath else null
            nav.push("guide")
        }
        Spacer(Modifier.height(8.dp))
        Text("提示：首次使用请确认已在「设置」里填写 DeepSeek API Key。", fontSize = 12.sp, color = CMuted)
    }
}

@Composable
fun GuideScreen(nav: Nav) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val mode = Session.studyMode

    var phase by remember { mutableStateOf("loading") }
    var err by remember { mutableStateOf("") }
    var questionId by remember { mutableStateOf<Long?>(null) }
    var stem by remember { mutableStateOf("") }
    var nodeId by remember { mutableStateOf("") }
    var nodeName by remember { mutableStateOf("") }
    var nodeIds by remember { mutableStateOf(listOf<String>()) }
    var d0 by remember { mutableStateOf(3) }
    var attemptId by remember { mutableStateOf<Long?>(null) }
    var hint by remember { mutableStateOf("") }
    var stuck by remember { mutableStateOf("") }
    var verdict by remember { mutableStateOf("") }
    var round by remember { mutableStateOf(0) }
    var usedSolution by remember { mutableStateOf(false) }
    var steps by remember { mutableStateOf(listOf<String>()) }
    var history by remember { mutableStateOf("") }
    var diag by remember { mutableStateOf<Diagnosis?>(null) }
    var selfReport by remember { mutableStateOf(-1f) }
    var savedMsg by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var pendingAns by remember { mutableStateOf<File?>(null) }

    suspend fun allowedList(): List<String> {
        val g = Prefs.grade().ifBlank { "八上" }
        return allowedMethods(App.dao.methodScopes(), App.dao.unlocks(), g).toList().sorted()
    }

    suspend fun personalNote(): String {
        val st = App.dao.mastery(nodeId)
        val band = when {
            st == null || st.nQuiz == 0 -> "未接触过"
            st.m < 0.4f -> "偏弱"
            st.m < 0.7f -> "中等"
            else -> "稳固"
        }
        return "该知识点对孩子的掌握档位：$band；避免超纲方法，优先用已学基础方法。"
    }

    suspend fun showSolution() {
        busy = true
        try {
            val g = Prefs.grade().ifBlank { "八上" }
            val s = Ai.fullSolution(stem, nodeName, g, allowedList())
            steps = s
            usedSolution = true
        } catch (e: Exception) {
            err = e.message ?: "解析生成失败"
        } finally { busy = false }
    }

    suspend fun handleStepPhoto(path: String) {
        busy = true
        try {
            val g = Prefs.grade().ifBlank { "八上" }
            val r = Ai.guideStep(
                stem = stem, nodeName = nodeName, grade = g, allowed = allowedList(),
                round = round + 1, maxRounds = 4, history = history,
                childAnswerImage = path, personalNote = personalNote()
            )
            verdict = r.verdict; stuck = r.stuck; hint = r.hint; round += 1
            history += "\n第${round}轮：孩子作答 -> AI判定 ${r.verdict}；提示：${r.hint}"
            if (r.verdict == "no_idea") history += "（孩子说没头绪，已建议拆步）"
        } catch (e: Exception) {
            err = e.message ?: "AI 判定失败"
        } finally { busy = false }
    }

    suspend fun noIdea() {
        busy = true
        try {
            val g = Prefs.grade().ifBlank { "八上" }
            val r = Ai.guideStep(
                stem = stem, nodeName = nodeName, grade = g, allowed = allowedList(),
                round = round + 1, maxRounds = 4,
                history = history + "\n孩子说「没头绪」，请把这道题拆成一步一步的小问题，只给第一步的引导。",
                childAnswerImage = null, personalNote = personalNote()
            )
            hint = r.hint; verdict = r.verdict; stuck = r.stuck; round += 1
            history += "\n第${round}轮：孩子没头绪 -> 提示：${r.hint}"
        } catch (e: Exception) {
            err = e.message ?: "请求失败"
        } finally { busy = false }
    }

    suspend fun saveResult(isCorrect: Boolean) {
        val qid = questionId ?: return
        val nid = nodeId.ifBlank { return }
        busy = true
        try {
            val now = System.currentTimeMillis()
            val tier = when {
                usedSolution -> MasteryEngine.SOLUTION
                mode == "blank" -> MasteryEngine.HINTED
                else -> MasteryEngine.INDEP
            }
            val aiVerdict = if (usedSolution) selfReport >= 0.5f else isCorrect
            val aid = App.dao.insertAttempt(
                Attempt(
                    questionId = qid, entryMode = mode, hintRounds = round,
                    usedFullSolution = usedSolution, selfReport = selfReport,
                    startedAt = now, endedAt = now
                )
            )
            attemptId = aid
            val tag = "{\"ai\":{\"cause\":\"${diag?.cause ?: "未归类"}\"}}"
            val ev = Repo.saveQuizEvidence(
                nodeId = nid, questionId = qid, attemptId = aid,
                aiVerdict = aiVerdict, selfReport = maxOf(0f, selfReport),
                hintTier = tier, d0 = d0, isReview = false, tagJson = tag
            )
            savedMsg = if (aiVerdict) "已记录：这次做对了。该知识点的复习时间已排好。" else "已记录：这次没做对，已放进错题集，会按间隔安排复习。"
            phase = "done"
        } catch (e: Exception) {
            err = e.message ?: "保存失败"
        } finally { busy = false }
    }

    val takeAns = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        if (ok) {
            val p = pendingAns?.absolutePath
            if (p != null) scope.launch { handleStepPhoto(p) }
        }
    }
    val pickAns = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        if (uri != null) {
            val p = Files.copyUri(ctx, uri)
            scope.launch { handleStepPhoto(p) }
        }
    }

    fun shootAns() {
        val f = Files.newPhotoFile(ctx)
        pendingAns = f
        val uri = FileProvider.getUriForFile(ctx, ctx.packageName + ".fileprovider", f)
        takeAns.launch(uri)
    }

    LaunchedEffect(Unit) {
        phase = "loading"
        try {
            val g = Prefs.grade().ifBlank { "八上" }
            val photo = Session.problemPath ?: throw AiException("没有题目照片")
            val gradeIdx = gradeIndex(g)
            var cands = App.dao.nodes().filter { it.subject == "math" && gradeIndex(it.gradeBand) <= gradeIdx }
            if (cands.isEmpty()) cands = App.dao.nodes().filter { it.subject == "math" }
            val parsed = Ai.parseProblem(photo, g, cands)
            val now = System.currentTimeMillis()
            val q = Question(
                subject = parsed.subject, stemText = parsed.stem, answerText = parsed.answer,
                type = parsed.type, difficultyD0 = parsed.d0, nodeIds = idsJson(parsed.nodeIds),
                imagePath = photo, draftImagePath = Session.draftPath, source = "photo", createdAt = now
            )
            val qid = App.dao.insertQuestion(q)
            questionId = qid; stem = parsed.stem; d0 = parsed.d0; nodeIds = parsed.nodeIds
            val primary = parsed.nodeIds.firstOrNull() ?: ""
            nodeId = primary
            nodeName = App.dao.node(primary)?.name ?: ""
            if (mode == "blank") {
                val r = Ai.guideStep(
                    stem = stem, nodeName = nodeName, grade = g, allowed = allowedList(),
                    round = 1, maxRounds = 4, history = "", childAnswerImage = null, personalNote = personalNote()
                )
                hint = r.hint; verdict = r.verdict; stuck = r.stuck; round = 1
                history = "第1轮：AI 给出提示：${r.hint}"
            } else {
                val photoB64 = Files.base64Jpeg(photo)
                val diagRes = Ai.diagnose(stem.ifBlank { "（题面见照片）" }, g, photo, Session.draftPath)
                diag = diagRes; verdict = diagRes.verdict
                val d = diagRes
                diag = Diagnosis(d.verdict, d.where, d.summary, d.cause)
            }
            phase = "ready"
        } catch (e: Exception) {
            err = e.message ?: "识别失败"
            phase = "error"
        }
        Unit
    }

    Page("解题引导", nav) {
        if (err.isNotBlank() && phase != "done") {
            Card2 {
                Text(err, color = CWarn, fontSize = 14.sp)
                Spacer(Modifier.height(8.dp))
                Btn("返回", primary = false) { nav.pop() }
            }
        }
        when (phase) {
            "loading" -> {
                Card2 {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp)
                        Text("AI 正在识别题目并给出第一步…", modifier = Modifier.padding(start = 10.dp), fontSize = 14.sp)
                    }
                }
            }
            "error" -> {}
            else -> {
                if (stem.isNotBlank()) {
                    Card2 {
                        Text("题目", fontWeight = FontWeight.Bold, color = CPrimary)
                        Text(stem, fontSize = 15.sp, color = CInk, modifier = Modifier.padding(top = 4.dp))
                        Text("知识点：${nodeName.ifBlank { "待定" }} · 难度 ${"★".repeat(d0)}", fontSize = 12.sp, color = CMuted, modifier = Modifier.padding(top = 4.dp))
                    }
                }
                Spacer(Modifier.height(10.dp))

                if (phase == "done") {
                    Card2 {
                        Text("已完成", fontWeight = FontWeight.Bold, color = COk)
                        Text(savedMsg, fontSize = 14.sp, color = CInk, modifier = Modifier.padding(top = 4.dp))
                        Spacer(Modifier.height(8.dp))
                        Btn("返回首页") { nav.home() }
                    }
                } else if (mode == "blank") {
                    if (hint.isNotBlank()) {
                        Card2 {
                            Text("${if (usedSolution) "解析" else "第 $round 轮 · 最小提示"}", fontWeight = FontWeight.Bold, color = CPrimary)
                            if (stuck.isNotBlank() && !usedSolution) Text(stuck, fontSize = 13.sp, color = CWarn, modifier = Modifier.padding(top = 2.dp))
                            Text(hint, fontSize = 16.sp, color = CInk, modifier = Modifier.padding(top = 6.dp))
                            if (verdict == "correct" && !usedSolution) Text("✓ 这一步对了", color = COk, fontSize = 13.sp, modifier = Modifier.padding(top = 4.dp))
                        }
                    }
                    if (steps.isNotEmpty()) {
                        Spacer(Modifier.height(10.dp))
                        Card2 {
                            Text("分步解析（仅本学段方法）", fontWeight = FontWeight.Bold, color = CPrimary)
                            steps.forEachIndexed { i, s ->
                                Text("${i + 1}. $s", fontSize = 14.sp, color = CInk, modifier = Modifier.padding(top = 4.dp))
                            }
                            Text("看过解析后做对，只记较弱的证据，且不计入毕业连续次数。", fontSize = 12.sp, color = CMuted, modifier = Modifier.padding(top = 6.dp))
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    if (usedSolution || verdict == "correct" || round >= 4) {
                        Card2 {
                            Text("这道题你觉得自己掌握了吗？", fontWeight = FontWeight.Bold, color = CPrimary)
                            Spacer(Modifier.height(6.dp))
                            SelfReportRow(selfReport) { selfReport = it }
                            Spacer(Modifier.height(8.dp))
                            Btn("记录并完成", enabled = selfReport >= 0 && !busy) {
                                scope.launch { saveResult(verdict == "correct") }
                            }
                        }
                    } else {
                        Card2 {
                            Btn("我做完了（或做到这一步），拍给你看", enabled = !busy) { shootAns() }
                            Spacer(Modifier.height(6.dp))
                            OutlinedButton(onClick = { pickAns.launch("image/*") }, modifier = Modifier.fillMaxWidth()) { Text("从相册选作答照片") }
                            Spacer(Modifier.height(8.dp))
                            Btn("没头绪，请拆成小步", primary = false, enabled = !busy) { scope.launch { noIdea() } }
                            Spacer(Modifier.height(6.dp))
                            Btn("直接看解析", primary = false, enabled = !busy) { scope.launch { showSolution() } }
                            Spacer(Modifier.height(4.dp))
                            Text("已用 $round / 4 轮提示", fontSize = 12.sp, color = CMuted)
                        }
                    }
                } else {
                    // 已做题诊断
                    val d = diag
                    if (d != null) {
                        Card2 {
                            Text(
                                when (d.verdict) { "correct" -> "思路与结果：正确"; "partial" -> "思路部分对，但不完整"; else -> "这题有问题" },
                                fontWeight = FontWeight.Bold, color = if (d.verdict == "correct") COk else CWarn
                            )
                            if (d.where.isNotBlank()) Text("卡点：${d.where}", fontSize = 14.sp, color = CInk, modifier = Modifier.padding(top = 4.dp))
                            if (d.summary.isNotBlank()) Text(d.summary, fontSize = 14.sp, color = CInk, modifier = Modifier.padding(top = 4.dp))
                            Text("可能错因：${d.cause}", fontSize = 12.sp, color = CMuted, modifier = Modifier.padding(top = 4.dp))
                        }
                        Spacer(Modifier.height(10.dp))
                        Card2 {
                            Text("你的自评（和 AI 判定都会记录）", fontWeight = FontWeight.Bold, color = CPrimary)
                            Spacer(Modifier.height(6.dp))
                            SelfReportRow(selfReport) { selfReport = it }
                            Spacer(Modifier.height(8.dp))
                            Btn("记录并完成", enabled = selfReport >= 0 && !busy) {
                                scope.launch { saveResult(d.verdict == "correct") }
                            }
                        }
                    }
                }
                if (busy) {
                    Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                        Text("处理中…", fontSize = 13.sp, color = CMuted, modifier = Modifier.padding(start = 8.dp))
                    }
                }
            }
        }
    }
}
