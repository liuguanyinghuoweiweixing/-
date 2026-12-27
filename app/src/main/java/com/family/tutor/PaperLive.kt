package com.family.tutor

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import kotlinx.coroutines.launch

@Composable
fun PaperLive(initial:PaperRun, words:Map<Long,VocabWord>, speed:Float, finish:(PaperRun)->Unit) {
    val context=LocalContext.current
    val scope=rememberCoroutineScope()
    val life=LocalLifecycleOwner.current.lifecycle
    var run by remember { mutableStateOf(initial) }
    val ids=remember { initial.ids() }
    var phase by remember { mutableStateOf("ready") }
    var slow by remember { mutableStateOf(false) }
    var voice by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("") }
    var mic by remember { mutableStateOf(ContextCompat.checkSelfPermission(context,Manifest.permission.RECORD_AUDIO)==PackageManager.PERMISSION_GRANTED) }
    val ask=rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { mic=it }
    LaunchedEffect(Unit) { Tts.init(context); if(!mic) ask.launch(Manifest.permission.RECORD_AUDIO) }
    fun read() {
        phase="playing"
        val w=words.getValue(ids[run.position]).word
        val rate=if(slow) .6f else speed
        val failed={ phase="error" }
        Tts.speak(context,w,rate,failed) {
            Tts.speak(context,w,rate,failed) { phase="wait" }
        }
    }
    fun command(cmd:String) {
        when {
            cmd=="pause" -> { Tts.stop();phase="ready" }
            phase=="ready" && cmd=="begin" -> read()
            phase=="error" && cmd=="replay" -> read()
            phase!="wait" -> return
            cmd=="slow" || cmd=="replay" -> { if(cmd=="slow") slow=true;read() }
            cmd=="next" -> {
                phase="saving"
                scope.launch {
                    val done=run.position+1==ids.size
                    val next=run.copy(position=run.position+1,status=if(!done) "running" else if(run.replacementFor==null) "pending" else "recheck")
                    try {
                        App.dao.updatePaper(next)
                        run=next;slow=false
                        if(done) finish(next)
                        else if(life.currentState.isAtLeast(Lifecycle.State.RESUMED)) read() else phase="ready"
                    } catch(e:Exception) { message="进度保存失败，请再试一次";phase="wait" }
                }
            }
        }
    }
    val handler by rememberUpdatedState<(String)->Unit> { command(it) }
    var foreground by remember { mutableStateOf(life.currentState.isAtLeast(Lifecycle.State.RESUMED)) }
    DisposableEffect(life) {
        val observer=LifecycleEventObserver { _,event->
            if(event==Lifecycle.Event.ON_PAUSE){ foreground=false;Tts.stop();if(phase!="saving")phase="ready" }
            if(event==Lifecycle.Event.ON_RESUME) foreground=true
        }
        life.addObserver(observer)
        onDispose { life.removeObserver(observer);Tts.stop() }
    }
    DisposableEffect(phase,foreground,mic) {
        val listener=if(mic && foreground && phase in setOf("ready","wait")) VoiceCommandListener(context) {
            if(foreground) handler(it)
        } else null
        voice=runCatching { listener?.start()==true }.getOrDefault(false)
        onDispose { listener?.destroy() }
    }
    Card2 {
        Text("第 ${(run.position+1).coerceAtMost(ids.size)} / ${ids.size} 个词",style=MaterialTheme.typography.headlineSmall)
        Spacer(Modifier.height(16.dp))
        when (phase) {
            "ready" -> {
                Text(if(voice) "准备好纸笔，说「准备好了」。" else "准备好纸笔后，点击下方按钮。")
                Btn("我准备好了") { command("begin") }
            }
            "playing" -> { Text("正在读两遍，慢慢写。");Btn("暂停",false){command("pause")} }
            "wait" -> {
                Text(if(voice) "正在听你说话 · 写完说「可以了」或 OK" else "语音指令不可用，请用按钮继续。")
                Btn(if(run.position==ids.lastIndex) "完成听写" else "下一个") { command("next") }
                Btn("再来一遍",false) { command("replay") }
                Btn("慢一点",false) { command("slow") }
                Btn("暂停",false) { command("pause") }
            }
            "error" -> { Text("没有成功朗读，请检查系统英语语音包。");Btn("重试"){command("replay")} }
            else -> Text("正在保存进度…")
        }
        Text(message.ifEmpty { "退出后可以从这个词继续。" },color=CMuted)
    }
}
