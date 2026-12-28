package com.family.tutor

import android.Manifest
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.Alignment
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.semantics.*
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
fun PaperLive(initial:PaperRun, words:Map<Long,VocabWord>, speed:Float, leave:()->Unit, finish:(PaperRun)->Unit) {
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
        Row(Modifier.fillMaxWidth(),Arrangement.SpaceBetween,Alignment.CenterVertically) {
            TextButton(onClick=leave,enabled=phase!="saving"){ Glyph(R.drawable.v3_back);Text("保存退出") }
            if(phase=="playing" || phase=="wait") TextButton(onClick={command("pause")}){ Text("暂停") }
        }
        Column(Modifier.fillMaxWidth().padding(vertical=12.dp),horizontalAlignment=Alignment.CenterHorizontally,
            verticalArrangement=Arrangement.spacedBy(16.dp)){
            Text("${(run.position+1).coerceAtMost(ids.size)} / ${ids.size}",color=CPrimary,fontSize=22.sp)
            Row(Modifier.size(124.dp).background(Tint,CircleShape),horizontalArrangement=Arrangement.Center,
                verticalAlignment=Alignment.CenterVertically) {
                for(h in listOf(12,20,36,22,50,35,14,27,45,30,16)){
                    Box(Modifier.padding(horizontal=2.dp).width(4.dp).height(h.dp).background(CPrimary,CircleShape))
                }
            }
            val title=when(phase){
                "ready"->"准备好纸笔了吗？"
                "playing"->if(slow)"正在慢读" else "正在朗读"
                "wait"->"写好了吗？"
                "error"->"没有听到发音"
                else->"正在保存进度…"
            }
            Text(title,Modifier.semantics { liveRegion=LiveRegionMode.Polite },color=CInk,fontWeight=FontWeight.Bold,fontSize=24.sp)
            Text(when(phase){
                "ready"->if(voice)"说“准备好了”，或点击下面的按钮" else "准备好纸笔后，点击下面的按钮。"
                "playing"->"听两遍，在本子上写下单词。"
                "wait"->if(voice)"写好了，说“可以了”或 OK" else "请用下面的按钮继续。"
                "error"->"请检查系统英语语音包，再试一次。"
                else->""
            },fontSize=LocalReadSize.current,lineHeight=32.sp,textAlign=TextAlign.Center)
            if(phase=="ready" || phase=="wait")Text(if(voice)"正在听你说话" else "语音指令未开启",color=CMuted)
        }
        when(phase){
            "ready"->Btn("我准备好了",icon=R.drawable.v3_audio){command("begin")}
            "error"->Btn("重试"){command("replay")}
            "wait"->{
                Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){
                    Btn("再来一遍",false,modifier=Modifier.weight(1f),icon=R.drawable.v3_audio){command("replay")}
                    Btn("慢一点",false,modifier=Modifier.weight(1f)){command("slow")}
                }
                Btn(if(run.position==ids.lastIndex)"完成听写" else "下一个"){command("next")}
            }
        }
        if(message.isNotEmpty()) Text(message,color=CWarn)
    }
}
