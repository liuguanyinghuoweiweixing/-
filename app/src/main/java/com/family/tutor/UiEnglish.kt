package com.family.tutor

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import kotlinx.coroutines.launch
import java.io.File

@Composable
fun VocabScreen(nav: Nav) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var batches by remember { mutableStateOf(listOf<WordBatch>()) }
    var words by remember { mutableStateOf(listOf<VocabWord>()) }
    var dims by remember { mutableStateOf(mapOf<String, WordDimState>()) }
    var msg by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var parsed by remember { mutableStateOf<List<ParsedWord>?>(null) }
    var manual by remember { mutableStateOf("") }
    var pendingFile by remember { mutableStateOf<File?>(null) }
    var mode by remember { mutableStateOf(WordRules.DIM_SPELL) }

    suspend fun refresh() {
        batches = App.dao.batches()
        words = App.dao.allWords()
        dims = App.dao.allWordDims().associateBy { it.key }
    }

    LaunchedEffect(Unit) { refresh() }

    suspend fun importWords(items: List<ParsedWord>, source: String, title: String) {
        if (items.isEmpty()) { msg = "没有识别到单词"; return }
        val now = System.currentTimeMillis()
        val bid = App.dao.insertBatch(WordBatch(title = title, source = source, createdAt = now))
        var added = 0; var skipped = 0
        for (p in items) {
            val norm = WordRules.norm(p.word)
            if (norm.isBlank()) continue
            val exist = App.dao.wordByNorm(norm)
            if (exist != null) { skipped++; continue }
            App.dao.insertWord(
                VocabWord(
                    word = p.word.trim(), wordNorm = norm, phonetic = p.phonetic, pos = p.pos,
                    meanings = idsJson(listOf(p.meaning.ifBlank { "（无释义）" })),
                    firstBatchId = bid, createdAt = now
                )
            )
            added++
        }
        msg = "导入完成：新增 $added 个词，重复跳过 $skipped 个（汇入已有词条，不重置历史）"
        parsed = null
        refresh()
    }

    val takeList = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        if (ok) {
            val p = pendingFile?.absolutePath ?: return@rememberLauncherForActivityResult
            scope.launch {
                busy = true; msg = ""
                try {
                    val g = Prefs.grade().ifBlank { "八下" }
                    parsed = Ai.parseWordList(p, g)
                    msg = "识别到 ${parsed?.size ?: 0} 个词，请核对后确认导入"
                } catch (e: Exception) { msg = e.message ?: "识别失败" } finally { busy = false }
            }
        }
    }
    val pickList = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        if (uri != null) {
            val p = Files.copyUri(ctx, uri)
            scope.launch {
                busy = true; msg = ""
                try {
                    val g = Prefs.grade().ifBlank { "八下" }
                    parsed = Ai.parseWordList(p, g)
                    msg = "识别到 ${parsed?.size ?: 0} 个词，请核对后确认导入"
                } catch (e: Exception) { msg = e.message ?: "识别失败" } finally { busy = false }
            }
        }
    }

    Page("英语听写", nav) {
        Card2 {
            Text("开始听写", fontWeight = FontWeight.Bold, color = CPrimary)
            val now = System.currentTimeMillis()
            val dueCount = words.count { w ->
                val st = dims["${w.id}|$mode"]
                st == null || (st.dueDate ?: 0L) <= now
            }
            Text("当前模式有 $dueCount 个到期词；不足 10 个时按最近到期时间补齐。", fontSize = 12.sp, color = CMuted, modifier = Modifier.padding(top = 3.dp))
            Spacer(Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                val modes = listOf(WordRules.DIM_SPELL to "拼写", WordRules.DIM_MEANING to "认义", WordRules.DIM_LISTEN to "听辨")
                for ((m, label) in modes) {
                    if (mode == m) Button(onClick = { mode = m }, modifier = Modifier.weight(1f), contentPadding = PaddingValues(horizontal = 6.dp, vertical = 8.dp)) { Text(label, fontSize = 13.sp) }
                    else OutlinedButton(onClick = { mode = m }, modifier = Modifier.weight(1f), contentPadding = PaddingValues(horizontal = 6.dp, vertical = 8.dp)) { Text(label, fontSize = 13.sp) }
                }
            }
            Spacer(Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { Session.batchId = null; Session.dictMode = mode; Session.dictOrder = "list"; nav.push("dictation") }, modifier = Modifier.weight(1f), enabled = words.isNotEmpty()) { Text("按顺序练", fontSize = 14.sp) }
                OutlinedButton(onClick = { Session.batchId = null; Session.dictMode = mode; Session.dictOrder = "random"; nav.push("dictation") }, modifier = Modifier.weight(1f), enabled = words.isNotEmpty()) { Text("随机练", fontSize = 14.sp) }
            }
            if (words.isEmpty()) Text("词库为空，先导入单词表或粘贴几个词。", fontSize = 12.sp, color = CMuted, modifier = Modifier.padding(top = 4.dp))
        }
        Spacer(Modifier.height(8.dp))
        Card2 {
            Text("拍照导入单词表（人教版式词表）", fontWeight = FontWeight.Bold, color = CPrimary)
            Text("拍下课本后的单词表，AI 识别成词库（需联网）。识别后先确认再导入；重复的词会并入已有词条，不重置历史。", fontSize = 12.sp, color = CMuted, modifier = Modifier.padding(top = 4.dp))
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = {
                    val f = Files.newPhotoFile(ctx); pendingFile = f
                    takeList.launch(FileProvider.getUriForFile(ctx, ctx.packageName + ".fileprovider", f))
                }, modifier = Modifier.weight(1f), enabled = !busy) { Text("拍照识别") }
                OutlinedButton(onClick = { pickList.launch("image/*") }, modifier = Modifier.weight(1f), enabled = !busy) { Text("从相册选") }
            }
            if (busy) Row(Modifier.padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                Text(" 正在识别…", fontSize = 13.sp, color = CMuted)
            }
        }
        parsed?.let { list ->
            Spacer(Modifier.height(8.dp))
            Card2 {
                Text("识别结果（请核对；误识别的词可稍后手动改正，或取消重拍）", fontWeight = FontWeight.Bold, color = CPrimary, fontSize = 14.sp)
                Text("共 ${list.size} 个词", fontSize = 12.sp, color = CMuted)
                for (w in list.take(12)) Text("· ${w.word} ${w.pos} ${w.meaning}", fontSize = 13.sp, color = CInk)
                if (list.size > 12) Text("… 其余 ${list.size - 12} 个略", fontSize = 12.sp, color = CMuted)
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { scope.launch { importWords(list, "photo", "照片导入 ${fmtTime(System.currentTimeMillis())}") } }, modifier = Modifier.weight(1f)) { Text("确认导入") }
                    OutlinedButton(onClick = { parsed = null; msg = "" }, modifier = Modifier.weight(1f)) { Text("取消") }
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        Card2 {
            Text("手动粘贴导入（断网 / 无 Key 也能用）", fontWeight = FontWeight.Bold, color = CPrimary, fontSize = 14.sp)
            OutlinedTextField(
                value = manual, onValueChange = { manual = it },
                label = { Text("每行一个词：word 中文释义（可带音标/词性）") },
                modifier = Modifier.fillMaxWidth().padding(top = 4.dp), minLines = 3
            )
            Spacer(Modifier.height(6.dp))
            OutlinedButton(onClick = {
                val items = manual.lines().mapNotNull { line ->
                    val t = line.trim()
                    if (t.isBlank()) return@mapNotNull null
                    val firstWs = t.indexOfFirst { it.isWhitespace() || it == ',' || it == '\t' }
                    if (firstWs <= 0) ParsedWord(t, "", "", "") else ParsedWord(t.substring(0, firstWs).trim(), "", "", t.substring(firstWs + 1).trim().trimStart(',', ' '))
                }
                if (items.isEmpty()) msg = "请先粘贴内容" else scope.launch { importWords(items, "manual", "手动导入 ${fmtTime(System.currentTimeMillis())}") }
            }, modifier = Modifier.fillMaxWidth()) { Text("解析并导入") }
        }
        if (msg.isNotBlank()) Text(msg, fontSize = 13.sp, color = CInk, modifier = Modifier.padding(top = 6.dp))
        Spacer(Modifier.height(10.dp))
        Card2 {
            Text("词库（${words.size} 词，${batches.size} 个批次）", fontWeight = FontWeight.Bold, color = CPrimary)
            val now = System.currentTimeMillis()
            val dueCount = words.count { w ->
                listOf(WordRules.DIM_MEANING, WordRules.DIM_LISTEN, WordRules.DIM_SPELL).any { d ->
                    val st = dims["${w.id}|$d"]
                    st == null || (st.dueDate ?: 0L) <= now
                }
            }
            Text("当前可练 $dueCount 个词。按词计，不按「单元」：每次拍照是一个「本次」批次。", fontSize = 12.sp, color = CMuted)
            val preview = words.take(8)
            for (w in preview) {
                val meanings = parseIds(w.meanings).firstOrNull() ?: ""
                Text("· ${w.word}  $meanings", fontSize = 13.sp, color = CInk, modifier = Modifier.padding(top = 2.dp))
            }
            if (words.size > preview.size) Text("… 共 ${words.size} 词", fontSize = 12.sp, color = CMuted)
        }
        Spacer(Modifier.height(10.dp))
    }
}

@Composable
fun DictationScreen(nav: Nav) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var phase by remember { mutableStateOf("loading") }
    var words by remember { mutableStateOf(listOf<VocabWord>()) }
    var idx by remember { mutableStateOf(0) }
    val mode = Session.dictMode
    var input by remember { mutableStateOf("") }
    var options by remember { mutableStateOf(listOf<String>()) }
    var correctIdx by remember { mutableStateOf(-1) }
    var answered by remember { mutableStateOf(false) }
    var wasCorrect by remember { mutableStateOf(false) }
    var replays by remember { mutableStateOf(0) }
    var correctCount by remember { mutableStateOf(0) }
    var msg by remember { mutableStateOf("") }
    var cmdHandler by remember { mutableStateOf<(String) -> Unit>({}) }
    var micGranted by remember {
        mutableStateOf(ContextCompat.checkSelfPermission(ctx, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED)
    }
    var permissionAsked by remember { mutableStateOf(false) }
    var voiceStatus by remember { mutableStateOf("") }
    var voiceListener by remember { mutableStateOf<VoiceCommandListener?>(null) }
    var ttsPlaying by remember { mutableStateOf(false) }
    var ttsGeneration by remember { mutableIntStateOf(0) }
    val micPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        micGranted = granted
        voiceStatus = if (granted) "" else "未授予麦克风权限，语音指令关闭；屏幕按钮仍可使用。"
    }

    suspend fun prepare() {
        val w = words.getOrNull(idx) ?: return
        input = ""; answered = false; wasCorrect = false; replays = 0; msg = ""
        if (mode == WordRules.DIM_MEANING) {
            val correct = parseIds(w.meanings).firstOrNull() ?: "（无释义）"
            val others = words.filter { it.id != w.id }.mapNotNull { parseIds(it.meanings).firstOrNull() }
                .filter { it != correct }.distinct().shuffled().take(3)
            val opts = (listOf(correct) + others).shuffled()
            options = opts; correctIdx = opts.indexOf(correct)
        } else if (mode == WordRules.DIM_LISTEN) {
            val correct = w.word
            val others = words.filter { it.id != w.id }.map { it.word }.filter { it != correct }.distinct().shuffled().take(3)
            val opts = (listOf(correct) + others).shuffled()
            options = opts; correctIdx = opts.indexOf(correct)
        } else {
            options = emptyList(); correctIdx = -1
        }
    }

    suspend fun answer(correct: Boolean) {
        val w = words.getOrNull(idx) ?: return
        val dim = mode
        val key = "${w.id}|$dim"
        val old = App.dao.wordDim(w.id, dim) ?: WordDimState(key = key, wordId = w.id, dim = dim)
        val updated = WordRules.applyAnswer(old, correct, System.currentTimeMillis(), replays)
        App.dao.upsertWordDim(updated)
        answered = true; wasCorrect = correct
        if (correct) correctCount += 1
        val ansText = when (mode) {
            WordRules.DIM_MEANING -> "正确意思：${parseIds(w.meanings).firstOrNull() ?: ""}"
            WordRules.DIM_LISTEN -> "正确单词：${w.word}"
            else -> "正确拼写：${w.word}"
        }
        msg = if (correct) "✓ 正确！${if (replays > 0) "（用了 ${replays} 次重听，只记较弱证据）" else ""}" else "✗ 不对。$ansText —— 先看正确写法并跟读，再记住它，下次还会遇到。"
    }

    fun speakWord(rate: Float = 1f) {
        val w = words.getOrNull(idx) ?: return
        val generation = ++ttsGeneration
        ttsPlaying = true
        voiceListener?.pauseForSpeech()
        Tts.speak(ctx, w.word, rate) {
            if (generation == ttsGeneration) {
                ttsPlaying = false
                voiceListener?.resumeAfterSpeech()
            }
        }
    }

    fun goNext() {
        if (idx + 1 < words.size) {
            idx += 1
            scope.launch { prepare() }
        } else phase = "finished"
    }

    fun submitSpell() {
        val w = words.getOrNull(idx) ?: return
        if (input.isBlank() || answered) return
        val ok = WordRules.norm(input) == w.wordNorm
        scope.launch { answer(ok) }
    }

    // 进入页面：加载词、排序
    LaunchedEffect(Unit) {
        App.init(ctx)
        var list = App.dao.allWords()
        Session.batchId?.let { bid -> list = list.filter { it.firstBatchId == bid } }
        val selected = WordRules.selectWords(list, App.dao.allWordDims(), mode, System.currentTimeMillis())
        words = if (Session.dictOrder == "random") selected.shuffled() else selected
        if (words.isEmpty()) { phase = "empty" } else { phase = "running"; prepare() }
    }

    // 读词：每道题开始时自动播报
    LaunchedEffect(idx, phase, mode) {
        if (phase == "running" && mode != WordRules.DIM_MEANING) speakWord()
    }

    LaunchedEffect(phase, mode, micGranted, permissionAsked) {
        if (phase == "running" && mode != WordRules.DIM_MEANING && !micGranted && !permissionAsked) {
            permissionAsked = true
            micPermission.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    // 语音指令回调（每次重组更新处理函数）
    cmdHandler = { cmd ->
        if (phase == "running") {
            when (cmd) {
                "replay", "slow" -> if (!answered) {
                    replays += 1
                    speakWord(if (cmd == "slow") 0.65f else 1f)
                }
                "next" -> {
                    if (answered) goNext() else if (mode == WordRules.DIM_SPELL) submitSpell()
                }
                "skip" -> if (!answered) scope.launch { answer(false) }
            }
        }
    }

    DisposableEffect(micGranted, phase, mode) {
        if (!micGranted || phase != "running" || mode == WordRules.DIM_MEANING) {
            voiceListener = null
            if (!micGranted) voiceStatus = "未授予麦克风权限，语音指令关闭；屏幕按钮仍可使用。"
            onDispose { }
        } else {
            val listener = VoiceCommandListener(ctx) { c -> cmdHandler(c) }
            val available = listener.start()
            if (available) {
                voiceListener = listener
                voiceStatus = ""
                if (ttsPlaying) listener.pauseForSpeech()
            } else {
                voiceListener = null
                voiceStatus = "设备未提供语音识别服务；屏幕按钮仍可使用。"
            }
            onDispose {
                listener.destroy()
                if (voiceListener === listener) voiceListener = null
                Tts.stop()
            }
        }
    }

    Page("听写", nav) {
        when (phase) {
            "loading" -> CircularProgressIndicator(Modifier.size(26.dp))
            "empty" -> Card2 {
                Text("词库为空。先回到听写页导入单词表或粘贴单词。", fontSize = 14.sp, color = CInk)
                Spacer(Modifier.height(8.dp))
                Btn("返回", primary = false) { nav.pop() }
            }
            "finished" -> Card2 {
                Text("本次听写完成", fontWeight = FontWeight.Bold, color = CPrimary, fontSize = 17.sp)
                Text("共 ${words.size} 个词 · 答对 $correctCount 个 · 答错的词已进入回炉流程", fontSize = 14.sp, color = CInk, modifier = Modifier.padding(top = 6.dp))
                Spacer(Modifier.height(10.dp))
                Btn("返回词库") { nav.pop() }
                Spacer(Modifier.height(6.dp))
                Btn("回首页", primary = false) { nav.home() }
            }
            else -> {
                val w = words.getOrNull(idx)
                if (w == null) { CircularProgressIndicator(Modifier.size(24.dp)) } else {
                    Text("第 ${idx + 1} / ${words.size} 题 · 模式：${when (mode) { WordRules.DIM_MEANING -> "认义"; WordRules.DIM_LISTEN -> "听辨"; else -> "拼写" }}", fontSize = 13.sp, color = CMuted)
                    Spacer(Modifier.height(8.dp))
                    if (mode == WordRules.DIM_MEANING) {
                        Card2 {
                            Text(w.word, fontSize = 28.sp, fontWeight = FontWeight.Bold, color = CPrimary)
                            Text("它的意思是？", fontSize = 13.sp, color = CMuted)
                        }
                    } else {
                        Card2 {
                            Text(if (mode == WordRules.DIM_SPELL) "🔊 听发音，写出这个单词" else "🔊 听发音，选出你听到的单词", fontSize = 15.sp, color = CInk)
                            Text("没听清可以说「再来一遍 / 慢一点」", fontSize = 12.sp, color = CMuted, modifier = Modifier.padding(top = 4.dp))
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    if (!answered) {
                        if (mode == WordRules.DIM_SPELL) {
                            OutlinedTextField(
                                value = input, onValueChange = { input = it },
                                label = { Text("写出单词") }, singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            Spacer(Modifier.height(8.dp))
                            Btn("提交（或说「可以了 / 下一个」）") { submitSpell() }
                        } else {
                            options.forEachIndexed { i, opt ->
                                OutlinedButton(onClick = { scope.launch { answer(i == correctIdx) } }, modifier = Modifier.fillMaxWidth().padding(bottom = 6.dp)) {
                                    Text(opt, fontSize = 16.sp)
                                }
                            }
                        }
                        Spacer(Modifier.height(10.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(onClick = { replays += 1; speakWord() }, modifier = Modifier.weight(1f), enabled = mode != WordRules.DIM_MEANING) { Text("再来一遍", fontSize = 13.sp) }
                            OutlinedButton(onClick = { replays += 1; speakWord(0.65f) }, modifier = Modifier.weight(1f), enabled = mode != WordRules.DIM_MEANING) { Text("慢一点", fontSize = 13.sp) }
                            OutlinedButton(onClick = { scope.launch { answer(false) } }, modifier = Modifier.weight(1f)) { Text("跳过", fontSize = 13.sp) }
                        }
                    } else {
                        Card2 {
                            Text(msg, fontSize = 15.sp, color = if (wasCorrect) COk else CWarn)
                            Spacer(Modifier.height(8.dp))
                            Btn("下一个（或说「下一个」）") { goNext() }
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    Text(if (voiceStatus.isNotBlank()) voiceStatus else "TTS 播报期间麦克风会关闭。语音指令：下一个 / 再来一遍 / 慢一点 / 跳过。",
                        fontSize = 11.sp, color = CMuted)
                }
            }
        }
    }
}
