@file:OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class, androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
package studio.mojing.ink

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.unit.*
import kotlin.math.*

import android.graphics.Canvas as PageCanvas
import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas

const val SIGN_RIGHT=64
const val SIGN_SMALL=128
const val SIGN_OUTLINE=256
const val SIGN_NEW=512
private const val SCRIPT=7 shl 10
private const val ROUND=8192
private const val DOUBLE=16384
internal const val SIGN_DOWN=1 shl 24
internal const val SIGN_ACROSS=2 shl 24
internal const val SIGN_BACK=3 shl 24
internal const val SIGN_FLOW=3 shl 24
const val SIGN_MASK=960 or SCRIPT or ROUND or DOUBLE or SIGN_FLOW

internal fun String.forInscription(flags:Int):String{
    if(flags and SIGN_FLOW!=SIGN_BACK)return this
    return buildString{for(ch in this@forInscription.codePoints().toArray().reversedArray())appendCodePoint(ch)}
}

@Composable internal fun SignatureFlow(flags:Int,defaultFlow:Int,set:(Int)->Unit){
    val current=(flags and SIGN_FLOW).takeIf{it!=0}?:defaultFlow
    FlowRow{
        for((mask,title) in listOf(SIGN_DOWN to "竖书",SIGN_ACROSS to "横书向右",SIGN_BACK to "横书向左")){
            Action(title,current==mask){set((flags and SIGN_FLOW.inv()) or mask)}
        }
    }
}
private val scripts=listOf("正楷" to "MaShanZheng-Regular.ttf","行书" to "ZhiMangXing-Regular.ttf",
    "小楷" to WENKAI,"草书" to "LiuJianMaoCao-Regular.ttf")
// Existing pages store a three-bit script id. Keep old seals and signature slots readable.
private val scriptIds=listOf(0,1,2,4)
private fun scriptIndex(id:Int)=when(id){3->1;5->2;else->scriptIds.indexOf(id).coerceAtLeast(0)}
fun signatureFace(flags:Int)=scripts[scriptIndex((flags and SCRIPT) shr 10)].second
fun drawImprint(canvas:PageCanvas,face:Typeface,word:String,outline:Boolean,flags:Int=0){
    if(word.isEmpty())return
    val ink=0xffa52b20.toInt()
    val p=Paint(Paint.ANTI_ALIAS_FLAG).apply{
        typeface=face;color=ink;textAlign=Paint.Align.CENTER;strokeWidth=6f
        if(outline)style=Paint.Style.STROKE
    }
    val round=flags and ROUND!=0
    val double=flags and DOUBLE!=0
    val radius=if(round)58f else 6f
    // A fixed grain pattern keeps the print identical in preview and export.
    p.shader=android.graphics.LinearGradient(9f,4f,112f,121f,
        intArrayOf(0xffb83625.toInt(),0xff9c241b.toInt(),0xffb53120.toInt()),null,android.graphics.Shader.TileMode.CLAMP)
    canvas.drawRoundRect(3f,3f,119f,119f,radius,radius,p)
    p.shader=null
    if(!outline){
        val rng=java.util.Random(119L)
        p.color=0x56ffe5bc
        repeat(360){
            val x=5f+112f*rng.nextFloat();val y=5f+112f*rng.nextFloat()
            if(!round || hypot(x-61f,y-61f)<55f)canvas.drawCircle(x,y,.18f+rng.nextFloat()*.62f,p)
        }
    }
    if(double){
        p.style=Paint.Style.STROKE;p.strokeWidth=2.5f
        p.color=if(outline)ink else 0xfff9e6bd.toInt()
        canvas.drawRoundRect(11f,11f,111f,111f,if(round)50f else 4f,if(round)50f else 4f,p)
    }
    p.style=Paint.Style.FILL
    p.color=if(outline)ink else 0xfff9e6bd.toInt()
    val letters=word.codePoints().limit(4).toArray()
    p.textSize=when(letters.size){1->93f;2->55f;else->51f}
    if(round || double){
        canvas.save()
        val k=if(round).76f else .86f
        canvas.scale(k,k,61f,61f)
    }
    letters.forEachIndexed{i,ch->
        val x=if(letters.size<3)61f else if(i<=1)87f else 35f
        val y=if(letters.size==1 || letters.size==3 && i==2)61f else if(i%2==0)35f else 87f
        canvas.drawText(String(Character.toChars(ch)),x,y-(p.ascent()+p.descent())/2,p)
    }
    if(round || double)canvas.restore()
}
fun writeSignature(c:PageCanvas,p:Page,face:Typeface){
    val fan=p.effect and 16!=0
    val small=p.effect and SIGN_SMALL!=0
    val chars=p.signature.codePoints().limit(20).toArray()
    val count=if(!fan && (p.effect and SIGN_FLOW==SIGN_ACROSS || p.effect and SIGN_FLOW==SIGN_BACK))0 else chars.size
    val scale=minOf(if(small).71f else 1f,(p.h*.89f)/(218f+count*66f),p.w/350f)
    val right=p.effect and SIGN_RIGHT!=0 && !fan
    val x=if(right)p.w-116f*scale else 116f*scale
    c.save()
    if(fan){c.translate(437f,-470f);c.rotate(-24f,112f,1300f)}
    c.translate(x,p.h-75f*scale);c.scale(scale,scale)
    val paint=Paint(Paint.ANTI_ALIAS_FLAG).apply{typeface=face;textSize=58f;color=0xff221b15.toInt();textAlign=Paint.Align.CENTER}
    val flow=p.effect and SIGN_FLOW
    if(!fan && (flow==SIGN_ACROSS || flow==SIGN_BACK)){
        val text=p.signature.forInscription(flow)
        val gap=if(p.seal.isEmpty())-61f else 96f
        paint.textAlign=if(right)Paint.Align.RIGHT else Paint.Align.LEFT
        paint.textSize*=min(1f,(p.w/scale-171f-gap)/max(1f,paint.measureText(text)))
        c.drawText(text,if(right)-gap else gap,-61f-(paint.ascent()+paint.descent())*.5f,paint)
    }else chars.reversedArray().forEachIndexed{i,ch->
        c.drawText(String(Character.toChars(ch)),0f,-166f-i*66f,paint)
    }
    c.translate(-61f,-122f)
    drawImprint(c,face,p.seal,p.effect and SIGN_OUTLINE!=0,p.effect)
    c.restore()
}
@Composable fun Inscription(d:Studio){
    val page=d.page
    var name by androidx.compose.runtime.saveable.rememberSaveable{mutableStateOf(page.signature)}
    var seal by androidx.compose.runtime.saveable.rememberSaveable{mutableStateOf(page.seal)}
    var flags by androidx.compose.runtime.saveable.rememberSaveable{mutableIntStateOf(page.effect or SIGN_NEW)}
    fun use(mask:Int,enabled:Boolean){flags=if(enabled)flags or mask else flags and mask.inv()}
    fun draft()=page.copy(signature=name.practiceText(),seal=seal.practiceText(),effect=flags)
    val fan=page.effect and 16!=0
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal=10.dp,vertical=6.dp),verticalArrangement=Arrangement.spacedBy(7.dp)){
        Box(Modifier.fillMaxWidth().height(164.dp).background(paperColors[3])){
            Asset("pulp",m=Modifier.matchParentSize().alpha(.17f))
            Plate(d,"study:1",Modifier.align(Alignment.CenterEnd).fillMaxHeight().fillMaxWidth(.35f))
            if(name.isNotBlank() && !fan)Canvas(Modifier.align(Alignment.CenterStart).fillMaxWidth(.64f).fillMaxHeight()){
                val h=860
                val w=(h*size.width/size.height).toInt().coerceAtLeast(1)
                val c=drawContext.canvas.nativeCanvas
                c.save();c.scale(size.width/w,size.height/h)
                writeSignature(c,draft().copy(w=w,h=h),d.art.font(signatureFace(flags)))
                c.restore()
            }else Row(Modifier.align(Alignment.CenterStart).fillMaxWidth(.7f).padding(16.dp),verticalAlignment=Alignment.CenterVertically){
                Canvas(Modifier.size(66.dp)){
                    drawIntoCanvas{
                        val c=it.nativeCanvas
                        c.save();c.scale(size.width/122f,size.height/122f)
                        drawImprint(c,d.art.font(signatureFace(flags)),seal.ifBlank{"印"},flags and SIGN_OUTLINE!=0,flags)
                        c.restore()
                    }
                }
                Column(Modifier.padding(start=17.dp)){
                    Label(name.firstCells(4).ifBlank{"落款"}.forInscription(if(fan)0 else flags),26,soot,face=d.art.font(signatureFace(flags)))
                    Label(if(seal.isBlank())"印章预览" else if(flags and SIGN_OUTLINE!=0)"朱文印" else "白文印",14,stone)
                }
            }
        }
        androidx.compose.foundation.lazy.LazyRow(horizontalArrangement=Arrangement.spacedBy(5.dp)){
            items(scripts.size){i->
                val on=scriptIndex((flags and SCRIPT) shr 10)==i
                Column(Modifier.width(97.dp).background(if(on)paperColors[0] else linen)
                    .border(1.5.dp,if(on)scarlet else Color.Transparent)
                    .inkTap{flags=(flags and SCRIPT.inv()) or (scriptIds[i] shl 10)}.padding(vertical=9.dp),horizontalAlignment=Alignment.CenterHorizontally){
                    Label(name.practiceText().ifBlank{"墨客"}.firstCells(2),29,soot,face=d.art.font(scripts[i].second))
                    Label(scripts[i].first,13,if(on)scarlet else stone)
                }
            }
        }
        SheetSection{
            StampShelf(d,Imprint(name,seal,flags)){name=it.name;seal=it.seal;flags=(flags and SIGN_MASK.inv()) or it.flags}
            Field(name,"署名 · 可留空"){name=it.firstCells(20)}
            Field(seal,"印文 · 一至四字"){seal=it.firstCells(4)}
            if(!fan)SignatureFlow(flags,SIGN_DOWN){flags=it}
            FoldSection("印章样式与位置"){
            FlowRow{
                Action("白文",flags and SIGN_OUTLINE==0){use(SIGN_OUTLINE,false)}
                Action("朱文",flags and SIGN_OUTLINE!=0){use(SIGN_OUTLINE,true)}
            }
            FlowRow{
                listOf("方印","圆印","双边方印","双边圆印").forEachIndexed{i,title->
                    Action(title,flags and (ROUND or DOUBLE)==listOf(0,ROUND,DOUBLE,ROUND or DOUBLE)[i]){
                        use(ROUND,i==1 || i==3);use(DOUBLE,i>=2)
                    }
                }
            }
            Rule("纸上位置")
            FlowRow{
                if(fan)Label("扇面随弧线落款",14,stone) else{
                    Action("左下",flags and SIGN_RIGHT==0){use(SIGN_RIGHT,false)}
                    Action("右下",flags and SIGN_RIGHT!=0){use(SIGN_RIGHT,true)}
                }
                Action("适中",flags and SIGN_SMALL==0){use(SIGN_SMALL,false)}
                Action("小款",flags and SIGN_SMALL!=0){use(SIGN_SMALL,true)}
            }
            }
            Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
                if(page.signature.isNotEmpty() || page.seal.isNotEmpty())Action("移除本页款印"){d.edit(page.copy(signature="",seal="",effect=page.effect and SIGN_MASK.inv()));d.writeNow()}
                Spacer(Modifier.weight(1f))
                Seal("落款"){
                    val p=draft()
                    if(p.signature.isNotEmpty() || p.seal.isNotEmpty()){
                        d.prefs.edit().putString("signedName",p.signature).putString("signedSeal",p.seal).putInt("signedFlags",flags).apply()
                        d.signatures.keep(Imprint(p.signature,p.seal,flags))
                        d.edit(p);d.cue(5);d.writeNow()
                    }else d.message("先填写署名或印文")
                }
            }
        }
    }
}

@Composable internal fun MountDetails(flags:Int,update:(Int)->Unit){
    FoldSection("书体与印式"){
        FlowRow{
            for((i,script) in scripts.withIndex())Action(script.first,scriptIndex((flags and SCRIPT) shr 10)==i){
                update((flags and SCRIPT.inv()) or (scriptIds[i] shl 10))
            }
        }
        FlowRow{
            listOf("方印","圆印","双边方印","双边圆印").forEachIndexed{i,label->
                val form=listOf(0,ROUND,DOUBLE,ROUND or DOUBLE)[i]
                Action(label,flags and (ROUND or DOUBLE)==form){update((flags and (ROUND or DOUBLE).inv()) or form)}
            }
            Action("小款",flags and SIGN_SMALL!=0){update(flags xor SIGN_SMALL)}
        }
    }
}
