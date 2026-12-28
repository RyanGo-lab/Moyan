@file:OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class, androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
package studio.mojing.ink

import android.graphics.BitmapFactory
import android.graphics.Typeface
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke as Outline
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.*
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.*
import androidx.compose.ui.unit.*
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.*
import kotlin.math.*

@Composable fun RubberKey(d:Studio,full:Boolean=false){
    val clock=d.clock
    val state=clock.state
    val token=clock.revision
    val countdown=remember{mutableFloatStateOf(0f)}
    LaunchedEffect(token,state){
        if(state==ToolState.ERASER_GRACE || state==ToolState.ERASER_ARMED){
            while(clock.revision==token){
                countdown.floatValue=((clock.due-android.os.SystemClock.uptimeMillis())/clock.interval.toFloat()).coerceIn(0f,1f)
                if(countdown.floatValue<=0)break
                delay(42)
            }
        }
    }
    Box(contentAlignment=Alignment.Center){
        Box(Modifier.size(62.dp).combinedClickable(onLongClick={if(full)d.toggleLock() else d.panel="橡皮"}){
            if(d.clock.state!=ToolState.ERASER_ACTIVE){d.tapRubber()}
        },contentAlignment=Alignment.Center){
            Label("擦",25,if(d.eraser || d.rubbing)gold else linen,face=d.art.kai)
        }
        if(state==ToolState.ERASER_GRACE || state==ToolState.ERASER_ARMED)Canvas(Modifier.size(33.dp)){
            drawArc(gold,-90f,360f*countdown.floatValue,false,style=Outline(1.25.dp.toPx()))
        }
    }
}
@Composable fun MatchSwitch(d:Studio){
    Column(Modifier.fillMaxWidth().padding(bottom=8.dp)){
        Toggle("按作品自动选笔",d.autoPen){d.autoSelect(it)}
        if(d.matched!=null)Label("已匹配 · ${pens[d.config.pen]}",13,stone,Modifier.padding(horizontal=10.dp))
    }
}
@Composable fun WritingPanel(d:Studio){
    Row(verticalAlignment=Alignment.CenterVertically){
        WritingKey(d)
        Label(if(d.real)"像真毛笔一样，墨色随书写渐淡，墨尽再蘸。" else "墨色恒定 · 涮水后保持淡墨",13,stone,Modifier.padding(start=12.dp))
    }
    TipSetting(d)
    Rule(penShelf[d.activePen].label+" · 笔径")
    WidthPanel(d)

    Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
        Action("恢复推荐"){
            if(d.autoPen && d.template && d.pageFit!=null){d.releaseMatch();d.fitCurrent()}
            else{d.setup=penShelf[d.activePen].custom?:PenSetup.preset(d.config.pen,d.mode);d.keepBrush()}
        }
        Action("调锋"){d.panel="调锋"}
        Spacer(Modifier.weight(1f))
        Seal("开始书写"){d.writeNow()}
    }
}
@Composable fun WidthPanel(d:Studio){
    val style=d.pageBrush()
    val c=style.brush
    val screen=style.screen
    val z=d.stage.layout?.let{d.stage.cam.scale(d.page,it.sheet)}?:d.density
    val max=if(screen)64f else 320f
    fun setWidth(v:Float){d.setup=style.copy(brush=c.copy(size=v.coerceIn(.1f,max)),auto=false);d.keepBrush()}
    fun switch(v:Boolean){
        if(screen==v)return
        d.setup=style.copy(screen=v,brush=c.copy(size=(c.size*if(v)z/d.density else d.density/z).coerceIn(.1f,if(v)64f else 320f)))
        d.keepBrush()
    }
    val diameter=c.size*(if(screen)d.density else z)*(if(d.matched!=null)1f else d.devices.profile.base)
    Canvas(Modifier.fillMaxWidth().height(54.dp).background(Color(0xfffcf9ee)).clipToBounds()){
        drawLine(Color(d.tint),Offset(size.width*.14f,center.y),Offset(size.width*.86f,center.y),diameter,cap=StrokeCap.Round)
    }
    SliderLine(sqrt(((c.size-.1f)/(max-.1f)).coerceIn(0f,1f))){setWidth(.1f+it*it*(max-.1f))}
    FoldSection("精确调整"){
    Label("%.2f %s    ·    %.2f px".format(c.size,if(screen)"dp" else "纸面单位",diameter),14,stone)
    FlowRow{
        Action("固定纸面",!screen){switch(false)}
        Action("固定屏幕",screen){switch(true)}
        Action(if(d.matched!=null)"恢复手选笔" else "推荐笔径"){if(d.matched!=null)d.releaseMatch() else d.recommend()}
    }
    FlowRow{
        for(delta in listOf(-1f,-.1f,-.01f,.01f,.1f,1f))
            Action((if(delta>0)"+" else "")+delta){setWidth(c.size+delta)}
    }
    Toggle("恒定粗细",style.steady){d.setup=style.copy(steady=it);d.keepBrush()}
    Toggle("保留飞白",c.scratch>0f){d.config=c.copy(scratch=if(it).36f else 0f)}
    }
}

@Composable fun TipSetting(d:Studio){
    Toggle("拟真笔锋",d.responsive){d.chooseTip(it)}
    Label(if(d.responsive)"轻按细，重按粗。关闭后保持所选笔宽。" else "当前笔宽固定。开启后，提按和转向会改变笔形。",13,stone,Modifier.padding(horizontal=10.dp))
    if(d.responsive && (d.setup.steady || d.devices.profile.constant || d.devices.profile.off)){
        Action("启用动态笔压"){
            d.setup=d.setup.copy(steady=false)
            d.devices.profile=d.devices.profile.copy(constant=false,off=false)
            d.devices.save();d.keepBrush()
        }
    }
}
