@file:OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class, androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
package studio.mojing.ink

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.unit.*
import kotlin.math.*
import androidx.compose.ui.layout.*
import androidx.compose.ui.semantics.*
import androidx.compose.ui.graphics.drawscope.Stroke as Line
import kotlinx.coroutines.delay

@Composable fun BoxScope.EdgeRail(d:Studio,width:Dp,height:Dp){
    val opts=d.options
    val full=d.immersive
    val right=when(opts.side){1->false;2->true;else->d.leftHand}
    val list=if(full)listOf("撤销") else opts.normal
    val available=(height-12.dp).coerceAtLeast(50.dp)
    val estimated=minOf(available,(72+50*list.size).dp)
    val y=(height-estimated)*.32f*(opts.level-1)
    val shiftY by animateDpAsState(y,tween(180),label="位置")
    val shift=d.railOffset
    val lift=shiftY
    val anchor=object:Alignment{
        override fun align(size:IntSize,space:IntSize,layoutDirection:LayoutDirection):IntOffset{
            val span=(space.width-size.width).coerceAtLeast(0)
            val center=(space.height-size.height)*.5f
            val limit=(center-4*d.density).coerceAtLeast(0f)
            val base=(lift.value*d.density).coerceIn(-limit,limit)
            val range=d.rail.range
            range.set(if(right)-span.toFloat() else 0f,-limit-base,if(right)0f else span.toFloat(),limit-base)
            val dx=shift.x.coerceIn(range.left,range.right)
            val dy=shift.y.coerceIn(range.top,range.bottom)
            return IntOffset((if(right)span else 0)+dx.roundToInt(),(center+base+dy).roundToInt())
        }
    }
    Column(Modifier.align(anchor)
        .padding(horizontal=4.dp).heightIn(max=available).clip(RoundedCornerShape(4.dp))
        .background(Color(0xeb202124)).border(if(d.locked || d.railDragging)2.dp else .6.dp,if(d.locked || d.railDragging)gold else Color(0x668d7857),RoundedCornerShape(4.dp))
        .animateContentSize(tween(165)).verticalScroll(rememberScrollState(),enabled=available<(72+50*list.size).dp),horizontalAlignment=Alignment.CenterHorizontally){
            Box(Modifier.size(68.dp,72.dp).systemGestureExclusion { c ->
                val pad=13*d.density
                androidx.compose.ui.geometry.Rect(-pad,-pad,c.size.width+pad,c.size.height.toFloat())
            }.onGloballyPositioned{coordinates->
                val bounds=coordinates.boundsInWindow();d.view.eraserHit.set(bounds.left,bounds.top,bounds.right,bounds.bottom)
            }.background(if(d.eraser || d.rubbing)scarlet else Color.Transparent),contentAlignment=Alignment.Center){
                RubberKey(d,true)
                if(d.locked)Padlock(true,Modifier.align(Alignment.TopEnd).padding(5.dp).size(16.dp))
            }
            for(k in list)key(k){
                when(k){
                    "锁纸"->BarKey(if(d.locked)"解锁" else "锁纸",d.locked){d.toggleLock()}
                    "撤销"->Box(Modifier.size(62.dp,50.dp).onGloballyPositioned{c->
                        val hit=c.boundsInWindow();d.rail.undo.set(hit.left,hit.top,hit.right,hit.bottom)
                    }.semantics{contentDescription="撤销，长按拖动侧栏"}.inkTap{d.undo()},contentAlignment=Alignment.Center){
                        Canvas(Modifier.size(26.dp)){
                            val u=size.width/24f
                            val path=Path().apply{
                                moveTo(9*u,4*u);lineTo(3*u,10*u);lineTo(9*u,16*u)
                                moveTo(3*u,10*u);lineTo(14*u,10*u)
                                cubicTo(19*u,10*u,22*u,14*u,21*u,20*u)
                            }
                            drawPath(path,linen,style=Line(1.85f*u,cap=StrokeCap.Round,join=StrokeJoin.Round))
                        }
                    }
                    "重做"->BarKey("↷"){d.redo()}
                    "净稿"->BarKey(if(d.clean)"显帖" else "净稿",d.clean){d.toggleGuide()}
                    "复位"->BarKey(k){d.reset()}
                    "笔架"->BarKey(k){d.panel="笔架"}
                    "换纸"->BarKey(k){d.panel="纸笺"}
                    "再练"->BarKey(k){d.again()}
                    "寻字"->BarKey(k){d.panel="寻字"}
                    "设置"->BarKey(k){d.panel="偏好"}
                }
            }
    }
    if(full){
        FullDeskTools(d)
        InkPocket(d)
    }
    var pulse by remember{mutableStateOf(false)}
    LaunchedEffect(d.lockPulse){
        if(d.lockPulse!=0){pulse=true;delay(680);pulse=false;d.lockPulse=0}
    }
    androidx.compose.animation.AnimatedVisibility(pulse,Modifier.align(Alignment.Center),enter=fadeIn()+scaleIn(initialScale=.82f),exit=fadeOut()){
        Padlock(d.locked,Modifier.size(76.dp).background(night.copy(.91f),RoundedCornerShape(13.dp)).padding(16.dp))
    }
}
@Composable private fun BoxScope.FullDeskTools(d:Studio){
    // Only the first reveal in a new full-screen session retracts automatically.
    LaunchedEffect(d.cornerIntro){
        if(d.cornerIntro){
            withFrameNanos { }
            delay(260)
            if(d.cornerIntro && d.immersive){
                d.corner=false
                d.cornerIntro=false
            }
        }
    }
    val progress by animateFloatAsState(if(d.corner)1f else 0f,
        tween(if(d.corner)255 else 250,easing=FastOutSlowInEasing),label="书案边签")
    val shape=RoundedCornerShape(6.dp)
    Row(Modifier.align(Alignment.TopEnd).padding(top=10.dp,end=10.dp*progress)
        .height(48.dp),verticalAlignment=Alignment.CenterVertically){
        // Clip both drawing and hit testing to the visible strip, leaving paper usable.
        if(progress>0f)Box(Modifier.width(190.dp*progress).fillMaxHeight().clipToBounds(),contentAlignment=Alignment.CenterStart){
            Row(Modifier.wrapContentWidth(Alignment.Start,unbounded=true).width(190.dp).fillMaxHeight()
                .background(night.copy(.96f),RoundedCornerShape(topStart=6.dp,bottomStart=6.dp))
                .graphicsLayer{alpha=progress},verticalAlignment=Alignment.CenterVertically){
                Box(Modifier.weight(1f).fillMaxHeight().inkTap{d.cornerIntro=false;d.panel="随身笔墨"},contentAlignment=Alignment.Center){
                    Label("笔墨",17,gold,face=d.art.kai)
                    if(d.real && d.config.pen<4)InkLevel(d,Modifier.align(Alignment.BottomCenter).padding(bottom=6.dp).size(35.dp,2.dp))
                }
                Spacer(Modifier.size(.7.dp,18.dp).background(gold.copy(.5f)))
                Box(Modifier.weight(1f).fillMaxHeight().inkTap{d.cornerIntro=false;d.toggleGuide()},contentAlignment=Alignment.Center){
                    Label(if(d.clean)"显帖" else "净稿",17,if(d.clean)gold else linen,face=d.art.kai)
                }
                Spacer(Modifier.size(.7.dp,18.dp).background(gold.copy(.5f)))
                Box(Modifier.weight(1f).fillMaxHeight().inkTap{d.immersive=false;d.auto=false},contentAlignment=Alignment.Center){
                    Label("退出",17,linen,face=d.art.kai)
                }
            }
        }
        Box(Modifier.size(46.dp,48.dp).semantics{contentDescription=if(d.corner)"收起全屏工具" else "展开全屏工具"}
            .inkTap{d.cornerIntro=false;d.corner=!d.corner},contentAlignment=Alignment.CenterEnd){
            val w=26.dp+20.dp*progress
            Canvas(Modifier.width(w).height(48.dp).clip(shape)){
                drawRect(scarlet)
                val u=1.dp.toPx()
                val cx=center.x;val cy=center.y
                val pen=2.1f*u
                fun line(a:Float,b:Float,x:Float,y:Float,alpha:Float=1f){
                    drawLine(linen.copy(alpha),Offset(cx+a*u,cy+b*u),Offset(cx+x*u,cy+y*u),pen,StrokeCap.Round)
                }
                val end=2.2f+7.8f*progress
                line(end,-10f,end,10f)
                line(-2.2f-9f*progress,-10f+10f*progress,-2.2f+6f*progress,10f-10f*progress)
                line(-2.5f,-6.5f,4f,0f,progress)
                line(-2.5f,6.5f,4f,0f,progress)
            }
        }
    }
}
@Composable private fun Padlock(locked:Boolean,modifier:Modifier){
    Canvas(modifier.semantics{contentDescription=if(locked)"纸张已固定" else "纸张可移动"}){
        val u=size.width/24f
        val arch=Path().apply{
            moveTo(7*u,12*u);lineTo(7*u,8*u)
            cubicTo(7*u,1*u,17*u,1*u,17*u,8*u)
            if(locked)lineTo(17*u,12*u)
        }
        drawPath(arch,gold,style=Line(u*2.3f,cap=StrokeCap.Round))
        drawRoundRect(gold,Offset(3*u,11*u),androidx.compose.ui.geometry.Size(18*u,12*u),androidx.compose.ui.geometry.CornerRadius(2*u))
        drawCircle(night,1.8f*u,Offset(12*u,16*u))
        drawLine(night,Offset(12*u,16*u),Offset(12*u,19*u),2*u)
    }
}
@Composable fun EdgeEditor(d:Studio){
    val opt=d.options
    val keys=opt.normal
    Rule("侧栏位置")
    FlowRow{listOf("随惯用手","左侧","右侧").forEachIndexed{i,n->Action(n,opt.side==i){opt.side=i;d.railOffset=Offset.Zero;opt.save()}}}
    FlowRow{listOf("偏上","居中","偏下").forEachIndexed{i,n->Action(n,opt.level==i){opt.level=i;d.railOffset=Offset.Zero;opt.save()}}}
    Rule("侧栏预览")
    FlowRow(Modifier.fillMaxWidth().background(night).padding(8.dp),verticalArrangement=Arrangement.Center){
        (listOf("擦")+keys).forEach{
            Label(it,17,if(it in keys)linen else gold,Modifier.padding(9.dp),d.art.kai)
        }
    }
    FoldSection("添加或移除按键 · ${keys.size}/3"){
    FlowRow{
        for(k in shortcuts)Action(k,k in keys){
            if(k !in keys && keys.size>=3)d.message("请先移除一项")
            else{
                val next=if(k in keys)keys-k else keys+k
                opt.normal=next
                opt.save()
            }
        }
    }
    }
    Label("长按「擦」锁纸，长按撤销拖动侧栏",14,stone,Modifier.padding(vertical=8.dp))
    FlowRow{Action("恢复默认"){opt.resetRail();d.railOffset=Offset.Zero};Action("完成",true){d.backPanel()}}
}

