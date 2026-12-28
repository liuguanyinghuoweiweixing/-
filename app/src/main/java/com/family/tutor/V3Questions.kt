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


private fun Question.subjectName() = if(subject=="math") "数学" else "英语"
private fun Question.progress(states:Map<String,MasteryState>):String {
    val state=states[parseIds(nodeIds).firstOrNull()] ?: return "还没练"
    return when {
        state.nQuiz==0 -> "还没练"
        state.graduatedAt!=null || state.gradStreak>0 -> "已完成"
        else -> "再练一次"
    }
}

@Composable
fun QuestionList(items:List<Question>, states:Map<String,MasteryState>, nav:Nav) {
    Card2 {
        if(items.isEmpty()) Text("这里还没有题目。拍一道题，学过后再来看。",color=CMuted)
        for((index,q) in items.withIndex()){
            if(index>0) HorizontalDivider(color=CBorder)
            val state=q.progress(states)
            Row(Modifier.fillMaxWidth().clickable(role=Role.Button){nav.question(q.id)}
                .heightIn(min=68.dp).padding(vertical=6.dp),verticalAlignment=Alignment.CenterVertically,
                horizontalArrangement=Arrangement.spacedBy(8.dp)){
                if(LocalDisplayWidth.current>610.dp){
                    Box(Modifier.size(42.dp).background(if(q.subject=="math") Sun else Iris,RoundedCornerShape(13.dp)),
                        contentAlignment=Alignment.Center){
                        Glyph(if(q.subject=="math") R.drawable.v3_math else R.drawable.v3_letter,tint=CInk)
                    }
                }
                Column(Modifier.weight(1f)){
                    Text(q.stemText.ifBlank { "拍照题" },fontWeight=FontWeight.SemiBold,color=CInk,
                        maxLines=2,overflow=TextOverflow.Ellipsis,fontSize=17.sp,lineHeight=25.sp)
                    Text(q.subjectName()+" · "+fmtTime(q.createdAt),fontSize=13.sp,color=CMuted)
                }
                Text(state,Modifier.background(when(state){"再练一次"->Sun;"已完成"->Tint;else->Faint},CircleShape)
                    .padding(9.dp,5.dp),fontSize=13.sp,color=if(state=="再练一次") CWarn else CInk)
            }
        }
    }
}

@Composable
fun MistakeBookScreen(nav:Nav) {
    var questions by remember { mutableStateOf(emptyList<Question>()) }
    var states by remember { mutableStateOf(emptyMap<String,MasteryState>()) }
    var filter by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf("全部") }
    var count by androidx.compose.runtime.saveable.rememberSaveable { mutableIntStateOf(40) }
    LaunchedEffect(Unit) {
        questions=App.dao.allQuestions()
        states=App.dao.allMastery().associateBy { it.nodeId }
    }
    Page("错题集",nav){
        val options=listOf("全部","数学","英语","再练一次","已完成")
        for(row in options.chunked(if(LocalDisplayWidth.current<530.dp)3 else 5)){
            Row(horizontalArrangement=Arrangement.spacedBy(7.dp)) {
                row.forEach { f->Choice(f,filter==f,Modifier.weight(1f)){filter=f;count=40} }
            }
        }
        val items=questions.filter { filter=="全部" || filter==it.subjectName() || filter==it.progress(states) }
        QuestionList(items.take(count),states,nav)
        if(items.size>count)Btn("继续显示",false){count+=40}
        Btn("拍一道新题",false,icon=R.drawable.v3_camera){Session.studyMode="blank";nav.push("capture")}
    }
}

@Composable
fun QuestionDetail(nav:Nav){
    val id=nav.stack.last().id
    var item by remember(id){mutableStateOf<Question?>(null)}
    var names by remember(id){mutableStateOf("")}
    var reveal by remember(id){mutableStateOf(false)}
    LaunchedEffect(id){
        if(id!=null) App.dao.question(id)?.let { q->
            item=q
            names=parseIds(q.nodeIds).map { App.dao.node(it)?.name ?: it }.joinToString("、")
        }
    }
    Page("题目详情",nav){
        item?.let { q->
            Card2 {
                Section(q.subjectName(),R.drawable.v3_book)
                Text(q.stemText.ifBlank { "对照照片想一想" },fontSize=LocalReadSize.current,lineHeight=32.sp)
                Thumb(q.imagePath)
                Text("难度 "+"★".repeat(q.difficultyD0)+" · "+fmtTime(q.createdAt),color=CMuted)
                if(names.isNotBlank()) Note("知识点",names)
                if(q.answerText.isNotBlank()){
                    Btn(if(reveal)"收起答案" else "查看参考答案",false){reveal=!reveal}
                    if(reveal) Note("参考答案",q.answerText)
                }
            }
            Btn("本周复习",icon=R.drawable.v3_review){nav.push("review")}
        } ?: CircularProgressIndicator()
    }
}
