package studio.mojing.ink

import android.content.SharedPreferences
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.unit.dp
import org.json.JSONArray
import org.json.JSONObject

internal data class Imprint(val name:String,val seal:String,val flags:Int){
    val blank get()=name.isBlank() && seal.isBlank()
    fun normalized()=Imprint(name.practiceText().firstCells(20),seal.practiceText().firstCells(4),(flags and SIGN_MASK) or SIGN_NEW)
}
internal class SignatureBook(private val prefs:SharedPreferences){
    private fun read():List<Imprint>{
        val saved=prefs.getString("signatures.v1",null)
        if(saved!=null)return runCatching{
            val a=JSONArray(saved)
            List(a.length()){i->val r=a.getJSONObject(i)
                Imprint(r.getString("n"),r.getString("s"),r.getInt("f")).normalized()}
        }.getOrDefault(emptyList())
        val old=mutableListOf<Imprint>()
        fun add(n:String,s:String,f:String){
            old.add(Imprint(prefs.getString(n,"").orEmpty(),prefs.getString(s,"").orEmpty(),prefs.getInt(f,SIGN_NEW)).normalized())
        }
        add("signedName","signedSeal","signedFlags")
        add("mountName","mountSeal","mountFlags")
        prefs.all.keys.filter{it.startsWith("mount.")}.sortedDescending().forEach{key->
            runCatching{
                val r=JSONObject(prefs.getString(key,null)!!)
                val n=r.getString("name");val s=r.getString("seal")
                if(n.isNotEmpty() || s!="墨")old.add(Imprint(n,s,r.getInt("flags")).normalized())
            }
        }
        return old.filterNot{it.blank}.distinct()
    }
    var entries by mutableStateOf(read())
        private set
    private fun update(items:List<Imprint>){
        val data=JSONArray()
        for(i in items)data.put(JSONObject().put("n",i.name).put("s",i.seal).put("f",i.flags))
        prefs.edit().putString("signatures.v1",data.toString()).apply()
        entries=items
    }
    fun keep(value:Imprint){
        val stamp=value.normalized()
        if(!stamp.blank)update(listOf(stamp)+(entries-stamp))
    }
    fun forget(value:Imprint){update(entries-value)}
}

@Composable internal fun StampShelf(d:Studio,current:Imprint,apply:(Imprint)->Unit){
    val book=d.signatures
    var managing by remember{mutableStateOf(false)}
    val active=current.normalized()
    if(active.blank && book.entries.isEmpty())return
    Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
        Label("我的款印",17,soot,Modifier.weight(1f),d.art.kai)
        if(book.entries.isNotEmpty())Action(if(managing)"完成" else "管理"){managing=!managing}
        if(!managing && !active.blank)Action("新款"){apply(Imprint("","",SIGN_NEW))}
        if(!active.blank && !managing && active !in book.entries)Action("存入"){book.keep(active);d.cue(5)}
    }
    if(book.entries.isNotEmpty()){
        if(managing)Label("轻点移出款印库，已落款的作品不变",13,stone)
        LazyRow(horizontalArrangement=Arrangement.spacedBy(6.dp),modifier=Modifier.padding(bottom=8.dp)){
            items(book.entries.size){i->
                val v=book.entries[i]
                Row(Modifier.height(58.dp).background(paperColors[4]).border(1.dp,if(active==v || managing)scarlet else tea.copy(.42f))
                    .inkTap{if(managing){book.forget(v);if(book.entries.isEmpty())managing=false}else{apply(v);d.cue(5)}}
                    .padding(horizontal=11.dp),verticalAlignment=Alignment.CenterVertically){
                    val face=d.art.font(signatureFace(v.flags))
                    if(v.seal.isNotEmpty())Canvas(Modifier.size(34.dp)){
                        val c=drawContext.canvas.nativeCanvas
                        c.save();c.scale(size.width/122f,size.width/122f)
                        drawImprint(c,face,v.seal,v.flags and SIGN_OUTLINE!=0,v.flags,d.art)
                        c.restore()
                    }
                    Label(if(managing)"移出" else v.name.ifBlank{v.seal}.firstCells(6),16,if(managing)scarlet else soot,
                        Modifier.padding(start=7.dp),face)
                }
            }
        }
    }
}
