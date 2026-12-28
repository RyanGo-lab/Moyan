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
import androidx.lifecycle.lifecycleScope
import kotlin.math.*

import android.graphics.Bitmap
import android.opengl.GLES30.*
import androidx.compose.foundation.lazy.staggeredgrid.*
import java.io.File
import java.nio.ByteBuffer
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

private val previewLock=Mutex()
private val coverSlots=kotlinx.coroutines.sync.Semaphore(2)
private fun Record.key(side:Int,clean:Boolean)="$id:$modified:$side:$clean"
private fun Studio.coverFile(id:Long,side:Int,clean:Boolean)=File(host.cacheDir,(if(clean)"clean-" else "")+"prev5-$id-$side.png")
private fun Studio.cachedCover(r:Record,side:Int,clean:Boolean):Bitmap?{
    album.images.get(r.key(side,clean))?.let{return it}
    val f=coverFile(r.id,side,clean)
    if(f.lastModified()!=r.modified)return null
    return BitmapFactory.decodeFile(f.path)?.takeIf{it.getPixel(0,0) ushr 24!=0}?.also{album.images.put(r.key(side,clean),it)}
}
// Only a temporary first frame for uncached, ordinary single-layer pages.
// Complex layer histories always use the full renderer.
internal fun quickPage(d:Studio,w:Work,clean:Boolean,transparent:Boolean=false):Bitmap?{
    if(w.page.layers.enabled || w.lines.any{it.layer==MERGE || it.layer==COPY_LAYER})return null
    val p=if(clean)w.page.clean() else w.page
    val z=360f/max(p.w,p.h)
    val width=max(1,(p.w*z).roundToInt());val height=max(1,(p.h*z).roundToInt())
    val b=Bitmap.createBitmap(width,height,Bitmap.Config.ARGB_8888)
    val canvas=android.graphics.Canvas(b)
    if(!transparent){
        canvas.drawColor(paperColors[p.paper].toArgb())
        canvas.drawBitmap(d.art.guide(p,width,height),0f,0f,null)
    }
    canvas.saveLayer(0f,0f,width.toFloat(),height.toFloat(),null)
    canvas.scale(z,z)
    val paint=android.graphics.Paint(3).apply{strokeCap=android.graphics.Paint.Cap.ROUND}
    val clear=android.graphics.PorterDuffXfermode(android.graphics.PorterDuff.Mode.CLEAR)
    for(s in w.lines.visibleInk()){
        if(s.layer<0 || s.path.isEmpty() || !p.layers.visible(s.layer))continue
        paint.color=pigment(s.tone,0xffdee5dc.toInt(),s.cfg.rinse*.41f)
        val opacity=if(s.cfg.engine>=CHARGED && !s.infinite)chargeOpacity(s.ink,s.cfg.wash,s.cfg.flowRevision)
            else (1f-max(0f,s.water-.57f)*.75f)*min(1f,s.ink*5f)
        paint.alpha=(255*p.layers.alpha(s.layer)*opacity*(1f-s.cfg.rinse*.22f)).toInt().coerceIn(0,255)
        paint.xfermode=if(s.erase)clear else null
        var last=s.path.first()
        for(q in s.path){
            paint.strokeWidth=max(.7f/z,s.cfg.size*if(s.erase || s.cfg.pen>=4)1f else if(s.cfg.engine==FLEX)s.cfg.tipWidth(q.pressure) else .44f+q.pressure.coerceIn(0f,1f)*.49f)
            canvas.drawLine(last.x,last.y,q.x,q.y,paint);last=q
        }
    }
    canvas.restore()
    return b
}
suspend fun renderPreview(d:Studio,r:Record,side:Int,clean:Boolean=false):Bitmap?=withContext(Dispatchers.IO){
    d.cachedCover(r,side,clean)?.let{return@withContext it}
    previewLock.withLock{
        d.album.images.get(r.key(side,clean))?.let{return@withLock it}
        val file=d.coverFile(r.id,side,clean)
        runCatching{
            val w=if(r.id==d.id && !d.protectedWork(r.id))d.work else checkNotNull(d.store.open(r.id))
            val p=if(clean)w.page.clean() else w.page
            val z=side.toFloat()/max(p.w,p.h)
            val x=(p.w*z).roundToInt().coerceAtLeast(1)
            val y=(p.h*z).roundToInt().coerceAtLeast(1)
            Offscreen(x,y,null).use{
                val g=CanvasRenderer(d.art,side)
                g.paper(p,true)
                g.rebuild(w.lines)
                g.begin();g.display(Area(0,0,x,y),y,Camera())
                val pixels=ByteBuffer.allocateDirect(x*y*4)
                glReadPixels(0,0,x,y,GL_RGBA,GL_UNSIGNED_BYTE,pixels)
                // Paper mode always emits an opaque pixel, including outside fan cut-outs.
                check(glGetError()==GL_NO_ERROR && pixels.get(3).toInt()!=0)
                val raw=Bitmap.createBitmap(x,y,Bitmap.Config.ARGB_8888)
                raw.copyPixelsFromBuffer(pixels)
                val b=Bitmap.createBitmap(raw,0,0,x,y,android.graphics.Matrix().apply{setScale(1f,-1f)},false)
                d.album.images.put(r.key(side,clean),b)
                runCatching{
                    val tmp=File(file.parentFile,file.name+".tmp")
                    tmp.outputStream().use{stream->check(b.compress(Bitmap.CompressFormat.PNG,100,stream))}
                    tmp.setLastModified(r.modified)
                    tmp.renameTo(file)
                }
                b
            }
        }.getOrNull()
    }
}
@Composable fun Cover(d:Studio,r:Record,side:Int,modifier:Modifier,clean:Boolean=false){
    var img by remember(r.id,r.modified,side,clean){mutableStateOf(d.album.images.get(r.key(side,clean))?:d.album.images.get(r.key(480,clean)))}
    var failed by remember(r.id,r.modified,side,clean){mutableStateOf(false)}
    LaunchedEffect(r.id,r.modified,side,clean){
        val exact=withContext(Dispatchers.IO){d.cachedCover(r,side,clean)}
        if(exact!=null){img=exact;return@LaunchedEffect}
        if(img==null){
            val live=if(r.id==d.id && !d.protectedWork(r.id))d.work else null
            coverSlots.acquire()
            try{
                img=withContext(Dispatchers.IO){
                    d.cachedCover(r,480,clean)?:runCatching{
                        val w=live?:d.store.open(r.id)?:return@runCatching null
                        quickPage(d,w,clean)
                    }.getOrNull()
                }
            }finally{coverSlots.release()}
        }
        if(side==480 && img!=null)delay(125)
        renderPreview(d,r,side,clean)?.let{img=it}
        failed=img==null
    }
    Box(modifier.background(if(side>=820)night else paperColors[3]),contentAlignment=Alignment.Center){
        val b=img
        if(b==null){
            Asset("pulp",m=Modifier.matchParentSize().alpha(.12f))
            if(failed)Label("预览不可用",14,if(side>=820)tea else stone,face=d.art.kai)
        }else Image(b.asImageBitmap(),r.page.name,Modifier.fillMaxSize().padding(if(side>=820)0.dp else 4.dp),contentScale=ContentScale.Fit,filterQuality=FilterQuality.High)
    }
}
fun Studio.duplicate(w:Work,name:String=w.page.name+" · 副本"){
    load(w.copy(id=newWorkId(w.id),page=w.page.copy(name=name)))
}
enum class AlbumTab(val title:String,val key:String){
    ALL("全部","false"),DRAFT("待完成","draft"),DONE("已完稿","true")
}
class AlbumMemory(private val prefs:android.content.SharedPreferences){
    val images=object:android.util.LruCache<String,Bitmap>(16*1024*1024){
        override fun sizeOf(key:String,value:Bitmap)=value.allocationByteCount
    }
    var revision by mutableIntStateOf(0)
    var selecting by mutableStateOf(false)
    var chosen by mutableStateOf(emptySet<Long>())
    var askDelete by mutableStateOf(false)
    var busy by mutableStateOf(false)
    fun exitSelection(){
        selecting=false;chosen=emptySet();askDelete=false
    }
    fun toggle(id:Long){
        if(!askDelete && !busy)chosen=if(id in chosen)chosen-id else chosen+id
    }
    var confirm by mutableLongStateOf(0L)
    var records by mutableStateOf(emptyList<Record>())
    var focus by mutableStateOf<Record?>(null)
    var tab by mutableStateOf(AlbumTab.entries.firstOrNull{it.key==prefs.getString("album.tab",null)}
        ?:if(prefs.getBoolean("album.favorites",false))AlbumTab.DONE else AlbumTab.ALL)
    var origin by mutableStateOf<List<String>?>(null)
    private val grids=mutableMapOf<String,LazyStaggeredGridState>()
    private val visible=mutableMapOf<String,List<Record>>()
    val bar=ScrollState(0)
    fun update(rows:List<Record>){
        records=rows.sortedWith(compareByDescending<Record>{it.modified}.thenByDescending{it.id})
    }
    fun filtered(d:Studio)=when(tab){
        AlbumTab.ALL->records
        AlbumTab.DRAFT->records.filterNot{d.completed(it.id)}
        AlbumTab.DONE->records.filter{d.completed(it.id)}
    }
    fun grid(items:List<Record>):LazyStaggeredGridState{
        val fav=tab.key
        visible[fav]=items
        return grids.getOrPut(fav){
            val id=prefs.getLong("album.anchor.$fav",-1)
            val index=items.indexOfFirst{it.id==id}
            LazyStaggeredGridState(if(index<0)0 else index,if(index<0)0 else prefs.getInt("album.offset.$fav",0))
        }
    }
    fun save(){
        val change=prefs.edit().putString("album.tab",tab.key).remove("album.favorites").remove("album.order")
        for((fav,state) in grids){
            val rec=visible[fav]?.getOrNull(state.firstVisibleItemIndex)?:continue
            change.putLong("album.anchor.$fav",rec.id).putInt("album.offset.$fav",state.firstVisibleItemScrollOffset)
        }
        change.apply()
    }
}
@Composable fun Album(d:Studio){
    val mem=d.album
    var list by mem::records
    var filter by mem::tab
    val rev=mem.revision
    var preview by mem::focus
    var pending by mem::confirm
    val scope=rememberCoroutineScope()
    LaunchedEffect(Unit){
        mem.update(withContext(Dispatchers.IO){d.store.snapshot()})
        preview?.let{old->preview=list.firstOrNull{it.id==old.id}}
    }
    DisposableEffect(Unit){onDispose{mem.save();pending=0;if(!mem.busy)mem.exitSelection()}}
    val focus=preview
    if(focus!=null){
        val locked=d.protectedWork(focus.id)
        val finished=d.completed(focus.id)
        var without by androidx.compose.runtime.saveable.rememberSaveable(focus.id,finished){mutableStateOf(finished)}
        Column(Modifier.fillMaxSize().padding(horizontal=16.dp),horizontalAlignment=Alignment.CenterHorizontally){
        Row(Modifier.fillMaxWidth().height(52.dp),verticalAlignment=Alignment.CenterVertically){
            Box(Modifier.weight(1f)){Label(focus.page.name.firstCells(if(androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp<420)9 else 20),20,linen,face=d.art.kai)}
            if(focus.ids.isNotEmpty())BarKey(if(without)"看原帖" else "只看手写",without){without=!without}
        }
        Cover(d,focus,820,Modifier.fillMaxWidth().weight(1f),without)
        Row(Modifier.fillMaxWidth().heightIn(min=52.dp),verticalAlignment=Alignment.CenterVertically){
            Box(Modifier.weight(1f)){
                Label(if(locked)"已封笔 · 续写另存" else papers[focus.page.paper]+"   ·   ${focus.page.w} × ${focus.page.h}",14,if(locked)gold else tea)
            }
            if(!d.completed(focus.id))BarKey(if(locked)"解除封笔" else "封笔",locked){pending=0;d.protect(focus.id,!locked)}
        }
        Row(Modifier.fillMaxWidth().padding(bottom=6.dp),verticalAlignment=Alignment.CenterVertically){
            val done=d.completed(focus.id)
            Label(if(done)"改为待完成" else "标为完稿",16,if(done)tea else gold,
                Modifier.inkTap{d.completed(focus.id,!done);pending=0;d.cue(3)}.padding(12.dp),d.art.kai)
            Spacer(Modifier.weight(1f))
            Label("落款与分享",17,gold,Modifier.inkTap{pending=0;d.panel="落款与分享"}.padding(12.dp),d.art.kai)
        }
        if(!locked && pending==focus.id){
            Row(Modifier.fillMaxWidth().padding(bottom=12.dp),verticalAlignment=Alignment.CenterVertically){
                Label("可从回收站恢复",14,tea,Modifier.weight(1f))
                BarKey("取消"){pending=0}
                Seal("确认删除"){
                    pending=0
                    d.host.lifecycleScope.launch{
                        if(withContext(Dispatchers.IO){d.store.moveToTrash(focus.id)}){
                            d.discardActive(focus.id)
                            list=list.filterNot{it.id==focus.id}
                            if(preview?.id==focus.id)preview=null
                        }else d.message("未能删除，请检查原作锁定状态")
                    }
                }
            }
        }else Row(Modifier.fillMaxWidth().padding(bottom=12.dp),verticalAlignment=Alignment.CenterVertically){
            BarKey("复制"){

                scope.launch{
                    val w=if(d.id==focus.id && !locked)d.work else withContext(Dispatchers.IO){d.store.open(focus.id)}
                    if(w!=null){d.rememberAlbum();d.duplicate(w)}
                }
            }
            if(!locked && focus.id==d.id){BarKey("改名"){d.panel="题名"};BarKey("另存"){d.panel="另存"}}
            if(!locked)BarKey("删除"){pending=focus.id}
            Spacer(Modifier.weight(1f))
            if(finished){
                BarKey("续写副本"){d.host.open(focus.id)}
                Spacer(Modifier.width(8.dp))
                Seal("笔迹回放"){d.startReplay(focus.id)}
            }else Seal(if(locked)"续写副本" else "继续编辑"){d.host.open(focus.id)}
        }
        }
    }else{
        val records=remember(list,filter,rev){mem.filtered(d)}
        if(mem.selecting)SelectionActions(d,records)
        else Row(Modifier.fillMaxWidth().height(50.dp).padding(horizontal=7.dp),verticalAlignment=Alignment.CenterVertically){
            Row(Modifier.weight(1f).horizontalScroll(mem.bar),verticalAlignment=Alignment.CenterVertically){
                for(tab in AlbumTab.entries){
                    val current=tab==filter
                    Box(Modifier.height(48.dp).inkTap{mem.save();filter=tab}.padding(horizontal=9.dp),contentAlignment=Alignment.Center){
                        Label(tab.title,16,if(current)gold else linen,face=d.art.kai)
                        if(current)Spacer(Modifier.align(Alignment.BottomCenter).padding(bottom=5.dp).size(21.dp,2.dp).background(gold))
                    }
                }
                Spacer(Modifier.padding(horizontal=5.dp).size(1.dp,15.dp).background(tea.copy(.46f)))
                Label("回收站",14,tea,Modifier.inkTap{mem.save();d.panel="回收站"}.padding(horizontal=8.dp,vertical=14.dp))
            }
            Seal("新建"){d.panel="新卷"}
        }
        val empty=when(filter){
            AlbumTab.ALL->"写下第一笔后，作品会自动保存在这里"
            AlbumTab.DRAFT->"目前没有待完成的作品"
            AlbumTab.DONE->"在作品下方点「完稿」，作品会封笔并收在这里"
        }
        if(records.isEmpty())Label(empty,15,tea,Modifier.fillMaxWidth().padding(22.dp))
        if(records.isNotEmpty())Wall{n->
            val grid=mem.grid(records)
            LazyVerticalStaggeredGrid(state=grid,modifier=Modifier.fillMaxSize().selectWorks(d,grid,records,n),columns=StaggeredGridCells.Fixed(n),horizontalArrangement=Arrangement.spacedBy(5.dp),verticalItemSpacing=7.dp){
                items(records.size,key={records[it].id}){i->
                    val rec=records[i]
                    val done=remember(rec.id,rev){d.completed(rec.id)}
                    val checked=rec.id in mem.chosen
                    Column(Modifier.fillMaxWidth().inkTap{
                        if(mem.selecting)mem.toggle(rec.id) else {mem.save();preview=rec;pending=0}
                    }){
                        Box(Modifier.fillMaxWidth().aspectRatio((rec.page.w.toFloat()/rec.page.h).coerceIn(.55f,1.53f))){
                            Cover(d,rec,480,Modifier.matchParentSize(),done)
                            if(d.protectedWork(rec.id))Label(if(done)"完稿" else "封笔",13,linen,Modifier.align(Alignment.TopStart).padding(7.dp)
                                .background(scarlet).padding(horizontal=7.dp,vertical=3.dp),d.art.kai)
                            if(mem.selecting)SelectionMark(checked)
                        }
                        Row(verticalAlignment=Alignment.CenterVertically){
                            Column(Modifier.weight(1f).padding(5.dp)){
                                Label(rec.page.name,15,if(rec.id==d.id)gold else linen)
                                Label(java.text.SimpleDateFormat("MM/dd HH:mm",java.util.Locale.CHINA).format(java.util.Date(rec.modified)),12,dim)
                            }
                            if(!mem.selecting && !done)Label("完稿",15,gold,Modifier.inkTap{
                                d.completed(rec.id,true);d.cue(3)
                            }.padding(horizontal=10.dp,vertical=12.dp),d.art.kai)
                        }
                    }
                }
            }
        }
    }
}

@Composable fun DeletedWorks(d:Studio){
    var rows by remember{mutableStateOf<List<Record>?>(null)}
    var pending by remember{mutableLongStateOf(0)}
    val scope=rememberCoroutineScope()
    LaunchedEffect(Unit){rows=withContext(Dispatchers.IO){d.store.deleted()}}
    fun update(item:Record,restore:Boolean){
        pending=0
        scope.launch{
            val ok=withContext(Dispatchers.IO){
                if(restore)d.store.restore(item.id) else d.store.permanentlyRemove(item.id)
            }
            if(ok){
                rows=rows.orEmpty().filterNot{it.id==item.id}
                if(restore)d.message("已恢复到我的作品")
                else{
                    d.prefs.edit().remove("work."+item.id).remove("autoSeal."+item.id).remove("mount."+item.id).apply()
                    withContext(Dispatchers.IO){
                        for(n in listOf(480,820))for(clean in listOf(false,true))d.coverFile(item.id,n,clean).delete()
                    }
                }
            }else d.message("操作未完成，原文件保留")
        }
    }
    Column(Modifier.fillMaxSize().padding(14.dp)){
        if(rows?.isEmpty()==true)Label("暂无已删除的作品",16,tea)
        androidx.compose.foundation.lazy.LazyColumn(verticalArrangement=Arrangement.spacedBy(6.dp)){
            val entries=rows.orEmpty()
            items(entries.size,key={entries[it].id}){i->
                val item=entries[i]
                Row(Modifier.fillMaxWidth().background(linen).padding(12.dp),verticalAlignment=Alignment.CenterVertically){
                    Column(Modifier.weight(1f)){
                        Label(item.page.name,19,soot,face=d.art.kai)
                        Label(if(pending==item.id)"删除后无法恢复" else java.text.SimpleDateFormat("yyyy/MM/dd HH:mm",java.util.Locale.CHINA).format(java.util.Date(item.modified)),13,stone)
                    }
                    if(pending==item.id){
                        Action("取消"){pending=0}
                        Seal("永久删除"){update(item,false)}
                    }else{
                        Action("彻底删除"){pending=item.id}
                        Seal("恢复"){update(item,true)}
                    }
                }
            }
        }
    }
}
