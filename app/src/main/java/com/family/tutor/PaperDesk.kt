package com.family.tutor

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.room.withTransaction
import java.io.File
import java.time.LocalDate
import kotlinx.coroutines.*

fun preparePaper(nav:Nav,ids:List<Long>,replacement:Long?=null) {
    if(ids.isEmpty()) return
    Session.selected=ids.distinct();Session.replace=replacement
    nav.push("prepare")
}

@Composable
fun ParentPending() {
    var items by remember { mutableStateOf(emptyList<PaperRun>()) }
    var release by remember { mutableStateOf<PaperRun?>(null) }
    val scope=rememberCoroutineScope()
    suspend fun refresh(){ items=App.dao.papers().filter { it.status=="pending" } }
    LaunchedEffect(Unit) { refresh() }
    if(items.isNotEmpty()) Card2 {
        Text("当前待检查 · ${items.size} 次",fontWeight=FontWeight.Bold)
        items.forEach { r->Btn("${fmtTime(r.started)} · ${r.ids().size} 词 · 解除待办",false){release=r} }
    }
    release?.let { r ->
        AlertDialog(onDismissRequest={release=null},title={Text("解除这一条待检查？")},
            text={Text("仅在听写本丢失等无法核对时使用。原记录保留，标为未核对，不计成绩。")},
            confirmButton={TextButton(onClick={
                release=null
                scope.launch {
                    App.db.withTransaction { if(App.dao.paper(r.id)?.status=="pending") App.dao.voidPaper(r.id) }
                    refresh()
                }
            }) { Text("确认解除") }},dismissButton={TextButton(onClick={release=null}){Text("取消")}})
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PaperDesk(nav: Nav) {
    val route=nav.stack.last().name
    val scope=rememberCoroutineScope()
    val ctx=LocalContext.current
    var words by remember { mutableStateOf(emptyMap<Long,VocabWord>()) }
    var runs by remember { mutableStateOf(emptyList<PaperRun>()) }
    var speed by remember { mutableFloatStateOf(.87f) }
    var shuffle by remember { mutableStateOf(false) }
    var options by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var loaded by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf("") }
    var bad by remember { mutableStateOf(emptySet<Long>()) }
    var proceed by remember { mutableStateOf<(() -> Unit)?>(null) }
    val run=Session.paper
    val pending=runs.filter { it.status=="pending" }
    fun gate(action:()->Unit) {
        if(pending.isEmpty()) action() else proceed=action
    }
    fun resume(r:PaperRun) { Session.paper=r;nav.push(if(r.waiting()) "donePaper" else "paper") }
    LaunchedEffect(route){
        words=App.dao.allWords().associateBy { it.id };runs=App.dao.papers()
        speed=App.dao.setting("paperRate")?.toFloatOrNull() ?: .87f
        shuffle=App.dao.setting("paperRandom")=="true"
        loaded=true
    }
    fun save(block:suspend ()->Unit) {
        if(busy)return
        busy=true
        scope.launch {
            try { block() } catch(e:Exception) { error=e.message ?: "请重试" } finally { busy=false }
        }
    }
    proceed?.let { action ->
        AlertDialog(onDismissRequest={proceed=null},title={Text("还有 ${pending.size} 次待检查")},
            text={Text(if(pending.size>=3) "先核对其中一次，或补听丢失的听写本。" else "先核对上次写的词吗？")},
            confirmButton={TextButton(onClick={proceed=null;nav.push("queue")}){Text("现在检查")}},
            dismissButton={TextButton(onClick={proceed=null;if(pending.size<3)action()}){Text(if(pending.size>=3)"返回" else "先开始听写")}})
    }
    DisposableEffect(route) { onDispose { Tts.stop() } }
    if(options) ModalBottomSheet(onDismissRequest={options=false;Tts.stop()}) {
        Column(Modifier.padding(18.dp)) {
            Text("听写设置 · 每词读两遍")
            Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                listOf("按顺序","随机").forEachIndexed { i,label ->
                    Choice(label,shuffle==(i==1),modifier=Modifier.weight(1f)) {
                        shuffle=i==1;scope.launch{Prefs.set("paperRandom",shuffle.toString())}
                    }
                }
            }
            Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                for((rate,t) in listOf(.6f to "慢速",.87f to "正常",1.05f to "稍快")){
                    Choice(t,speed==rate,modifier=Modifier.weight(1f)) {
                        speed=rate;scope.launch{Prefs.set("paperRate",rate.toString())}
                    }
                }
            }
            Btn("试听第一个词",false){ words[Session.selected.first()]?.let { Tts.speak(ctx,it.word,speed) } }
            Btn("完成"){Tts.stop();options=false}
        }
    }
    val title=when(route){
        "shelf"->"我的词库";"prepare"->"本次听写准备";"paper"->"纸笔听写";"queue"->"待检查"
        "donePaper"->"本次听写完成";"selfCheck"->"自己核对";"paperResult"->"听写结果";else->"英语听写"
    }
    Page(title,nav) {
        if(!loaded){CircularProgressIndicator();return@Page}
        if(error.isNotBlank()) Text(error,color=CWarn)
        when(route){
            "vocab" -> {
                LaunchPanel(true,{gate { nav.push("captureList") }})
                runs.filter { it.status=="running" }.forEach { r->
                    Entry("继续上次听写 · ${r.position}/${r.ids().size}",
                        fmtTime(r.started)+" · 从第 ${r.position+1} 个词继续",R.drawable.v3_play){resume(r)}
                    Btn("从头开始",false){ save {
                        val fresh=r.copy(position=0)
                        App.dao.updatePaper(fresh)
                        resume(fresh)
                    } }
                }
                if(pending.isNotEmpty()) Entry("待检查 · ${pending.size} 次","拍照检查或自己核对",R.drawable.v3_clock){nav.push("queue")}
                PairLayout(LocalDisplayWidth.current>720.dp,left={
                    Entry("辅助练习","拼写、认义、听音选词",R.drawable.v3_english){nav.push("aux")}
                },right={
                    Entry("我的词库","找单词、看记录、复习错词",R.drawable.v3_book,warm=true){nav.push("shelf")}
                })
            }
            "queue" -> for(r in pending) Card2(Modifier.padding(bottom=10.dp)){
                Text("${fmtTime(r.started)} · ${r.ids().size} 个词")
                Btn("现在检查"){resume(r)}
                val replacement=runs.find { it.replacementFor==r.id && it.status!="void" }
                Btn(if(replacement==null) "本子丢了，重新听写" else "继续补听或检查",false){
                    if(replacement!=null) resume(replacement) else preparePaper(nav,r.ids(),r.id)
                }
            }
            "shelf" -> WordShelf(words,runs){ ids->gate { preparePaper(nav,ids) } }
            "prepare" -> {
                Card2 {
                    Session.selected.forEachIndexed { i,id->
                        if(i>0) HorizontalDivider(color=CBorder)
                        words[id]?.let { word->
                            Row(Modifier.fillMaxWidth().padding(vertical=8.dp),horizontalArrangement=Arrangement.spacedBy(12.dp)){
                                Text((i+1).toString(),color=CMuted)
                                Text(word.word,Modifier.weight(1f),fontWeight=FontWeight.Bold,fontSize=LocalReadSize.current)
                                Text(parseIds(word.meanings).firstOrNull().orEmpty(),Modifier.weight(.8f),color=CMuted)
                            }
                        }
                    }
                }
                Row(horizontalArrangement=Arrangement.spacedBy(10.dp)){
                Btn("开始听写",enabled=!busy,modifier=Modifier.weight(1.55f),icon=R.drawable.v3_english){ save {
                    val ids=if(shuffle)Session.selected.shuffled() else Session.selected
                    val fresh=PaperRun(started=System.currentTimeMillis(),wordIds=idsJson(ids.map { it.toString() }),replacementFor=Session.replace)
                    val id=App.dao.insertPaper(fresh)
                    Session.paper=fresh.copy(id=id)
                    nav.desk();nav.push("paper")
                }}
                Btn("设置",false,!busy,Modifier.weight(1f),R.drawable.v3_settings){options=true}
                }
            }
            "paper" -> if(run!=null) PaperLive(run,words,speed,{nav.desk()}){ finished->
                Session.paper=finished;nav.desk();nav.push("donePaper")
            }
            "donePaper" -> Card2 {
                Section("写完啦！现在来核对一下。",R.drawable.v3_check)
                Btn("拍照检查听写本",icon=R.drawable.v3_camera){nav.push("capturePaper")}
                Btn("自己核对",false){nav.push("selfCheck")}
                Btn("稍后处理",false){nav.desk()}
            }
            "selfCheck" -> if(run!=null) Card2 {
                Text("只点写错的词，再点一次可取消。")
                run.ids().forEach { id->
                    Btn(words.getValue(id).word + if(id in bad)" · 已标错" else "",id in bad) {
                        bad=if(id in bad)bad-id else bad+id
                    }
                }
                Btn("确认 · 正确 ${run.ids().size-bad.size} 个，错误 ${bad.size} 个",enabled=!busy){save{
                    Session.paper=checkPaper(run,bad,"自己核对")
                    nav.desk();nav.push("paperResult")
                }}
            }
            "paperResult" -> if(run!=null) Card2 {
                Text("写对 ${run.ids().size-run.missed().size} / ${run.ids().size} 个词。",color=COk)
                if(run.missed().isNotEmpty()) {
                    Text("本次错词："+run.missed().joinToString("、") { words.getValue(it).word })
                    Btn("只重听这些词"){gate{preparePaper(nav,run.missed())}}
                } else Text("全部写对了！隔一天再试试。")
                Btn("查看成长",false){nav.push("growth")}
                Btn("完成",false){nav.desk()}
            }
        }
    }
}

@Composable
fun WordShelf(words:Map<Long,VocabWord>,runs:List<PaperRun>,practice:(List<Long>)->Unit){
    var batches by remember { mutableStateOf(emptyList<WordBatch>()) }
    var links by remember { mutableStateOf(emptyList<WordGroup>()) }
    var due by remember { mutableStateOf(emptySet<Long>()) }
    var title by remember { mutableStateOf("") }
    var unit by remember { mutableStateOf("") }
    var text by remember { mutableStateOf("") }
    var form by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf("") }
    var selected by remember { mutableStateOf<String?>(null) }
    var book by remember { mutableStateOf<String?>(null) }
    val scope=rememberCoroutineScope()
    val today=LocalDate.now()
    val ctx=LocalContext.current
    suspend fun refresh(){
        batches=App.dao.batches()
        links=App.dao.groups()
        due=dueWords(App.dao.wordResults())
    }
    var all by remember { mutableStateOf(words) }
    LaunchedEffect(Unit){refresh()}
    val picker=rememberLauncherForActivityResult(ActivityResultContracts.GetContent()){ uri->
        if(uri!=null) scope.launch {
            runCatching { withContext(Dispatchers.IO) { ctx.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }.orEmpty() } }
                .onSuccess { text=it }.onFailure { error="读取失败，请粘贴词表。" }
        }
    }
    fun idsFor(group:List<WordBatch>)=links.filter { link->group.any { it.id==link.batchId } }.map { it.wordId }.distinct()
    val books=batches.filter { it.source=="unit" }.groupBy { it.title.substringBefore(" · ") }
    val calendar=batches.filter { it.source!="unit" }.groupBy { localDay(it.createdAt) }
    val dates=(calendar.keys+runs.map { localDay(it.started) }+today).sortedDescending()
    val groups=linkedMapOf<String,List<Long>>()
    fun idsAt(date:LocalDate)=(idsFor(calendar[date].orEmpty())+runs.filter { localDay(it.started)==date }.flatMap { it.ids() }).distinct()
    groups["今天"]=idsAt(today)
    groups["近 7 天"]=dates.filter { it>today.minusDays(7) }.flatMap { idsAt(it) }.distinct()
    groups["待巩固"]=due.toList()
    for(date in dates.filter { it!=today }) groups[date.toString()]=idsAt(date)
    val first=dates.last()
    val weeks=dates.groupBy { java.time.temporal.ChronoUnit.DAYS.between(first,it)/7 }
    for((number,days) in weeks) {
        val start=first.plusWeeks(number)
        groups["七天组 · $start"]=days.flatMap { idsAt(it) }.distinct()
    }
    val units=books[book].orEmpty().groupBy { it.title }.mapValues { idsFor(it.value) }
    groups.putAll(units)
    if(books.isNotEmpty()) groups["课外词汇"]=all.keys.filter { it !in idsFor(books.values.flatten()) }
    val group=selected
    if(group!=null){
        val ids=groups[group].orEmpty()
        val from=when {
            group=="今天"->today
            group=="近 7 天"->today.minusDays(6)
            group.startsWith("七天组 · ")->LocalDate.parse(group.substringAfter(" · "))
            else->runCatching { LocalDate.parse(group) }.getOrNull()
        }
        val to=from?.plusDays(if(group=="近 7 天" || group.startsWith("七天组")) 6 else 0)
        Card2 {
            Btn("返回词组",false){selected=null}
            Text("$group · ${ids.size} 词",fontWeight=FontWeight.Bold)
            if(ids.isNotEmpty()) Btn("再听写这组"){practice(ids)}
            val errors=due.filter { it in ids || group=="近 7 天" }
            if(errors.isNotEmpty())Btn("复习错词 · ${errors.size} 词",false){practice(errors)}
            for(id in ids) all[id]?.let { w->
                TextButton(onClick={Tts.speak(ctx,w.word)}) {
                    Text("${w.word}   ${parseIds(w.meanings).firstOrNull().orEmpty()}"+if(id in due)" · 待巩固" else "")
                }
            }
            Text("每日听写记录",fontWeight=FontWeight.Bold)
            for(r in runs) {
                val date=localDay(r.started)
                if(from!=null && (date<from || date>to!!))continue
                val subset=r.ids().intersect(ids.toSet())
                if(subset.isEmpty())continue
                val missed=r.missed().filter { it in subset }
                Text("${fmtTime(r.started)} · ${subset.size} 词 · "+if(r.status=="done") "${r.via} · 错 ${missed.size} 词" else r.caption())
                Text(subset.joinToString("、") { all[it]?.word.orEmpty()+if(it in missed)"（错）" else "" }, color=CMuted)
            }
        }
    } else if(form) Card2 {
        Text("导入单元或词表",fontWeight=FontWeight.Bold)
        OutlinedTextField(title,{title=it},label={Text("课本名（留空则按日期保存）")})
        if(title.isNotBlank())OutlinedTextField(unit,{unit=it},label={Text("单元名，如 Unit 1")})
        OutlinedTextField(text,{text=it},label={Text("每行一个单词，可附释义")},minLines=4)
        Btn("从文本文件读取",false){picker.launch("text/*")}
        Text(error,color=CWarn)
        Btn("确认导入",enabled=text.isNotBlank() && (title.isBlank() || unit.isNotBlank())) {
            scope.launch {
                try {
                    val named=title.isNotBlank()
                    saveList(manualDraft(text,"词表"),if(named)"${title.trim()} · ${unit.trim()}" else today.toString(),if(named)"unit" else "manual")
                    all=App.dao.allWords().associateBy { it.id };refresh()
                    form=false;text="";unit="";error=""
                } catch(e:Exception){error=e.message.orEmpty()}
            }
        }
        Btn("取消",false){form=false}
    } else if(book!=null){
        Btn("返回课本",false){book=null}
        units.forEach { (label,list)->Entry(label,"${list.size} 词",if(label=="待巩固")R.drawable.v3_review else R.drawable.v3_date,warm=label=="待巩固"){selected=label} }
    } else {
        Btn("导入课本或词表",icon=R.drawable.v3_book){form=true}
        for(name in books.keys) Entry(name,"查看单元与听写记录",R.drawable.v3_book){book=name}
        groups.filterKeys { it !in units }.forEach { (label,list)->
            Entry(label,"${list.size} 词",if(label=="待巩固")R.drawable.v3_review else R.drawable.v3_date,warm=label=="待巩固"){selected=label}
        }
        Text("错词需在不同日期连续写对两次，才会移出待巩固。",color=CMuted)
    }
}
