package studio.mojing.ink

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.unit.*
import kotlinx.coroutines.*

val inkNames=colors+listOf(
    "胭脂","绛紫","茜红","丹砂","珊瑚","桃夭",
    "黛蓝","群青","花青","湖蓝","天青","月白",
    "松烟","苍翠","孔雀","竹青","柳黄","水绿",
    "栗褐","赤铜","秋香","泥金","杏黄","牙白",
    "墨紫","丁香","藕荷","青灰","银砂","铅白"
)
val inkTones=palette.toList()+listOf(
    0xa2224b,0x84254e,0xda3545,0xe45228,0xfa8059,0xe999ad,
    0x1c254c,0x3f4eb9,0x1d5891,0x198dba,0x68b5c2,0xc9dfed,
    0x162f30,0x315a42,0x008786,0x61a560,0xb7bd47,0x90cbad,
    0x563528,0xba613d,0xa78028,0xd3a039,0xf4c169,0xffe8be,
    0x432747,0x8962ad,0xc09abe,0x6d7682,0xabc2d0,0xfffdf6
).map{it or 0xff000000.toInt()}
// Keep the original index table for old mixtures. Only curated colours appear on the desk.
val studyColors=listOf(0,18,12,14,19,5,1,6,3,24,27,35)

// 0..5 belong to archived strokes. The colour is independent of the nib.
internal data class Dye(val title:String,val tone:Int,val light:Int)
internal val dyes=listOf(
    Dye("桃夭",0xffd95e8b.toInt(),0xffffecf4.toInt()),Dye("青璃",0xff13428e.toInt(),0xff21b8a6.toInt()),
    Dye("丹霞",0xffa42c29.toInt(),0xffffbe5c.toInt()),Dye("竹露",0xff12534c.toInt(),0xffbad67a.toInt()),
    Dye("藤萝",0xff543778.toInt(),0xffdba6e0.toInt()),Dye("霁月",0xff263451.toInt(),0xffa3c9ef.toInt()))
internal fun Int.validDye()=takeIf{it in 6..11}?:0
internal fun legacyDye(index:Int)=when(index){ROSE->6;AZURE->7;else->0}
internal fun Studio.selectDye(kind:Int){
    if(!advanced || kind.validDye()==0)return
    inkFinish=kind;stage.color=strokeTone;stage.second=highlighted
    stage.level=1f;stage.post{stage.tubs[0].reset()}
    prefs.edit().putInt("washPalette",kind).apply()
    ink=config.load;water=config.water;wash=0f;eraser=false;move=false
    view.requestRender();cue(3)
}
internal fun Studio.solidInk(tone:Int)=color(tone)
internal fun Studio.savedColors()=prefs.getString("personalInks","").orEmpty().split(',').mapNotNull{it.toIntOrNull()}
internal fun Studio.pinColor(tone:Int):List<Int>{
    val old=savedColors()
    val items=if(tone in old)old-tone else listOf(tone)+old
    prefs.edit().putString("personalInks",items.joinToString(",")).apply()
    return items
}

@Composable internal fun MixTray(d:Studio){
    val tone=d.pigment
    val ink=Color(tone)
    var saved by remember{mutableStateOf(d.savedColors())}
    Row(verticalAlignment=Alignment.CenterVertically){
        Box(Modifier.weight(1f).height(61.dp).background(if(ink.luminance()>.42f)night else paperColors[3]),contentAlignment=Alignment.Center){
            Label("山 水",31,ink,face=d.art.xing)
            Asset("pulp",m=Modifier.matchParentSize().alpha(.08f))
        }
        Action(if(tone in saved)"移出常用" else "存为常用",tone !in saved){saved=d.pinColor(tone)}
    }
    for((i,s) in listOf("红","绿","蓝").withIndex()){
        val shift=16-i*8
        Scale(s,(tone shr shift and 255).toFloat(),0f,255f){
            d.color((d.pigment and (255 shl shift).inv()) or (it.toInt() shl shift),true)
        }
    }
    if(saved.isNotEmpty())Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),verticalAlignment=Alignment.CenterVertically){
        Label("常用",14,stone,Modifier.padding(end=9.dp))
        saved.forEach{c->
            Box(Modifier.size(46.dp).inkTap{d.solidInk(c)}.padding(4.dp)
                .border(1.dp,if(tone==c && d.strokeFinish==0)scarlet else stone.copy(.24f),androidx.compose.foundation.shape.CircleShape)
                .padding(4.dp).background(Color(c),androidx.compose.foundation.shape.CircleShape))
        }
    }
}

// All six specimens share one off-screen render and the same shader used for
// drawing, replay and export. The tiles alternate two nib widths.
internal fun dyeSheet():Work {
    val glyph=yong()
    val lines=ArrayList<Stroke>()
    for((i,dye) in dyes.withIndex())for(s in glyph.lines){
        val x=i%3*1600f;val y=i/3*1600f
        val trace=s.path.mapTo(ArrayList()){it.copy(x=x+it.x,y=y+it.y)}
        lines.add(s.copy(tone=dye.tone,cfg=s.cfg.copy(finish=6+i,engine=1,size=if(i%2==0)148f else 119f),paper=1,
            path=trace,id=lines.size+1L))
    }
    return Work(0,Page(w=4800,h=3200),lines)
}

@Composable private fun DyeTiles(d:Studio){
    var atlas by remember{mutableStateOf<ImageBitmap?>(null)}
    LaunchedEffect(Unit){
        atlas=withContext(Dispatchers.IO){runCatching{renderPixels(d,dyeSheet(),768,3){false}.takeIf{tile->
            (0 until 256 step 8).any{y->(0 until 256 step 8).any{x->tile.getPixel(x,y) ushr 24!=0}}
        }?.asImageBitmap()}.getOrNull()}
    }
    for(row in 0..1)Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(5.dp)){
        repeat(3){col->
            val i=row*3+col
            val dye=dyes[i]
            val active=d.strokeFinish==6+i
            Box(Modifier.weight(1f).height(110.dp).background(if(active)Color(0xff4a636b) else Color(0xfff6f2e9))
                .border(1.6.dp,if(active)gold else Color.Transparent)
                .inkTap{d.selectDye(i+6);d.writeNow()},contentAlignment=Alignment.Center){
                Asset("pulp",m=Modifier.matchParentSize().alpha(.13f))
                Canvas(Modifier.padding(bottom=24.dp).size(78.dp)){
                    val img=atlas
                    if(img!=null)drawImage(img,IntOffset(col*256,row*256),IntSize(256,256),
                        IntOffset.Zero,IntSize(size.width.toInt(),size.height.toInt()),filterQuality=FilterQuality.High)
                    else{
                        val p=android.graphics.Paint(3).apply{
                            typeface=d.art.kai;textSize=size.height*.9f;textAlign=android.graphics.Paint.Align.CENTER
                            shader=android.graphics.LinearGradient(0f,0f,size.width,size.height,
                                intArrayOf(dye.tone,dye.light,dye.tone),null,android.graphics.Shader.TileMode.CLAMP)
                        }
                        drawContext.canvas.nativeCanvas.drawText("永",center.x,center.y-(p.ascent()+p.descent())/2,p)
                    }
                }
                Label(dye.title,16,if(active)linen else soot,Modifier.align(Alignment.BottomCenter).padding(bottom=6.dp),d.art.kai)
                if(active)Label("选",11,linen,Modifier.align(Alignment.TopEnd).padding(4.dp).background(scarlet).padding(2.dp))
            }
        }
    }
}

// Only the current ink uses the blue ground.
@Composable private fun InkSwatch(d:Studio,i:Int,on:Boolean,modifier:Modifier,tap:()->Unit){
    val ink=Color(inkTones[i])
    val dark=on
    Box(modifier.height(83.dp).background(if(dark)Color(0xff4a636b) else Color(0xfff6f2e9))
        .inkTap(tap).border(if(on)1.6.dp else 0.dp,if(on)gold else Color.Transparent)){
        Canvas(Modifier.fillMaxWidth().height(55.dp).padding(horizontal=6.dp,vertical=4.dp)){
            val w=size.width;val h=size.height
            val pigment=if(i==5)Brush.linearGradient(listOf(Color(0xffffcf38),Color(0xfffff8a0),Color(0xffffdb45),Color(0xfffff5a0)),Offset.Zero,Offset(w,h))
            else Brush.linearGradient(listOf(ink,ink.copy(.96f),ink.copy(.85f),ink.copy(.42f)),
                Offset(.1f*w,h),Offset(w,0f))
            val stroke=Path().apply{
                moveTo(.09f*w,.52f*h)
                cubicTo(.12f*w,.41f*h,.44f*w,.19f*h,.89f*w,.125f*h)
                lineTo(.84f*w,.19f*h);lineTo(.94f*w,.16f*h)
                quadraticBezierTo(.83f*w,.27f*h,.9f*w,.37f*h)
                lineTo(.79f*w,.42f*h);lineTo(.84f*w,.44f*h)
                cubicTo(.58f*w,.52f*h,.3f*w,.89f*h,.2f*w,.86f*h)
                quadraticBezierTo(.07f*w,.81f*h,.09f*w,.52f*h)
            }
            if(!on && ink.luminance()>.58f)drawPath(stroke,soot.copy(.30f),style=androidx.compose.ui.graphics.drawscope.Stroke(1.3.dp.toPx()))
            drawPath(stroke,pigment)
            val rng=java.util.Random(37L+i)
            repeat(42){
                val t=rng.nextFloat()
                val from=Offset((.12f+.08f*t)*w,(.48f+.39f*t)*h)
                val to=Offset((.79f+.18f*rng.nextFloat())*w,(.10f+.38f*t)*h)
                val trail=Path().apply{
                    moveTo(from.x,from.y)
                    quadraticBezierTo(.56f*w,(.14f+.41f*t)*h,to.x,to.y)
                }
                drawPath(trail,if(it%4==0)Color.White.copy(.095f) else ink.copy(.24f),style=androidx.compose.ui.graphics.drawscope.Stroke(.46.dp.toPx()))
            }
        }
        Asset("pulp",m=Modifier.matchParentSize().alpha(.15f))
        Label(inkNames[i],16,if(dark)linen else soot,Modifier.align(Alignment.BottomCenter).padding(bottom=7.dp),d.art.kai)
        if(on)Label("选",10,linen,Modifier.align(Alignment.TopEnd).padding(4.dp).background(scarlet).padding(horizontal=2.dp,vertical=1.dp),d.art.kai)
    }
}
@Composable fun ColorStudio(d:Studio){
    val tone=d.strokeTone
    val ink=Color(tone)
    val name=dyes.getOrNull(d.strokeFinish-6)?.title?:inkNames.getOrNull(inkTones.indexOf(tone))?:"自调"
    Column(Modifier.fillMaxSize().padding(horizontal=14.dp)){
        Row(Modifier.fillMaxWidth().height(54.dp),verticalAlignment=Alignment.CenterVertically){
            Label("常用国色",20,linen,Modifier.weight(1f),d.art.kai)
            Label(name,15,gold,Modifier.padding(end=14.dp))
            Seal("回书案"){d.writeNow()}
        }
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(bottom=24.dp),
            verticalArrangement=Arrangement.spacedBy(9.dp)){
            Box(Modifier.fillMaxWidth().height(103.dp).background(if(ink.luminance()>.53f)Color(0xff394449) else paperColors[3]),contentAlignment=Alignment.Center){
                Asset("pulp",m=Modifier.matchParentSize().alpha(.16f))
                if(d.highlighted!=null || tone==palette[5]){
                    Canvas(Modifier.fillMaxSize()){
                        val p=android.graphics.Paint(3).apply{
                            typeface=d.art.xing;textSize=minOf(42.dp.toPx(),size.width/5.5f);textAlign=android.graphics.Paint.Align.CENTER
                            val light=d.highlighted?:0xfffffaa4.toInt()
                            shader=android.graphics.LinearGradient(0f,0f,0f,textSize,
                                intArrayOf(tone,light,tone),null,android.graphics.Shader.TileMode.MIRROR)
                        }
                        drawContext.canvas.nativeCanvas.drawText("山色有无中",center.x,center.y-(p.ascent()+p.descent())/2,p)
                    }
                }else Label("山色有无中",42,ink,face=d.art.xing)
            }
            BasinKeys(d,true)
            val columns=when(windowFormat()){
                DeskFormat.PHONE->if(androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp>=455)5 else 4
                DeskFormat.OPEN_PORTRAIT->6
                DeskFormat.LANDSCAPE->if(androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp>=800)8 else 6
            }
            Column(verticalArrangement=Arrangement.spacedBy(4.dp)){
                for(row in studyColors.chunked(columns))Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(4.dp)){
                    for(i in row){
                        val on=d.strokeFinish==0 && inkTones[i]==tone
                        InkSwatch(d,i,on,Modifier.weight(1f)){d.solidInk(inkTones[i])}
                    }
                }
            }
            Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
                Label("彩毫",20,linen,Modifier.weight(1f),d.art.kai)
                Label(penShelf[d.activePen].label+"  ·  换笔",15,gold,Modifier.inkTap{d.panel="笔架"}.padding(9.dp))
            }
            DyeTiles(d)
            SheetSection{
                FoldSection("自调墨色"){MixTray(d)}
            }
        }
    }
}
