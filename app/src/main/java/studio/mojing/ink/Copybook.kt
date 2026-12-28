package studio.mojing.ink

import java.io.*
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.*
import kotlin.math.*

fun String.practiceText()=filterNot{it.isWhitespace() || it.isISOControl()}
// Respect equal-length lines or clauses, including their punctuation.
// For unpunctuated verse, favour complete five- or seven-character lines.
fun verseSpan(raw:String,count:Int):Int{
    if(count<=6)return count.coerceAtLeast(1)
    val first=raw.trimStart().take(48)
    val split=first.indexOfFirst{it in "，。！？；,!?;\n\r"}
    if(split>=0){
        val n=first.take(split+1).practiceText().glyphCount()
        if(n in 2..12)return n
    }
    return when{
        count%7==0->7
        count%5==0->5
        count%4==0->4
        count<=12->(count+1)/2
        else->6
    }
}
fun String.glyphCount()=codePointCount(0,length)
fun String.cell(i:Int):String{
    val at=offsetByCodePoints(0,i)
    return substring(at,offsetByCodePoints(at,1))
}
fun String.firstCells(n:Int):String{
    val at=if(length<=n)n.coerceAtMost(length) else offsetByCodePoints(0,min(n,take(n*2).glyphCount()))
    return substring(0,at)
}
fun String.dropCell(i:Int):String{
    val at=offsetByCodePoints(0,i)
    return removeRange(at,offsetByCodePoints(at,1))
}
fun Session.capacity():Int=cols*(if(cols==1)1 else ceil(cols*1.25).toInt())
private fun Studio.copyFile(seed:Long)=File(host.filesDir,"copy-$seed.bin")
// A fixed-size code point index lets page turns read only the requested range.
class CopySource(val file:File){
    fun write(text:String){
        val tmp=File(file.parentFile,file.name+".tmp")
        try{
            DataOutputStream(tmp.outputStream().buffered()).use{out->
                var i=0
                while(i<text.length){
                    val point=text.codePointAt(i)
                    out.writeInt(point);i+=Character.charCount(point)
                }
            }
            if(tmp.length()==0L || file.exists() || !tmp.renameTo(file))throw IOException("copy source unavailable")
        }finally{if(tmp.exists())tmp.delete()}
    }
    val count get()=(file.length()/4).toInt()
    fun section(offset:Long,length:Int):String{
        val n=count
        require(n>0)
        return RandomAccessFile(file,"r").use{src->
            src.seek(offset%n*4)
            buildString{
                repeat(length){
                    if(src.filePointer>=src.length())src.seek(0)
                    appendCodePoint(src.readInt())
                }
            }
        }
    }
    fun page(s:Session):Pair<Session,Page>{
        val total=count.toLong()*s.repeats
        val cap=s.capacity()
        val pages=((total+cap-1)/cap).toInt()
        val next=s.copy(index=s.index.coerceIn(0,pages-1),count=pages)
        val start=next.index.toLong()*cap
        val body=section(start,min(cap.toLong(),total-start).toInt())
        val label=section(0,min(8,count))
        val entry=Entry(s.key,"自选",label,"","","","","",0,0)
        val step=1536f/next.cols
        val lines=max(1,ceil(body.glyphCount().toFloat()/next.cols).toInt())
        val extent=(lines*step+64f).roundToInt()
        val page=next.page(entry,body)
        return next to (if(next.horizontal)page.copy(h=extent) else page.copy(w=extent,h=1600)).copy(opacity=next.trace)
    }
}
fun Studio.startCopy(value:String,font:String,grid:Int,red:Boolean,horizontal:Boolean,columns:Int,repeats:Int,trace:Float=.31f){
    if(task!="")return
    val clean=value.practiceText()
    if(clean.isEmpty()){message("请先输入文字");return}
    var seed=max(id+1,System.currentTimeMillis())
    while(copyFile(seed).exists())seed++
    val n=clean.glyphCount()
    val cols=if(columns==0)if(n<=6)n else 6 else columns
    val plan=Session(-seed,0,1,cols,false,horizontal,grid,red,font,repeats,-1,seed,trace.coerceIn(.05f,1f))
    rememberSource()
    task="正在展卷";panel=""
    host.lifecycleScope.launch{
        try{
            val (s,p)=withContext(Dispatchers.IO){
                CopySource(copyFile(seed)).run{write(clean);page(plan)}
            }
            create(p,curated=true);track(s)
            prefs.edit().putLong("lastCopy",seed).apply()
        }catch(_:IOException){message("自选练习保存失败，请检查可用空间")}
        finally{task=""}
    }
}
fun Studio.editCopy(s:Session){
    host.lifecycleScope.launch{
        val value=withContext(Dispatchers.IO){
            runCatching{CopySource(copyFile(s.seed)).run{section(0,count)}}.getOrNull()
        }
        if(value!=null){query=value;panel="寻字"}else message("没有找到原文字稿，已写页仍可在我的作品中打开")
    }
}
fun Studio.readCopy(s:Session)=CopySource(copyFile(s.seed)).page(s)
