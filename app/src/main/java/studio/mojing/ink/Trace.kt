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
import android.graphics.Matrix
import android.graphics.Paint
import androidx.lifecycle.lifecycleScope
import java.io.File

object PhotoTools {
    fun adjust(input:Bitmap,corners:List<Offset>,turns:Int,contrast:Float,mode:Int):Bitmap{
        val src=FloatArray(8){i->if(i%2==0)corners[i/2].x*input.width else corners[i/2].y*input.height}
        fun span(i:Int,j:Int)=hypot(src[i*2]-src[j*2],src[i*2+1]-src[j*2+1])
        val w=max(span(0,1),span(2,3)).roundToInt().coerceIn(32,3600)
        val h=max(span(0,3),span(1,2)).roundToInt().coerceIn(32,3600)
        for(i in 0..3){
            val a=corners[(i+1)%4]-corners[i]
            val b=corners[(i+2)%4]-corners[(i+1)%4]
            require(a.x*b.y-a.y*b.x>.006f){"请保持四角顺时针排列"}
        }
        val dest=floatArrayOf(0f,0f,w.toFloat(),0f,w.toFloat(),h.toFloat(),0f,h.toFloat())
        val rect=Matrix()
        check(rect.setPolyToPoly(src,0,dest,0,4))
        val odd=turns%2!=0
        val target=Bitmap.createBitmap(if(odd)h else w,if(odd)w else h,Bitmap.Config.ARGB_8888)
        android.graphics.Canvas(target).apply{
            translate(width/2f,height/2f);rotate(turns*90f);translate(-w*.5f,-h*.5f)
            drawBitmap(input,rect,Paint(3))
        }
        if(mode==0 && contrast==1f)return target
        val width=target.width
        val height=target.height
        val buf=IntArray(width*height)
        target.getPixels(buf,0,width,0,0,width,height)
        fun adjust(x:Int)=((x-128)*contrast+128).roundToInt().coerceIn(0,255)
        fun gray(col:Int):Int{
            val a=col ushr 24
            val y=((col shr 16 and 255)*77+(col shr 8 and 255)*150+(col and 255)*29)/256
            return adjust(255-(255-y)*a/255)
        }
        if(mode==3){
            val y=ByteArray(buf.size){gray(buf[it]).toByte()}
            fun v(i:Int)=y[i].toInt() and 255
            val step=max(1,min(width,height)/910)
            val row=width*step
            for(i in buf.indices){
                if(i<row || i>=buf.size-row || i%width<step || i%width>=width-step){buf[i]=0;continue}
                val gx=v(i+step)-v(i-step)
                val gy=v(i+row)-v(i-row)
                val mag=(sqrt((gx*gx+gy*gy).toFloat())-12f)*2.9f
                buf[i]=(mag.toInt().coerceIn(0,255) shl 24) or 0x232321
            }
        }else for(i in buf.indices){
            val c=buf[i]
            val g=gray(c)
            buf[i]=when(mode){
                1->(c and -0x1000000) or (g*65793)
                2->(((246-g)*1.45f).toInt().coerceIn(0,255) shl 24) or (c and 0xffffff)
                4->-0x1000000 or ((255-g)*65793)
                else->(c and -0x1000000) or (adjust(c shr 16 and 255) shl 16) or (adjust(c shr 8 and 255) shl 8) or adjust(c and 255)
            }
        }
        target.setPixels(buf,0,width,0,0,width,height)
        return target
    }
    val full=listOf(Offset.Zero,Offset(1f,0f),Offset(1f,1f),Offset(0f,1f))
}
fun Studio.transform(corners:List<Offset>,turns:Int,contrast:Float,mode:Int){
    val original=page
    val oldId=id
    val path=File(host.filesDir,"trace-${System.nanoTime()}.png")
    writeNow();task="正在处理原图"
    host.lifecycleScope.launch{
        try{
            withContext(Dispatchers.Default){
                val b=PhotoTools.adjust(checkNotNull(art.photo(original.image)),corners,turns,contrast,mode)
                path.outputStream().use{check(b.compress(Bitmap.CompressFormat.PNG,100,it))}
                b.recycle()
            }
            if(id==oldId){
                prefs.edit().putString("source.${path.name}",prefs.getString("source.${File(original.image).name}",original.image)).apply()
                if(clean)toggleGuide()
                edit(original.copy(image=path.path,effect=original.effect and (16 or SIGN_MASK),imageVisible=true,fixed=true))
            }
        }catch(e:Exception){message(e.message?:"无法处理图片")}finally{task=""}
    }
}
@Composable fun AdjustImage(d:Studio){
    val src=d.page.image
    var image by remember(src){mutableStateOf<Bitmap?>(null)}
    LaunchedEffect(src){image=withContext(Dispatchers.Default){d.art.photo(src)}}
    val b=image?:return
    var handles by remember{mutableStateOf(PhotoTools.full)}
    var turns by remember{mutableIntStateOf(0)}
    var contrast by remember{mutableFloatStateOf(1f)}
    var mode by remember{mutableIntStateOf(0)}
    Label("拖动四个朱点选定纸面，应用时校正透视",13,stone)
    Box(Modifier.fillMaxWidth().padding(14.dp),contentAlignment=Alignment.Center){
        Box(Modifier.heightIn(max=300.dp).aspectRatio(b.width.toFloat()/b.height)){
            Image(b.asImageBitmap(),null,Modifier.fillMaxSize(),contentScale=ContentScale.FillBounds)
            Canvas(Modifier.fillMaxSize().pointerInput(src){
                var corner=0
                detectDragGestures(onDragStart={pt->
                    corner=handles.indices.minBy{(Offset(handles[it].x*size.width,handles[it].y*size.height)-pt).getDistance()}
                }){change,delta->
                    change.consume()
                    val a=handles[corner];val dims=size
                    handles=handles.toMutableList().apply{set(corner,Offset((a.x+delta.x/dims.width).coerceIn(0f,1f),(a.y+delta.y/dims.height).coerceIn(0f,1f)))}
                }
            }){
                val pts=handles.map{Offset(it.x*size.width,it.y*size.height)}
                pts.forEachIndexed{i,a->drawLine(scarlet,a,pts[(i+1)%4],2.dp.toPx());drawCircle(scarlet,8.dp.toPx(),a)}
            }
        }
    }
    FlowRow{
        Action("复位"){handles=PhotoTools.full;turns=0;contrast=1f;mode=0}
        Action("顺转 ${turns*90}°"){turns=(turns+1)%4}
        listOf("原色","灰度","去浅底","线稿","拓片反色").forEachIndexed{i,s->Action(s,mode==i){mode=i}}
    }
    Scale("对比度",contrast,.5f,2.8f){contrast=it}
    Action("应用到临摹底图",true){d.transform(handles,turns,contrast,mode)}
}
@Composable fun TraceModes(d:Studio){
    val p=d.page
    fun start(split:Boolean=false,fade:Int=0,grid:Int=0){
        if(d.clean)d.toggleGuide()
        d.split=split;d.fade=fade
        d.edit(p.copy(grid=grid,imageVisible=true,fixed=true))
        d.writeNow()
    }
    Rule("临摹方式")
    FlowRow{
        Action("覆盖"){start()}
        Action("对照"){start(true)}
        Action("九宫格"){start(grid=4)}
        Action("提取线稿"){d.transform(PhotoTools.full,0,1f,3)}
        Action("渐隐 30 秒"){start(fade=30)}
        Action("记忆 10 秒"){start(fade=10)}
        Action("自由画"){d.split=false;d.fade=0;if(!d.clean)d.toggleGuide();d.writeNow()}
    }
    FlowRow{
        Action("裁剪与校正",true){d.panel="校正图片"}
        val original=d.prefs.getString("source.${File(p.image).name}",null)
        if(original!=null)Action("还原文件"){d.edit(p.copy(image=original,effect=p.effect and (16 or SIGN_MASK)))}
    }
}
@Composable fun MemoryTimer(d:Studio){
    LaunchedEffect(d.fade,d.id){
        val duration=d.fade
        if(duration<=0)return@LaunchedEffect
        try{
            for(i in 0 until duration*4){
                delay(250)
                if(d.clean)break
                if(duration==30){
                    d.stage.guideFade=1f-(i+1)/120f
                    d.view.requestRender()
                }
            }
            if(!d.clean)d.toggleGuide()
        }finally{d.stage.guideFade=1f;d.fade=0;d.view.requestRender()}
    }
}
