package com.family.tutor

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import java.io.File
import java.time.LocalDate
import kotlinx.coroutines.*

@Composable
fun WordCamera(nav:Nav) {
    val ctx=LocalContext.current
    val scope=rememberCoroutineScope()
    val proof=nav.stack.last().name=="capturePaper"
    val run=Session.paper
    var pages by rememberSaveable { mutableStateOf(arrayListOf<String>()) }
    var pending by rememberSaveable { mutableStateOf("") }
    var launched by rememberSaveable { mutableStateOf(false) }
    var manual by rememberSaveable { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf(false) }
    var expected by remember { mutableStateOf(listOf<VocabWord>()) }
    val rows=remember { mutableStateListOf<Draft>() }
    val written=remember { mutableStateListOf<String>() }
    fun task(block:suspend ()->Unit){
        if(busy)return
        busy=true;error=""
        scope.launch {
            try { block() }
            catch(e:Exception){ error=e.message ?: "处理失败，可手动录入。" }
            finally { busy=false }
        }
    }
    val camera=rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()){ ok->
        if(ok && pending.isNotBlank())pages=ArrayList(pages+pending)
    }
    val album=rememberLauncherForActivityResult(ActivityResultContracts.GetMultipleContents()){ uris->
        if(uris.isNotEmpty())task {
            val files=withContext(Dispatchers.IO){ uris.map { Files.copyUri(ctx,it) } }
            pages=ArrayList(pages+files)
        }
    }
    fun shoot(){
        runCatching {
            val f=Files.newPhotoFile(ctx)
            pending=f.absolutePath
            camera.launch(FileProvider.getUriForFile(ctx,ctx.packageName+".fileprovider",f))
        }.onFailure { error="无法启动相机，请从相册选择或手动输入。" }
    }
    LaunchedEffect(Unit){ if(!launched){launched=true;shoot()} }
    Page(if(proof)"检查听写本" else if(confirm)"确认本次单词" else "拍词表",nav){
        pages.forEachIndexed { index,path->
            Card2 {
                Text("第 ${index+1} 页")
                Thumb(path)
                if(!confirm) Btn("移除此页",false,enabled=!busy){pages=ArrayList(pages-path)}
            }
        }
        if(!confirm) {
            Card2 {
                Row(horizontalArrangement=Arrangement.spacedBy(6.dp)){
                    Btn("继续拍照",false,!busy,Modifier.weight(1f)){shoot()}
                    Btn("相册",false,!busy,Modifier.weight(1f)){album.launch("image/*")}
                }
                Text("默认在本机识别，识别后请对照原图。仅点「联网识别」会将照片发给已配置的 AI 服务。",color=CMuted)
                OutlinedTextField(manual,{manual=it},label={Text(if(proof)"每行抄一个词，空缺写 -" else "每行一个词，可附释义")},minLines=3,modifier=Modifier.fillMaxWidth())
                fun recognize(images:List<String>, online:Boolean=false)=task {
                    if(proof){
                        val byId=App.dao.allWords().associateBy { it.id }
                        expected=run!!.ids().map { byId.getValue(it) }
                        val lines=withContext(Dispatchers.IO){ images.flatMap { if(online) Ai.handwriting(it) else localLines(ctx,it) } }+
                            manual.trim().lines().filter { it.isNotBlank() }
                        require(lines.size<=expected.size) { "行数多于词表，请调整图片或手动录入。" }
                        written.clear()
                        written.addAll(expected.indices.map { lines.getOrNull(it).orEmpty() })
                    } else {
                        val grade=Prefs.grade()
                        val result=withContext(Dispatchers.IO){
                            images.flatMapIndexed { i,path ->
                                val source="第 ${i+1} 页"
                                if(!online) {
                                    val lines=localLines(ctx,path)
                                    require(lines.isNotEmpty()){ "$source 未识别到词，请调整或手动录入。" }
                                    return@flatMapIndexed lines.map { localDraft(it,source) }
                                }
                                val recognized=Ai.parseWordList(path,grade)
                                require(recognized.isNotEmpty()) { "第 ${i+1} 页未识别到词，请重拍或手动录入。" }
                                recognized.map { Draft(it.word,it.meaning,"第 ${i+1} 页",it.meaning.isBlank()||!validEnglish(it.word)) }
                            }
                        }+manualDraft(manual,"手动录入")
                        require(result.isNotEmpty()) { "请先录入单词" }
                        rows.clear();rows.addAll(mergeWords(result))
                    }
                    confirm=true
                }
                if(pages.isNotEmpty()){
                    Btn("本机识别 · ${pages.size} 页",enabled=!busy){recognize(pages)}
                    Btn("联网识别",false,!busy){recognize(pages,true)}
                }
                Btn("只用手动录入",false,!busy&&manual.isNotBlank()){recognize(emptyList())}
            }
        } else if(proof) {
            Text("对照原文，识别错了可直接修改。没写的填 - 。")
            expected.forEachIndexed { i,w->
                val unsure=!validEnglish(written[i]) && written[i]!="-"
                Column(Modifier.fillMaxWidth().background(if(unsure) CWarn.copy(alpha=.12f) else CCard).padding(8.dp)) {
                    Text("${i+1}. 正确答案：${w.word}")
                    OutlinedTextField(written[i],{written[i]=it},singleLine=true,label={Text("纸上写的")})
                    Text(if(unsure)"请检查原文" else if(WordRules.norm(written[i])==w.wordNorm)"正确" else "拼写不同")
                }
            }
            Btn("确认检查结果",enabled=!busy && written.all { validEnglish(it)||it=="-" }){
                task {
                    val bad=expected.filterIndexed { i,w -> WordRules.norm(written[i])!=w.wordNorm }.map { it.id }.toSet()
                    Session.paper=checkPaper(run!!,bad,"拍照检查")
                    nav.desk();nav.push("paperResult")
                }
            }
        } else {
            Text("共 ${rows.size} 词 · 点词可直接修改，同词只听一次。")
            rows.forEachIndexed { i,row->
                val flag=row.unsure||!validEnglish(row.en)
                Column(Modifier.fillMaxWidth().background(if(flag) CWarn.copy(alpha=.12f) else CCard).padding(10.dp)){
                    OutlinedTextField(row.en,{rows[i]=row.copy(en=it,unsure=false)},label={Text("英文")},singleLine=true)
                    OutlinedTextField(row.meaning,{rows[i]=row.copy(meaning=it)},label={Text("释义（选填）")},singleLine=true)
                    Row { Text(row.source,Modifier.weight(1f),color=CMuted);TextButton(onClick={rows.removeAt(i)}){Text("删除")} }
                }
            }
            Btn("补词",false){rows.add(Draft("","","手动补词"))}
            Btn("确认词表",enabled=!busy && rows.isNotEmpty()){
                task {
                    val ids=saveList(rows.toList(),LocalDate.now().toString(),"photo")
                    preparePaper(nav,ids)
                }
            }
        }
        if(confirm) Btn("返回调整",false,!busy){ confirm=false }
        if(busy) CircularProgressIndicator()
        if(error.isNotBlank())Text(error,color=CWarn)
    }
}
