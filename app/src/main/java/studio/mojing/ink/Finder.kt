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

import androidx.compose.foundation.lazy.grid.items
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.TextRange

@Composable fun Finder(d:Studio){
    var tab by androidx.compose.runtime.saveable.rememberSaveable{mutableStateOf("整组练习")}
    var current by androidx.compose.runtime.saveable.rememberSaveable{mutableIntStateOf(0)}
    var font by androidx.compose.runtime.saveable.rememberSaveable{mutableStateOf(d.prefs.getString("copyFace",null)?.takeIf{it in fontsForStudy.values || it==d.prefs.getString("ownFont",null)}?:WENKAI)}
    val verse=d.panel=="诗句排帖"
    var trace by androidx.compose.runtime.saveable.rememberSaveable{mutableFloatStateOf(if(verse)d.prefs.getFloat("verseAlpha",.38f) else .31f)}
    var grid by androidx.compose.runtime.saveable.rememberSaveable{mutableIntStateOf(if(verse)d.prefs.getInt("verseGrid",2) else 1)}
    var red by androidx.compose.runtime.saveable.rememberSaveable{mutableStateOf(verse && d.prefs.getBoolean("verseRed",true))}
    var horizontal by androidx.compose.runtime.saveable.rememberSaveable{mutableStateOf(!verse || d.prefs.getBoolean("verseHorizontal",false))}
    var cols by androidx.compose.runtime.saveable.rememberSaveable{mutableIntStateOf(0)}
    var copies by androidx.compose.runtime.saveable.rememberSaveable{mutableIntStateOf(0)}
    val form=d.navigation.path.lastOrNull()
    val input=remember(form){form?.keep("draft"){mutableStateOf(TextFieldValue(d.query,TextRange(d.query.length)))}
        ?:mutableStateOf(TextFieldValue(d.query,TextRange(d.query.length)))}
    var field by input
    val original=remember(field.text){field.text.practiceText()}
    var conversion by androidx.compose.runtime.saveable.rememberSaveable{mutableIntStateOf(0)}
    val text=remember(original,conversion){if(conversion==0)original else d.shelf.convert(original,conversion==2)}
    val n=remember(text){text.glyphCount()}
    val index=current.coerceIn(0,max(0,n-1))
    val ch=remember(index,text){if(n==0)"" else text.cell(index)}
    val size=when{cols!=0->cols;verse->verseSpan(field.text,n);n in 1..6->n;else->6}
    val copiesNow=if(copies==0)if(!verse && n in 2..6 && n==size)size else 1 else copies
    val cap=size*(if(size==1)1 else ceil(size*1.25).toInt())
    val pages=(n.toLong()*copiesNow+cap-1)/cap
    var recent by remember{mutableStateOf(d.prefs.getString("lastQueries","").orEmpty().split('|').filter{it.isNotBlank()})}
    var favorites by remember{mutableStateOf(d.prefs.getString("hard","").orEmpty())}
    fun setText(next:String){
        d.query=next;field=TextFieldValue(next,TextRange(next.length))
        current=0
    }
    fun record(){
        val edit=d.prefs.edit().putString("copyFace",font)
        if(verse)edit.putFloat("verseAlpha",trace).putInt("verseGrid",grid).putBoolean("verseRed",red).putBoolean("verseHorizontal",horizontal)
        if(original.length in 1..100 && '|' !in original){
            recent=(listOf(original)+recent).distinct().take(10)
            edit.putString("lastQueries",recent.joinToString("|"))
        }
        edit.apply()
    }
    val faces=fontsForStudy.toMutableMap()
    d.ownTypeface?.let{faces["导入"]=it}
    val key=faces.entries.firstOrNull{it.value==font}?.key?:"楷书"
    val focus=LocalFocusManager.current
    var choosing by d.navigation::pickingFont
    val scroll=rememberScrollState()
    BackHandler(choosing){choosing=false}
    if(choosing){
        FontWall(d,faces,text,font,{choosing=false}){
            font=it
            d.prefs.edit().putString("copyFace",it).apply()
            choosing=false
        }
        return
    }
    Column(Modifier.fillMaxSize().padding(horizontal=10.dp)){
        Row(Modifier.fillMaxWidth().background(linen).padding(start=12.dp),verticalAlignment=Alignment.CenterVertically){
            Box(Modifier.weight(1f).padding(vertical=11.dp)){
                if(field.text.isEmpty())Label(if(verse)"输入或粘贴喜欢的词句" else "输入姓名、词句，或粘贴全文",16,stone)
                BasicTextField(field,{field=it;d.query=it.text;current=0},Modifier.fillMaxWidth(),
                    textStyle=TextStyle(fontSize=19.sp,color=soot,lineHeight=25.sp),cursorBrush=SolidColor(scarlet),maxLines=3)
            }
            if(n>0)Label("清空",14,stone,Modifier.inkTap{setText("")}.padding(11.dp))
            Seal(if(n==0)"选字" else if(tab=="名家单字")"整组排帖" else if(verse)"生成字帖" else "开始练习"){
                if(n==0){tab="选字表";focus.clearFocus()}
                else if(tab=="名家单字"){tab="整组练习";focus.clearFocus()}
                else{record();d.startCopy(text,font,grid,red,horizontal,size,copiesNow,trace)}
            }
        }
        val choices=listOf("整组练习","选字表","名家单字","最近")
        Rail(choices,tab){tab=it;focus.clearFocus()}
        if(n>0 && tab!="整组练习"){
            Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
                Label("$n 字",13,gold,Modifier.padding(horizontal=6.dp))
                LazyRow(Modifier.weight(1f)){
                    items(n){i->
                        val letter=remember(text,i){text.cell(i)}
                        Label(letter,21,if(index==i)linen else dim,Modifier.padding(2.dp).background(if(index==i)scarlet else Color(0xff343538))
                            .inkTap{current=i}.padding(horizontal=9.dp,vertical=6.dp),d.art.kai)
                    }
                }
                BarKey("删字"){setText(original.dropCell(index));current=max(0,index-1)}
            }
        }
        Spacer(Modifier.height(6.dp))
        when(tab){
            "选字表"->{
                var letters by remember{mutableStateOf("")}
                LaunchedEffect(Unit){letters=withContext(Dispatchers.IO){d.shelf.common()}}
                Label("点字追加到末尾   ·   可重复选取",14,tea,Modifier.padding(8.dp))
                LazyVerticalGrid(columns=GridCells.Adaptive(51.dp),verticalArrangement=Arrangement.spacedBy(3.dp),horizontalArrangement=Arrangement.spacedBy(3.dp)){
                    items(letters.length){i->
                        val word=letters[i].toString()
                        Box(Modifier.aspectRatio(1f).background(if(word in original)gold else linen).inkTap{setText(field.text+word);current=n},contentAlignment=Alignment.Center){
                            Label(word,29,soot,face=d.art.kai)
                        }
                    }
                }
            }
            "最近"->{
                Column(Modifier.verticalScroll(rememberScrollState())){
                    val last=d.prefs.getLong("lastCopy",0L)
                    val saved=Session.decode(d.prefs.getString("location.-$last",null))
                    if(saved!=null)Seal("续写上次自选帖"){d.go(saved)}
                    Label("最近练习",16,gold,Modifier.padding(10.dp))
                    FlowRow{
                        recent.forEach{q->Label(q.firstCells(12),21,soot,Modifier.padding(3.dp).background(linen).inkTap{setText(q);tab="整组练习"}.padding(13.dp),d.art.kai)}
                    }
                    if(favorites.isNotEmpty()){
                        Label("收藏难字 · 点字追加",16,gold,Modifier.padding(10.dp))
                        FlowRow{favorites.forEach{c->Label(c.toString(),25,soot,Modifier.padding(2.dp).background(linen).inkTap{setText(field.text+c)}.padding(12.dp),d.art.kai)}}
                    }
                    if(saved==null && recent.isEmpty() && favorites.isEmpty())Label("开始临写后，可在这里重新打开。",15,dim)
                }
            }
            "名家单字"->if(ch=="")Label("输入想查的字，再点上方字格切换。",16,tea,Modifier.padding(15.dp))else{
                var found by remember(ch){mutableStateOf<List<Form>>(emptyList())}
                LaunchedEffect(ch){found=withContext(Dispatchers.IO){d.shelf.forms(ch)}}
                var style by androidx.compose.runtime.saveable.rememberSaveable(ch){mutableStateOf("全部")}
                var author by androidx.compose.runtime.saveable.rememberSaveable(ch){mutableStateOf("各家")}
                if(found.isNotEmpty())Rail(listOf("全部")+found.map{it.entry.face}.distinct(),style){style=it}
                if(found.map{it.entry.author}.distinct().size>1)Rail(listOf("各家")+found.map{it.entry.author}.distinct(),author){author=it}
                Column(Modifier.verticalScroll(rememberScrollState()).fillMaxWidth().background(linen).padding(15.dp)){
                    var cells by androidx.compose.runtime.saveable.rememberSaveable{mutableIntStateOf(1)}
                    var split by androidx.compose.runtime.saveable.rememberSaveable{mutableStateOf(false)}
                    val choices=found.filter{(style=="全部" || it.entry.face==style) && (author=="各家" || it.entry.author==author)}
                    var chosen by androidx.compose.runtime.saveable.rememberSaveable(ch,style,author){mutableIntStateOf(0)}
                    val form=choices.getOrNull(chosen)
                    if(form!=null){
                        LazyRow{items(choices.size){i->
                            Column(Modifier.padding(3.dp).width(108.dp).inkTap{chosen=i},horizontalAlignment=Alignment.CenterHorizontally){
                                Plate(d,choices[i].uri+"|1|0",Modifier.size(102.dp).border(if(i==chosen)2.dp else .5.dp,if(i==chosen)scarlet else stone))
                                Label(choices[i].entry.author,13,stone)
                            }
                        }}
                        Rule(form.entry.title+" · "+form.entry.face)
                        Plate(d,form.uri+"|1|0",Modifier.fillMaxWidth().height(182.dp),true)
                    }else{
                        Label(ch,84,soot,Modifier.fillMaxWidth(),d.art.font(font))
                        Label(if(found.isEmpty())"此字暂无原帖定位，可用$key 练习" else "换个书体或作者查看影印",14,stone)
                    }
                    FlowRow{
                        Action("单练「$ch」",true){
                            record()
                            d.prefs.edit().putString("charQueue",(form?.char?:ch)+text.substring(text.offsetByCodePoints(0,index+1))).apply()
                            d.charPractice(form?.char?:ch,font,form,cells,grid,red,split)
                        }
                        if(ch.length==1)Action(if(ch in favorites)"已收藏" else "收藏难字",ch in favorites){
                            favorites=if(ch in favorites)favorites.replace(ch,"")else ch+favorites
                            d.prefs.edit().putString("hard",favorites).apply()
                        }
                        Action("相关作品"){d.collection("全部",ch)}
                    }
                    FlowRow{
                        listOf("独字","四格","九格","十六格").forEachIndexed{i,s->Action(s,i+1==cells){cells=i+1}}
                        Action("对照",split){split=!split}
                    }
                    if(form!=null){
                        Label(form.entry.source,12,stone)
                        Action("查看原帖"){d.selectedEntry=form.entry;d.panel="展帖"}
                    }
                    Label("已定位 148 字 · 180 处影印",12,stone)
                }
            }
            else->{
                Column(Modifier.fillMaxWidth().verticalScroll(scroll).padding(bottom=25.dp)){
                    val sample=if(n==0)"墨砚" else text.firstCells(cap)
                    val repeats=if(n==0)2 else copiesNow
                    val count=if(n==0)2 else size
                    val face=d.art.font(font)
                    val source=(sample.repeat(repeats)).firstCells(if(n==0)4 else cap)
                    Box(Modifier.fillMaxWidth().heightIn(min=140.dp,max=262.dp).background(paperColors[1]).padding(10.dp)){
                        Asset("pulp",m=Modifier.matchParentSize().alpha(.1f))
                        val symbols=remember(source){source.codePoints().toArray()}
                        Canvas(Modifier.fillMaxWidth().height(222.dp)){
                            val canvas=drawContext.canvas.nativeCanvas
                            val p=android.graphics.Paint(3).apply{typeface=face;textAlign=android.graphics.Paint.Align.CENTER}
                            val rows=ceil(symbols.size.toFloat()/count).toInt().coerceAtLeast(1)
                            val side=min(this.size.width/(if(horizontal)count else rows),this.size.height/(if(horizontal)rows else count))*.965f
                            val inkColor=if(red)scarlet else soot
                            p.textSize=side*.76f
                            val faint=Color(0x50ae6554)
                            for(i in symbols.indices){
                                val u=if(horizontal)i%count else rows-1-i/count
                                val v=if(horizontal)i/count else i%count
                                val x=center.x+side*(u-((if(horizontal)count else rows)-1)*.5f)
                                val y=center.y+side*(v-((if(horizontal)rows else count)-1)*.5f)
                                val a=Offset(x-side/2,y-side/2)
                                if(grid!=0){
                                    drawRect(faint,a,androidx.compose.ui.geometry.Size(side,side),style=Outline(1.3f))
                                    val parts=if(grid==3)3 else 2
                                    for(j in 1 until parts){
                                        val dist=side*j/parts
                                        drawLine(faint,a+Offset(dist,0f),a+Offset(dist,side))
                                        drawLine(faint,a+Offset(0f,dist),a+Offset(side,dist))
                                    }
                                    if(grid==1){drawLine(faint,a,a+Offset(side,side));drawLine(faint,a+Offset(0f,side),a+Offset(side,0f))}
                                }
                                p.typeface=d.art.font(d.art.faceFor(font,symbols[i]))
                                p.color=inkColor.copy(alpha=trace).toArgb()
                                canvas.drawText(String(Character.toChars(symbols[i])),x,y-(p.ascent()+p.descent())*.5f,p)
                            }
                        }
                        Label(if(n==0)"示例" else "第 1 / $pages 页",12,stone,Modifier.align(Alignment.BottomEnd))
                    }
                    Row(Modifier.padding(vertical=8.dp),verticalAlignment=Alignment.CenterVertically){
                        Label(if(n==0 && verse)"一段词句，自成一帖" else if(n==0)"输入名字，看看不同的写法" else "$n 字  ·  $copiesNow 遍",14,tea,Modifier.weight(1f))
                        if(n>0)Label("改选文字",14,gold,Modifier.inkTap{tab="选字表"}.padding(6.dp))
                    }
                    Row(Modifier.fillMaxWidth().padding(vertical=6.dp),verticalAlignment=Alignment.CenterVertically){
                        Box(Modifier.size(76.dp,46.dp).background(scarlet).inkTap{focus.clearFocus();choosing=true},contentAlignment=Alignment.Center){
                            Label("字体",21,linen,face=d.art.kai)
                        }
                        Spacer(Modifier.width(18.dp))
                        Label(key,17,linen,Modifier.weight(1f),d.art.kai)
                        Label("${faces.size} 款可选",13,tea,Modifier.padding(end=8.dp))
                    }
                    SheetSection{
                        @Composable fun layoutControls(){
                        FlowRow{
                            Action("横排",horizontal){horizontal=true}
                            Action("竖排",!horizontal){horizontal=false}
                            Action("描红",red){red=!red}
                            Action("重复 $copiesNow 遍"){copies=if(copiesNow>=9)1 else copiesNow+1}
                        }
                        FlowRow{listOf("无格","米字格","田字格","九宫格").forEachIndexed{i,s->Action(s,i==grid){grid=i}}}
                        }
                        if(verse)layoutControls() else FoldSection("排版与格线"){layoutControls()}
                        Scale("字迹浓度",trace,.05f,1f){trace=it}
                        FoldSection("简繁体与导入"){
                            FlowRow{listOf(0,1,2,4,6,8,12).forEach{c->Action(if(c==0)"自动" else if(horizontal)"每行 $c 字" else "每列 $c 字",cols==c){cols=c}}}
                            FlowRow{listOf("原文","简体","繁体").forEachIndexed{i,v->Action(v,i==conversion){conversion=i}}}
                            FlowRow{
                                Action("导入字体"){d.host.pick(true)}
                                Action("导入字帖"){d.host.pick(false)}
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable fun FontWall(d:Studio,faces:Map<String,String>,text:String,selected:String,back:()->Unit,choose:(String)->Unit){
    val sample=remember(text){text.ifEmpty{"清风明月"}.firstCells(4)}
    val codes=remember(sample){sample.codePoints().toArray()}
    var specimens by remember(sample,faces){mutableStateOf<List<Triple<String,String,Boolean>>>(emptyList())}
    LaunchedEffect(sample,faces){
        specimens=withContext(Dispatchers.IO){
            faces.map{(name,file)->
                d.art.font(file)
                Triple(name,file,codes.all{it<=65535 && d.art.has(file,it.toChar())})
            }.sortedByDescending{it.third}
        }
    }
    Column(Modifier.fillMaxSize().padding(horizontal=12.dp)){
        Row(Modifier.height(52.dp),verticalAlignment=Alignment.CenterVertically){
            Label("用自己的字试一试",16,linen,Modifier.weight(1f),d.art.kai)
            Label("轻点选用",14,tea)
            Label("取消",16,gold,Modifier.inkTap(back).padding(13.dp))
        }
        LazyVerticalGrid(GridCells.Adaptive(if(faces.size==5)128.dp else 148.dp),horizontalArrangement=Arrangement.spacedBy(6.dp),
            verticalArrangement=Arrangement.spacedBy(6.dp),contentPadding=PaddingValues(bottom=20.dp)){
            items(specimens,key={it.second}){(name,file,complete)->
                val on=file==selected
                Column(Modifier.background(if(on)paperColors[0] else paperColors[1])
                    .border(if(on)2.dp else 0.dp,if(on)scarlet else Color.Transparent).inkTap{choose(file)}){
                    Box(Modifier.fillMaxWidth().height(94.dp)){
                        Asset("pulp",m=Modifier.matchParentSize().alpha(.14f))
                        Canvas(Modifier.fillMaxSize()){
                            val spacing=min(size.height*.83f,size.width*.9f/codes.size)
                            val p=android.graphics.Paint(3).apply{textAlign=android.graphics.Paint.Align.CENTER;textSize=spacing*.93f;color=soot.toArgb()}
                            codes.forEachIndexed{i,cp->
                                p.typeface=d.art.font(d.art.faceFor(file,cp))
                                drawContext.canvas.nativeCanvas.drawText(String(Character.toChars(cp)),
                                    center.x+(i-(codes.size-1)*.5f)*spacing,center.y-(p.ascent()+p.descent())/2,p)
                            }
                        }
                    }
                    Row(Modifier.fillMaxWidth().height(35.dp).padding(horizontal=9.dp),verticalAlignment=Alignment.CenterVertically){
                        Label(name,14,if(on)scarlet else stone,Modifier.weight(1f))
                        if(!complete)Label("含补字",11,stone)
                        if(on)Label("选",12,linen,Modifier.padding(start=4.dp).background(scarlet).padding(2.dp),d.art.kai)
                    }
                }
            }
        }
    }
}

