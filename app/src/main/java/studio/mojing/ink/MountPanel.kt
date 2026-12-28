@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
package studio.mojing.ink

import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas as SurfaceCanvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.unit.*
import kotlinx.coroutines.*
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.draw.alpha
import kotlin.math.*

data class MountStyle(val kind:Int,val name:String,val seal:String,val flags:Int){
    fun source(w:Work)=w.copy(page=w.page.clean().copy(signature="",seal=""))
}
internal val mounts=listOf("暖宣","朱丝笺","青绫","沿用原纸","生宣","半熟宣","熟宣","洒金素宣","云母笺","豆青笺","仿古洒金")
private val stockIds=listOf(-1,-1,-1,-1,1,3,4,10,9,7,11)
internal fun MountStyle.stockId(w:Work)=if(kind==3)w.page.paper else stockIds[kind]
internal fun MountStyle.paper(d:Studio,w:Work,side:Int,cancel:()->Boolean):Bitmap?{
    if(kind<3)return null
    // Paint an uninterrupted sheet. No character layer, fan mask, desk or backing mat.
    val p=Page(w=w.page.w,h=w.page.h,paper=stockId(w))
    return renderPixels(d,Work(w.id,p,emptyList()),side,1,true,cancel=cancel)
}
private val silk=intArrayOf(0xffaa8755.toInt(),0xff772e20.toInt(),0xff32564e.toInt(),0xff524437.toInt())
private val ivory=intArrayOf(0xfff6ebd0.toInt(),0xfffbf2e0.toInt(),0xffeaf0e3.toInt(),0xffefe7d6.toInt())

// Inspect only the transparent final ink, including partial erasures.
internal fun Bitmap.hasMark(area:RectF):Boolean{
    val l=floor(area.left).toInt().coerceIn(0,width)
    val r=ceil(area.right).toInt().coerceIn(l,width)
    val t=floor(area.top).toInt().coerceIn(0,height)
    val b=ceil(area.bottom).toInt().coerceIn(t,height)
    if(l==r || t==b)return false
    val row=IntArray(r-l)
    for(y in t until b){
        getPixels(row,0,row.size,l,y,row.size,1)
        if(row.any{it ushr 24>3})return true
    }
    return false
}
fun MountStyle.paint(c:SurfaceCanvas,art:ArtAssets,ink:Bitmap?,width:Float,height:Float,paper:Bitmap?=null,stockId:Int=1,prefilled:Boolean=false){
    val side=min(width,height)
    val rim=side*.022f
    val rule=side*.042f
    val pen=Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    c.save()
    c.clipRect(0f,0f,width,height)
    if(kind>=3){
        if(paper!=null)c.drawBitmap(paper,null,RectF(0f,0f,width,height),pen)
        else if(!prefilled)c.drawColor(paperColors[stockId].toArgb())
    }else{
    c.drawColor(silk[kind])
    pen.color=ivory[kind]
    c.drawRect(rim,rim,width-rim,height-rim,pen)
    pen.shader=BitmapShader(art.decoration("pulp").asAndroidBitmap(),Shader.TileMode.REPEAT,Shader.TileMode.REPEAT)
    pen.alpha=39
    c.drawRect(0f,0f,width,height,pen)
    pen.shader=null
    pen.style=Paint.Style.STROKE;pen.color=silk[kind]
    pen.strokeWidth=side*.0018f
    c.drawRect(rule,rule,width-rule,height-rule,pen)
    pen.strokeWidth=side*.00085f
    val inset=rule+side*.0055f
    c.drawRect(inset,inset,width-inset,height-inset,pen)
    }
    val signed=seal.isNotBlank() || name.isNotBlank()
    val margin=side*.066f
    val down=flags and SIGN_FLOW==SIGN_DOWN && name.isNotBlank()
    var right=flags and SIGN_RIGHT!=0
    val insetInk=if(kind<3)margin else 0f
    val box=RectF(insetInk,insetInk,width-insetInk,height-insetInk)
    val stamp=if(flags and SIGN_SMALL!=0)side*.056f else side*.076f
    val gap=if(seal.isBlank())0f else stamp*1.26f
    val edge=if(kind<3)margin else side*.035f
    var rise=0f
    if(signed && ink!=null){
        val size=Paint(Paint.ANTI_ALIAS_FLAG).apply{typeface=art.font(signatureFace(flags));textSize=stamp*.57f}
        val span=if(name.isBlank())stamp else gap+if(down)name.codePointCount(0,name.length)*stamp*.69f else size.measureText(name.forInscription(flags))
        val sw=if(down)stamp else min(width-2*edge,max(stamp,span))
        val sh=if(!down)stamp else min(height-2*edge,max(stamp,span))
        val z=min(box.width()/ink.width,box.height()/ink.height)*(if(kind<3).99f else 1f)
        val ox=(width-ink.width*z)*.5f
        val oy=(height-ink.height*z)*.5f
        fun vacant(r:Boolean,up:Float):Boolean{
            val x=if(r)width-edge-sw else edge
            val y=height-edge-sh-up
            if(y<edge-.01f)return false
            val pad=side*.012f
            return !ink.hasMark(RectF((x-pad-ox)/z,(y-pad-oy)/z,(x+sw+pad-ox)/z,(y+sh+pad-oy)/z))
        }
        var placed=false
        search@for(r in listOf(right,!right))for(step in 0..5){
            val up=stamp*.4f*step
            if(vacant(r,up)){right=r;rise=up;placed=true;break@search}
        }
        if(!placed){
            val space=stamp+edge+side*.012f-insetInk
            when{
                !down->box.bottom-=space
                right->box.right-=space
                else->box.left+=space
            }
        }
    }
    if(kind==1){
        pen.alpha=64
        val count=(box.width()/(side*.108f)).roundToInt().coerceIn(3,48)
        for(i in 0..count){
            val x=box.left+box.width()*i/count
            c.drawLine(x,box.top,x,box.bottom,pen)
        }
        c.drawLine(box.left,box.top,box.right,box.top,pen)
        c.drawLine(box.left,box.bottom,box.right,box.bottom,pen)
    }
    if(ink!=null){
        val z=min(box.width()/ink.width,box.height()/ink.height)*(if(kind<3).99f else 1f)
        val dx=ink.width*z*.5f;val dy=ink.height*z*.5f
        c.drawBitmap(ink,null,RectF(box.centerX()-dx,box.centerY()-dy,box.centerX()+dx,box.centerY()+dy),Paint(Paint.FILTER_BITMAP_FLAG))
    }
    if(signed){
        c.save()
        c.translate(0f,-rise)
        val x=if(right)width-edge-stamp else edge
        val y=height-edge-stamp
        val face=art.font(signatureFace(flags))
        if(seal.isNotBlank()){
            c.save();c.translate(x,y);c.scale(stamp/122f,stamp/122f)
            drawImprint(c,face,seal,flags and SIGN_OUTLINE!=0,flags)
            c.restore()
        }
        if(name.isNotBlank()){
            val gap=if(seal.isBlank())0f else stamp*1.26f
            pen.style=Paint.Style.FILL;pen.color=if(kind>=3 && stockId in listOf(2,12,14))0xffffefc8.toInt() else 0xff413629.toInt();pen.typeface=face
            pen.textAlign=if(right)Paint.Align.RIGHT else Paint.Align.LEFT
            pen.textSize=stamp*.57f
            if(down){
                pen.textAlign=Paint.Align.CENTER
                val chars=name.codePoints().toArray()
                val pitch=min(stamp*.69f,(height-2*edge-gap)/max(1,chars.size))
                pen.textSize=min(pen.textSize,pitch*.9f)
                for((i,ch) in chars.withIndex()){
                    val center=height-edge-gap-(chars.size-i-.5f)*pitch
                    c.drawText(String(Character.toChars(ch)),x+stamp*.5f,center-(pen.ascent()+pen.descent())*.5f,pen)
                }
            }else{
                val text=name.forInscription(flags)
                pen.textSize*=min(1f,(width-2*edge-gap)/max(1f,pen.measureText(text)))
                c.drawText(text,if(right)width-edge-gap else edge+gap,y+stamp*.5f-(pen.ascent()+pen.descent())*.5f,pen)
            }
        }
        c.restore()
    }
    c.restore()
}

@Composable fun MountPanel(d:Studio,albumWork:Work?=null){
    val w=albumWork?:remember(d.id){d.work}
    val fromAlbum=albumWork!=null
    val saved=remember(w.id){if(fromAlbum)d.mountFor(w.id) else null}
    val prefs=d.prefs
    val recent=d.signatures.entries.firstOrNull()
    val own=w.page.signature.isNotBlank() || w.page.seal.isNotBlank()
    var kind by androidx.compose.runtime.saveable.rememberSaveable(w.id){mutableIntStateOf(saved?.kind?:if(fromAlbum)3 else prefs.getInt("mountKind",3).coerceIn(0,mounts.lastIndex))}
    var name by androidx.compose.runtime.saveable.rememberSaveable(w.id){mutableStateOf(saved?.name?:if(own)w.page.signature else recent?.name.orEmpty())}
    var seal by androidx.compose.runtime.saveable.rememberSaveable(w.id){mutableStateOf(saved?.seal?:if(own)w.page.seal else recent?.seal.orEmpty())}
    var flags by androidx.compose.runtime.saveable.rememberSaveable(w.id){mutableIntStateOf(saved?.flags?:if(own)w.page.effect or SIGN_NEW else recent?.flags?:SIGN_NEW)}
    val style=MountStyle(kind,name.practiceText().firstCells(20),seal.practiceText().firstCells(4),flags)
    val written=w.lines.hasWriting()
    var failed by remember{mutableStateOf(false)}
    var preview by remember(w.id){mutableStateOf<Bitmap?>(null)}
    val paperId=style.stockId(w)
    var paper by remember(w.id,paperId){mutableStateOf<Bitmap?>(null)}
    LaunchedEffect(w.id,paperId){
        if(paperId>=0)paper=withContext(Dispatchers.IO){runCatching{style.paper(d,w,810){false}}.getOrNull()}
    }
    LaunchedEffect(w.id){
        preview=null;failed=false
        if(written){
            val ink=withContext(Dispatchers.IO){
                val source=style.source(w)
                runCatching{renderPixels(d,source,810,3,requireContent=true){false}}.getOrNull()
                    ?:runCatching{quickPage(d,source,true,true)}.getOrNull()
            }
            preview=ink
            failed=ink==null
        }
    }
    fun keep(){
        if(fromAlbum){d.saveMount(w.id,style);return}
        d.signatures.keep(Imprint(style.name,style.seal,flags))
        prefs.edit().putInt("mountKind",kind).putString("mountName",style.name)
            .putString("mountSeal",style.seal).putInt("mountFlags",flags).apply()
    }
    fun release(send:SendTo?){
        if(d.task.isNotEmpty())return
        keep()
        d.host.export.save(3,side=3072,mount=style,albumWork=albumWork,send=send)
    }
    Column(Modifier.fillMaxSize()){
    Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal=12.dp,vertical=6.dp),
        verticalArrangement=Arrangement.spacedBy(9.dp)){
        Box(Modifier.fillMaxWidth().heightIn(min=178.dp,max=390.dp).height(315.dp),contentAlignment=Alignment.Center){
            Canvas(Modifier.fillMaxSize()){
                val z=min(size.width/w.page.w,size.height/w.page.h)
                val x=z*w.page.w;val y=z*w.page.h
                drawIntoCanvas{v->
                    val c=v.nativeCanvas
                    c.save();c.translate((size.width-x)/2,(size.height-y)/2)
                    style.paint(c,d.art,preview,x,y,paper,paperId)
                    c.restore()
                }
            }
            if(preview==null)Label(when{!written->"写好后，来这里装裱";failed->"预览暂不可用";else->"正在铺纸"},15,stone)
        }
        SheetSection{
            Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
                Label("纸笺",19,soot,Modifier.weight(1f),d.art.kai)
                Label(if(kind==3)"原作 · "+papers[paperId] else mounts[kind],14,scarlet)
            }
            androidx.compose.foundation.lazy.LazyRow(horizontalArrangement=Arrangement.spacedBy(6.dp),
                contentPadding=PaddingValues(vertical=8.dp)){
                val order=(3..mounts.lastIndex).toList()+listOf(0,1,2)
                items(order.size){j->
                    val i=order[j]
                    val id=style.copy(kind=i).stockId(w)
                    val shade=if(id>=0)paperColors[id] else Color(ivory[i])
                    Box(Modifier.width(86.dp).height(57.dp).background(shade).border(if(i==kind)2.dp else .65.dp,
                        if(i==kind)scarlet else stone.copy(.45f)).inkTap{kind=i},contentAlignment=Alignment.Center){
                        Asset("pulp",m=Modifier.matchParentSize().alpha(.13f))
                        if(i<3)Box(Modifier.matchParentSize().padding(5.dp).border(.7.dp,Color(silk[i])))
                        if(id in listOf(2,10,11,14))Canvas(Modifier.matchParentSize()){
                            val r=java.util.Random(41)
                            repeat(17){drawCircle(gold,1.1.dp.toPx(),androidx.compose.ui.geometry.Offset(size.width*r.nextFloat(),size.height*r.nextFloat()))}
                        }
                        Label(mounts[i],16,if(id in listOf(2,12,14))linen else soot,face=d.art.kai)
                    }
                }
            }
            StampShelf(d,Imprint(name,seal,flags)){name=it.name;seal=it.seal;flags=it.flags}
            Field(name,"署名 · 可留空"){name=it.firstCells(20)}
            Field(seal,"印文 · 输入姓名或斋号，最多四字"){seal=it.firstCells(4)}
            SignatureFlow(flags,SIGN_ACROSS){flags=it}
            FlowRow{
                val right=flags and SIGN_RIGHT!=0
                Action("左下",!right){flags=flags and SIGN_RIGHT.inv()}
                Action("右下",right){flags=flags or SIGN_RIGHT}
                Action(if(flags and SIGN_OUTLINE==0)"白文印" else "朱文印",true){flags=flags xor SIGN_OUTLINE}
            }
            MountDetails(flags){flags=it}
            Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
                Action(if(fromAlbum)"保存款印" else "记住款印"){keep();d.cue(5);d.message(if(fromAlbum)"已为这件作品保存款印" else "已记住纸笺与款印")}
                Spacer(Modifier.weight(1f))
                Seal(if(written)"保存成品" else "去书写"){
                    if(written)release(null) else d.writeNow()
                }
            }
        }
    }
    if(fromAlbum)Row(Modifier.fillMaxWidth().background(night).padding(horizontal=16.dp,vertical=8.dp),
        verticalAlignment=Alignment.CenterVertically){
        if(d.task.isNotEmpty()){
            Label(d.task,15,gold,Modifier.weight(1f))
            BarKey("取消"){d.host.export.cancel=true}
        }else{
            Label("分享图片",17,linen,Modifier.weight(1f).inkTap{release(SendTo.SYSTEM)}.padding(10.dp),d.art.kai)
            Seal("发到微信"){release(SendTo.WECHAT)}
        }
    }
    }
}
