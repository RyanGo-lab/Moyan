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
internal const val SCRIPT=7 shl 10
internal const val ROUND=8192
internal const val DOUBLE=16384
internal const val SIGN_DOWN=1 shl 24
internal const val SIGN_ACROSS=2 shl 24
internal const val SIGN_BACK=3 shl 24
internal const val SIGN_FLOW=3 shl 24
internal const val CUT=1 shl 26
internal const val FORMS=ROUND or DOUBLE or CUT
internal const val CARVING=3 shl 27
const val SIGN_MASK=960 or SCRIPT or FORMS or SIGN_FLOW or CARVING

internal fun String.forInscription(flags:Int):String{
    if(flags and SIGN_FLOW!=SIGN_BACK)return this
    return buildString{for(ch in this@forInscription.codePoints().toArray().reversedArray())appendCodePoint(ch)}
}

internal val scripts=listOf("正楷" to "MaShanZheng-Regular.ttf","行书" to "ZhiMangXing-Regular.ttf",
    "小楷" to WENKAI,"草书" to "LiuJianMaoCao-Regular.ttf")
// Existing pages store a three-bit script id. Keep old seals and signature slots readable.
internal val scriptIds=listOf(0,1,2,4)
internal fun scriptIndex(id:Int)=when(id){3->1;5->2;else->scriptIds.indexOf(id).coerceAtLeast(0)}
fun signatureFace(flags:Int)=scripts[scriptIndex((flags and SCRIPT) shr 10)].second
fun drawImprint(canvas:PageCanvas,face:Typeface,word:String,outline:Boolean,flags:Int=0,art:ArtAssets?=null){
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
    val cut=flags and CUT!=0
    val rim=if(cut)android.graphics.Path().apply{
        moveTo(24f,3f);lineTo(98f,3f);lineTo(119f,24f);lineTo(119f,98f)
        lineTo(98f,119f);lineTo(24f,119f);lineTo(3f,98f);lineTo(3f,24f);close()
    }else null
    if(rim!=null)canvas.drawPath(rim,p) else canvas.drawRoundRect(3f,3f,119f,119f,radius,radius,p)
    p.shader=null
    if(!outline){
        if(rim!=null){canvas.save();canvas.clipPath(rim)}
        val rng=java.util.Random(119L)
        p.color=0x56ffe5bc
        repeat(360){
            val x=5f+112f*rng.nextFloat();val y=5f+112f*rng.nextFloat()
            if(!round || hypot(x-61f,y-61f)<55f)canvas.drawCircle(x,y,.18f+rng.nextFloat()*.62f,p)
        }
        if(rim!=null)canvas.restore()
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
    if(round || double || cut){
        canvas.save()
        val k=if(round && flags and CARVING!=0).70f else if(round).76f else .86f
        canvas.scale(k,k,61f,61f)
    }
    letters.forEachIndexed{i,ch->
        val x=if(letters.size<3)61f else if(i<=1)87f else 35f
        val y=if(letters.size==1 || letters.size==3 && i==2)61f else if(i%2==0)35f else 87f
        val text=String(Character.toChars(ch))
        if(art==null || flags and CARVING==0 || !art.carve(canvas,text,flags,x,y,letters.size,p)){
            canvas.drawText(text,x,y-(p.ascent()+p.descent())/2,p)
        }
    }
    if(round || double || cut)canvas.restore()
}
fun writeSignature(c:PageCanvas,p:Page,face:Typeface,art:ArtAssets?=null,paintSeal:((PageCanvas)->Unit)?=null){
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
    if(paintSeal!=null)paintSeal(c) else drawImprint(c,face,p.seal,p.effect and SIGN_OUTLINE!=0,p.effect,art)
    c.restore()
}
@Composable fun Inscription(d:Studio){
    val page=d.page
    var name by androidx.compose.runtime.saveable.rememberSaveable{mutableStateOf(page.signature)}
    var seal by androidx.compose.runtime.saveable.rememberSaveable{mutableStateOf(page.seal)}
    var flags by androidx.compose.runtime.saveable.rememberSaveable{mutableIntStateOf(page.effect or SIGN_NEW)}
    fun draft()=page.copy(signature=name.practiceText(),seal=seal.practiceText(),effect=flags)
    val fan=page.effect and 16!=0
    // Freeze the underlying writing once. Switching a seal only redraws the lettering.
    val source=remember(d.id){
        d.work.takeIf{it.lines.hasWriting()}?.let{work->
            work.copy(page=page.clean().copy(signature="",seal=""),lines=work.lines.toList())
        }
    }
    val artwork by produceState<android.graphics.Bitmap?>(null,source){
        val w=source?:return@produceState
        value=kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO){
            runCatching{renderPixels(d,w,840,0,true){false}}.getOrNull()
                ?:runCatching{quickPage(d,w,true)}.getOrNull()
        }
    }
    StampStage(d,seal,flags){press,paintSeal->
        ImprintEditor(d,Imprint(name,seal,flags),fan=fan,update={
            name=it.name;seal=it.seal;flags=(flags and SIGN_MASK.inv()) or it.flags
        },preview={
            val image=artwork
            if(image!=null){
                Canvas(Modifier.fillMaxSize()){
                    val z=min(size.width/page.w,size.height/page.h)
                    val c=drawContext.canvas.nativeCanvas
                    c.save();c.translate((size.width-z*page.w)/2,(size.height-z*page.h)/2);c.scale(z,z)
                    c.drawBitmap(image,null,android.graphics.RectF(0f,0f,page.w.toFloat(),page.h.toFloat()),Paint(3))
                    writeSignature(c,draft(),d.art.font(signatureFace(flags)),d.art,paintSeal)
                    c.restore()
                }
            }else Box(Modifier.fillMaxSize().background(paperColors[3])){
                Asset("pulp",m=Modifier.matchParentSize().alpha(.19f))
                Box(Modifier.matchParentSize().padding(6.dp).border(.65.dp,Color(0x63897047)))
                Plate(d,"study:1",Modifier.align(if(flags and SIGN_RIGHT==0)Alignment.TopEnd else Alignment.TopStart)
                    .fillMaxHeight(.88f).fillMaxWidth(.52f).padding(11.dp).alpha(.64f))
                if(name.isBlank() && seal.isBlank()){
                    Label("落款",35,soot,Modifier.align(Alignment.CenterStart).padding(start=34.dp),d.art.xing)
                }else Canvas(Modifier.fillMaxSize().padding(14.dp)){
                    val c=drawContext.canvas.nativeCanvas
                    val chars=if((flags and SIGN_FLOW) in listOf(0,SIGN_DOWN))name.codePointCount(0,name.length) else 0
                    val scale=min(size.height/(234f+chars*66f),size.width/540f)
                    if(scale>0f){
                        c.save();c.scale(scale,scale)
                        writeSignature(c,draft().copy(w=(size.width/scale).toInt(),h=(size.height/scale).toInt(),
                            effect=if(fan)(flags and (16 or SIGN_FLOW or SIGN_RIGHT).inv()) or SIGN_DOWN else flags),
                            d.art.font(signatureFace(flags)),d.art,paintSeal)
                        c.restore()
                    }
                }
            }
        },actions={
            if(page.signature.isNotEmpty() || page.seal.isNotEmpty())FooterKey("移除款印"){
                d.edit(page.copy(signature="",seal="",effect=page.effect and SIGN_MASK.inv()));d.writeNow()
            }
            Spacer(Modifier.weight(1f))
            FooterKey("落款",true){
                val p=draft()
                if(p.signature.isNotEmpty() || p.seal.isNotEmpty()){
                    d.prefs.edit().putString("signedName",p.signature).putString("signedSeal",p.seal).putInt("signedFlags",flags).apply()
                    d.signatures.keep(Imprint(p.signature,p.seal,flags))
                    d.edit(p);press{d.writeNow()}
                }else d.message("先填写署名或印文")
            }
        })
    }
}
