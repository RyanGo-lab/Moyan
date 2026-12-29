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

import androidx.compose.foundation.lazy.grid.*
import androidx.compose.foundation.gestures.*
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.*
import androidx.compose.ui.graphics.drawscope.Stroke

@Composable fun ToolImage(index:Int,w:Dp,tint:Int,fill:Float,second:Int?=null){
    val base=penShelf[index].base
    if(index>=7)AtelierTip(index,w,tint,fill,second)
    else if(base<4)Pen(base,w,tint,fill,second)
    else HardNib(base,w,tint,second)
}
@Composable fun SheetSection(modifier:Modifier=Modifier,content:@Composable ColumnScope.()->Unit){
    Box(modifier.fillMaxWidth().background(linen)){
        Asset("pulp",m=Modifier.matchParentSize().alpha(.11f))
        Column(Modifier.fillMaxWidth().padding(horizontal=15.dp,vertical=10.dp),content=content)
    }
}
@Composable fun DeskBanner(d:Studio,title:String,subtitle:String,motif:Int){
    Box(Modifier.fillMaxWidth().height(104.dp).background(paperColors[3])){
        Asset("pulp",m=Modifier.matchParentSize().alpha(.15f))
        Plate(d,"study:$motif",Modifier.align(Alignment.CenterEnd).fillMaxHeight().fillMaxWidth(.31f))
        Column(Modifier.align(Alignment.CenterStart).fillMaxWidth(.71f).padding(start=17.dp)){
            Row(verticalAlignment=Alignment.CenterVertically){
                Label(title,30,soot,face=d.art.xing)
                Label("墨",13,linen,Modifier.padding(start=8.dp).background(scarlet).padding(3.dp),d.art.kai)
            }
            Label(subtitle,13,stone,Modifier.padding(top=7.dp))
        }
    }
}
@Composable fun HandSetting(d:Studio){
    FlowRow{
        handChoices.map{it.first}.forEachIndexed{i,n->Action(n,d.options.input==i){d.hand(i)}}
    }
    Label(handChoices[d.options.input].second,13,stone,Modifier.padding(7.dp))
}
@Composable fun RackPolicy(d:Studio){
    val dev=d.devices
    FlowRow{listOf("手指双击","仅笔尖","轻点切换").forEachIndexed{i,n->Action(n,dev.rack==i){dev.rack=i;dev.save()}}}
}
@Composable fun MenuLine(name:String,detail:String,go:()->Unit){
    Row(Modifier.fillMaxWidth().heightIn(min=55.dp).inkTap(go),verticalAlignment=Alignment.CenterVertically){
        Label(name,17,soot,Modifier.padding(start=10.dp))
        Box(Modifier.weight(1f).padding(start=8.dp),contentAlignment=Alignment.CenterEnd){Label(detail,13,stone)}
        Spacer(Modifier.width(10.dp))
    }
    Spacer(Modifier.fillMaxWidth().height(.6.dp).background(Color(0x287d5e3c)))
}

@Composable fun PenCard(d:Studio,i:Int,selected:Boolean,choose:()->Unit){
    val pen=penShelf[i]
    val screen=androidx.compose.ui.platform.LocalConfiguration.current
    val cardHeight=when{
        windowFormat()==DeskFormat.LANDSCAPE->(screen.screenHeightDp*.24f).coerceIn(124f,167f).dp
        windowFormat()==DeskFormat.OPEN_PORTRAIT->175.dp
        else->137.dp
    }
    BoxWithConstraints(Modifier.fillMaxWidth().height(cardHeight).clipToBounds().background(if(selected)Color(0xff473d30) else when(i){ROSE->Color(0xff402f34);AZURE->Color(0xff203742);else->Color(0xff302f2d)}).border(1.dp,if(selected)gold else Color.Transparent).inkTap(choose)){
        val width=maxWidth
        Asset("pulp",m=Modifier.matchParentSize().alpha(.058f))
        Row(Modifier.padding(horizontal=12.dp,vertical=9.dp),verticalAlignment=Alignment.CenterVertically){
            Label(pen.label,23,linen,face=d.art.kai)
            Spacer(Modifier.weight(1f))
            if(selected)Label("在用",12,gold)
        }
        Box(Modifier.align(Alignment.CenterEnd).offset(x=4.dp).heightIn(max=87.dp)){ToolImage(i,minOf(width*.94f,355.dp,(cardHeight-62.dp)*4.1f),d.tipTone,if(selected).92f else .25f,d.tipLight)}
        Row(Modifier.align(Alignment.BottomStart).fillMaxWidth().background(paperColors[3]).padding(horizontal=9.dp,vertical=7.dp),verticalAlignment=Alignment.CenterVertically){
            Label(pen.use,13,soot)
            Spacer(Modifier.weight(1f))
            val slot=d.options.slots.indexOf(i)
            if(slot>=0)Label("架 "+(slot+1),12,scarlet)
        }
    }
}
@Composable fun PenRoom(d:Studio,edit:Boolean=false){
    var slot by androidx.compose.runtime.saveable.rememberSaveable{mutableIntStateOf(0)}
    val active=if(edit)d.options.slots[slot] else d.activePen
    var group by androidx.compose.runtime.saveable.rememberSaveable{mutableStateOf(when{d.panel=="专业笔架" || active>=PRO_START->"拓展";active in 0..3->"毛笔";active in 4..6->"硬笔";else->"专用"})}
    Column(Modifier.fillMaxSize().padding(horizontal=9.dp)){
        if(edit){
            Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
                for(j in 0..3)Box(Modifier.weight(1f).padding(end=3.dp).background(if(j==slot)scarlet else paperColors[3]).inkTap{slot=j}.padding(vertical=12.dp),contentAlignment=Alignment.Center){
                    Label("${j+1} "+penShelf[d.options.slots[j]].label,15,if(j==slot)linen else soot,face=d.art.kai)
                }
            }
            Row(verticalAlignment=Alignment.CenterVertically){
                Label("先选笔位，再点下方的笔",13,tea,Modifier.weight(1f))
                BarKey("还原"){d.options.slots=listOf(0,1,2,3);d.options.save()}
                Seal("完成"){d.backPanel()}
            }
        }else{
            SheetSection{
                Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
                    WritingKey(d)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)){
                        Label(penShelf[active].label,20,scarlet,face=d.art.kai)
                        if(d.matched!=null)Label("自动配笔",12,stone)
                    }
                    Action("笔位"){d.panel="笔位"}
                }
            }
        }
        Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
            Box(Modifier.weight(1f)){
                Rail(listOf("毛笔","硬笔","专用")+if(d.advanced)listOf("拓展") else emptyList(),group){group=it}
            }
            if(!edit)Row(Modifier.heightIn(min=44.dp).inkTap{
                d.switchAdvanced(!d.advanced)
                if(!d.advanced && group=="拓展")group="毛笔"
            }.padding(start=7.dp),verticalAlignment=Alignment.CenterVertically){
                Label("进阶模式",14,if(d.advanced)gold else dim,face=d.art.kai)
                Label(if(d.advanced)"开" else "关",13,linen,Modifier.padding(start=4.dp)
                    .background(if(d.advanced)scarlet else stone.copy(.55f)).padding(4.dp))
            }
        }
        if(d.advanced && !edit)Row(Modifier.fillMaxWidth().padding(bottom=6.dp),verticalAlignment=Alignment.CenterVertically){
            Label("彩墨",16,gold,Modifier.inkTap{d.panel="颜料"}.padding(9.dp),d.art.kai)
            Label(d.materialName,14,dim,Modifier.weight(1f).inkTap{d.panel="颜料"}.padding(9.dp))
            if(d.strokeFinish!=0)BarKey("用纯色"){d.solidInk(d.pigment)}
            BarKey("调色"){d.panel="颜料"}
        }
        val ids=when(group){"毛笔"->0..3;"硬笔"->4..6;"拓展"->if(d.advanced)(PRO_START until ROSE) else emptyList();else->7..11}
        val screen=androidx.compose.ui.platform.LocalConfiguration.current
        val cols=when{
            windowFormat()==DeskFormat.LANDSCAPE && screen.screenWidthDp>=780 && ids.count()!=3->4
            windowFormat()==DeskFormat.LANDSCAPE && screen.screenWidthDp>=605->3
            screen.screenWidthDp>=910->3
            else->2
        }
        key(group){
        Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(7.dp)){

            ids.chunked(cols).forEach{row->
                Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(6.dp)){
                    for(index in row)Box(Modifier.weight(1f)){
                        PenCard(d,index,index==active){
                            if(edit){d.options.put(slot,index);d.cue(3)}
                            else{d.quick(index);d.writeNow()}
                        }
                    }
                    repeat(cols-row.size){Spacer(Modifier.weight(1f))}
                }
            }
        if(group=="拓展" && d.advanced && !edit)SheetSection{Recipes(d)}
        if(!edit){
            SheetSection(Modifier.padding(vertical=8.dp)){
                MatchSwitch(d)
                FlowRow{Action("调笔"){d.panel="笔法"};Action("调锋与压力"){d.panel="调锋"};Action("橡皮设置"){d.panel="橡皮"}}
            }
        }
        }
        }
    }
}

@Composable fun WritingKey(d:Studio){
    val fill by animateColorAsState(if(d.real)Color(0xff264d48) else scarlet,tween(170),label="笔法")
    Row(Modifier.clip(RoundedCornerShape(4.dp)).background(fill)
        .semantics{
            role=Role.Button
            onClick("切换到"+writingModes[1-d.mode]){d.switchWriting();true}
            onLongClick("毛笔设置"){d.panel="笔法";true}
        }
        .pointerInput(d){
            awaitEachGesture{
                val down=awaitFirstDown()
                down.consume()
                var timedOut=true
                val up=withTimeoutOrNull(460L){
                    val release=waitForUpOrCancellation()
                    timedOut=false
                    release
                }
                up?.consume()
                if(timedOut || (up!=null && up.uptimeMillis-down.uptimeMillis>=460L)){
                    d.cue(3);d.panel="笔法"
                }else if(up!=null)d.switchWriting()
            }
        }
        .heightIn(min=48.dp).padding(horizontal=13.dp),verticalAlignment=Alignment.CenterVertically){
        Label(writingModes[d.mode],19,linen,face=d.art.kai)
        Spacer(Modifier.width(8.dp))
        Canvas(Modifier.size(16.dp)){
            val u=size.width/16f
            fun line(a:Int,b:Int,c:Int,e:Int)=drawLine(linen,Offset(a*u,b*u),Offset(c*u,e*u),1.35f*u,StrokeCap.Round)
            line(1,5,15,5);line(12,2,15,5)
            line(15,11,1,11);line(1,11,4,14)
        }
    }
}

