package studio.mojing.ink

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.*

fun Studio.switchAdvanced(enabled:Boolean){
    if(advanced==enabled)return
    val retainMatch=matched!=null
    releaseMatch()
    keepBrush()
    val before=if(enabled)"basic" else "pro"
    val after=if(enabled)"pro" else "basic"
    val fallback=activePen.coerceAtMost(PRO_START-1)
    prefs.edit().putBoolean("advanced",enabled).putInt("$before.tool",activePen)
        .putInt("$before.finish",strokeFinish).putInt("$before.mode",mode).putInt("$before.color",pigment).apply()
    options.switchRack(enabled)
    advanced=enabled
    val tool=prefs.getInt("$after.tool",fallback).coerceIn(0,if(enabled)penShelf.lastIndex else PRO_START-1)
    if(tool<7)selectMode(prefs.getInt("$after.mode",mode),tool) else quick(tool)
    if(tool>=7){mode=if(prefs.getInt("$after.mode",mode)==1 && config.pen<4)1 else 0;keepBrush()}
    val newColor=prefs.getInt("$after.color",pigment)
    color(newColor);tint=newColor
    selectDye(prefs.getInt("$after.finish",legacyDye(tool)))
    if(retainMatch)fitCurrent()
}

fun Studio.storeFormula(slot:Int,title:String){
    val key="formula.$slot"
    prefs.edit().putString(key,title).putString("$key.params",setup.encode())
        .putInt("$key.tool",activePen).putInt("$key.mode",mode)
        .putInt("$key.swatch",strokeTone).putInt("$key.tone",pigment).putInt("$key.finish",inkFinish).apply()
}

fun Studio.useFormula(slot:Int){
    val key="formula.$slot"
    val raw=prefs.getString("$key.params",null)?:return
    val i=prefs.getInt("$key.tool",0)
    if(i !in penShelf.indices || !advanced)return
    val m=prefs.getInt("$key.mode",0)
    if(i<7)selectMode(m,i) else quick(i)
    setup=PenSetup.decode(raw,penShelf[i].base)
    mode=if(m==1 && config.pen<4)1 else 0

    val tone=prefs.getInt("$key.tone",palette[0])
    color(tone);tint=tone;water=config.water
    selectDye(prefs.getInt("$key.finish",0).validDye().takeIf{it!=0}?:legacyDye(i))
    prefs.edit().putInt("inkFinish",inkFinish).putInt("inkColor",tone).apply()
    keepBrush()
}

@Composable fun Recipes(d:Studio){
    var title by androidx.compose.runtime.saveable.rememberSaveable{mutableStateOf("")}
    var saving by androidx.compose.runtime.saveable.rememberSaveable{mutableStateOf(false)}
    var selected by androidx.compose.runtime.saveable.rememberSaveable{mutableIntStateOf(0)}
    Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
        Label("我的配方",19,soot,Modifier.weight(1f),d.art.kai)
        Action(if(saving)"取消" else "存当前笔墨"){saving=!saving}
    }
    if(saving){
        Field(title,"命名这支笔"){title=it.firstCells(10)}
        Row{
            repeat(4){i->
                Box(Modifier.weight(1f).padding(2.dp).background(if(i==selected)scarlet else paperColors[3])
                    .inkTap{selected=i}.padding(vertical=10.dp),contentAlignment=Alignment.Center){
                    Label(d.prefs.getString("formula.$i",null)?:"空位 ${i+1}",13,if(i==selected)linen else stone)
                }
            }
        }
        Row(verticalAlignment=Alignment.CenterVertically){
            Label(penShelf[d.activePen].label+" · "+d.materialName,14,stone,Modifier.weight(1f))
            Seal(if(d.prefs.contains("formula.$selected"))"覆盖此位" else "保存"){
                d.storeFormula(selected,title.trim().ifBlank{penShelf[d.activePen].label+" · "+d.materialName})
                saving=false;title=""
            }
        }
    }else{
        repeat(4){i->
            d.prefs.getString("formula.$i",null)?.let{name->
                Row(Modifier.fillMaxWidth().height(44.dp).inkTap{d.useFormula(i);d.writeNow()},verticalAlignment=Alignment.CenterVertically){
                    Box(Modifier.size(20.dp).background(Color(d.prefs.getInt("formula.$i.swatch",d.prefs.getInt("formula.$i.tone",palette[0])))))
                    Label(name,16,soot,Modifier.weight(1f))
                    Label("取用",14,scarlet)
                }
            }
        }
    }
}
