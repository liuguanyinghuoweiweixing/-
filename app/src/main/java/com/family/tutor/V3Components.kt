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


val Tint @Composable get() = LocalChrome.current.accentSoft
val Faint @Composable get() = LocalChrome.current.surfaceDim
val Sun @Composable get() = if (LocalDarkMode.current) Color(0xff413223) else Color(0xfffff0d8)
val Iris @Composable get() = if (LocalDarkMode.current) Color(0xff37314b) else Color(0xfff0ebff)
val LocalDisplayWidth = compositionLocalOf { 360.dp }
val LocalReadSize = compositionLocalOf { 18.sp }

@Composable
fun Glyph(id: Int, size: Dp = 22.dp, tint: Color = CPrimary, label: String? = null) =
    Icon(painterResource(id), label, Modifier.size(size), tint)

@Composable
fun Btn(text: String, primary: Boolean = true, enabled: Boolean = true,
        modifier: Modifier = Modifier, icon: Int? = null, onClick: () -> Unit) {
    val ink = if (primary) COnAccent else CAccent
    Surface(onClick, modifier.fillMaxWidth().heightIn(min=50.dp), enabled,
        shape=RoundedCornerShape(14.dp),
        color=if (!enabled) Faint else if (primary) CPrimary else CCard,
        contentColor=if (enabled) ink else CMuted,
        border=if (primary && enabled) null else BorderStroke(1.dp,CBorder)) {
        Row(Modifier.padding(horizontal=8.dp, vertical=11.dp), Arrangement.Center,Alignment.CenterVertically) {
            if(icon!=null) {
                Glyph(icon,20.dp,if(enabled) ink else CMuted)
                Spacer(Modifier.width(7.dp))
            }
            Text(text,fontSize=16.sp,lineHeight=23.sp,fontWeight=FontWeight.SemiBold,textAlign=TextAlign.Center)
        }
    }
}

@Composable
fun Card2(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    val shape = RoundedCornerShape(22.dp)
    Column(modifier.fillMaxWidth().clip(shape).background(CCard).border(1.dp,CBorder,shape)
        .padding(if(LocalDisplayWidth.current<=480.dp) 16.dp else 22.dp),
        verticalArrangement=Arrangement.spacedBy(8.dp),content=content)
}

@Composable
fun Section(title:String, icon:Int, modifier:Modifier=Modifier, trailing:@Composable ()->Unit={}) {
    Row(modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
        Glyph(icon)
        Text(title,Modifier.weight(1f).padding(start=8.dp).semantics { heading() },
            color=CInk,fontSize=20.sp,lineHeight=28.sp,fontWeight=FontWeight.Bold)
        trailing()
    }
}

@Composable
fun Link(label:String, click:()->Unit) {
    Row(Modifier.clip(RoundedCornerShape(12.dp)).clickable(role=Role.Button,onClick=click)
        .heightIn(min=48.dp).padding(horizontal=4.dp),verticalAlignment=Alignment.CenterVertically){
        Text(label,color=CAccent,fontSize=15.sp,fontWeight=FontWeight.SemiBold)
        Glyph(R.drawable.v3_right,18.dp)
    }
}

@Composable
fun Choice(label:String, active:Boolean, modifier:Modifier=Modifier, action:()->Unit) {
    val shape=RoundedCornerShape(14.dp)
    Box(modifier.clip(shape).background(if(active) Tint else CCard)
        .border(1.dp,if(active) CPrimary else CBorder,shape)
        .selectable(active,role=Role.RadioButton,onClick=action).heightIn(min=48.dp).padding(6.dp),
        contentAlignment=Alignment.Center) {
        Text(label,color=if(active) CAccent else CInk,fontSize=15.sp,fontWeight=FontWeight.SemiBold,
            textAlign=TextAlign.Center)
    }
}

@Composable
fun PairLayout(wide:Boolean, modifier:Modifier=Modifier, left:@Composable ()->Unit, right:@Composable ()->Unit) {
    if(wide) Row(modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(16.dp)){
        Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(10.dp)){ left() }
        Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(10.dp)){ right() }
    } else Column(modifier.fillMaxWidth(),verticalArrangement=Arrangement.spacedBy(12.dp)){ left();right() }
}

@Composable
fun Entry(label:String, sub:String, icon:Int, modifier:Modifier=Modifier, warm:Boolean=false, action:()->Unit) {
    val shape=RoundedCornerShape(21.dp)
    Row(modifier.fillMaxWidth().clip(shape).background(CCard).border(1.dp,CBorder,shape)
        .clickable(role=Role.Button,onClick=action).padding(16.dp),
        horizontalArrangement=Arrangement.spacedBy(12.dp),verticalAlignment=Alignment.CenterVertically) {
        Box(Modifier.size(if(LocalDisplayWidth.current>480.dp) 56.dp else 46.dp)
            .background(if(warm) Sun else Tint,RoundedCornerShape(15.dp)),contentAlignment=Alignment.Center){
            Glyph(icon,28.dp,if(warm) CWarn else CAccent)
        }
        Column(Modifier.weight(1f)){
            Text(label,fontSize=LocalReadSize.current,fontWeight=FontWeight.Bold,color=CInk)
            if(sub.isNotEmpty()) Text(sub,color=CMuted,fontSize=15.sp,lineHeight=22.sp)
        }
        Glyph(R.drawable.v3_right,tint=CMuted)
    }
}

@Composable
fun Note(label:String, value:String, modifier:Modifier=Modifier) {
    Column(modifier.fillMaxWidth().background(Faint,RoundedCornerShape(15.dp)).padding(14.dp),
        verticalArrangement=Arrangement.spacedBy(4.dp)) {
        Text(label,color=CAccent,fontWeight=FontWeight.Bold,fontSize=16.sp)
        Text(value,color=CInk,fontSize=16.sp,lineHeight=24.sp)
    }
}

@Composable
private fun CircleAction(icon:Int, label:String, click:()->Unit) {
    Box(Modifier.size(48.dp).clip(CircleShape).background(CCard).border(1.dp,CBorder,CircleShape)
        .clickable(role=Role.Button,onClick=click),contentAlignment=Alignment.Center) {
        Glyph(icon,22.dp,CInk,label)
    }
}

@Composable
private fun Header(title:String, nav:Nav, date:String?) {
    val scope=rememberCoroutineScope()
    val theme=LocalThemeController.current
    val dark=LocalDarkMode.current
    val width=LocalDisplayWidth.current
    val route=nav.stack.last().name
    val stacked=width<490.dp || LocalDensity.current.fontScale>1.2f
    Row(Modifier.fillMaxWidth().padding(vertical=if(width<840.dp) 15.dp else 21.dp),
        horizontalArrangement=Arrangement.spacedBy(10.dp),verticalAlignment=Alignment.CenterVertically) {
        if(destinations.none { it.route==route }) CircleAction(R.drawable.v3_back,"返回"){ nav.pop() }
        val heading:@Composable ()->Unit={
            Text(title,Modifier.semantics { heading() },fontWeight=FontWeight.Bold,color=CInk,
                fontSize=when { width<481.dp->22.sp; width<940.dp->25.sp;else->30.sp },lineHeight=32.sp)
        }
        val stamp:@Composable ()->Unit={
            if(date!=null) Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(6.dp)){
                Glyph(R.drawable.v3_date,17.dp,CMuted)
                Text(date,color=CMuted,fontSize=14.sp)
            }
        }
        if(stacked) Column(Modifier.weight(1f)){heading();stamp()}
        else Row(Modifier.weight(1f),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(16.dp)){
            heading();stamp()
        }
        CircleAction(if(dark) R.drawable.v3_sun else R.drawable.v3_moon,if(dark)"切换浅色" else "切换夜间"){
            val mode=if(dark)"light" else "dark"
            theme.setMode(mode)
            scope.launch { Prefs.set("theme_mode",mode) }
        }
    }
}

private data class Destination(val route:String,val label:String,val icon:Int)
private val destinations=listOf(
    Destination("home","首页",R.drawable.v3_home),
    Destination("mistakes","错题集",R.drawable.v3_book),
    Destination("review","复习",R.drawable.v3_review),
    Destination("vocab","听写",R.drawable.v3_english),
    Destination("settings","设置",R.drawable.v3_settings)
)
private val englishRoutes=setOf("vocab","dictation","shelf","queue","prepare","paper","donePaper",
    "paperResult","selfCheck","captureList","capturePaper","aux")

@Composable
private fun DestinationButton(d:Destination,selected:Boolean,rail:Boolean,modifier:Modifier,action:()->Unit) {
    Column(modifier.clip(RoundedCornerShape(if(rail)19.dp else 15.dp))
        .background(if(selected) Tint else Color.Transparent)
        .selectable(selected,role=Role.Tab,onClick=action).heightIn(min=if(rail)70.dp else 58.dp)
        .padding(vertical=5.dp),verticalArrangement=Arrangement.Center,horizontalAlignment=Alignment.CenterHorizontally){
        val color=if(selected) CAccent else CMuted
        Glyph(d.icon,if(rail)25.dp else 22.dp,color)
        Spacer(Modifier.height(3.dp))
        Text(d.label,fontSize=if(rail)14.sp else 13.sp,lineHeight=18.sp,color=color,
            fontWeight=if(selected) FontWeight.Bold else FontWeight.Medium)
    }
}

@Composable
fun AdaptiveAppFrame(nav:Nav, content:@Composable ()->Unit) {
    val lists=androidx.compose.runtime.saveable.rememberSaveableStateHolder()
    BoxWithConstraints(Modifier.fillMaxSize().background(CBg)) {
        val w=maxWidth
        val current=nav.stack.last().name
        val rail=w>=840.dp && current!="paper"
        val active=when(current) {
            in englishRoutes->"vocab"
            "parent"->"settings"
            "capture","guide","growth"->"home"
            "question"->"mistakes"
            else->current
        }
        val bottom=!rail && (destinations.any { it.route==current } || current=="growth")
        CompositionLocalProvider(LocalDisplayWidth provides w) {
            Row(Modifier.fillMaxSize()){
                if(rail) Column(Modifier.width(100.dp).fillMaxHeight().background(CCard)
                    .verticalScroll(rememberScrollState()).padding(horizontal=10.dp,vertical=18.dp),
                    horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.spacedBy(12.dp)){
                    Image(painterResource(R.drawable.v3_logo),null,Modifier.size(52.dp))
                    destinations.forEach { d->
                        DestinationButton(d,active==d.route,true,Modifier.width(74.dp)){nav.selectRoot(d.route)}
                    }
                }
                Column(Modifier.weight(1f).fillMaxHeight()) {
                    Box(Modifier.weight(1f).fillMaxWidth(),contentAlignment=Alignment.TopCenter) {
                        Box(Modifier.widthIn(max=if(current in englishRoutes)880.dp else 1260.dp).fillMaxSize()){
                            key(current) {
                                if(current=="home" || current=="mistakes") {
                                    lists.SaveableStateProvider(current) { content() }
                                } else content()
                            }
                        }
                    }
                    if(bottom) Row(Modifier.fillMaxWidth().background(CCard).padding(8.dp,6.dp),
                        horizontalArrangement=Arrangement.spacedBy(2.dp)){
                        destinations.forEach { d->
                            DestinationButton(d,active==d.route,false,Modifier.weight(1f)){nav.selectRoot(d.route)}
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun Page(title:String,nav:Nav,scroll:Boolean=true,date:String?=null,content:@Composable ColumnScope.()->Unit) {
    val w=LocalDisplayWidth.current
    val english=nav.stack.last().name in englishRoutes
    val pad=when { w<=370.dp->12.dp; w<=740.dp->16.dp; else->(w*.03f).coerceIn(18.dp,44.dp) }
    val base=Modifier.fillMaxSize()
    Column((if(scroll)base.verticalScroll(rememberScrollState()) else base)
        .padding(horizontal=pad).padding(bottom=if(scroll)32.dp else 0.dp),
        horizontalAlignment=Alignment.CenterHorizontally){
        Header(title,nav,date)
        Column(Modifier.widthIn(max=if(english)760.dp else 1200.dp).fillMaxWidth(),
            verticalArrangement=Arrangement.spacedBy(if(english)16.dp else 14.dp),content=content)
    }
}
