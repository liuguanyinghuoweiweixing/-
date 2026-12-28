package com.family.tutor

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import com.family.tutor.ui.theme.AccentTheme
import kotlinx.coroutines.launch

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun LaunchPanel(paper:Boolean, primary:()->Unit, secondary:()->Unit = {}) {
    val screen=LocalDisplayWidth.current
    val small=screen<=if(paper)720.dp else 610.dp
    val title=if(paper)"我来念，你来写" else "有道题卡住了？"
    val shape=RoundedCornerShape(if(screen<=740.dp)23.dp else 28.dp)
    val ink=if(LocalDarkMode.current) CInk else CAccent
    val pad=when {screen<=480.dp->17.dp;screen<=740.dp->23.dp;else->32.dp}
    val iconSize=if(screen<=370.dp || LocalDensity.current.fontScale>1.12f) .36f else .44f
    val buttonGroup:@Composable ()->Unit={
        if(paper) Btn("开始纸笔听写",modifier=Modifier.heightIn(min=60.dp),icon=R.drawable.v3_camera,onClick=primary)
        else if(screen<340.dp || LocalDensity.current.fontScale>1.32f){
            Column(verticalArrangement=Arrangement.spacedBy(8.dp)){
                Btn("拍题求助",icon=R.drawable.v3_camera,onClick=primary)
                Btn("检查作业",false,icon=R.drawable.v3_edit,onClick=secondary)
            }
        } else Row(horizontalArrangement=Arrangement.spacedBy(if(screen<380.dp)8.dp else 12.dp)){
            Btn("拍题求助",modifier=Modifier.weight(1f),icon=R.drawable.v3_camera,onClick=primary)
            Btn("检查作业",false,modifier=Modifier.weight(1f),icon=R.drawable.v3_edit,onClick=secondary)
        }
    }
    val art:@Composable (Modifier)->Unit={ mod->
        Image(painterResource(if(paper)R.drawable.v3_desk else R.drawable.v3_scene),null,
            mod,alpha=if(LocalDarkMode.current).84f else 1f)
    }
    val copy:@Composable ()->Unit={
        val size=when {screen<=370.dp->20;screen<=480.dp->if(paper)24 else 22;screen<=740.dp->27;else->32}
        Text(title,fontSize=size.sp,lineHeight=(size*1.35).sp,fontWeight=FontWeight.Bold,color=ink)
        Spacer(Modifier.height(9.dp))
        Text(if(paper)"拍下这次要听写的词。" else "拍下题目，看提示，\n一步步自己解开。",
            fontSize=if(paper)LocalReadSize.current else if(small)15.sp else 17.sp,lineHeight=26.sp,color=ink)
    }
    Box(Modifier.fillMaxWidth().clip(shape)
        .background(Brush.linearGradient(listOf(Tint,androidx.compose.ui.graphics.lerp(Tint,CPrimary,if(paper).085f else .04f))))
        .border(1.dp,CPrimary.copy(alpha=.1f),shape).padding(horizontal=pad,vertical=if(small)21.dp else 26.dp)){
        if(small) Column(verticalArrangement=Arrangement.spacedBy(21.dp)){
            Box(Modifier.fillMaxWidth()){
                art(Modifier.align(Alignment.CenterEnd).fillMaxWidth(if(paper).31f else iconSize)
                    .heightIn(max=128.dp))
                Column(Modifier.fillMaxWidth(if(paper).69f else 1f-iconSize)){copy()}
            }
            buttonGroup()
        } else Row(Modifier.fillMaxWidth().heightIn(min=174.dp),verticalAlignment=Alignment.CenterVertically){
            Column(Modifier.weight(if(paper).57f else .53f)){copy();Spacer(Modifier.height(24.dp));buttonGroup()}
            art(Modifier.weight(if(paper).43f else .47f).heightIn(max=232.dp))
        }
    }
}

@Composable
private fun Task(name:String,sub:String,english:Boolean,click:()->Unit) {
    val small=LocalDisplayWidth.current<=610.dp
    val shape=RoundedCornerShape(20.dp)
    val image:@Composable ()->Unit={
        Image(painterResource(if(english)R.drawable.v3_headset else R.drawable.v3_calendar),null,
            Modifier.size(if(small)48.dp else 64.dp).background(if(english)Iris else Sun,RoundedCornerShape(14.dp)).padding(5.dp))
    }
    val copy:@Composable ()->Unit={
        Text(name,fontWeight=FontWeight.Bold,fontSize=18.sp,color=CInk)
        Text(sub,color=CMuted,fontSize=14.sp,lineHeight=21.sp)
    }
    val m=Modifier.fillMaxWidth().clip(shape).background(CCard).border(1.dp,CBorder,shape)
        .clickable(role=Role.Button,onClick=click).padding(if(LocalDisplayWidth.current<370.dp)12.dp else 15.dp)
    if(small) Column(m,verticalArrangement=Arrangement.spacedBy(6.dp)){
        Row(Modifier.fillMaxWidth(),Arrangement.SpaceBetween,Alignment.CenterVertically){
            image();Glyph(R.drawable.v3_right,tint=CMuted)
        }
        copy()
    } else Row(m,horizontalArrangement=Arrangement.spacedBy(12.dp),verticalAlignment=Alignment.CenterVertically){
        image();Column(Modifier.weight(1f)){copy()};Glyph(R.drawable.v3_right,tint=CMuted)
    }
}

@Composable
fun HomeScreen(nav:Nav){
    var grade by remember { mutableStateOf("") }
    var recent by remember { mutableStateOf(emptyList<Question>()) }
    var states by remember { mutableStateOf(emptyMap<String,MasteryState>()) }
    var review by remember { mutableStateOf("回顾学过的题目") }
    var pending by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) {
        grade=Prefs.grade()
        recent=App.dao.allQuestions().take(3)
        states=App.dao.allMastery().associateBy { it.nodeId }
        pending=App.dao.papers().count { it.status=="pending" }
        App.dao.weeklyPack(Repo.currentWeeklyKey())?.let {
            review=if(it.consumedAt!=null)"本周已完成" else "还有 "+parseIds(it.questionIds).size+" 道题待复习"
        }
    }
    val date=SimpleDateFormat("M月d日EEEE",Locale.CHINA).format(Date())
    Page("学习辅导",nav,date=if(grade.isBlank())date else "$date · $grade") {
        LaunchPanel(false,{ Session.studyMode="blank";nav.push("capture") },
            { Session.studyMode="attempted";nav.push("capture") })
        GrowthPanel(nav,true)
        val wide=LocalDisplayWidth.current>740.dp
        val tasks:@Composable ()->Unit={
            Column(verticalArrangement=Arrangement.spacedBy(12.dp)){
                Section("今天的练习",R.drawable.v3_edit)
                PairLayout(!wide,left={
                    Task("本周复习",review,false){nav.push("review")}
                },right={
                    Task("英语听写",if(pending>0)"待检查 · $pending 次" else "用纸笔，听我念",true){nav.push("vocab")}
                })
            }
        }
        val latest:@Composable ()->Unit={
            Column {
                Section("最近学过",R.drawable.v3_clock){Link("查看全部"){nav.push("mistakes")}}
                QuestionList(recent,states,nav)
            }
        }
        if(wide) Row(horizontalArrangement=Arrangement.spacedBy(18.dp)){
            Box(Modifier.weight(1.36f)){latest()}
            Box(Modifier.weight(1f)){tasks()}
        } else {tasks();latest()}
    }
}
