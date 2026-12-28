package com.family.tutor

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.LocalDate
import kotlin.math.*
import kotlinx.coroutines.*

@Composable
fun Radar(axes: List<Axis>, demo: Boolean = false) {
    val line = CBorder
    val ink = CPrimary
    val prior = CMuted
    val surface = CCard
    var preview by remember { mutableStateOf(false) }
    val desc = axes.joinToString("，") { "${it.skill.label} 本期${it.now.text} 上期${it.before.text}" }
    Box(Modifier.fillMaxWidth().background(Faint,RoundedCornerShape(18.dp)).padding(6.dp), contentAlignment = Alignment.Center) {
        BoxWithConstraints(Modifier.widthIn(max = 440.dp).fillMaxWidth().aspectRatio(1f)) {
            val side = maxWidth
            Canvas(Modifier.fillMaxSize().semantics { contentDescription = desc }) {
                fun point(i: Int, level: Float): Offset {
                    val angle = i * PI / 3 - PI / 2
                    return center + Offset(cos(angle).toFloat(), sin(angle).toFloat()) * (size.width * .244f * level)
                }
                fun polygon(points: List<Offset>) = Path().apply {
                    moveTo(points.first().x, points.first().y)
                    points.drop(1).forEach { lineTo(it.x,it.y) }
                    close()
                }
                for (k in 1..4) drawPath(polygon(axes.indices.map { point(it,k / 4f) }),line,style=Stroke(1.dp.toPx()))
                for (i in axes.indices) drawLine(line,center,point(i,1f),1.dp.toPx())
                for (old in listOf(true,false)) {
                    val color = if (old) prior else ink
                    val pts = axes.mapIndexedNotNull { i,a ->
                        (if (old) a.before else a.now).ratio?.let { point(i,it) }
                    }
                    if (pts.size == axes.size) {
                        val path = polygon(pts)
                        if (!old) drawPath(path,ink.copy(alpha=.14f))
                        val dash = if (old) PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(),4.dp.toPx())) else null
                        drawPath(path,color,style=Stroke(if(old) 1.5.dp.toPx() else 2.dp.toPx(),pathEffect=dash))
                    }
                    pts.forEach {
                        if (old) drawCircle(surface,5.dp.toPx(),it)
                        drawCircle(color,if(old) 5.dp.toPx() else 3.dp.toPx(),it,style=if(old) Stroke(1.5.dp.toPx()) else androidx.compose.ui.graphics.drawscope.Fill)
                    }
                }
            }
            axes.forEachIndexed { i,a ->
                val angle = i * PI / 3 - PI / 2
                Column(Modifier.align(Alignment.Center).offset(
                    x = side * (.39f * cos(angle).toFloat()), y = side * (.39f * sin(angle).toFloat())
                ), horizontalAlignment = Alignment.CenterHorizontally) {
                    Image(painterResource(a.skill.icon),null,Modifier.size((side*.085f).coerceIn(20.dp,32.dp)))
                    Text(a.skill.label,color=CInk,fontSize=with(androidx.compose.ui.platform.LocalDensity.current){(side*.058f).coerceAtMost(15.dp).toSp()},fontWeight=FontWeight.Bold)
                }
            }
        }
    }
    Text("● 本期     ○ 上期     空白表示暂无记录",color=CMuted,fontSize=13.sp)
    if (!demo && axes.any { it.now.total == 0 }) {
        TextButton(onClick={preview=true}) { Text("看完整示例图") }
    }
    if (preview) AlertDialog(onDismissRequest={preview=false},title={Text("六维图 · 示例")},text={
        Column(Modifier.verticalScroll(rememberScrollState())) {
            Radar(Skill.entries.mapIndexed { i,s ->
                Axis(s,Count(listOf(9,8,6,9,8,7)[i],10,3),Count(listOf(6,7,8,6,7,5)[i],10,3))
            },true)
            Text("例如独立解题从 6/10 到 9/10。示例不计入学习记录。")
        }
    },confirmButton={TextButton(onClick={preview=false}) { Text("知道了") }})
}

@Composable
fun GrowthPanel(nav: Nav, compact: Boolean) {
    var report by remember { mutableStateOf<GrowthReport?>(null) }
    var hasWords by remember { mutableStateOf(false) }
    var due by remember { mutableStateOf(emptyList<Long>()) }
    LaunchedEffect(Unit) {
        val records = history()
        hasWords = App.dao.wordCount() > 0
        due=dueWords(records.words).toList()
        report = withContext(Dispatchers.Default) { records.report(Cycle.WEEK,LocalDate.now()) }
    }
    val r=report ?: run { CircularProgressIndicator();return }
    val wide=LocalDisplayWidth.current>740.dp
    val topic=r.topic ?: r.focus.label
    fun english() {
        if(due.isNotEmpty()) preparePaper(nav,due) else nav.push("vocab")
    }
    fun practice(){
        when(r.focus){
            Skill.SOLVE -> {
                Session.studyMode="blank"
                nav.push(if(r.answers.isEmpty()) "capture" else "mistakes")
            }
            Skill.WRITE, Skill.RECALL -> english()
            else -> {
                Session.dictMode=r.focus.mode!!
                Session.batchId=null
                nav.push(if(hasWords)"dictation" else "vocab")
            }
        }
    }
    if(compact){
        Card2 {
            Section("我的成长",R.drawable.v3_spark){Link("查看成长"){ nav.push("growth") }}
            Text("看懂自己的进步，决定今天先练什么。",color=CMuted,fontSize=14.sp)
            val notes=listOf("本周收获" to r.praise,"下一步" to r.focus.child,
                "英语" to if(due.isEmpty()) "拍下今天要听写的词。" else "再听写 ${due.size} 个错词。")
            if(wide) Row(horizontalArrangement=Arrangement.spacedBy(12.dp)){
                notes.forEach { (t,v)-> Note(t,v,Modifier.weight(1f)) }
            } else notes.forEach { (t,v)->Note(t,v) }
        }
        return
    }
    Card2 {
        Section("这一周，我学会了什么？",R.drawable.v3_spark)
        Text("本周和上周比，只看自己的变化。",color=CMuted)
        PairLayout(wide,left={
            Radar(r.axes)
        },right={
            Note("值得肯定",r.praise)
            Note("今天的重点",topic)
            Note("下一步",r.focus.child)
            Btn("现在去练",icon=R.drawable.v3_right){practice()}
        })
        Text(if(r.axes.any { it.delta!=null })"图里是做过的练习，不是考试分数。" else "还需要更多练习记录才能看出变化。",color=CMuted,fontSize=14.sp)
    }
    PairLayout(wide,left={
        Card2 {
            Section("答题与复习",R.drawable.v3_review)
            val solve=r.axes.first { it.skill==Skill.SOLVE }
            Text("作答 ${r.answers.size} 次 · 独立解题 ${solve.now.text}")
            Text("提示和解析单独记录。",color=CMuted)
            Btn("本周复习",false){nav.push("review")}
        }
    },right={
        Card2 {
            Section("英语听写",R.drawable.v3_english)
            Text("本周核对了 ${r.results.filter { it.mode==PAPER }.distinctBy { it.session }.size} 次听写。")
            r.axes.filter { it.skill.mode!=null }.forEach { Text(it.skill.label+" · "+it.now.text,color=CMuted) }
            Btn(if(due.isEmpty())"去听写" else "重听 ${due.size} 个错词",false){english()}
        }
    })
}

@Composable
fun FamilyReport(r: GrowthReport) {
    Card2 {
        Text(r.range.toString(),color=CPrimary,fontWeight=FontWeight.Bold)
        val paper = r.results.filter { it.mode == PAPER }
        val aux = r.results.filter { it.mode != PAPER }
        Text("作答 ${r.answers.size} 次 · 纸笔听写 ${paper.distinctBy { it.session }.size} 次 · 辅助练习 ${aux.distinctBy { it.session }.size} 轮",color=CMuted)
        fun changed(trend: String) = r.axes.filter { it.trend == trend }.joinToString("、") { it.skill.label }
        Text("进步在哪里",fontWeight=FontWeight.Bold,color=COk,modifier=Modifier.padding(top=12.dp))
        Text(changed("进步").ifEmpty { r.recovered?.let { "重新独立做对了「$it」" } ?: "还没有足够的变化可以确认进步。" })
        Text("需要关注",fontWeight=FontWeight.Bold,color=CWarn,modifier=Modifier.padding(top=10.dp))
        Text(changed("下降").let { if(it.isBlank()) "暂无明确下降。" else "$it 的正确比例下降。" })
        Text("一起练 · "+(r.topic ?: r.focus.label),fontWeight=FontWeight.Bold,color=CPrimary,modifier=Modifier.padding(top=10.dp))
        Text(r.focus.parent)
        Radar(r.axes)
        Text("对比 ${r.previous}",fontSize=13.sp,color=CMuted)
        for (a in r.axes) {
            HorizontalDivider(Modifier.padding(vertical=9.dp))
            val change = a.delta?.let { " · "+(if(it>0) "+" else "")+"$it 个百分点" }.orEmpty()
            Text("${a.skill.label} · ${a.trend}$change",fontWeight=FontWeight.Bold,color=when(a.trend) {
                "进步" -> COk; "下降" -> CWarn; else -> CInk
            })
            Text("本期 ${a.now.text}　上期 ${a.before.text}",color=CMuted)
        }
        Text("独立解题包含独立作答和复习自核，提示与解析单列。隔天记忆只看同词隔天首次复写。两期各至少 2 天、3 个结果才看趋势；变化不足 5 个百分点视为基本稳定，一次失误不判下降。",color=CMuted,fontSize=13.sp,modifier=Modifier.padding(top=8.dp))
        for ((via,rows) in paper.groupBy { it.via }) Text("$via · 写对 ${rows.count { it.correct }}/${rows.size} 词")
        for ((id,rows) in r.answers.groupBy { it.nodeId }) {
            val independent = rows.filter { it.hintTier == MasteryEngine.INDEP }
            Text("${r.names[id] ?: id} · 独立做对 ${independent.count { it.aiVerdict == 1f }}/${independent.size}，提示或解析 ${rows.size-independent.size} 次")
        }
    }
}
