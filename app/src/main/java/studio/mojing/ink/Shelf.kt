package studio.mojing.ink

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.Cursor
import android.graphics.*
import androidx.compose.runtime.*
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.*
import java.io.File
import kotlin.math.*

data class Entry(val id:Long,val group:String,val title:String,val author:String,val brief:String,val source:String,
    val face:String,val file:String,val width:Int,val height:Int){
    fun imagePage():Page{
        val scale=3200f/max(width,height)
        return Page(title,(width*scale).roundToInt(),(height*scale).roundToInt(),image=file,photoAlpha=.64f)
    }
}
data class Form(val char:String,val entry:Entry,val x:Int,val y:Int,val w:Int,val h:Int){
    val uri get()="piece|${entry.file}|$x|$y|$w|$h"
}
fun String.han()=filter{it in '㐀'..'鿿'}
const val WENKAI="LXGWWenKai-Regular.ttf"
val fontsForStudy=linkedMapOf(
    "霞鹜文楷" to WENKAI,"毛笔楷书" to "MaShanZheng-Regular.ttf","志莽行书" to "ZhiMangXing-Regular.ttf",
    "刘建毛草" to "LiuJianMaoCao-Regular.ttf","篆书" to "LXGWSeal-Regular.ttf"
)
fun studyFace(name:String)=when(name){
    "Yozai-Regular.ttf","Xiaolai-Regular.ttf","YShiWrittenSC-Regular.ttf",
    "Iansui-Regular.ttf","ZCOOLXiaoWei-Regular.ttf"->WENKAI
    "LongCang-Regular.ttf"->"ZhiMangXing-Regular.ttf"
    else->name
}
class Shelf(private val context:Context){
    val db by lazy{
        val f=File(context.filesDir,"shelf-300.db")
        synchronized(Shelf::class.java){
            if(!f.exists()){
                val tmp=File(context.filesDir,"library.new")
                context.assets.open("shelf.db").use{src->tmp.outputStream().use{src.copyTo(it)}}
                check(tmp.renameTo(f))
            }
        }
        SQLiteDatabase.openDatabase(f.path,null,SQLiteDatabase.OPEN_READONLY or SQLiteDatabase.NO_LOCALIZED_COLLATORS)
    }
    private val fields="w.id,cat,title,author,substr(w.s,1,28),src,style,img,w.w,w.h"
    private fun Cursor.entry()=Entry(getLong(0),getString(1),getString(2),getString(3),getString(4),getString(5),getString(6),getString(7),getInt(8),getInt(9))
    private fun mapping(f:String)=context.assets.open(f+"Characters.txt").bufferedReader().useLines{lines->
        lines.filter{it.length>2 && it[1]=='\t'}.associate{it[0] to it[2]}
    }
    private val st by lazy{mapping("ST")}
    private val ts by lazy{mapping("TS")}
    fun convert(s:String,traditional:Boolean)=s.map{(if(traditional)st else ts)[it]?:it}.joinToString("")
    fun readingBoxes(p:Page):List<GlyphBox>{
        if(p.image.isBlank() || p.text.isNotBlank() || p.image.startsWith("piece|"))return emptyList()
        return db.rawQuery("select g.x,g.y,g.w,g.h,w.w,w.h from glyph g join works w on g.work=w.id where w.img=? order by g.id",arrayOf(p.image)).use{c->
            buildList{
                while(c.moveToNext()){
                    val w=c.getFloat(4);val h=c.getFloat(5)
                    val z=min(p.w/w,p.h/h)*p.scale
                    val a=c.getFloat(2)*z;val b=c.getFloat(3)*z
                    add(GlyphBox((p.w-w*z)*.5f+p.ox+c.getFloat(0)*z+a*.5f,
                        (p.h-h*z)*.5f+p.oy+c.getFloat(1)*z+b*.5f,a,b))
                }
            }
        }
    }
    fun forms(text:String):List<Form>{
        val variants=(text+convert(text,false)+convert(text,true)).toSet().joinToString("")
        return db.rawQuery("select $fields,g.ch,g.x,g.y,g.w,g.h from glyph g join works w on g.work=w.id where instr(?,g.ch)>0 order by g.id",arrayOf(variants)).use{c->
            buildList{while(c.moveToNext())add(Form(c.getString(10),c.entry(),c.getInt(11),c.getInt(12),c.getInt(13),c.getInt(14)))}
        }
    }
    fun common():String=db.rawQuery("select s from works where cat='常用字' order by title",null).use{c->
        buildString{while(c.moveToNext())append(c.getString(0))}
    }
    fun entry(id:Long):Entry?=db.rawQuery("select $fields from works w where w.id=?",arrayOf(id.toString())).use{if(it.moveToFirst())it.entry() else null}
    fun text(id:Long,trad:Boolean)=db.rawQuery("select s,t from works where id=?",arrayOf(id.toString())).use{if(it.moveToFirst())it.getString(if(trad)1 else 0) else ""}
    fun search(query:String,group:String,style:String,limit:Int,keys:List<Long> = emptyList(),offset:Int=0):List<Entry>{
        val args=mutableListOf<String>()
        val tests=mutableListOf("1")
        if(group in listOf("收藏","最近","未完成")){
            if(keys.isEmpty())return emptyList()
            tests+="w.id in (${keys.joinToString()})"
        }else if(group=="诗词")tests+="cat in ('唐诗','宋词','五代词')"
        else if(group=="书法")tests+="cat in ('书迹','东亚书迹','笔画偏旁','常用字')"
        else if(group!="全部"){tests+="cat=?";args+=group}
        if(style!="全书体"){tests+="style=?";args+=style}
        if(query.isNotBlank()){
            val q=query.trim()
            tests+="(instr(title||author||s||src,?)>0 or instr(t,?)>0)"
            args+=convert(q,false);args+=q
        }
        val order=if(group=="最近" || group=="未完成")"case w.id "+keys.mapIndexed{i,id->"when $id then $i"}.joinToString(" ")+" end" else "w.rowid"
        return db.rawQuery("select $fields from works w where ${tests.joinToString(" and ")} order by $order limit ? offset ?",(args+limit.toString()+offset.toString()).toTypedArray()).use{c->
            buildList{while(c.moveToNext())add(c.entry())}
        }
    }
}
data class Session(val key:Long,val index:Int,val count:Int,val cols:Int,val trad:Boolean,val horizontal:Boolean,
    val grid:Int,val red:Boolean,val face:String,val repeats:Int,val sentence:Int,val seed:Long,val trace:Float=.31f){
    fun encode()=listOf(key,index,count,cols,trad,horizontal,grid,red,face,repeats,sentence,seed,trace).joinToString("|")
    companion object{
        fun decode(code:String?)=runCatching{
            val a=code!!.split('|')
            Session(a[0].toLong(),a[1].toInt(),a[2].toInt(),a[3].toInt(),a[4].toBoolean(),a[5].toBoolean(),a[6].toInt(),a[7].toBoolean(),a[8],a[9].toInt(),a[10].toInt(),a[11].toLong(),a.getOrNull(12)?.toFloatOrNull()?.coerceIn(.05f,1f)?:.31f)
        }.getOrNull()
    }
    fun pages(text:String):List<String>{
        val body=if(sentence<0)text else text.split('。','！','？','；').filter{it.han().isNotEmpty()}.getOrNull(sentence)?:text
        return body.han().repeat(repeats).chunked(cols*if(cols==1)1 else ceil(cols*1.25).toInt())
    }
    fun page(entry:Entry,section:String)=if(entry.file.isNotBlank())entry.imagePage() else {
        val rows=if(cols==1)1 else ceil(cols*1.25).toInt()
        val step=1536f/cols
        Page(entry.title+if(count>1)" · ${index+1}/$count" else "",h=(rows*step+64).roundToInt(),text=section,effect=32,
            font=face,cinnabar=red,grid=grid,vertical=!horizontal,opacity=.31f,size=step/1.1f,tracking=1.1f,leading=1.1f,paper=if(entry.group=="对联")3 else 1)
    }
}
fun Studio.track(s:Session){
    session=s
    prefs.edit().putString("session.$id",s.encode()).putLong("leaf.${s.seed}.${s.index}",id)
        .putLong("recent.${s.key}",System.currentTimeMillis()).putLong("resume.${s.key}",id)
        .putString("location.${s.key}",s.encode()).apply()
}
fun Studio.go(s:Session){
    rememberSource()
    panel="";task="正在展卷"
    host.lifecycleScope.launch{
        try{
            val dest=prefs.getLong("leaf.${s.seed}.${s.index}",0)
            val prior=if(dest==0L)null else withContext(Dispatchers.IO){store.existingWork(dest)}
            if(prior!=null){load(prior);track(s);return@launch}
            // An unopened leaf has a stable session identity but no album file.
            val reuse=dest>0 && withContext(Dispatchers.IO){store.canReuseLeaf(dest)}
            fun begin(page:Page,curated:Boolean=false){
                if(reuse){load(Work(dest,page,emptyList()),curated);cue(4)}
                else create(page,curated)
            }
            if(s.key<0){
                val (next,page)=withContext(Dispatchers.IO){readCopy(s)}
                begin(page,curated=true);track(next);return@launch
            }
            val (entry,sections)=withContext(Dispatchers.IO){
                val e=checkNotNull(shelf.entry(s.key))
                e to if(e.file.isEmpty())s.pages(shelf.text(e.id,s.trad)) else listOf("")
            }
            val next=s.copy(count=sections.size,index=s.index.coerceIn(0,sections.lastIndex))
            val page=next.page(entry,sections[next.index])
            begin(page,curated=true);track(next)
        }catch(_:Exception){message("这页暂时无法读取，已保存的卷仍可打开")}finally{task=""}
    }
}
fun Studio.collection(group:String,query:String=""){
    category=group;lookup=query;bookStyle="全书体";panel="藏帖"
}
fun Studio.charPractice(ch:String,font:String,form:Form?,cells:Int,grid:Int,red:Boolean,splitView:Boolean){
    val step=1500f/cells
    val single=form!=null
    val p=Page(ch+" · "+(form?.entry?.title?: "字体练习"),h=1600,
        text=if(single)"" else ch.repeat(cells*cells),font=font,size=step/1.1f,leading=1.1f,tracking=1.1f,grid=grid,
        image=if(single)form!!.uri+"|"+cells+"|"+(if(red)1 else 0) else "",cinnabar=red,opacity=.33f,photoAlpha=.46f)
    val prior=prefs.getLong("latest.$ch",0)
    create(p,curated=true);split=splitView
    prefs.edit().putString("queue.$id",prefs.getString("charQueue",null)?.takeIf{it.startsWith(ch)}).putString("char.$id",ch).putLong("latest.$ch",id).putLong("compare.$id",prior).apply()
    activeChar=ch
}
fun Studio.writeBack(){
    val spec=page.image.split('|')
    if(spec.size<8 || spec[6]!="1")return
    val letter=work
    val src=spec[1]
    val key=prefs.getLong("target.$src",0)
    task="正在展卷";panel=""
    host.lifecycleScope.launch{
        try{
            val item=withContext(Dispatchers.IO){shelf.search("","书迹","全书体",100).find{it.file==src}}?:return@launch
            val old=if(key!=0L)withContext(Dispatchers.IO){store.existingWork(key)}else null
            val target=old?:Work(System.currentTimeMillis(),item.imagePage().copy(name=item.title+" · 集临"),emptyList())
            val scale=min(target.page.w.toFloat()/item.width,target.page.h.toFloat()/item.height)
            val w=spec[4].toFloat();val h=spec[5].toFloat()
            val x=(spec[2].toFloat()+w/2-item.width/2f)*scale+target.page.w/2f
            val y=(spec[3].toFloat()+h/2-item.height/2f)*scale+target.page.h/2f
            val factor=max(w,h)*scale/1360f
            val converted=letter.lines.visibleInk().filter{it.layer>=0}.mapIndexed{i,l->
                l.copy(layer=0,id=System.nanoTime()+i,cfg=l.cfg.copy(size=l.cfg.size*factor),
                    path=ArrayList(l.path.map{it.copy(x=x+(it.x-800)*factor,y=y+(it.y-800)*factor)}))
            }
            if(converted.none{!it.erase}){message("请先临写");return@launch}
            if(letter.page.layers.enabled || letter.page.scale!=1f || letter.page.ox!=0f || letter.page.oy!=0f || target.page.image!=src || target.page.scale!=1f || target.page.ox!=0f || target.page.oy!=0f || !target.page.layers.canWrite()){
                message("请使用单墨层并将底图归位后再写回");return@launch
            }
            load(target)
            history.change(target.lines+converted);changed()
            prefs.edit().putLong("target.$src",id).apply()
            val z=(min(target.page.w,target.page.h)/(max(w,h)*scale*3)).coerceIn(1f,16f)
            stage.layout?.let{area->
                val zoom=Camera(factor=z);val r=zoom.scale(page,area.sheet)
                stage.cam=zoom.copy(dx=(page.w*.5f-x)*r,dy=(page.h*.5f-y)*r);stage.refocus()
            }
            message("已写回集临卷，可撤销")
        }finally{task=""}
    }
}

