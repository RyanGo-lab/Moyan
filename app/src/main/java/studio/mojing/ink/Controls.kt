@file:OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class, androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
package studio.mojing.ink

import android.graphics.BitmapFactory
import android.graphics.Typeface
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.*
import androidx.compose.animation.animateColorAsState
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

val linen=Color(0xfff3efe5)
val soot=Color(0xff29251f)
val stone=Color(0xff756c60)
val scarlet=Color(0xffa33225)
val desk=Color(0xff121215)
val gold=Color(0xffdfbd82)
val dim=Color(0xffbebbb5)
val paperColors=listOf(Color(0xffe8d4a5),Color(0xfff8f6ec),Color(0xffa0101b),Color(0xffeee6d4),
    Color(0xfffcfaf4),Color(0xffe6ebeb),Color(0xffe6d3a5),Color(0xffcee0ce),Color(0xfff3d7d0),Color(0xffdedbe6),Color(0xfff2e9d5),Color(0xffd5b780),
    Color(0xff839ba0),Color(0xfff2eae5),Color(0xff556381))
val LocalDesk=staticCompositionLocalOf<Studio>{error("desk")}
@Composable fun Label(s:String,n:Int=16,c:Color=soot,m:Modifier=Modifier,face:Typeface?=null){
    BasicText(s,m,style=TextStyle(color=c,fontSize=n.sp,fontFamily=if(face==null)FontFamily.Serif else FontFamily(face),
        textAlign=TextAlign.Center,lineHeight=(n*1.27f).sp),maxLines=if(s.contains('\n'))20 else 1,overflow=TextOverflow.Ellipsis)
}
@Composable fun Asset(name:String,tint:Color?=null,m:Modifier=Modifier){
    val a=LocalDesk.current.art
    val img=remember(name){a.decoration(name)}
    Image(img,null,m,contentScale=ContentScale.FillBounds,colorFilter=tint?.let{ColorFilter.tint(it)})
}
@Composable fun Pen(i:Int,w:Dp,color:Int,fill:Float,second:Int?=null){
    Box(Modifier.width(w).height(w*.233f)){
        Asset("pen$i",m=Modifier.fillMaxSize())
        val alpha=(.12f+fill*.78f).coerceIn(0f,1f)
        if(second==null)Asset("tip$i",Color(color).copy(alpha=alpha),Modifier.fillMaxSize())
        else Asset("tip$i",m=Modifier.fillMaxSize().graphicsLayer{
            compositingStrategy=CompositingStrategy.Offscreen
        }.drawWithCache{
            val ink=Brush.linearGradient(listOf(Color(color),Color(second),Color(color),Color(second)),
                Offset(size.width*.04f,size.height*.37f),Offset(size.width*.25f,size.height*.78f))
            onDrawWithContent{drawContent();drawRect(ink,alpha=alpha,blendMode=BlendMode.SrcIn)}
        })
    }
}
@Composable fun Action(title:String,chosen:Boolean=false,click:()->Unit){
    val tint by animateColorAsState(if(chosen)scarlet else Color.Transparent,tween(155),label="选中")
    Box(Modifier.padding(2.dp).heightIn(min=42.dp).background(tint).inkTap(click).padding(horizontal=11.dp,vertical=8.dp),
        contentAlignment=Alignment.Center){Label(title,15,if(chosen)linen else soot)}
}
@Composable fun BarKey(s:String,selected:Boolean=false,hold:(()->Unit)?=null,click:()->Unit){
    val wide=LocalConfiguration.current.screenWidthDp>=638
    val width=if(s=="擦" || s=="净稿" || s=="显帖" || s=="清屏")if(wide)48.dp else 40.dp else if(wide)39.dp else 34.dp
    Box(Modifier.defaultMinSize(width,46.dp).combinedClickable(onLongClick=hold,onClick=click).padding(horizontal=4.dp),
        contentAlignment=Alignment.Center){Label(s,if(s.length==1)20 else 14,if(selected)gold else dim)}
}
@Composable fun SliderLine(v:Float,set:(Float)->Unit){
    val cb by rememberUpdatedState(set)
    Canvas(Modifier.fillMaxWidth().height(37.dp).pointerInput(Unit){
        awaitEachGesture{
            val down=awaitFirstDown()
            cb((down.position.x/size.width).coerceIn(0f,1f))
            down.consume()
            drag(down.id){cb((it.position.x/size.width).coerceIn(0f,1f));it.consume()}
        }
    }){
        val x=size.width*v.coerceIn(0f,1f)
        drawLine(Color(0x4550473b),Offset(0f,center.y),Offset(size.width,center.y),2f)
        drawLine(scarlet,Offset(0f,center.y),Offset(x,center.y),3f)
        drawCircle(scarlet.copy(alpha=.12f),10.dp.toPx(),Offset(x,center.y));drawCircle(scarlet,5.dp.toPx(),Offset(x,center.y))
    }
}
@Composable fun Scale(title:String,v:Float,min:Float=0f,max:Float=1f,set:(Float)->Unit){
    Row(Modifier.fillMaxWidth().padding(vertical=4.dp),verticalAlignment=Alignment.CenterVertically){
        Label(title,14,stone,Modifier.width(76.dp))
        Box(Modifier.weight(1f)){SliderLine((v-min)/(max-min)){set(min+(max-min)*it)}}
        Label(if(max>5)v.roundToInt().toString() else "%.2f".format(v),13,stone,Modifier.width(47.dp))
    }
}
@Composable fun Diagnostics(d:Studio,top:Dp){
    var text by remember{mutableStateOf("")}
    LaunchedEffect(Unit){while(true){
        val r=Runtime.getRuntime()
        text=d.lastTool+"   "+d.measure+"\n%.0f Hz    %.1f fps    CPU %.2f ms    %d MB".format(d.hz,d.stage.fps,d.stage.cost,(r.totalMemory()-r.freeMemory())/1048576)+
            "\n"+d.stage.info+"   墨 %.2f 水 %.2f".format(d.ink,d.water)+"\n"+d.stage.backend
        delay(330)
    }}
    Label(text,11,linen,Modifier.padding(top=top).background(Color(0xca151515)).clickable{d.panel="验收"}.padding(8.dp))
}
@Composable fun Playback(d:Studio,modifier:Modifier) {
    LaunchedEffect(d.playing) {
        if(d.playing){
            val duration=d.replayDuration
            var then=withFrameMillis{it}
            while(d.progress<1f && d.playing) {
                val now=withFrameMillis{it}
                d.seek(d.progress+(now-then).coerceIn(0L,80L)*d.rate/duration);then=now
            }
            d.playing=false
        }
    }
    Column(modifier.fillMaxWidth().height(104.dp).background(linen).padding(horizontal=12.dp)){
        Row(Modifier.fillMaxWidth().height(51.dp),verticalAlignment=Alignment.CenterVertically){
            Action(if(d.playing)"暂停" else if(d.progress==1f)"重播" else "播放",true){
                if(d.progress==1f)d.seek(0f)
                d.playing=!d.playing
            }
            Box(Modifier.weight(1f).padding(horizontal=12.dp)){SliderLine(d.progress){d.playing=false;d.seek(it)}}
            if(!d.albumReplay)Action(if(d.clean)"显帖" else "净稿",d.clean){d.toggleGuide()}
            Action("退出"){d.exitReplay()}
        }
        Row(Modifier.fillMaxWidth().height(48.dp),verticalAlignment=Alignment.CenterVertically){
            Label("行笔",17,soot,face=d.art.kai)
            Label("缓",13,stone,Modifier.padding(start=14.dp))
            Box(Modifier.weight(1f).padding(horizontal=10.dp)){
                // Logarithmic scale puts natural speed exactly at the middle.
                Canvas(Modifier.fillMaxWidth().height(37.dp)){
                    repeat(21){i->
                        val x=size.width*i/20
                        val dy=(if(i==10)10 else if(i%5==0)7 else 3).dp.toPx()
                        drawLine(if(i==10)scarlet else stone.copy(.48f),Offset(x,center.y-dy),Offset(x,center.y+dy),1.dp.toPx())
                    }
                }
                SliderLine((log2(d.rate)+1f)/2){d.rate=(2f.pow(it*2-1)*100).roundToInt()/100f}
            }
            Label("疾",13,stone)
            Label("%.2f×".format(java.util.Locale.ROOT,d.rate),15,scarlet,Modifier.width(65.dp).inkTap{d.rate=1f}.padding(vertical=12.dp))
        }
    }
}
