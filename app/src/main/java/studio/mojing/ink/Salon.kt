@file:OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class, androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
package studio.mojing.ink

import androidx.compose.ui.semantics.*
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

import androidx.compose.foundation.lazy.staggeredgrid.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.ui.graphics.drawscope.*


val night=Color(0xff202126)
val tea=Color(0xffd6c9b3)
val pale=Color(0xfff5efe0)
val panelNames=mapOf("专业笔架" to "进阶笔架","字帖" to "墨砚","新卷" to "新建作品","进度" to "练习选项","笔架" to "选笔","偏好" to "设置","校准" to "笔压校准","临摹" to "图片临摹","原帖" to "调整范本","墨层" to "图层","导出" to "保存到相册","书写习惯" to "书写与防误触","纸笺" to "选纸","字帖库" to "基础练习","画谱" to "画谱","卷册" to "我的作品","展帖" to "作品详情","题名" to "修改名称","清屏选项" to "清理画布","寻字" to "自选文字","笔法" to "毛笔设置","笔位" to "常用笔位","快捷键" to "侧栏按键","调锋" to "笔锋细调","对照" to "分屏对照")
@Composable fun Seal(text:String,click:()->Unit){
    Box(Modifier.padding(horizontal=4.dp).background(scarlet).inkTap(click).padding(horizontal=9.dp,vertical=5.dp),contentAlignment=Alignment.Center){
        Label(text,18,linen,face=LocalDesk.current.art.kai)
    }
}
@Composable fun Rail(labels:List<String>,current:String,select:(String)->Unit){
    val state=androidx.compose.foundation.lazy.rememberLazyListState()
    LaunchedEffect(current){
        val index=labels.indexOf(current)
        if(index>0 && state.layoutInfo.visibleItemsInfo.none{it.index==index})state.scrollToItem(max(0,index-1))
    }
    LazyRow(Modifier.fillMaxWidth(),state=state,verticalAlignment=Alignment.CenterVertically){
        items(labels.size){i->
            val s=labels[i]
            val on=s==current
            Column(Modifier.height(43.dp).inkTap{select(s)}.padding(horizontal=11.dp),horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.Center){
                Label(s,15,if(on)gold else dim)
                Spacer(Modifier.padding(top=4.dp).width(16.dp).height(1.5.dp).background(if(on)gold else Color.Transparent))
            }
        }
    }
}
@Composable fun Heading(d:Studio){
    val page=d.panel.ifEmpty{"字帖"}
    if(page!="字帖"){SectionHeader(d,page);return}
    Row(Modifier.fillMaxWidth().height(55.dp).padding(horizontal=8.dp),verticalAlignment=Alignment.CenterVertically){
        if(page!="字帖")BarKey("返回"){d.backPanel()}
        Label(panelNames[page]?:page,if(page=="字帖")30 else 24,linen,Modifier.padding(horizontal=8.dp),if(page=="字帖")d.art.xing else d.art.kai)
        Spacer(Modifier.weight(1f))
        val wide=LocalConfiguration.current.screenWidthDp>=540
        if(page in listOf("字帖","藏帖","画谱","字帖库","卷册")){
            Spacer(Modifier.width(7.dp))
            Seal("寻字"){d.panel="寻字"}
            Spacer(Modifier.width(if(wide)12.dp else 5.dp))
            if(page!="藏帖")BarKey("藏帖"){d.collection("全部")}
            if(wide && page!="画谱")BarKey("画谱"){d.panel="画谱"}
            if(wide && page!="字帖库")BarKey("基础练习"){d.panel="字帖库"}
            if(wide && page=="字帖")BarKey("导入图片"){d.panel="临摹"}
        }else if(page!="文房" && wide)BarKey("文房"){d.panel="文房"}
        if(page=="卷册" && d.album.focus!=null)BarKey("回作品"){d.backPanel()} else BarKey("收起"){d.backPanel()}
    }
}
@Composable fun Wall(content:@Composable (Int)->Unit){
    BoxWithConstraints(Modifier.fillMaxSize().padding(horizontal=6.dp)){
        val cell=when(windowFormat()){
            DeskFormat.PHONE->174f
            DeskFormat.OPEN_PORTRAIT->165f
            DeskFormat.LANDSCAPE->180f
        }
        content((maxWidth.value/cell).toInt().coerceIn(2,5))
    }
}
@Composable fun Leaf(text:String,font:Typeface,modifier:Modifier=Modifier){
    Canvas(modifier){
        val letters=text.filter{it.isLetterOrDigit()}.take(28)
        if(letters.isEmpty())return@Canvas
        val n=letters.length
        val cols=when{n<=2->1;n==4->2;else->ceil(sqrt(n*size.width/size.height)).toInt().coerceIn(1,n)}
        val rows=ceil(n.toFloat()/cols).toInt()
        val step=min(size.width*.88f/cols,size.height*.87f/rows)
        val pen=android.graphics.Paint(3).apply{
            textSize=step*(if(n==1).95f else .92f)
            typeface=font;textAlign=android.graphics.Paint.Align.CENTER;color=0xff24201c.toInt()
        }
        letters.forEachIndexed{i,c->
            val x=center.x+((cols-1)*.5f-i/rows)*step
            val y=center.y+(i%rows-(rows-1)*.5f)*step
            drawContext.canvas.nativeCanvas.drawText(c.toString(),x,y-(pen.ascent()+pen.descent())/2,pen)
        }
    }
}
@Composable fun ScrollTile(d:Studio,index:Int,title:String,subtitle:String,text:String="",file:String="",paper:Int=1,
    aspect:Float=0f,star:Boolean?=null,collect:()->Unit={},open:()->Unit){
    val ratio=if(aspect>0f)aspect else if(text.length<=4).9f else .77f
    Column(Modifier.fillMaxWidth().inkTap(open)){
        Box(Modifier.fillMaxWidth().aspectRatio(ratio).background(paperColors[paper]).padding(4.dp).border(.6.dp,Color(0x33756243)),contentAlignment=Alignment.Center){
            Asset("pulp",m=Modifier.fillMaxSize().alpha(.13f))
            if(file!="")Plate(d,file,Modifier.fillMaxSize().padding(4.dp))
            else{
                Leaf(text.ifBlank{title},if(index%4==1)d.art.xing else d.art.kai,Modifier.fillMaxSize().padding(start=6.dp,end=3.dp,top=7.dp,bottom=9.dp))
                Box(Modifier.align(Alignment.BottomStart).padding(6.dp).background(if(paper==2)Color(0xffdbb575)else scarlet).padding(1.dp)){
                    Label("墨",10,linen,face=d.art.kai)
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(start=3.dp).heightIn(min=48.dp),verticalAlignment=Alignment.CenterVertically){
            Column(Modifier.weight(1f).padding(vertical=5.dp)){
                Label(title,15,pale)
                if(subtitle.isNotBlank())Label(subtitle,11,Color(0xffb8afa1))
            }
            if(star!=null)SaveMark(star,collect)
        }
    }
}
@Composable fun SaveMark(on:Boolean,click:()->Unit){
    Box(Modifier.size(40.dp,46.dp).semantics{contentDescription=if(on)"取消收藏" else "收藏"}.inkTap(click),contentAlignment=Alignment.Center){
        Label(if(on)"已藏" else "收藏",13,if(on)gold else tea,face=LocalDesk.current.art.kai)
    }
}
@Composable fun SearchStrip(value:String,hint:String,change:(String)->Unit){
    Row(Modifier.fillMaxWidth().padding(horizontal=8.dp,vertical=3.dp).background(Color(0xff303136)).padding(start=13.dp),verticalAlignment=Alignment.CenterVertically){
        Box(Modifier.weight(1f).padding(vertical=10.dp)){
            if(value.isEmpty())Label(hint,15,Color(0xffbbb4aa))
            BasicTextField(value,change,Modifier.fillMaxWidth(),textStyle=TextStyle(color=linen,fontSize=16.sp),singleLine=true,cursorBrush=SolidColor(gold))
        }
        if(value!="")BarKey("清除"){change("")}
    }
}
@Composable fun FoldSection(title:String,expanded:Boolean=false,body:@Composable ()->Unit){
    var shown by androidx.compose.runtime.saveable.rememberSaveable{mutableStateOf(expanded)}
    Row(Modifier.fillMaxWidth().inkTap{shown=!shown}.padding(vertical=12.dp),verticalAlignment=Alignment.CenterVertically){
        Label(title,16,soot);Spacer(Modifier.weight(1f));Label(if(shown)"收起  −" else "展开  ＋",14,scarlet)
    }
    AnimatedVisibility(shown,enter=expandVertically(tween(175))+fadeIn(),exit=shrinkVertically(tween(150))+fadeOut()){
        Column(Modifier.fillMaxWidth()){body()}
    }
}
@Composable fun Salon(d:Studio){
    val tab=d.salonTab
    val list=when(tab){
        "笔墨"->listOf("笔架","笔法","纸笺","颜料","水墨","橡皮","调锋","校准")
        "画布"->listOf("原帖","临摹","墨层","对照","复位","移动","锁纸","重做","再练一张","清屏选项","题名")
        else->listOf("字帖库","寻字","卷册","新卷","字帖","画谱","落款","导出","回放")
    }
    val labels=mapOf("寻字" to "自选文字","字帖" to "精选字帖","临摹" to "导入图片","卷册" to "我的作品","新卷" to "写新作",
        "原帖" to "范本与格线","颜料" to "调颜色","水墨" to "换墨与换水","移动" to if(d.move)"恢复书写" else "移动纸张",
        "锁纸" to if(d.locked)"松开纸张" else "固定纸张","回放" to "笔迹回放","复位" to "纸张归位","导出" to "导出作品")
    val motifs=mapOf("字帖库" to "bamboo","寻字" to "study:1","卷册" to "study:6","新卷" to "study:4",
        "字帖" to "study:12","画谱" to "study:0","落款" to "study:3","导出" to "study:5","回放" to "study:8")
    fun select(k:String){
        when(k){
            "回放"->d.startReplay()
            "再练一张"->d.again()
            "锁纸"->{d.toggleLock();d.writeNow()}
            "移动"->{d.move=!d.move;if(d.move)d.locked=false;d.writeNow()}
            "复位"->{d.reset();d.writeNow()}
            "重做"->{d.redo();d.writeNow()}
            else->{if(k=="寻字")d.query="";d.panel=k}
        }
    }
    Column(Modifier.fillMaxSize().padding(horizontal=14.dp)){
        Row(verticalAlignment=Alignment.CenterVertically){
            Box(Modifier.weight(1f)){Rail(listOf("习字","笔墨","画布"),tab){d.salonTab=it}}
            if(d.activeChar.isNotEmpty() || d.session!=null)
                Label("练习选项",14,gold,Modifier.inkTap{d.panel="进度"}.padding(10.dp))
        }
        Spacer(Modifier.height(6.dp))
        val hero=list.first()
        key(tab){
            val config=LocalConfiguration.current
            val format=windowFormat()
            val wide=format!=DeskFormat.PHONE && config.screenWidthDp>=590
            val landscape=config.screenWidthDp>=680 && format==DeskFormat.LANDSCAPE
            val cols=if(wide)2 else 1
            val state=d.navigation.path.lastOrNull()?.keep("salon-$tab"){androidx.compose.foundation.lazy.LazyListState()}
                ?:androidx.compose.foundation.lazy.rememberLazyListState()
            if(landscape){
                OpenSalon(d,tab,list,labels,motifs,state,::select)
            }else androidx.compose.foundation.lazy.LazyColumn(Modifier.fillMaxSize(),state=state,
                verticalArrangement=Arrangement.spacedBy(9.dp),contentPadding=PaddingValues(bottom=26.dp)){
                item{
                    Box(Modifier.fillMaxWidth().height(if(wide)166.dp else 130.dp).background(paperColors[3]).inkTap{select(hero)}){
                        Asset("pulp",m=Modifier.matchParentSize().alpha(.18f))
                        if(tab=="笔墨")Box(Modifier.align(Alignment.CenterEnd)){ToolImage(d.activePen,if(wide)290.dp else 144.dp,d.tipTone,.95f,d.tipLight)}
                        else Plate(d,if(tab=="习字")"bamboo" else "study:1",Modifier.align(Alignment.CenterEnd).fillMaxWidth(.43f).fillMaxHeight().padding(7.dp))
                        Column(Modifier.align(Alignment.CenterStart).padding(start=24.dp),verticalArrangement=Arrangement.spacedBy(10.dp)){
                            Row(verticalAlignment=Alignment.CenterVertically){
                                Label(labels[hero]?:panelNames[hero]?:hero,32,soot,face=d.art.kai)
                                Label("墨",12,linen,Modifier.padding(start=8.dp).background(scarlet).padding(2.dp),d.art.kai)
                            }
                            Label(when(tab){"习字"->"从一横开始";"笔墨"->penShelf[d.activePen].label;else->"换字体、调格线"},15,stone)
                        }
                    }
                }
                val rows=list.drop(1).chunked(cols)
                items(rows.size){i->
                    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(9.dp)){
                        for(k in rows[i]){
                            val label=labels[k]?:panelNames[k]?:k
                            Row(Modifier.weight(1f).height(if(wide)94.dp else 72.dp).background(if(i%2==0)linen else paperColors[1])
                                .inkTap{select(k)}.padding(horizontal=16.dp),verticalAlignment=Alignment.CenterVertically){
                                val motif=motifs[k]
                                if(k=="回放")PlaybackMark(Modifier.size(if(wide)62.dp else 48.dp))
                                else if(k=="落款")Image(remember{sealModel(0).asImageBitmap()},null,Modifier.size(if(wide)62.dp else 48.dp))
                                else if(motif!=null)Plate(d,motif,Modifier.size(if(wide)62.dp else 48.dp))
                                else DeskSymbol(k,Modifier.size(if(wide)58.dp else 48.dp))
                                Label(label,21,soot,Modifier.padding(start=17.dp),d.art.kai)
                                Spacer(Modifier.weight(1f))
                            }
                        }
                        if(rows[i].size<cols)Spacer(Modifier.weight(1f))
                    }
                }
            }
        }
    }
}


@Composable private fun OpenSalon(
    d:Studio,tab:String,tools:List<String>,labels:Map<String,String>,motifs:Map<String,String>,
    state:androidx.compose.foundation.lazy.LazyListState,select:(String)->Unit
){
    val hero=tools.first()
    val rows=tools.drop(1).chunked(2)
    BoxWithConstraints(Modifier.fillMaxSize().padding(bottom=14.dp)){
        val crease=with(LocalDensity.current){(d.hinge?.centerX()?:0).toDp()}-14.dp
        val width=if(!d.across && crease>=250.dp && maxWidth-crease>=360.dp)crease-9.dp else maxWidth*.34f
        val cell=((maxHeight-8.dp*(rows.size-1))/rows.size).coerceIn(77.dp,159.dp)
        val compact=maxHeight<345.dp
        val toolWidth=maxWidth-width
        val brushWidth=minOf(width*.85f,maxHeight*.58f)
        Row(Modifier.fillMaxSize(),horizontalArrangement=Arrangement.spacedBy(18.dp)){
            Box(Modifier.width(width).fillMaxHeight().background(paperColors[3]).inkTap{select(hero)}){
                Asset("pulp",m=Modifier.matchParentSize().alpha(.16f))
                if(tab=="笔墨"){
                    Column(Modifier.align(Alignment.BottomEnd).fillMaxHeight(.64f),verticalArrangement=Arrangement.SpaceEvenly){
                        for(i in d.deskPens.take(if(compact)2 else 4))ToolImage(i,brushWidth,d.tipTone,if(i==d.activePen).9f else .1f)
                    }
                }else Plate(d,if(tab=="习字")"bamboo" else "study:1",Modifier.align(Alignment.BottomEnd)
                    .fillMaxWidth(if(compact).56f else .95f).fillMaxHeight(if(compact).75f else .68f).padding(8.dp))
                Box(Modifier.matchParentSize().padding(8.dp).border(.7.dp,Color(0x697c633f)))
                Column(Modifier.padding(start=24.dp,top=if(compact)17.dp else 30.dp)){
                    Row(verticalAlignment=Alignment.CenterVertically){
                        Label(labels[hero]?:panelNames[hero]?:hero,if(compact)27 else 34,soot,face=d.art.xing)
                        Label("墨",13,linen,Modifier.padding(start=7.dp).background(scarlet).padding(2.dp),d.art.kai)
                    }
                    Label(when(tab){"习字"->"从一横开始";"笔墨"->penShelf[d.activePen].label;else->"换字体、调格线"},15,stone,Modifier.padding(top=7.dp))
                }
            }
            androidx.compose.foundation.lazy.LazyColumn(Modifier.weight(1f).fillMaxHeight(),state=state,
                verticalArrangement=Arrangement.spacedBy(8.dp)){
                items(rows.size){i->
                    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(9.dp)){
                        for(k in rows[i]){
                            Box(Modifier.weight(1f).height(cell).background(if(i%2==0)linen else paperColors[1]).inkTap{select(k)}){
                                Asset("pulp",m=Modifier.matchParentSize().alpha(.1f))
                                Row(Modifier.fillMaxSize().padding(horizontal=12.dp),verticalAlignment=Alignment.CenterVertically){
                                    val motif=motifs[k]
                                    val side=minOf(68.dp,cell*.58f,toolWidth*.115f)
                                    when{
                                        k=="回放"->PlaybackMark(Modifier.size(side))
                                        k=="落款"->Image(remember{sealModel(0).asImageBitmap()},null,Modifier.size(side))
                                        motif!=null->Plate(d,motif,Modifier.size(side))
                                        else->DeskSymbol(k,Modifier.size(side))
                                    }
                                    Label(labels[k]?:panelNames[k]?:k,if(toolWidth<475.dp)17 else 21,soot,
                                        Modifier.padding(start=10.dp),d.art.kai)
                                }
                            }
                        }
                        if(rows[i].size==1)Spacer(Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

@Composable private fun PlaybackMark(modifier:Modifier){
    Canvas(modifier){
        val u=size.minDimension/60
        val bounds=androidx.compose.ui.geometry.Size(44*u,44*u)
        drawArc(soot,21f,310f,false,Offset(8*u,8*u),bounds,style=Outline(2.6f*u,cap=StrokeCap.Round))
        drawArc(soot.copy(.47f),114f,136f,false,Offset(5*u,7*u),bounds,style=Outline(1.2f*u))
        drawPath(Path().apply{moveTo(25*u,20*u);lineTo(40*u,30*u);lineTo(25*u,40*u);close()},scarlet)
    }
}
