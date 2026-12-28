@file:OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
package studio.mojing.ink

import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.staggeredgrid.LazyStaggeredGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.input.pointer.*
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.*
import kotlin.math.*

// Rebuild from the initial selection when reversing direction. No toggling twice
// when the thumb jitters over the same card, or a recycled tile is composed.
internal fun selectionRange(base:Set<Long>,records:List<Record>,start:Int,end:Int,lanes:Int):Set<Long>{
    val first=min(start,end)/lanes*lanes
    val last=min(records.lastIndex,(max(start,end)/lanes+1)*lanes-1)
    val remove=records[start].id in base
    return base.toMutableSet().apply{
        for(i in first..last)if(remove)remove(records[i].id) else add(records[i].id)
    }
}

fun Modifier.selectWorks(d:Studio,state:LazyStaggeredGridState,records:List<Record>,columns:Int)=
    pointerInput(records,state,columns){
        val m=d.album
        val edge=26.dp.toPx()
        val zone=54.dp.toPx()
        val step=14.dp.toPx()
        coroutineScope{
            awaitEachGesture{
                val down=awaitFirstDown(requireUnconsumed=false,pass=PointerEventPass.Main)
                if(m.askDelete || m.busy)return@awaitEachGesture
                fun at(pos:Offset):Int?{
                    val x=pos.x.coerceIn(0f,size.width-1f)
                    val y=pos.y.coerceIn(0f,size.height-1f)
                    val tile=state.layoutInfo.visibleItemsInfo.minByOrNull{
                        val dx=abs(x-it.offset.x-it.size.width*.5f)-it.size.width*.5f
                        val dy=abs(y-it.offset.y-it.size.height*.5f)-it.size.height*.5f
                        max(0f,dx)+max(0f,dy)
                    }?:return null
                    return tile.index.takeIf{it in records.indices && records[it].id==tile.key}
                }
                val start=at(down.position)?:return@awaitEachGesture
                // Use the contact's uptime as well as the timer. When the UI thread
                // is busy decoding covers, a MOVE may arrive before the timeout runs.
                var point=down.position
                var released=false
                val early=withTimeoutOrNull(430L){
                    while(true){
                        val e=awaitPointerEvent(PointerEventPass.Initial)
                        val p=e.changes.singleOrNull()?:return@withTimeoutOrNull true
                        if(p.id!=down.id || p.isConsumed || (p.position-down.position).getDistance()>viewConfiguration.touchSlop)
                            return@withTimeoutOrNull true
                        point=p.position
                        if(p.uptimeMillis-down.uptimeMillis>=430L){
                            p.consume()
                            released=!p.pressed
                            break
                        }
                        if(!p.pressed)return@withTimeoutOrNull true
                    }
                    false
                }
                if(early==true)return@awaitEachGesture
                if(m.busy || m.askDelete)return@awaitEachGesture
                val lanes=if(down.position.x<edge || down.position.x>size.width-edge)columns else 1
                val initial=m.chosen
                var last=-1
                fun select(i:Int){
                    if(i==last)return
                    last=i
                    m.chosen=selectionRange(initial,records,start,i,lanes)
                }
                m.selecting=true;select(start);d.cue(3)
                if(released)return@awaitEachGesture
                var moved=false
                // Run only in the edge band and stop on UP, CANCEL or disposal.
                val handler=android.os.Handler(android.os.Looper.getMainLooper())
                val viewport=size.height.toFloat()
                var velocity=0f
                val scroll=object:Runnable{
                    override fun run(){
                        if(!m.selecting || velocity==0f)return
                        val amount=state.dispatchRawDelta(step*velocity)
                        at(point)?.let{select(it)}
                        if(amount!=0f)handler.postDelayed(this,16L)
                    }
                }
                try{
                    while(true){
                        val e=awaitPointerEvent(PointerEventPass.Initial)
                        val change=e.changes.firstOrNull{it.id==down.id}?:break
                        change.consume()
                        point=change.position
                        if(!change.pressed || e.changes.size!=1)break
                        if((point-down.position).getDistance()>viewConfiguration.touchSlop)moved=true
                        if(moved){
                            at(point)?.let{select(it)}
                            val speed=when{
                                point.y<zone->(point.y-zone)/zone
                                point.y>viewport-zone->(point.y-viewport+zone)/zone
                                else->0f
                            }
                            velocity=speed.coerceIn(-1f,1f)
                            if(velocity!=0f && !handler.hasCallbacks(scroll))handler.post(scroll)
                        }
                    }
                }finally{handler.removeCallbacks(scroll)}
            }
        }
    }

@Composable fun BoxScope.SelectionMark(checked:Boolean){
    if(checked)Box(Modifier.matchParentSize().background(Color(0x242a1404)).border(2.dp,gold))
    Box(Modifier.align(Alignment.TopEnd).padding(8.dp).size(24.dp)
        .semantics{selected=checked}.background(if(checked)scarlet else Color(0x7330251c),CircleShape)
        .border(1.2.dp,linen,CircleShape),contentAlignment=Alignment.Center){
        if(checked)Canvas(Modifier.size(15.dp)){
            val a=Offset(size.width*.40f,size.height*.75f)
            drawLine(linen,Offset(1f,size.height*.45f),a,2.dp.toPx(),StrokeCap.Round)
            drawLine(linen,a,Offset(size.width-1f,size.height*.20f),2.dp.toPx(),StrokeCap.Round)
        }
    }
}
@Composable fun SelectionHeader(d:Studio){
    val m=d.album
    Row(Modifier.fillMaxWidth().height(if(androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp<445)48.dp else 62.dp)
        .padding(horizontal=12.dp),verticalAlignment=Alignment.CenterVertically){
        Label("取消",16,linen,Modifier.inkTap{d.backPanel()}.padding(12.dp))
        Label("已选 ${m.chosen.size} 件",19,gold,Modifier.weight(1f),d.art.kai)
        if(m.chosen.isEmpty() || m.askDelete || m.busy)Label("删除",16,stone,Modifier.padding(12.dp))
        else Seal("删除"){m.askDelete=true}
    }
}
@Composable fun SelectionActions(d:Studio,records:List<Record>){
    val m=d.album
    val unlocked=m.chosen.filterNot{d.protectedWork(it)}
    val locks=m.chosen.size-unlocked.size
    Row(Modifier.fillMaxWidth().height(50.dp).background(Color(0xff302d29)).padding(horizontal=10.dp),verticalAlignment=Alignment.CenterVertically){
        when{
            m.busy->Label("正在移入回收站",14,linen)
            m.askDelete->{
                Label(when{
                    unlocked.isEmpty()->"已封笔，请先解除封笔"
                    locks>0->"删除 ${unlocked.size} 件，保留 $locks 件封笔"
                    else->"${unlocked.size} 件移入回收站"
                },14,linen,Modifier.weight(1f))
                if(unlocked.isNotEmpty())Seal("确认删除"){
                    m.busy=true
                    d.host.lifecycleScope.launch{
                        val done=withContext(Dispatchers.IO){unlocked.filter{runCatching{d.store.moveToTrash(it)}.getOrDefault(false)}.toSet()}
                        if(d.id in done)d.discardActive(d.id)
                        m.update(m.records.filterNot{it.id in done})
                        m.busy=false;m.exitSelection()
                        d.message(if(done.size==unlocked.size)"已移入回收站，可恢复" else "${done.size} 件已移入，其他原作保留")
                    }
                }else BarKey("返回"){m.askDelete=false}
            }
            else->{
                val all=m.chosen.size==records.size
                BarKey(if(all)"全不选" else "全选"){m.chosen=if(all)emptySet() else records.map{it.id}.toSet()}
                Label(if(locks>0)"已封笔 $locks 件，删除时保留" else "轻点增减 · 长按滑选",13,tea,Modifier.weight(1f))
            }
        }
    }
}
