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

import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.lazy.grid.itemsIndexed

@Composable fun Modifier.blockThrough():Modifier = clickable(interactionSource=remember{MutableInteractionSource()},indication=null){}
@Composable fun Modifier.inkTap(onTap:()->Unit):Modifier{
    val source=remember{MutableInteractionSource()}
    val down by source.collectIsPressedAsState()
    val opacity by animateFloatAsState(if(down).78f else 1f,tween(if(down)65 else 135),label="轻触")
    return graphicsLayer{alpha=opacity}.clickable(interactionSource=source,indication=null,onClick=onTap)
}
@Composable fun PaperChip(index:Int,modifier:Modifier,small:Boolean=false){
    val art=LocalDesk.current.art
    Box(modifier.background(paperColors[index]),contentAlignment=Alignment.Center){
        Asset("pulp",m=Modifier.fillMaxSize().alpha(.11f*stock[index].grain))
        if(index==2)Canvas(Modifier.matchParentSize()){
            val rng=kotlin.random.Random(37)
            repeat(39){drawCircle(gold.copy(.8f),(.25f+rng.nextFloat()*.57f)*density,Offset(rng.nextFloat()*size.width,rng.nextFloat()*size.height))}
        }
        if(index==12)Canvas(Modifier.matchParentSize()){
            val step=2.dp.toPx()
            for(i in 0..(size.width/step).toInt())drawLine(Color(0x23eafaff),Offset(i*step,0f),Offset(i*step,size.height),step*.4f)
            for(i in 0..(size.height/step).toInt())drawLine(Color(0x22133040),Offset(0f,i*step),Offset(size.width,i*step),step*.3f)
        }
        if(index==13 || index==14)Canvas(Modifier.matchParentSize()){
            drawRect(Brush.linearGradient(if(index==13)listOf(Color(0xffe0eced),Color(0xfff8f2ed),Color(0xfff0dbd8)) else listOf(Color(0xff465572),Color(0xff667795),Color(0xff476a78))))
        }
        if(index in 10..11 || index==14)Canvas(Modifier.matchParentSize()){
            val random=java.util.Random(21)
            repeat(40){drawCircle(if(index==14)gold else Color(0x98ae7f25),.35.dp.toPx()+random.nextFloat()*.86.dp.toPx(),Offset(random.nextFloat()*size.width,random.nextFloat()*size.height))}
        }
        if(small)Label(papers[index][0].toString(),16,if(index==2 || index==14 || index==12)linen else stone,face=art.kai)
        else{
            Label(listOf("山","水","福","月","雪","风","竹","青","花","云","春","秋","雾","霁","星")[index],42,when(index){12->Color(0xffffd2e4);13->Color(0xff24549e);14->gold;else->soot},face=art.xing)
            Box(Modifier.align(Alignment.BottomStart).padding(7.dp).size(9.dp,12.dp).background(if(index==2)gold else scarlet)){
                Label("墨",8,linen,face=art.kai)
            }
        }
    }
}
@Composable fun DeskPaper(d:Studio,width:Dp,modifier:Modifier){
    val lift by animateFloatAsState(if(d.panel=="纸笺")1f else 0f,tween(210),label="提纸")
    Box(modifier.size(maxOf(48.dp,width),maxOf(48.dp,width*1.36f)).inkTap{d.panel="纸笺"},contentAlignment=Alignment.Center){
        Box(Modifier.width(width*.82f).height(width*1.17f).rotate(-10f-lift*6).background(Color(0xffc7bcac)))
        Box(Modifier.width(width*.82f).height(width*1.17f).rotate(-4f).background(Color(0xffdfd7c6)))
        PaperChip(d.page.paper,Modifier.width(width*.82f).height(width*1.17f).graphicsLayer{
            translationY=-lift*7.dp.toPx();rotationZ=2+lift*5;shadowElevation=4.dp.toPx()
        },true)
    }
}
@Composable fun BoxScope.PaperPicker(d:Studio,bottom:Dp){
    val shown=d.panel=="纸笺"
    AnimatedVisibility(shown,modifier=Modifier.fillMaxSize(),enter=fadeIn(tween(120)),exit=fadeOut(tween(110))){
        Box(Modifier.fillMaxSize().inkTap{d.backPanel()})
    }
    AnimatedVisibility(shown,modifier=Modifier.align(Alignment.BottomCenter).padding(bottom=minOf(bottom*.68f,105.dp)),
        enter=fadeIn(tween(135))+scaleIn(tween(210),.88f,TransformOrigin(if(d.leftHand).37f else .63f,1f)),
        exit=fadeOut(tween(130))+scaleOut(tween(160),.95f,TransformOrigin(if(d.leftHand).37f else .63f,1f))){
        BoxWithConstraints(Modifier.padding(horizontal=12.dp).widthIn(max=746.dp).fillMaxWidth().shadow(12.dp).background(Color(0xffece6d8)).blockThrough().padding(horizontal=9.dp,vertical=6.dp)){
            var pro by remember(d.advanced){mutableStateOf(d.advanced && d.page.paper in studioPapers)}
            val ids=if(pro)studioPapers else everydayPapers
            val columns=when{
                maxWidth>660.dp && pro->9
                maxWidth>510.dp && !pro->6
                else->3
            }
            val labelSize=if(maxWidth/columns<86.dp)12 else 13
            val heightLimit=maxHeight-50.dp
            val tall=minOf(139.dp,(maxWidth/columns)*1.17f).coerceAtLeast(89.dp)
            Column{
                Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
                    if(d.advanced){
                        Action("常用",!pro){pro=false}
                        Action("专业",pro){pro=true}
                    }else Label("选纸",23,soot,Modifier.padding(horizontal=7.dp),d.art.kai)
                    Label(papers[d.page.paper],13,stone,Modifier.weight(1f))
                    Label("收起",15,scarlet,Modifier.inkTap{d.backPanel()}.padding(12.dp))
                }
                LazyVerticalGrid(columns=GridCells.Fixed(columns),modifier=Modifier.heightIn(max=minOf((tall+6.dp)*((ids.size+columns-1)/columns),heightLimit).coerceAtLeast(54.dp)),
                    horizontalArrangement=Arrangement.spacedBy(5.dp),verticalArrangement=Arrangement.spacedBy(5.dp)){
                    itemsIndexed(ids,key={_,i->i}){_,i->
                        val name=papers[i]
                        val selected=i==d.page.paper
                        Column(Modifier.height(tall).inkTap{
                            if(!selected){d.edit(d.page.copy(paper=i));d.cue(4)}
                            d.backPanel();if(d.panel.isNotEmpty())d.writeNow()
                        },horizontalAlignment=Alignment.CenterHorizontally){
                            PaperChip(i,Modifier.fillMaxWidth().weight(1f).border(if(selected)2.dp else 0.dp,if(selected)scarlet else Color.Transparent))
                            Label(name,labelSize,if(selected)scarlet else soot,Modifier.padding(vertical=5.dp))
                        }
                    }
                }
            }
        }
    }
}
