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

import android.graphics.Bitmap
import androidx.compose.foundation.lazy.staggeredgrid.*
import androidx.compose.foundation.lazy.rememberLazyListState
import android.util.LruCache
import java.io.File

private val thumbCache=object:LruCache<String,Bitmap>(9*1024*1024){
    override fun sizeOf(key:String,value:Bitmap)=value.allocationByteCount
}
internal fun dropBookPreviews(){thumbCache.evictAll()}
@Composable fun Plate(d:Studio,file:String,modifier:Modifier,full:Boolean=false){
    var b by remember(file,full){mutableStateOf<Bitmap?>(if(full)null else thumbCache.get(file))}
    LaunchedEffect(file,full){
        b=withContext(Dispatchers.IO){
            if(file=="bamboo" || file.startsWith("study:")){
                thumbCache.get(file)?:study(if(file=="bamboo")2 else file.substringAfter(':').toInt(),324).also{thumbCache.put(file,it)}
            }else if(file.startsWith("piece|")){
                val key="$file:$full"
                thumbCache.get(key)?:runCatching{d.art.piece(file,if(full)464 else 208).also{thumbCache.put(key,it)}}.getOrNull()
            }else if(full)d.art.photo(file)
            else thumbCache.get(file)?:runCatching{
                val asset=if(file.startsWith("plate"))file else "$file.jpg"
                val info=BitmapFactory.Options().apply{inJustDecodeBounds=true}
                d.host.assets.open(asset).use{BitmapFactory.decodeStream(it,null,info)}
                var n=1
                while(max(info.outHeight,info.outWidth)/n>640)n*=2
                val result=d.host.assets.open(asset).use{BitmapFactory.decodeStream(it,null,BitmapFactory.Options().apply{inSampleSize=n})}
                if(result!=null)thumbCache.put(file,result)
                result
            }.getOrNull()
        }
    }
    val paint=remember{android.graphics.Paint(3)}
    Canvas(modifier){
        val bitmap=b?:return@Canvas
        val z=min(size.width/bitmap.width,size.height/bitmap.height)
        val w=bitmap.width*z;val h=bitmap.height*z
        drawContext.canvas.nativeCanvas.drawBitmap(bitmap,null,android.graphics.RectF(
            center.x-w/2,center.y-h/2,center.x+w/2,center.y+h/2),paint)
    }
}
private class BookSnapshot(d:Studio){
    var term by mutableStateOf(d.lookup)
    var category by mutableStateOf(d.category)
    var style by mutableStateOf(d.bookStyle)
    var key=listOf(term,category,style)
    var rows by mutableStateOf<List<Entry>>(emptyList())
    val scroll=LazyStaggeredGridState()
}
@Composable fun Books(d:Studio){
    val visit=d.navigation.path.lastOrNull()
    val cache=remember(visit){visit?.keep("books"){BookSnapshot(d)}?:BookSnapshot(d)}
    var results by cache::rows
    var rev by androidx.compose.runtime.saveable.rememberSaveable{mutableIntStateOf(0)}
    var page by androidx.compose.runtime.saveable.rememberSaveable{mutableIntStateOf(1)}
    var style by cache::style
    var filters by androidx.compose.runtime.saveable.rememberSaveable{mutableStateOf(style!="全书体")}
    val state=cache.scroll
    var busy by remember{mutableStateOf(true)}
    LaunchedEffect(cache.term,cache.category,style){
        if(cache.key!=listOf(cache.term,cache.category,style)){
            cache.key=listOf(cache.term,cache.category,style)
            results=emptyList();page=1;state.scrollToItem(0)
        }
    }
    LaunchedEffect(cache.term,cache.category,style,rev,page){
        busy=true
        val term=cache.term;val cat=cache.category
        delay(if(term.isBlank())0 else 250)
        val keep=if(cat=="收藏")emptyList() else results.take(min(results.size,(page-1)*40))
        results=keep+withContext(Dispatchers.IO){
            val prefix=if(cat=="收藏")"saved." else "recent."
            val keys=if(cat in listOf("最近","收藏","未完成"))d.prefs.all.entries.filter{it.key.startsWith(prefix) && it.value is Long}
                .sortedByDescending{it.value as Long}.map{it.key.substringAfter('.').toLong()}.filter{cat!="未完成" || !d.prefs.getBoolean("done.$it",false)} else emptyList()
            d.shelf.search(term,cat,style,40*page+1-keep.size,keys,keep.size)
        }
        busy=false
    }
    Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
        Box(Modifier.weight(1f)){SearchStrip(cache.term,"搜作品、作者或正文"){cache.term=it;d.lookup=it}}
        BarKey(if(style!="全书体")style else "书体",filters){filters=!filters}
    }
    Rail(listOf("全部","收藏","最近","未完成","书法","诗词","古文","书迹","绘画","唐诗","宋词","五代词","经典","成语","名句","常用字","笔画偏旁","启蒙","对联","东亚书迹"),cache.category){
        cache.category=it;d.category=it;style="全书体"
    }
    if(filters)Rail(listOf("全书体","楷书","行书","草书","行草","行楷","隶书","篆书"),style){style=it;filters=false}
    val count=40*page
    val near by remember(state){derivedStateOf{
        val info=state.layoutInfo
        (info.visibleItemsInfo.lastOrNull()?.index?:-1)>=info.totalItemsCount-9
    }}
    LaunchedEffect(near,busy,results.size){if(!busy && near && results.size>count)page++}
    if(results.isEmpty())Label(if(busy)"正在展卷" else "没有匹配的作品，试试其他分类",16,tea,Modifier.fillMaxWidth().padding(24.dp))
    Wall{cols->
        LazyVerticalStaggeredGrid(columns=StaggeredGridCells.Fixed(cols),state=state,
            modifier=Modifier.fillMaxSize(),horizontalArrangement=Arrangement.spacedBy(5.dp),verticalItemSpacing=5.dp){
            items(min(count,results.size),key={results[it].id}){i->
                val e=results[i];val key="saved.${e.id}"
                var star by remember(e.id){mutableStateOf(d.prefs.contains(key))}
                val progress=Session.decode(d.prefs.getString("location.${e.id}",null))
                val subtitle=if(progress!=null)"${progress.index+1} / ${progress.count}   "+e.author else e.author
                ScrollTile(d,i,e.title,subtitle,e.brief,e.file,
                    if(e.group=="对联")3 else listOf(1,3,1,0,1,10)[i%6],
                    if(e.width>0)(e.width.toFloat()/e.height).coerceIn(.51f,1.53f) else 0f,star,{
                        val edit=d.prefs.edit()
                        if(star)edit.remove(key) else edit.putLong(key,System.currentTimeMillis())
                        edit.apply();star=!star
                        if(cache.category=="收藏")rev++
                    }){d.selectedEntry=e;d.panel="展帖"}
            }
        }
    }
}
@Composable fun EntryView(d:Studio){
    val current=d.selectedEntry?:return
    val e=d.navigation.path.lastOrNull()?.keep("entry"){current}?:current
    var trad by androidx.compose.runtime.saveable.rememberSaveable{mutableStateOf(false)}
    var horiz by androidx.compose.runtime.saveable.rememberSaveable{mutableStateOf(false)}
    var red by androidx.compose.runtime.saveable.rememberSaveable{mutableStateOf(false)}
    var cols by androidx.compose.runtime.saveable.rememberSaveable{mutableIntStateOf(if(e.group=="对联")2 else 6)}
    var grid by androidx.compose.runtime.saveable.rememberSaveable{mutableIntStateOf(if(e.group=="对联")0 else 1)}
    var repeats by androidx.compose.runtime.saveable.rememberSaveable{mutableIntStateOf(1)}
    var line by androidx.compose.runtime.saveable.rememberSaveable{mutableIntStateOf(-1)}
    var font by androidx.compose.runtime.saveable.rememberSaveable{mutableStateOf(fontsForStudy.values.first())}
    var body by remember{mutableStateOf("")}
    LaunchedEffect(e.id,trad){body=withContext(Dispatchers.IO){d.shelf.text(e.id,trad)}}
    val original=e.file!=""
    val last=Session.decode(d.prefs.getString("location.${e.id}",null))
    val sentences=remember(body){body.split('。','！','？','；').filter{it.han().isNotEmpty()}}
    val plan=Session(e.id,0,1,cols,trad,horiz,grid,red,font,repeats,line,0)
    val pages=if(original)1 else plan.pages(body).size
    Label(e.title,26,soot,Modifier.fillMaxWidth().padding(top=8.dp),d.art.kai)
    Label(e.author+"   ·   "+e.group,14,stone,Modifier.fillMaxWidth().padding(vertical=10.dp))
    if(original)Plate(d,e.file,Modifier.fillMaxWidth().height(286.dp),true)
    else{
        val excerpt=if(line<0)body else sentences.getOrNull(line).orEmpty()
        Box(Modifier.fillMaxWidth().height(242.dp).background(paperColors[1])){
            Asset("pulp",m=Modifier.matchParentSize().alpha(.12f))
            Leaf(excerpt,d.art.font(font),Modifier.fillMaxSize().padding(12.dp))
        }
    }
    Row(Modifier.fillMaxWidth().padding(vertical=12.dp),verticalAlignment=Alignment.CenterVertically){
        if(last!=null)Action("上次第 ${last.index+1} 页"){d.go(last)}
        Spacer(Modifier.weight(1f))
        if(pages>0)Seal(if(original)"开始临摹" else "开始练习"){
            d.prefs.edit().remove("done.${e.id}").apply()
            d.split=false
            d.go(plan.copy(seed=System.currentTimeMillis()))
        }
    }
    FoldSection("出处"){Label(e.source,14,stone)}
    if(original){
        Action("左右对照"){d.split=true;d.go(plan.copy(seed=System.currentTimeMillis()))}
        return
    }
    FoldSection("排版与格线"){
    FlowRow{
        Action("简体",!trad){trad=false};Action("繁体",trad){trad=true}
        Action("竖排",!horiz){horiz=false};Action("横排",horiz){horiz=true}
        Action("描红",red){red=!red}
    }
    FlowRow{
        Action("整篇",line<0){line=-1}
        if(sentences.isNotEmpty()){
            Action("单句 ${max(1,line+1)}",line>=0){line=(line+1)%sentences.size}
            if(line>=0)Action("上一句"){line=max(0,line-1)}
        }
        Action("重复 $repeats 次"){repeats=repeats%4+1}
        Action("选字练习"){d.query=(if(line<0)body else sentences.getOrNull(line).orEmpty()).han();d.panel="寻字"}
    }
    FlowRow{for(n in listOf(1,2,4,6,8,10,14,20))Action(if(n==1)"独字" else "$n 列",cols==n){cols=n}}
    FlowRow{listOf("留白","米字","田字","九宫").forEachIndexed{i,n->Action(n,i==grid){grid=i}}}
    FoldSection("字体 · "+fontsForStudy.entries.first{it.value==font}.key){FlowRow{for((n,f) in fontsForStudy)Action(n,font==f){font=f}}}
    }
    FoldSection("阅读全文"){BasicText(body,style=TextStyle(fontSize=18.sp,color=soot,lineHeight=31.sp))}
}
@Composable fun ProgressPanel(d:Studio){
    val s=d.session
    if(s!=null){
        Rule(d.page.name)
        FlowRow{
            if(s.index>0)Action("上一页"){d.go(s.copy(index=s.index-1))}
            if(s.index+1<s.count)Action("下一页",true){d.go(s.copy(index=s.index+1))}
            Action("标为完成"){d.prefs.edit().putBoolean("done.${s.key}",true).apply();d.writeNow()}
            if(s.key<0)Action("重排文字"){d.editCopy(s)} else Action("最近练习"){d.collection("最近")}
        }
    }
    val ch=d.activeChar
    if(ch!=""){
        val previous=d.prefs.getLong("compare.${d.id}",0)
        Rule(ch+" · 单字练习")
        if(previous!=0L){
            var record by remember{mutableStateOf<Record?>(null)}
            LaunchedEffect(previous){record=withContext(Dispatchers.IO){d.store.list().find{it.id==previous}}}
            record?.let{r->
                Rule("上一次与本次")
                Row{
                    Cover(d,r,480,Modifier.weight(1f).height(178.dp))
                    Cover(d,Record(d.id,d.page,d.history.lines.map{it.id}),480,Modifier.weight(1f).height(178.dp))
                }
            }
        }
        FlowRow{
            Action("再练一卷",true){
                val prior=d.id;d.create(d.page)
                d.prefs.edit().putString("queue.${d.id}",d.prefs.getString("queue.$prior",null)).putString("char.${d.id}",ch).putLong("compare.${d.id}",prior).putLong("latest.$ch",d.id).apply();d.activeChar=ch
            }
            val rest=d.prefs.getString("queue.${d.id}",null)?.let{it.substring(it.firstCells(1).length)}?:d.query.substringAfter(ch,"")
            val next=rest.firstCells(1)
            if(next!="")Action("下一个 · $next"){
                if(d.page.image.isEmpty()){d.prefs.edit().putString("charQueue",rest).apply();d.charPractice(next,d.page.font,null,sqrt(d.page.text.glyphCount().toFloat()).toInt().coerceIn(1,4),d.page.grid,d.page.cinnabar,d.split)}
                else{d.query=rest;d.panel="寻字"}
            }
            if(d.page.image.startsWith("piece|") && d.page.image.split('|')[6]=="1")Action("写回集临卷"){d.writeBack()}
            Action("返回寻字"){d.panel="寻字"}
        }
    }
    FlowRow{
        Action("对照",d.split){d.split=!d.split;d.writeNow()}
        Action("渐隐 30 秒"){if(d.clean)d.toggleGuide();d.fade=30;d.writeNow()}
        Action("调原帖"){d.panel=if(d.page.image.isEmpty())"原帖" else "临摹"}
        Action("推荐笔径"){d.recommend();d.panel="笔法"}
    }
}

