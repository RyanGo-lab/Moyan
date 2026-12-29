package studio.mojing.ink

import android.content.Context
import android.graphics.*
import androidx.compose.ui.graphics.asImageBitmap
import android.util.AtomicFile
import java.io.*
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.concurrent.Executors
import kotlin.math.*

data class Page(val name:String="未题卷",val w:Int=1600,val h:Int=2000,val paper:Int=1,
    val grid:Int=0,val text:String="",val font:String="MaShanZheng-Regular.ttf",val cinnabar:Boolean=false,
    val opacity:Float=.19f,val size:Float=360f,val leading:Float=1.08f,val tracking:Float=1.1f,
    val vertical:Boolean=true,val image:String="",val photoAlpha:Float=.47f,val imageVisible:Boolean=true,
    val ox:Float=0f,val oy:Float=0f,val scale:Float=1f,val fixed:Boolean=true,
    val seal:String="",val signature:String="",val effect:Int=0,
    val layers:Layers=Layers()):Serializable
data class Layers(val enabled:Boolean=false,val active:Int=0,val flipped:Boolean=false,
    val locked:Int=0,val hidden:Int=0,val first:Float=1f,val second:Float=1f):Serializable {
    fun locked(i:Int)=locked and (1 shl i)!=0
    fun visible(i:Int)=hidden and (1 shl i)==0
    fun alpha(i:Int)=if(!visible(i))0f else if(i==0)first else second
    fun canWrite()=visible(active) && !locked(active) && alpha(active)>0
}
data class Record(val id:Long,val page:Page,val ids:List<Long>,val modified:Long=System.currentTimeMillis()):Serializable
data class Work(val id:Long,val page:Page,val lines:List<Stroke>)
fun List<Stroke>.hasWriting()=any{it.layer>=0 && !it.erase && it.path.isNotEmpty()}

class HistoryManager {
    private val undo=ArrayDeque<List<Stroke>>()
    private val redo=ArrayDeque<List<Stroke>>()
    var lines:List<Stroke> = emptyList()
        private set
    fun load(s:List<Stroke>){lines=s;undo.clear();redo.clear()}
    fun change(s:List<Stroke>){
        undo.addLast(lines)
        if(undo.size>125)undo.removeFirst()
        lines=s;redo.clear()
    }
    fun back(){if(undo.isNotEmpty()){redo.addLast(lines);lines=undo.removeLast()}}
    fun forward(){if(redo.isNotEmpty()){undo.addLast(lines);lines=redo.removeLast()}}
}

// Commit newly completed strokes before publishing a new ordered index.
class DocumentEngine(val root:File,val fail:(String)->Unit) {
    private val io=Executors.newSingleThreadExecutor()
    private val written=HashSet<Pair<Long,Long>>()
    var isProtected:(Long)->Boolean={false}
    private val indexes=java.util.concurrent.ConcurrentHashMap<Long,Record>()
    private val removed=File(root.parentFile,"archive")
    private val knownInk=java.util.concurrent.ConcurrentHashMap.newKeySet<Pair<Long,Long>>()
    fun exists(id:Long)=File(root,"$id/index").isFile
    // Legacy indexes have no ink flag. Cache the first verified mark per work
    // without changing the serialized Record format or rewriting old files.
    private fun containsInk(dir:File,r:Record):Boolean{
        for(sid in r.ids){
            val token=r.id to sid
            if(token in knownInk)return true
            val s=runCatching{read(File(dir,"s$sid")) as Stroke}.getOrNull()?:continue
            if(s.layer>=0 && !s.erase && s.path.isNotEmpty()){knownInk.add(token);return true}
        }
        return false
    }
    init{root.mkdirs()}
    // Single writer, same directory, fsync before publication. A failed replace
    // must reach the save error handler instead of silently leaving a stale index.
    private fun write(f:File,obj:Serializable) {
        val pending=File(f.parentFile,f.name+".pending")
        try{
            FileOutputStream(pending).use{stream->
                ObjectOutputStream(BufferedOutputStream(stream)).use{output->
                    output.writeObject(obj)
                    output.flush()
                    stream.fd.sync()
                }
            }
            Files.move(pending.toPath(),f.toPath(),StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING)
        }finally{pending.delete()}
    }
    private fun read(f:File)=ObjectInputStream(BufferedInputStream(AtomicFile(f).openRead())).use{it.readObject()}
    fun save(work:Work,added:Stroke?=null) {
        if(isProtected(work.id))return
        // Keep blank practice sheets in memory. A real undo to empty on a saved
        // work still needs to supersede its previous index.
        val mark=work.lines.firstOrNull{it.layer>=0 && !it.erase && it.path.isNotEmpty()}
        if(mark==null && added!=null)return
        io.execute {
            if((mark==null && !exists(work.id)) || File(removed,work.id.toString()).exists())return@execute
            try {
                val dir=File(root,work.id.toString()).apply{mkdirs()}
                fun commit(s:Stroke){
                    val k=work.id to s.id
                    if(k !in written) {
                        val f=File(dir,"s${s.id}")
                        if(!f.exists()) write(f,s)
                        written.add(k)
                    }
                }
                if(added!=null)commit(added)
                work.lines.forEach{if((work.id to it.id) !in written)commit(it)}
                val index=File(dir,"index")
                val old=indexes[work.id]?:if(index.isFile)read(index) as Record else null
                val ids=work.lines.map{it.id}
                if(old?.page==work.page && old.ids==ids){
                    indexes[work.id]=old
                    if(current()!=work.id)write(File(root,"current"),work.id)
                    return@execute
                }
                if(old!=null)write(File(dir,"prior"),old)
                val next=Record(work.id,work.page,ids,maxOf(System.currentTimeMillis(),(old?.modified?:0)+1))
                write(index,next)
                // Publish to album readers after the current-work pointer is stable.
                // Appending to the same work needs no second replacement or fsync.
                if(current()!=work.id)write(File(root,"current"),work.id)
                if(mark!=null)knownInk.add(work.id to mark.id)
                indexes[work.id]=next
            }catch(t:Exception){fail("未能保存，原卷保留 · "+t.javaClass.simpleName)}
        }
    }
    // Called from Dispatchers.IO. A pen-up can still be queued when the reader
    // turns two pages in quick succession.
    fun existingWork(id:Long):Work?{
        io.submit{}.get()
        if(!File(root,id.toString()).exists())return null
        return open(id) ?: throw IOException("unreadable saved work")
    }
    fun canReuseLeaf(id:Long)=id>0 && !File(root,id.toString()).exists() &&
        !File(root.parentFile,"archive/$id").exists() && !isProtected(id)
    // Wait off the UI thread for the last committed pen-up before opening the album.
    fun snapshot():List<Record>{
        io.submit{}.get()
        return list()
    }
    fun list():List<Record> = root.listFiles().orEmpty().mapNotNull{dir->
        val id=dir.name.toLongOrNull()?:return@mapNotNull null
        val r=indexes[id]?:runCatching{read(File(dir,"index")) as Record}.getOrNull()?.also{indexes.putIfAbsent(id,it)}
        r?.takeIf{it.id==id && containsInk(dir,it)}
    }.sortedByDescending{it.modified}
    fun current()=runCatching{read(File(root,"current")) as Long}.getOrNull()?.takeIf{it>0 && exists(it)}
    fun open(id:Long):Work?{
        val d=File(root,id.toString())
        for(name in listOf("index","prior"))try {
            val rec=read(File(d,name)) as Record
            val lines=rec.ids.map{read(File(d,"s$it")) as Stroke}
            if(name=="prior")fail("已从上一存档恢复到新卷，受损原卷保留")
            return Work(if(name=="prior")System.currentTimeMillis() else id,rec.page,lines)
        }catch(_:Exception){ }
        fail("原卷读取失败，已保护原文件")
        return null
    }
    fun deleted():List<Record> = removed.listFiles().orEmpty().mapNotNull{dir->
        val id=dir.name.toLongOrNull()?:return@mapNotNull null
        runCatching{read(File(dir,"index")) as Record}.getOrNull()?.takeIf{it.id==id}
    }.sortedByDescending{it.modified}
    private fun moveRecord(id:Long,restore:Boolean):Boolean{
        val source=File(if(restore)removed else root,id.toString())
        val dest=File(if(restore)root else removed,id.toString())
        if(id<=0 || isProtected(id) || !File(source,"index").isFile || dest.exists())return false
        dest.parentFile?.mkdirs()
        if(!source.renameTo(dest))return false
        indexes.remove(id)
        return true
    }
    fun archive(id:Long){io.execute{if(!moveRecord(id,false))fail("原作受保护或移动失败")}}
    fun moveToTrash(id:Long)=io.submit<Boolean>{moveRecord(id,false)}.get()
    fun restore(id:Long)=io.submit<Boolean>{moveRecord(id,true)}.get()
    fun permanentlyRemove(id:Long)=io.submit<Boolean>{
        val dir=File(removed,id.toString())
        if(id<=0 || isProtected(id) || !dir.isDirectory || dir.canonicalFile.parentFile!=removed.canonicalFile)return@submit false
        if(!dir.deleteRecursively())return@submit false
        written.removeAll{it.first==id}
        knownInk.removeAll{it.first==id}
        true
    }.get()
    fun close(){io.shutdown()}
}

class ArtAssets(val ctx:Context) {
    private val decor=HashMap<String,androidx.compose.ui.graphics.ImageBitmap>()
    @Synchronized fun decoration(name:String)=decor.getOrPut(name){
        ctx.assets.open("$name.png").use{BitmapFactory.decodeStream(it)!!.asImageBitmap()}
    }
    private val fonts=HashMap<String,Typeface>()
    @Synchronized fun font(source:String):Typeface=studyFace(source).let{name->fonts.getOrPut(name){
        runCatching{if(name.startsWith("/"))Typeface.createFromFile(name) else Typeface.createFromAsset(ctx.assets,name)}
            .getOrElse{Typeface.createFromAsset(ctx.assets,"MaShanZheng-Regular.ttf")}
    }}
    val kai get()=font("MaShanZheng-Regular.ttf")
    val xing get()=font("ZhiMangXing-Regular.ttf")
    internal val sealAliases by lazy {
        ctx.assets.open("ebas-aliases.txt").bufferedReader().use{it.readText()}.chunked(2).associate{it[0] to it[1]}
    }
    private val characters=HashMap<String,java.util.BitSet>()
    @Synchronized fun has(source:String,ch:Char):Boolean{
        val name=studyFace(source)
        if(name.startsWith("/"))return Paint().apply{typeface=font(name)}.hasGlyph(ch.toString())
        return characters.getOrPut(name){
            java.util.BitSet().apply{
                runCatching{ctx.assets.open(name+".chars").bufferedReader().use{r->r.readText().forEach{set(it.code)}}}
            }
        }[ch.code]
    }
    fun faceFor(name:String,code:Int):String{
        if(code>65535 || has(name,code.toChar()))return name
        if(has(WENKAI,code.toChar()))return WENKAI
        return if(has("serif.otf",code.toChar()))"serif.otf" else name
    }
    private val estimated by lazy{
        ctx.assets.open("stroke-widths.txt").bufferedReader().useLines{rows->
            rows.associate{it.substringBefore(' ') to it.substringAfter(' ').toFloat()}
        }
    }
    fun strokeWidth(path:String):Float?{
        if(!path.startsWith("piece|"))return null
        val fields=path.split('|')
        return estimated[fields.take(6).joinToString("|")]?.let{1360f*it/fields[6].toInt()}
    }
    fun piece(code:String,side:Int=1600):Bitmap{
        val v=code.split('|')
        val im=checkNotNull(photo(v[1]))
        val x=v[2].toInt();val y=v[3].toInt();val w=v[4].toInt();val h=v[5].toInt()
        val out=Bitmap.createBitmap(side,side,Bitmap.Config.ARGB_8888)
        val src=Rect(x,y,x+w,y+h);val c=Canvas(out)
        c.scale(side/1600f,side/1600f)
        val cells=v[6].toInt()
        val p=Paint(Paint.FILTER_BITMAP_FLAG)
        if(v[7]=="1")p.colorFilter=ColorMatrixColorFilter(ColorMatrix(floatArrayOf(
            0f,0f,0f,0f,180f,0f,0f,0f,0f,40f,0f,0f,0f,0f,29f,-.54f,-1.06f,-.18f,0f,340f)))
        if(v[7]=="1" && v[1] in listOf("plater42.jpg","plateu137.jpg","plateu3.jpg"))
            p.colorFilter=ColorMatrixColorFilter(ColorMatrix(floatArrayOf(
                0f,0f,0f,0f,180f,0f,0f,0f,0f,40f,0f,0f,0f,0f,29f,.54f,1.06f,.18f,0f,-186f)))
        val scale=1360f/cells/max(w,h)
        for(i in 0 until cells)for(j in 0 until cells){
            val a=50f+(i+.5f)*1500/cells;val b=50f+(j+.5f)*1500/cells
            c.drawBitmap(im,src,RectF(a-w*scale/2,b-h*scale/2,a+w*scale/2,b+h*scale/2),p)
        }
        return out
    }
    private var cached:Pair<String,Bitmap>?=null
    @Synchronized fun dropPhoto(){cached=null}
    @Synchronized fun photo(path:String):Bitmap? {
        cached?.takeIf{it.first==path}?.let{return it.second}
        return runCatching{
            (when {
                path.startsWith("piece|")->piece(path)
                path.startsWith("plate")->ctx.assets.open(path).use{BitmapFactory.decodeStream(it)}
                path=="bamboo"->inkBamboo(1800)
                path=="cao" || path=="lanting"->ctx.assets.open("$path.jpg").use{BitmapFactory.decodeStream(it)}
                path.startsWith("study:")->study(path.substringAfter(':').toInt())
                else->ImageDecoder.decodeBitmap(ImageDecoder.createSource(File(path))){decoder,info,_->
                decoder.allocator=ImageDecoder.ALLOCATOR_SOFTWARE
                val ratio=min(1f,3072f/max(info.size.width,info.size.height))
                decoder.setTargetSize(max(1,(info.size.width*ratio).toInt()),max(1,(info.size.height*ratio).toInt()))
            }
            }).also{cached=path to it}
        }.getOrNull()
    }
    fun guide(p:Page,w:Int,h:Int):Bitmap {
        val bitmap=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888)
        val c=Canvas(bitmap)
        c.scale(w.toFloat()/p.w,h.toFloat()/p.h)
        val b=Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        if(p.imageVisible && p.image.isNotBlank())photo(p.image)?.let{
            val scale=min(p.w.toFloat()/it.width,p.h.toFloat()/it.height)*p.scale
            val x=(p.w-it.width*scale)/2+p.ox
            val y=(p.h-it.height*scale)/2+p.oy
            b.alpha=(255*p.photoAlpha).toInt()
            if(p.effect and 1!=0)b.colorFilter=ColorMatrixColorFilter(ColorMatrix().apply{setSaturation(0f)})
            c.drawBitmap(it,null,RectF(x,y,x+scale*it.width,y+scale*it.height),b)
            b.colorFilter=null
        }
        if(p.grid==4){
            b.color=0x98a13629.toInt();b.strokeWidth=2f
            for(i in 1..2){c.drawLine(0f,p.h*i/3f,p.w.toFloat(),p.h*i/3f,b);c.drawLine(p.w*i/3f,0f,p.w*i/3f,p.h.toFloat(),b)}
        }
        val cw=p.size*(if(p.vertical)p.leading else p.tracking)
        val ch=p.size*(if(p.vertical)p.tracking else p.leading)
        val cols=max(1,(p.w/cw).toInt())
        val rows=max(1,(p.h/ch).toInt())
        val ox=(p.w-cols*cw)*.5f
        val oy=(p.h-rows*ch)*.5f
        b.typeface=font(p.font)
        b.textAlign=Paint.Align.CENTER
        b.textSize=p.size*.89f
        val training=p.effect and TRAINING!=0 && p.text.isNotEmpty()
        val example=((p.effect ushr 16) and 15)-1
        val chars=if(training)p.text.codePoints().toArray() else p.text.practiceText().codePoints().toArray()
        val dash=DashPathEffect(floatArrayOf(p.size*.024f,p.size*.017f),0f)
        for(i in 0 until cols*rows) {
            val x=ox+cw*(if(p.vertical)cols-1-i/rows else i%cols)
            val y=oy+ch*(if(p.vertical)i%rows else i/cols)
            if(p.grid in 1..3){
                b.style=Paint.Style.STROKE
                b.strokeWidth=max(1f,p.size*.0034f)
                b.color=0x80a23c32.toInt()
                c.drawRect(x,y,x+cw,y+ch,b)
                b.pathEffect=dash
                b.strokeWidth*=.7f
                val parts=if(p.grid==3)3 else 2
                for(j in 1 until parts) {
                    c.drawLine(x+cw*j/parts,y,x+cw*j/parts,y+ch,b)
                    c.drawLine(x,y+ch*j/parts,x+cw,y+ch*j/parts,b)
                }
                if(p.grid==1){
                    c.drawLine(x,y,x+cw,y+ch,b)
                    c.drawLine(x+cw,y,x,y+ch,b)
                }
                b.pathEffect=null
                b.style=Paint.Style.FILL
            }
            if(training){
                val row=i/cols
                val col=i%cols
                if(row>=chars.size || col>=3)continue
                val alpha=when(col){0->.96f;1->p.opacity;else->p.opacity*.48f}
                b.color=if(col==0 || !p.cinnabar)0xff28231e.toInt() else 0xffaf3020.toInt()
                b.alpha=(255*alpha).toInt()
                val center=x+cw*.5f
                if(row==0 && example in 0..7)drawExample(c,example,center,y+ch*.5f,min(cw,ch)*.89f,b)
                else{
                    val cp=chars[row];b.typeface=font(faceFor(p.font,cp))
                    c.drawText(String(Character.toChars(cp)),center,y+ch*.5f-(b.ascent()+b.descent())*.5f,b)
                }
            }else if(i<chars.size || (chars.size==1 && p.effect and 32==0)) {
                val code=chars[i%chars.size]
                val face=faceFor(p.font,code)
                b.typeface=font(face)
                b.color=if(p.cinnabar)0xffb92e21.toInt() else 0xff27201e.toInt()
                b.alpha=(p.opacity*255).toInt()
                c.drawText(String(Character.toChars(code)),x+cw*.5f,y+ch*.5f-(b.ascent()+b.descent())*.5f,b)
            }
        }
        if(p.effect and SIGN_NEW!=0){
            writeSignature(c,p,font(signatureFace(p.effect)),this)
            return bitmap
        }
        if(p.effect and 16!=0){c.translate(437f,-470f);c.rotate(-24f,112f,1300f)}
        b.typeface=kai
        b.color=0xff221b15.toInt()
        b.textSize=58f
        p.signature.takeLast(20).reversed().forEachIndexed{i,t->c.drawText("$t",112f,p.h-240f-i*66,b)}
        if(p.seal.isNotEmpty()){
            b.color=0xffae2c1f.toInt()
            c.drawRect(56f,p.h-197f,178f,p.h-75f,b)
            b.color=0xfff9e6bd.toInt()
            b.textSize=54f
            p.seal.take(4).forEachIndexed{i,t->c.drawText("$t",143f-53*(i/2),p.h-143f+54*(i%2),b)}
        }
        return bitmap
    }
}
