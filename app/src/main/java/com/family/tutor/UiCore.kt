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
import androidx.compose.foundation.isSystemInDarkTheme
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
import com.family.tutor.ui.theme.AccentTheme
import com.family.tutor.ui.theme.Chrome
import com.family.tutor.ui.theme.ChromeDark
import com.family.tutor.ui.theme.ChromeLight
import com.family.tutor.ui.theme.Radius
import com.family.tutor.ui.theme.Space
import com.family.tutor.ui.theme.Tone
import com.family.tutor.ui.theme.ToneDark
import com.family.tutor.ui.theme.TypeSize
import kotlinx.coroutines.launch
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

// ---------- 主题色：来自 docs/ui-redesign/DesignTokens.kt ----------
data class ThemeController(
    val accent: AccentTheme,
    val mode: String,
    val setAccent: (AccentTheme) -> Unit,
    val setMode: (String) -> Unit
)

private val LocalChrome = staticCompositionLocalOf { ChromeLight.getValue(AccentTheme.Blue) }
private val LocalDarkMode = staticCompositionLocalOf { false }
private val LocalThemeController = staticCompositionLocalOf<ThemeController> {
    error("ThemeController is not provided")
}

val CInk: Color @Composable get() = LocalChrome.current.inkPrimary
val CPrimary: Color @Composable get() = LocalChrome.current.accent
val CAccent: Color @Composable get() = LocalChrome.current.accentInk
val COnAccent: Color @Composable get() = LocalChrome.current.onAccent
val CBg: Color @Composable get() = LocalChrome.current.surfaceApp
val CCard: Color @Composable get() = LocalChrome.current.surfaceCard
val CBorder: Color @Composable get() = LocalChrome.current.borderDefault
val CMuted: Color @Composable get() = LocalChrome.current.inkMuted
val COk: Color @Composable get() = if (LocalDarkMode.current) ToneDark.successInk else Tone.successInk
val CWarn: Color @Composable get() = if (LocalDarkMode.current) ToneDark.urgentInk else Tone.urgentInk
val CError: Color @Composable get() = if (LocalDarkMode.current) ToneDark.dangerInk else Tone.dangerInk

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
        Button(onClick = onClick, enabled = enabled, modifier = modifier.fillMaxWidth(), shape = RoundedCornerShape(Radius.md)) {
            Text(text, fontSize = TypeSize.btn)
        }
    } else {
        OutlinedButton(onClick = onClick, enabled = enabled, modifier = modifier.fillMaxWidth(), shape = RoundedCornerShape(Radius.md)) {
            Text(text, fontSize = TypeSize.btn, color = CPrimary)
        }
    }
}

@Composable
fun Card2(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(CCard, RoundedCornerShape(Radius.md))
            .border(1.dp, CBorder, RoundedCornerShape(Radius.md))
            .padding(Space.S4),
        content = content
    )
}

@Composable
fun Page(title: String, nav: Nav, scroll: Boolean = true, content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxSize().background(CBg)) {
        Row(
            Modifier.fillMaxWidth().background(CPrimary).padding(horizontal = Space.S3, vertical = Space.S2),
            verticalAlignment = Alignment.CenterVertically
        ) {
            TextButton(
                onClick = { if (nav.stack.size > 1) nav.pop() else nav.home() },
                modifier = Modifier.defaultMinSize(minWidth = 48.dp, minHeight = 48.dp),
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
            ) { Text("‹ 返回", color = COnAccent, fontSize = TypeSize.btn) }
            Text(title, color = COnAccent, fontSize = TypeSize.title, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = Space.S2))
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
            bitmap = bmp.asImageBitmap(), contentDescription = "题目照片",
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
    var accent by remember { mutableStateOf(AccentTheme.Blue) }
    var appearance by remember { mutableStateOf("system") }

    LaunchedEffect(Unit) {
        App.init(ctx)
        Repo.seedIfNeeded()
        accent = runCatching { AccentTheme.valueOf(App.dao.setting("theme_accent") ?: AccentTheme.Blue.name) }
            .getOrDefault(AccentTheme.Blue)
        appearance = App.dao.setting("theme_mode")?.takeIf { it in setOf("system", "light", "dark") } ?: "system"
        ready = true
        if (Prefs.grade().isBlank()) nav.push("settings")
    }

    val dark = when (appearance) {
        "dark" -> true
        "light" -> false
        else -> isSystemInDarkTheme()
    }
    val chrome = (if (dark) ChromeDark else ChromeLight)[accent]
        ?: (if (dark) ChromeDark else ChromeLight).getValue(AccentTheme.Blue)
    val controller = ThemeController(
        accent = accent,
        mode = appearance,
        setAccent = { accent = it },
        setMode = { appearance = it }
    )
    val colorScheme = if (dark) {
        darkColorScheme(
            primary = chrome.accent, onPrimary = chrome.onAccent,
            secondary = chrome.accentHover, onSecondary = chrome.onAccent,
            background = chrome.surfaceApp, onBackground = chrome.inkPrimary,
            surface = chrome.surfaceCard, onSurface = chrome.inkPrimary,
            surfaceVariant = chrome.surfaceDim, onSurfaceVariant = chrome.inkSecondary,
            outline = chrome.borderDefault
        )
    } else {
        lightColorScheme(
            primary = chrome.accent, onPrimary = chrome.onAccent,
            secondary = chrome.accentHover, onSecondary = chrome.onAccent,
            background = chrome.surfaceApp, onBackground = chrome.inkPrimary,
            surface = chrome.surfaceCard, onSurface = chrome.inkPrimary,
            surfaceVariant = chrome.surfaceDim, onSurfaceVariant = chrome.inkSecondary,
            outline = chrome.borderDefault
        )
    }
    CompositionLocalProvider(
        LocalChrome provides chrome,
        LocalDarkMode provides dark,
        LocalThemeController provides controller
    ) {
        MaterialTheme(colorScheme = colorScheme) {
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
}

@Composable
fun HomeScreen(nav: Nav) {
    val ctx = LocalContext.current
    val wideLayout = androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp >= 840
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

        if (wideLayout) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(Space.S2),
                verticalAlignment = Alignment.Top
            ) {
                HomeMathGroup(nav, Modifier.weight(1f))
                HomeReviewGroup(nav, Modifier.weight(1f))
                HomeFamilyGroup(nav, Modifier.weight(1f))
            }
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(Space.S2)) {
                HomeMathGroup(nav)
                HomeReviewGroup(nav)
                HomeFamilyGroup(nav)
            }
        }
        Text("说明：拍照解题与讲解需要联网（DeepSeek）；听写、看错题、做已缓存的复习题可离线。",
            fontSize = 12.sp, color = CMuted, modifier = Modifier.padding(top = 6.dp))
    }
}

@Composable
private fun HomeGroup(
    title: String,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    Card2(modifier) {
        Text(title, fontWeight = FontWeight.Bold, color = CPrimary, fontSize = TypeSize.label)
        Spacer(Modifier.height(Space.S2))
        content()
    }
}

@Composable
private fun HomeMathGroup(nav: Nav, modifier: Modifier = Modifier) {
    HomeGroup("数学", modifier) {
        Btn("拍一道还没做的题") { Session.studyMode = "blank"; nav.push("capture") }
        Spacer(Modifier.height(Space.S2))
        Btn("我做过了，帮我看看", primary = false) { Session.studyMode = "attempted"; nav.push("capture") }
    }
}

@Composable
private fun HomeReviewGroup(nav: Nav, modifier: Modifier = Modifier) {
    HomeGroup("复习与记录", modifier) {
        Btn("本周复习（周场）", primary = false) { nav.push("review") }
        Spacer(Modifier.height(Space.S2))
        Btn("错题集", primary = false) { nav.push("mistakes") }
    }
}

@Composable
private fun HomeFamilyGroup(nav: Nav, modifier: Modifier = Modifier) {
    HomeGroup("英语与家长", modifier) {
        Btn("英语听写", primary = false) { nav.push("vocab") }
        Spacer(Modifier.height(Space.S2))
        Btn("家长模式", primary = false) { nav.push("parent") }
        Spacer(Modifier.height(Space.S2))
        Btn("设置", primary = false) { nav.push("settings") }
    }
}

@Composable
fun SettingsScreen(nav: Nav) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val themeController = LocalThemeController.current
    var grade by remember { mutableStateOf("") }
    var key by remember { mutableStateOf("") }
    var keySuffix by remember { mutableStateOf("") }
    var hasSavedKey by remember { mutableStateOf(false) }
    var savedMsg by remember { mutableStateOf("") }
    var showKey by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        grade = Prefs.grade()
        val storedKey = Prefs.apiKey()
        hasSavedKey = storedKey.isNotBlank()
        keySuffix = storedKey.takeLast(4)
    }

    Page("设置", nav) {
        Card2 {
            Text("外观", fontWeight = FontWeight.Bold, color = CPrimary)
            Text("强调色", fontSize = 13.sp, color = CMuted, modifier = Modifier.padding(top = 4.dp))
            AccentTheme.values().toList().chunked(4).forEach { row ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    row.forEach { option ->
                        val selected = themeController.accent == option
                        val buttonModifier = Modifier.weight(1f)
                        if (selected) Button(
                            onClick = {
                                themeController.setAccent(option)
                                scope.launch { Prefs.set("theme_accent", option.name) }
                            },
                            modifier = buttonModifier,
                            contentPadding = PaddingValues(horizontal = 2.dp, vertical = 8.dp)
                        ) { Text(option.label, fontSize = 12.sp) }
                        else OutlinedButton(
                            onClick = {
                                themeController.setAccent(option)
                                scope.launch { Prefs.set("theme_accent", option.name) }
                            },
                            modifier = buttonModifier,
                            contentPadding = PaddingValues(horizontal = 2.dp, vertical = 8.dp)
                        ) { Text(option.label, fontSize = 12.sp) }
                    }
                    repeat(4 - row.size) { Spacer(Modifier.weight(1f)) }
                }
                Spacer(Modifier.height(4.dp))
            }
            Text("外观模式", fontSize = 13.sp, color = CMuted, modifier = Modifier.padding(top = 4.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf("system" to "跟随系统", "light" to "浅色", "dark" to "夜间").forEach { (mode, label) ->
                    val selected = themeController.mode == mode
                    if (selected) Button(
                        onClick = {
                            themeController.setMode(mode)
                            scope.launch { Prefs.set("theme_mode", mode) }
                        },
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 8.dp)
                    ) { Text(label, fontSize = 12.sp) }
                    else OutlinedButton(
                        onClick = {
                            themeController.setMode(mode)
                            scope.launch { Prefs.set("theme_mode", mode) }
                        },
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 8.dp)
                    ) { Text(label, fontSize = 12.sp) }
                }
            }
        }
        Spacer(Modifier.height(10.dp))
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
                    try {
                        if (grade.isNotBlank()) Prefs.set("grade", grade)
                        if (key.isNotBlank()) {
                            val trimmed = key.trim()
                            Prefs.set("api_key", trimmed)
                            keySuffix = trimmed.takeLast(4)
                            hasSavedKey = true
                            key = ""; showKey = false
                        }
                        savedMsg = "已保存" + if (hasSavedKey) "（Key 末 4 位：$keySuffix）" else "（尚未配置 Key）"
                    } catch (e: Exception) {
                        savedMsg = "保存失败：${e.message ?: "加密存储不可用"}"
                    }
                }
            }
            if (hasSavedKey) Text("当前 Key：•••• $keySuffix", fontSize = 13.sp, color = CMuted, modifier = Modifier.padding(top = 6.dp))
            Spacer(Modifier.height(6.dp))
            OutlinedButton(onClick = { scope.launch { Prefs.set("api_key", ""); key = ""; keySuffix = ""; hasSavedKey = false; savedMsg = "已清除本机 Key" } }, modifier = Modifier.fillMaxWidth()) {
                Text("清除本机 Key")
            }
            if (savedMsg.isNotBlank()) Text(savedMsg, color = COk, fontSize = 13.sp, modifier = Modifier.padding(top = 6.dp))
        }
        Spacer(Modifier.height(10.dp))
        Card2 {
            Text("关于", fontWeight = FontWeight.Bold, color = CPrimary)
            Text("学习辅导 v0.2.0（M1–M3）。数据只存在本机；拍照解题时题目照片会发送至 DeepSeek 用于识别与讲解。",
                fontSize = 13.sp, color = CMuted, modifier = Modifier.padding(top = 4.dp))
            Text("已配置 Key：${if (hasSavedKey) "是（末4位 $keySuffix）" else "否"}", fontSize = 13.sp, color = CMuted)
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
    var candidateNodes by remember { mutableStateOf(listOf<KnowledgeNode>()) }
    var parsedSubject by remember { mutableStateOf("unknown") }
    var problemType by remember { mutableStateOf("") }
    var answerText by remember { mutableStateOf("") }
    var parseConfidence by remember { mutableFloatStateOf(0f) }
    var candidateSearch by remember { mutableStateOf("") }
    var d0 by remember { mutableStateOf(3) }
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
            val attempt = Attempt(
                    questionId = qid, entryMode = mode, hintRounds = round,
                    usedFullSolution = usedSolution, selfReport = selfReport,
                    startedAt = now, endedAt = now
            )
            val tag = "{\"ai\":{\"cause\":\"${diag?.cause ?: "未归类"}\"}}"
            val ev = Repo.saveQuizEvidence(
                nodeId = nid, questionId = qid, attemptId = null, attempt = attempt,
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

    suspend fun confirmProblem() {
        val selected = candidateNodes.firstOrNull { it.id == nodeId && it.subject == parsedSubject }
        if (stem.isBlank()) {
            err = "请先核对并补全题干。"
            return
        }
        if (selected == null) {
            err = "请选择与题目学科相符的知识点后再开始。"
            return
        }
        busy = true
        err = ""
        try {
            val g = Prefs.grade().ifBlank { "八上" }
            nodeId = selected.id
            nodeName = selected.name
            if (mode == "blank") {
                val r = Ai.guideStep(
                    stem = stem.trim(), nodeName = selected.name, grade = g, allowed = allowedList(),
                    round = 1, maxRounds = 4, history = "", childAnswerImage = null, personalNote = personalNote()
                )
                hint = r.hint; verdict = r.verdict; stuck = r.stuck; round = 1
                history = "第1轮：AI 给出提示：${r.hint}"
            } else {
                val photo = Session.problemPath ?: throw AiException("没有题目照片")
                val diagRes = Ai.diagnose(stem.trim(), g, photo, Session.draftPath)
                diag = diagRes
                verdict = diagRes.verdict
            }
            val photo = Session.problemPath ?: throw AiException("没有题目照片")
            val q = Question(
                subject = parsedSubject, stemText = stem.trim(), answerText = answerText.trim(),
                type = problemType, difficultyD0 = d0.coerceIn(1, 5),
                nodeIds = idsJson(listOf(selected.id)), imagePath = photo,
                draftImagePath = Session.draftPath, source = "photo", createdAt = System.currentTimeMillis()
            )
            questionId = App.dao.insertQuestion(q)
            nodeIds = listOf(selected.id)
            phase = "ready"
        } catch (e: Exception) {
            err = e.message ?: "题目确认失败"
            phase = "error"
        } finally {
            busy = false
        }
    }

    LaunchedEffect(Unit) {
        phase = "loading"
        try {
            val g = Prefs.grade().ifBlank { "八上" }
            val photo = Session.problemPath ?: throw AiException("没有题目照片")
            val gradeIdx = gradeIndex(g)
            val allNodes = App.dao.nodes()
            var cands = allNodes.filter { gradeIndex(it.gradeBand) <= gradeIdx }
            if (cands.isEmpty()) cands = allNodes
            if (cands.isEmpty()) throw AiException("知识点库为空，暂时无法归类题目")
            val parsed = Ai.parseProblem(photo, g, cands)
            candidateNodes = cands
            stem = parsed.stem
            answerText = parsed.answer
            problemType = parsed.type
            parsedSubject = parsed.subject
            d0 = parsed.d0
            parseConfidence = parsed.confidence
            nodeIds = parsed.nodeIds
            nodeId = parsed.nodeIds.firstOrNull().orEmpty()
            nodeName = cands.firstOrNull { it.id == nodeId }?.name.orEmpty()
            phase = "confirm"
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
                        Text("AI 正在识别题目…", modifier = Modifier.padding(start = 10.dp), fontSize = 14.sp)
                    }
                }
            }
            "error" -> {}
            "confirm" -> {
                Card2 {
                    Text("核对题目与知识点", fontWeight = FontWeight.Bold, color = CPrimary)
                    Text(
                        "为避免把题目记到错误知识点，开始辅导前请确认识别结果。",
                        fontSize = 12.sp, color = CMuted, modifier = Modifier.padding(top = 4.dp)
                    )
                    Text(
                        "AI 识别把握度：${(parseConfidence * 100).toInt()}%" +
                            if (parseConfidence < 0.65f) "（较低，请仔细核对）" else "（仍请核对）",
                        fontSize = 12.sp, color = if (parseConfidence < 0.65f) CWarn else CMuted,
                        modifier = Modifier.padding(top = 6.dp)
                    )
                    OutlinedTextField(
                        value = stem, onValueChange = { stem = it; err = "" },
                        label = { Text("题干（可修改）") }, modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                        minLines = 3
                    )
                    Text("学科", fontSize = 13.sp, color = CMuted, modifier = Modifier.padding(top = 8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        for ((subject, label) in listOf("math" to "数学", "english" to "英语")) {
                            val selected = parsedSubject == subject
                            if (selected) Button(
                                onClick = { parsedSubject = subject; if (candidateNodes.none { it.id == nodeId && it.subject == subject }) nodeId = ""; candidateSearch = ""; err = "" },
                                modifier = Modifier.weight(1f)
                            ) { Text(label) }
                            else OutlinedButton(
                                onClick = { parsedSubject = subject; if (candidateNodes.none { it.id == nodeId && it.subject == subject }) nodeId = ""; candidateSearch = ""; err = "" },
                                modifier = Modifier.weight(1f)
                            ) { Text(label) }
                        }
                    }
                    Text("难度", fontSize = 13.sp, color = CMuted, modifier = Modifier.padding(top = 8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                        (1..5).forEach { level ->
                            if (d0 == level) Button(
                                onClick = { d0 = level }, modifier = Modifier.weight(1f),
                                contentPadding = PaddingValues(horizontal = 2.dp, vertical = 6.dp)
                            ) { Text("$level") }
                            else OutlinedButton(
                                onClick = { d0 = level }, modifier = Modifier.weight(1f),
                                contentPadding = PaddingValues(horizontal = 2.dp, vertical = 6.dp)
                            ) { Text("$level") }
                        }
                    }
                    OutlinedTextField(
                        value = candidateSearch, onValueChange = { candidateSearch = it },
                        label = { Text("搜索知识点") }, singleLine = true,
                        modifier = Modifier.fillMaxWidth().padding(top = 8.dp)
                    )
                    val matchingNodes = candidateNodes.filter {
                        it.subject == parsedSubject &&
                            (candidateSearch.isBlank() || it.name.contains(candidateSearch.trim(), ignoreCase = true) ||
                                it.module.contains(candidateSearch.trim(), ignoreCase = true))
                    }
                    Text("选择一个知识点", fontSize = 13.sp, color = CMuted, modifier = Modifier.padding(top = 6.dp))
                    matchingNodes.take(20).forEach { candidate ->
                        val chosen = candidate.id == nodeId
                        val label = "${candidate.name} · ${candidate.module} · ${candidate.gradeBand}"
                        if (chosen) Button(
                            onClick = { nodeId = candidate.id; nodeName = candidate.name; err = "" },
                            modifier = Modifier.fillMaxWidth().padding(top = 4.dp)
                        ) { Text(label) }
                        else OutlinedButton(
                            onClick = { nodeId = candidate.id; nodeName = candidate.name; err = "" },
                            modifier = Modifier.fillMaxWidth().padding(top = 4.dp)
                        ) { Text(label) }
                    }
                    if (matchingNodes.isEmpty()) Text("没有匹配项，请换学科或搜索词。", fontSize = 12.sp, color = CMuted)
                    else if (matchingNodes.size > 20) Text("结果较多，请用搜索框缩小范围。", fontSize = 12.sp, color = CMuted)
                    Spacer(Modifier.height(8.dp))
                    Btn("确认并开始辅导", enabled = !busy && stem.isNotBlank() && nodeId.isNotBlank()) {
                        scope.launch { confirmProblem() }
                    }
                    if (busy) Text("正在准备辅导…", fontSize = 12.sp, color = CMuted, modifier = Modifier.padding(top = 6.dp))
                }
            }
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
