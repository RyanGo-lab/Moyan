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
import androidx.compose.ui.semantics.*
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.*
import kotlin.math.*

fun arrange(w:Int,h:Int,den:Float,top:Int,bottom:Int,d:Studio):Layout{
    val content=(h-top-bottom).coerceAtLeast(1)
    var area=Area(0,top,w,content)
    var left:Area?=null
    if(d.split && !d.clean && !d.replay) {
        val hinge=d.hinge
        val gap=(10*den).roundToInt()
        if(d.across){
            val cy=hinge?.centerY()?.takeIf{it in (top+gap+1) until (h-bottom-gap)}?:top+content/2
            val safe=max(gap,(hinge?.height()?:0)/2)
            left=Area(0,top,w,max(1,cy-safe-top))
            area=Area(0,cy+safe,w,max(1,h-bottom-cy-safe))
        }else{
            val cx=hinge?.centerX()?.takeIf{it in (gap+1) until (w-gap)}?:w/2
            val safe=max(gap,(hinge?.width()?:0)/2)
            val side=max(1,min(cx,w-cx)-safe)
            left=Area(cx-safe-side,top,side,content)
            area=Area(cx+safe,top,side,content)
        }
    }
    val bowls=if(bottom==0 || d.replay)emptyList() else {
        val size=min(w*.208f,bottom*.89f).toInt()
        val offset=(w*((if(w>h && w>=610*den).048f else .014f)+d.dock*.04f)).toInt()
        val start=if(d.leftHand)w-offset-2*size else offset
        List(2){Area(start+it*size,h-bottom+(bottom-size)/2,size,size)}
    }
    return Layout(area,left,bowls)
}
@Composable fun Workspace(d:Studio) {
    CompositionLocalProvider(LocalDesk provides d) {
        MemoryTimer(d)
        val vessels=d.cabinet.desk
        LaunchedEffect(vessels){
            val old=d.stage.wares
            val next=kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default){
                vessels.map{c->old.find{it.clay==c}?:VesselSkin(c,Potter.render(d.host,c))}
            }
            d.stage.wares=next
            d.view.requestRender()
        }
        LaunchedEffect(d.panel,d.immersive){
            d.exitHintAt=0L
        }
        BackHandler{
            when{
                d.replay->d.exitReplay()
                d.panel!=""->d.backPanel()
                d.immersive->{d.immersive=false;d.auto=false}
                d.returnFromDesk()->Unit
                else->{
                    val time=android.os.SystemClock.elapsedRealtime()
                    if(d.exitHintAt>0 && time-d.exitHintAt<1800)d.host.finish()
                    else d.exitHintAt=time
                }
            }
        }
        val statusSpace=if(d.showStatus)Modifier.windowInsetsPadding(WindowInsets.statusBarsIgnoringVisibility) else Modifier
        Box(Modifier.fillMaxSize().background(desk).then(statusSpace).navigationBarsPadding().displayCutoutPadding()){
        BoxWithConstraints(Modifier.fillMaxSize().background(desk)){
            val den=LocalDensity.current
            val w=constraints.maxWidth
            val h=constraints.maxHeight
            val format=windowFormat()
            val horizontal=format==DeskFormat.LANDSCAPE && maxWidth>=610.dp
            val narrow=maxWidth<695.dp
            val tiny=maxWidth<510.dp
            val maxWidthForKeys=maxWidth>=392.dp
            val denseKeys=maxWidth in 392.dp..425.dp
            val top=if(d.immersive || d.replay)0.dp else if(maxHeight<450.dp)38.dp else 50.dp
            val bottom=when{
                d.replay->104.dp
                d.immersive->0.dp
                horizontal->(maxHeight*.207f).coerceIn(94.dp,174.dp)
                format==DeskFormat.OPEN_PORTRAIT->minOf(maxWidth*.256f,maxHeight*.21f,190.dp)
                else->minOf(maxWidth*.267f,maxHeight*.216f,192.dp)
            }
            val layout=arrange(w,h,den.density,with(den){top.roundToPx()},with(den){bottom.roundToPx()},d).let{if(d.devices.calibration>=0)it.copy(bowls=emptyList()) else it}
            SideEffect{if(d.stage.layout!=layout){d.stage.layout=layout;if(!d.replay)d.stage.refocus();d.view.requestRender()}}
            AndroidView({d.view},Modifier.fillMaxSize())
            if(!d.immersive && !d.replay && d.devices.calibration<0)Row(Modifier.fillMaxWidth().height(top).background(Color(0xff212226)).padding(horizontal=4.dp),
                verticalAlignment=Alignment.CenterVertically) {
                Row(Modifier.combinedClickable(onLongClick={d.stats=!d.stats},onClick={if(d.album.origin!=null)d.returnToAlbum() else d.panel="卷册"}).padding(horizontal=if(denseKeys)1.dp else 5.dp,vertical=6.dp),verticalAlignment=Alignment.CenterVertically) {
                    Label(if(d.album.origin==null)"墨砚" else "回作品",if(d.album.origin==null)20 else 16,linen,face=d.art.xing)
                    Box(Modifier.size(6.dp,11.dp).background(scarlet))
                }
                if(this@BoxWithConstraints.maxWidth>=354.dp)DeskHistory(false,tiny,denseKeys){d.undo()}
                if(this@BoxWithConstraints.maxWidth>=380.dp)DeskHistory(true,tiny,denseKeys){d.redo()}
                if(!narrow)Label(d.page.name,14,dim,Modifier.widthIn(max=82.dp).clickable{d.panel="题名"}.padding(6.dp))
                Spacer(Modifier.weight(1f))
                Box(Modifier.padding(horizontal=if(denseKeys)1.dp else if(tiny)5.dp else 12.dp).size(if(tiny)35.dp else 56.dp,36.dp)
                    .background(scarlet).inkTap{d.panel="字帖"},contentAlignment=Alignment.Center){
                    Label(if(tiny)"帖" else "字帖",if(tiny)21 else 18,linen,face=d.art.kai)
                }
                BarKey(if(d.clean)"显帖" else "净稿",d.clean){d.toggleGuide()}
                if(!narrow)BarKey("临摹"){d.panel="临摹"}
                BarKey(if(tiny)"笔" else "笔架"){d.panel="笔架"}
                BarKey(if(tiny)"清" else "清屏",false,{d.panel="清屏选项"}){d.clear()}
                if(!narrow)BarKey("移",d.move){d.move=!d.move}
                if(maxWidthForKeys)BarKey("复位",d.locked,{d.toggleLock()}){d.reset()}
                BarKey(if(tiny)"展" else "全屏"){d.immersive=true}
                StudioPortal(d,tiny)
            }
            if(!d.replay && d.devices.calibration<0)EdgeRail(d,maxWidth,maxHeight)
            if(d.exitHintAt!=0L){
                LaunchedEffect(d.exitHintAt){delay(1800);d.exitHintAt=0}
                Label("再按一次退出墨砚",15,linen,Modifier.align(Alignment.BottomCenter).padding(bottom=bottom+24.dp)
                    .background(night).padding(horizontal=18.dp,vertical=10.dp))
            }
            if(d.replay)Playback(d,Modifier.align(Alignment.BottomCenter))
            else if(!d.immersive && d.devices.calibration<0) {
                val shelfWidth=maxWidth
                val hand=d.leftHand
                val a=if(hand)Alignment.BottomStart else Alignment.BottomEnd
                val mid=if(horizontal){if(hand).39f else .61f}else if(hand).35f else .65f
                val paperWidth=minOf(maxWidth*.112f,bottom*(if(horizontal).63f else .572f))
                DeskPaper(d,paperWidth,Modifier.align(Alignment.BottomStart).offset(x=maxWidth*mid-maxOf(48.dp,paperWidth)/2,y=-(bottom-maxOf(48.dp,paperWidth*1.36f))/2))
                Column(Modifier.align(a).width(maxWidth*.245f).height(bottom).clipToBounds(),
                    verticalArrangement=Arrangement.Center,horizontalAlignment=if(hand)Alignment.Start else Alignment.End){
                    val slots=d.deskPens
                    for(i in slots) {
                        val dx by animateDpAsState(if(d.activePen==i)0.dp else minOf(bottom*.22f,shelfWidth*.054f),tween(170),label="取笔")
                        Box(Modifier.offset{IntOffset((if(hand)-dx else dx).roundToPx(),0)}.height(bottom*(.888f/slots.size)).graphicsLayer{scaleX=if(hand)-1f else 1f},contentAlignment=Alignment.Center){
                            ToolImage(i,minOf(shelfWidth*.234f,bottom*1.02f),d.tipTone,if(d.activePen==i)d.ink else .08f,d.tipLight)
                            if(d.activePen==i){
                                Box(Modifier.align(Alignment.CenterEnd).background(scarlet).graphicsLayer{scaleX=if(hand)-1f else 1f}.padding(horizontal=4.dp,vertical=1.dp)){
                                    Label(penShelf[i].label,if(bottom>120.dp)13 else 10,linen,face=d.art.kai)
                                }
                            }
                        }
                    }
                }
                val last=if(hand)layout.bowls.firstOrNull() else layout.bowls.lastOrNull()
                if(last!=null){
                    val x=with(den){(if(hand)last.x else last.x+last.w).toDp()}
                    val gap=(if(hand)x-maxWidth*mid else maxWidth*mid-x)-maxOf(48.dp,paperWidth)/2
                    val wide=gap>=100.dp && bottom>=92.dp
                    val keysWidth=if(wide)minOf(gap-4.dp,138.dp) else minOf(gap,52.dp).coerceAtLeast(36.dp)
                    val inset=if(horizontal)maxOf(0.dp,(gap-keysWidth)*.39f) else 0.dp
                    Column(Modifier.align(Alignment.BottomStart).offset(x=if(hand)x-keysWidth-inset else x+inset).width(keysWidth).height(bottom),
                        horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.Center){
                        Row(Modifier.height(minOf(48.dp,bottom*.49f)),verticalAlignment=Alignment.CenterVertically){
                            Box(Modifier.size(44.dp).inkTap{d.panel="颜料"},contentAlignment=Alignment.Center){
                                Box(Modifier.size(33.dp).clip(CircleShape).background(Color(0xff343436)),contentAlignment=Alignment.Center){
                                    Box(Modifier.size(20.dp).background(Brush.linearGradient(listOf(Color(d.strokeTone),Color(d.highlighted?:d.strokeTone))),CircleShape).border(1.dp,dim,CircleShape))
                                }
                            }
                            if(wide)BarKey("水墨",d.real){d.panel="颜料"}
                        }
                        if(wide)BasinKeys(d,true)
                        else Box(Modifier.fillMaxWidth().height(minOf(48.dp,bottom*.5f)).inkTap{d.panel="颜料"},
                            contentAlignment=Alignment.Center){Label("水墨",15,if(d.real)gold else dim,face=d.art.kai)}
                    }
                }
            }
            d.hover?.let{pt->Canvas(Modifier.fillMaxSize()){
                val z=d.stage.cam.scale(d.page,layout.sheet)
                val r=if(d.eraser || d.rubbing)d.rubber.size(z,density,d.devices.mode==5)*z*.5f else (d.pageBrush().brush.size*(if(d.setup.screen)d.density else z)*.36f).coerceIn(3f,100f)
                if(d.eraser || d.rubbing)drawCircle(Color.White.copy(.71f),r,Offset(pt.x,pt.y),style=Outline(4f))
                drawCircle(Color(d.strokeTone).copy(.56f),r,Offset(pt.x,pt.y),style=Outline(1.5f))
                drawCircle(Color(d.strokeTone),1.7f,Offset(pt.x,pt.y))
            }}
            if((d.session?.count?:0)>1 && !d.immersive && !d.replay && d.devices.calibration<0){
                val s=d.session
                val tag="第 ${(s?.index?:0)+1} / ${s?.count} 页"
                Label(tag,13,gold,Modifier.align(Alignment.BottomCenter).padding(bottom=6.dp)
                    .background(Color(0xe6272625)).clickable{d.panel="进度"}.padding(horizontal=8.dp,vertical=7.dp))
            }
            if(!d.replay && d.cleared!=0L){
                LaunchedEffect(d.cleared){delay(3800);d.cleared=0}
                Label("已清屏   ·   撤销",15,gold,Modifier.align(Alignment.BottomCenter).padding(bottom=bottom+10.dp)
                    .background(desk).clickable{d.undo()}.padding(horizontal=16.dp,vertical=9.dp))
            }
            if(d.devices.calibration>=0)CalibrationBar(d,Modifier.align(Alignment.BottomCenter))
            if(d.stats)Diagnostics(d,top)
            PaperPicker(d,bottom)
            if(d.task!="")Column(Modifier.align(Alignment.Center).background(linen).padding(22.dp),horizontalAlignment=Alignment.CenterHorizontally){
                Label(d.task)
                if(d.task!="正在整理笔迹" && d.task!="正在展卷" && d.task!="正在处理原图")Action("取消"){d.host.export.cancel=true}
            }
        }
        if(!d.replay)d.NavigationHost()
        }
    }
}

@Composable private fun DeskHistory(redo:Boolean,tiny:Boolean,dense:Boolean,action:()->Unit){
    Box(Modifier.width(if(dense)30.dp else if(tiny)34.dp else 42.dp).fillMaxHeight()
        .semantics{contentDescription=if(redo)"重做" else "撤销"}.inkTap(action),contentAlignment=Alignment.Center){
        Canvas(Modifier.size(21.dp).graphicsLayer{scaleX=if(redo)-1f else 1f}){
            val u=size.width/24
            val curve=Path().apply{
                moveTo(7.8f*u,4.6f*u);lineTo(2.8f*u,9.4f*u);lineTo(7.8f*u,14.1f*u)
                moveTo(3.5f*u,9.4f*u);lineTo(12.2f*u,9.4f*u)
                cubicTo(18.2f*u,9.4f*u,21.2f*u,12.9f*u,21.2f*u,19.1f*u)
            }
            drawPath(curve,linen.copy(.69f),style=Outline(1.85f*u,cap=StrokeCap.Round,join=StrokeJoin.Round))
        }
    }
}
@Composable private fun StudioPortal(d:Studio,tiny:Boolean){
    val width=if(tiny)45.dp else 58.dp
    Box(Modifier.fillMaxHeight().width(width+10.dp)
        .semantics{contentDescription="文房与设置"}.inkTap{d.panel="文房"},contentAlignment=Alignment.Center){
        Spacer(Modifier.align(Alignment.CenterStart).size(.65.dp,19.dp).background(linen.copy(.16f)))
        Asset("portal-ink",m=Modifier.padding(start=3.dp).size(width,width*204f/558f))
    }
}
