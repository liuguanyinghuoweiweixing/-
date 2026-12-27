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
import androidx.room.withTransaction
import java.io.File

@Composable
fun VocabScreen(nav:Nav) {
    var mode by remember { mutableStateOf(Session.dictMode) }
    var batches by remember { mutableStateOf(emptyList<WordBatch>()) }
    var batch by remember { mutableStateOf<Long?>(null) }
    var expanded by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { batches=App.dao.batches() }
    Page("辅助练习",nav) {
        Card2 {
            Text("选一种练习",color=CPrimary,fontWeight=FontWeight.Bold)
            for ((m,label) in listOf(WordRules.DIM_SPELL to "听音拼写",WordRules.DIM_MEANING to "看词认义",WordRules.DIM_LISTEN to "听音选词")) {
                Btn(label,primary=mode==m) { mode=m }
            }
            Box {
                TextButton(onClick={expanded=true}) { Text("词组："+(batches.find { it.id==batch }?.title ?: "全部单词")+" ▾") }
                DropdownMenu(expanded=expanded,onDismissRequest={expanded=false}) {
                    DropdownMenuItem(text={Text("全部单词")},onClick={batch=null;expanded=false})
                    batches.forEach { b-> DropdownMenuItem(text={Text(b.title)},onClick={batch=b.id;expanded=false}) }
                }
            }
            if (batches.isEmpty()) Btn("先去我的词库") { nav.push("shelf") }
            else for ((order,label) in listOf("list" to "按顺序练习","random" to "随机练习")) {
                Btn(label,primary=order=="list") {
                    Session.batchId=batch;Session.dictMode=mode;Session.dictOrder=order;nav.push("dictation")
                }
            }
            Text("练习单独记录，不影响纸笔错词复习。",color=CMuted)
        }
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
    val session = remember { java.util.UUID.randomUUID().toString() }
    var saving by remember { mutableStateOf(false) }
    var input by remember { mutableStateOf("") }
    var options by remember { mutableStateOf(listOf<String>()) }
    var correctIdx by remember { mutableStateOf(-1) }
    var answered by remember { mutableStateOf(false) }
    var wasCorrect by remember { mutableStateOf(false) }
    var replays by remember { mutableStateOf(0) }
    var correctCount by remember { mutableStateOf(0) }
    var msg by remember { mutableStateOf("") }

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
        if (saving || answered) return
        saving = true
        try {
        val dim = mode
        val key = "${w.id}|$dim"
        val old = App.dao.wordDim(w.id, dim) ?: WordDimState(key = key, wordId = w.id, dim = dim)
        val updated = WordRules.applyAnswer(old, correct, System.currentTimeMillis(), replays)
        App.db.withTransaction {
            App.dao.upsertWordDim(updated)
            App.dao.addResults(listOf(WordResult(ts=System.currentTimeMillis(),wordId=w.id,mode=mode,correct=correct,session=session,via="辅助练习")))
        }
        answered = true; wasCorrect = correct
        if (correct) correctCount += 1
        val ansText = when (mode) {
            WordRules.DIM_MEANING -> "正确意思：${parseIds(w.meanings).firstOrNull() ?: ""}"
            WordRules.DIM_LISTEN -> "正确单词：${w.word}"
            else -> "正确拼写：${w.word}"
        }
        val skill = Skill.entries.first { it.mode == mode }
        msg = if (correct) "这次答对了！你认出了 ${w.word}。" else "$ansText。下一步：${skill.child}"
        } catch (e: Exception) { voiceStatus = "未保存，请重试。" }
        finally { saving = false }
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
        if(!answered || phase!="running") return
        answered=false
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
        Session.batchId?.let { bid ->
            val ids=App.dao.groups().filter { it.batchId==bid }.map { it.wordId }.toSet()
            list = list.filter { it.id in ids }
        }
        if (mode == WordRules.DIM_MEANING) list = list.filter { parseIds(it.meanings).firstOrNull().orEmpty() !in listOf("", "（无释义）") }
        if (mode != WordRules.DIM_SPELL && list.distinctBy { if(mode==WordRules.DIM_MEANING) parseIds(it.meanings).firstOrNull() else it.wordNorm }.size < 2) {
            phase = "empty"; return@LaunchedEffect
        }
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
    val cmdHandler by rememberUpdatedState<(String) -> Unit> { cmd ->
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

    DisposableEffect(Unit){ onDispose { Tts.stop() } }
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
                Text("请先导入词表。选择题需要至少两个不同的有效选项。", fontSize = 14.sp, color = CInk)
                Spacer(Modifier.height(8.dp))
                Btn("返回", primary = false) { nav.pop() }
            }
            "finished" -> Card2 {
                Text("本次听写完成", fontWeight = FontWeight.Bold, color = CPrimary, fontSize = 17.sp)
                Text("共 ${words.size} 个词 · 答对 $correctCount 个 · ${if(correctCount==words.size) "这轮全部做对了！" else Skill.entries.first { it.mode==mode }.child}", fontSize = 14.sp, color = CInk, modifier = Modifier.padding(top = 6.dp))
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
