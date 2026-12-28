@file:OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class, androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
package studio.mojing.ink

import androidx.compose.foundation.lazy.staggeredgrid.*
import androidx.compose.ui.semantics.*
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

data class Mount(val name:String,val copy:String,val weight:Float,val paper:Int=1,val face:Int=0)
val wall=listOf(
 listOf(Mount("兰亭","永和九年岁在癸丑暮春之初会于会稽山阴之兰亭修禊事也群贤毕至少长咸集此地有崇山峻岭茂林修竹",.17f,3,1),
    Mount("春晓","春眠不觉晓处处闻啼鸟夜来风雨声花落知多少",.55f,1,1),Mount("行云","行云",.28f,1,1)),
 listOf(Mount("竹","竹",.24f,1,1),Mount("登鹳雀楼","白日依山尽黄河入海流欲穷千里目更上一层楼",.43f,3),Mount("山居","明月松间照清泉石上流",.33f,0,1)),
 listOf(Mount("千字文","天地玄黄宇宙洪荒日月盈昃辰宿列张寒来暑往秋收冬藏闰余成岁律吕调阳",.13f),
    Mount("永字八法","永",.29f),Mount("静夜思","床前明月光疑是地上霜举头望明月低头思故乡",.58f,1)),
 listOf(Mount("江雪","千山鸟飞绝万径人踪灭孤舟蓑笠翁独钓寒江雪",.46f,0),
    Mount("远山","山高水长",.23f,1,1),Mount("墨竹","",.31f)),
 listOf(Mount("纳福","福",.28f,3),Mount("相思","红豆生南国春来发几枝愿君多采撷此物最相思",.26f,1,1),
    Mount("岁寒","岁寒知松柏",.46f,3))
)
class FeatureVisit(val seed:Long=kotlin.random.Random.nextLong()){
    val scroll=LazyStaggeredGridState()
}
// Negative values identify the original calligraphy mounts. Mix each batch
// independently, so early screens always include both text and illustrations.
fun featureOrder(entries:List<Entry>,seed:Long):List<Int>{
    val random=kotlin.random.Random(seed)
    val mounts=wall.flatten().indices.map{-1-it}.shuffled(random)
    val plates=entries.indices.filter{entries[it].file.isNotEmpty()}.shuffled(random)
    val words=entries.indices.filter{entries[it].file.isEmpty()}.groupBy{entries[it].group}
        .values.map{it.shuffled(random)}.shuffled(random)
    val texts=(0 until (words.maxOfOrNull{it.size}?:0)).flatMap{i->words.mapNotNull{it.getOrNull(i)}}
    return buildList{
        var a=0;var b=0;var c=0
        while(a<mounts.size || b<plates.size || c<texts.size){
            val packet=mutableListOf<Int>()
            if(a<mounts.size)packet+=mounts[a++]
            if(b<plates.size)packet+=plates[b++]
            repeat(if(a<mounts.size)3 else 5){if(c<texts.size)packet+=texts[c++]}
            addAll(packet.shuffled(random))
        }
    }
}
@Composable fun Gallery(d:Studio){
    Column(Modifier.fillMaxSize().background(Color(0xff202126)).displayCutoutPadding().padding(5.dp)){
        Heading(d)
        Rail(listOf("精选","书法","诗词","古文","书迹","绘画","练名字","收藏","最近","我的作品","基础练习","导入图片"),"精选"){
            when(it){
                "精选"->Unit
                "我的作品"->d.panel="卷册"
                "基础练习"->d.panel="字帖库"
                "导入图片"->d.panel="临摹"
                "绘画"->d.panel="画谱"
                "练名字"->{d.query="";d.panel="寻字"}
                else->d.collection(it)
            }
        }
        BoxWithConstraints(Modifier.fillMaxSize()){
            val columns=(maxWidth.value/136).roundToInt().coerceIn(2,7)
            val entries=d.features
            val visit=d.featureVisit
            val order=remember(entries,visit){if(entries.isEmpty())emptyList() else featureOrder(entries,visit.seed)}
            val mounts=remember{wall.flatten()}
            LazyVerticalStaggeredGrid(StaggeredGridCells.Fixed(columns),state=visit.scroll,
                modifier=Modifier.fillMaxSize(),contentPadding=PaddingValues(bottom=24.dp)){
                items(order.size,key={val n=order[it];if(n<0)"mount$n" else "plate${entries[n].id}"}){i->
                    val n=order[i]
                    if(n<0){
                        val entry=mounts[-n-1]
                        Opening(d,entry,Modifier.fillMaxWidth().aspectRatio((.24f/entry.weight).coerceIn(.46f,1.25f)))
                        return@items
                    }
                    val e=entries[n]
                    val image=e.file.isNotEmpty()
                    val ratio=if(image)(e.width.toFloat()/e.height).coerceIn(.42f,1.45f)
                        else listOf(.82f,.57f,.97f,.68f,.53f,.91f,.74f)[i%7]
                    val paper=when(i%9){2,8->3;3->0;else->1}
                    val face=if(i%4==1)"ZhiMangXing-Regular.ttf" else "MaShanZheng-Regular.ttf"
                    Box(Modifier.fillMaxWidth().aspectRatio(ratio).padding(1.4.dp).background(paperColors[paper])
                        .semantics{contentDescription=e.title+" "+e.author}.inkTap{
                            val count=e.brief.han().length
                            val cols=when{count<=4->2;count<=10->3;count<=20->4;else->5}
                            d.go(Session(e.id,0,1,cols,false,false,0,false,face,1,-1,max(d.id+1,System.currentTimeMillis())))
                        }){
                        Asset("pulp",m=Modifier.matchParentSize().alpha(.13f))
                        if(image)Plate(d,e.file,Modifier.fillMaxSize().padding(3.dp))
                        else{
                            Leaf(e.brief.han(),d.art.font(face),Modifier.fillMaxSize().padding(start=9.dp,end=6.dp,top=7.dp,bottom=15.dp))
                            Label("墨",10,linen,Modifier.align(Alignment.BottomStart).padding(6.dp).background(scarlet).padding(horizontal=1.dp),d.art.kai)
                        }
                    }
                }
            }
        }
    }
}

// Interleave short exercises, texts and plates. Keep only metadata here.
fun Shelf.featured():List<Entry>{
    val opening=wall.flatten().map{it.copy}.toSet()
    val favorites=listOf("鹿柴","送元二使安西","枫桥夜泊","望庐山瀑布","早发白帝城","黄鹤楼","山居秋暝","出塞","春望","送友人","琵琶行","长恨歌","虞美人","水调歌头","如梦令","念奴娇","声声慢","岳阳楼记","醉翁亭记","爱莲说","陋室铭","前赤壁赋","桃花源记","归去来兮辞","兰亭集序","道德经","论语","大学","心经")
    val all=search("","全部","全书体",2000).filter{
        if(it.file.isNotEmpty())it.width>0 && it.height>0 && it.width.toFloat()/it.height in .23f..2.8f
        else it.brief.han().isNotEmpty() && it.brief.han() !in opening
    }.groupBy{it.group}
    val themes=linkedMapOf("唐诗" to 96,"绘画" to 45,"成语" to 64,"宋词" to 48,"名句" to 80,"书迹" to 38,"古文" to 25,"对联" to 32,"经典" to 23,"五代词" to 1,"启蒙" to 8)
    val batches=themes.map{(category,limit)->
        all[category].orEmpty().sortedWith(compareBy<Entry>{
            val i=favorites.indexOfFirst{title->it.title.startsWith(title)}
            if(i<0)100 else i
        }.thenBy{if(category=="唐诗")it.brief.length else 0}.thenBy{it.id*7919%1009}).take(limit)
    }
    return (0 until batches.maxOf{it.size}).flatMap{n->batches.mapNotNull{it.getOrNull(n)}}
        .distinctBy{it.file.ifEmpty{it.brief.han()}}
}

@Composable private fun Opening(d:Studio,entry:Mount,modifier:Modifier){
    val image=entry.copy.isEmpty()
    Box(modifier.padding(1.4.dp).background(paperColors[entry.paper]).inkTap{
        val n=entry.copy.length
        val s=when{n<=1->1300f;n<=5->345f;n<=10->348f;n<=20->346f;else->172f}
        d.create(Page(entry.name,h=if(n<=1)1600 else 2000,paper=entry.paper,
            text=entry.copy,font=if(entry.face==1)"ZhiMangXing-Regular.ttf" else "MaShanZheng-Regular.ttf",
            size=s,grid=if(entry.copy=="永")1 else 0,image=if(image)"bamboo" else ""),curated=true)
    }){
        Asset("pulp",m=Modifier.fillMaxSize().alpha(.12f))
        if(image)Plate(d,"bamboo",Modifier.fillMaxSize())
        else Canvas(Modifier.fillMaxSize().padding(5.dp)){
            val n=entry.copy.length
            val cols=when(n){1,2,5->1;10->2;20->if(size.height>size.width*2.35f)2 else 4;else->ceil(sqrt(n*size.width/size.height)).toInt().coerceIn(1,n)}
            val rows=ceil(n.toFloat()/cols).toInt()
            val step=min(size.width/cols,size.height/rows)*.91f
            val paint=android.graphics.Paint(3).apply{
                textSize=step*.99f;textAlign=android.graphics.Paint.Align.CENTER
                typeface=if(entry.face==1)d.art.xing else d.art.kai;color=0xff171514.toInt()
            }
            entry.copy.forEachIndexed{i,c->
                drawContext.canvas.nativeCanvas.drawText(c.toString(),center.x+((cols-1)*.5f-i/rows)*step,
                    center.y+((i%rows)-(rows-1)*.5f)*step-(paint.ascent()+paint.descent())/2,paint)
            }
            val side=min(size.width*.095f,size.height*.12f)
            val cx=size.width*.085f
            val cy=size.height*.897f
            drawRect(scarlet,Offset(cx-side*.5f,cy-side*.5f),androidx.compose.ui.geometry.Size(side,side))
            paint.color=0xfff6dfbf.toInt()
            paint.textSize=side*.88f
            drawContext.canvas.nativeCanvas.drawText("墨",cx,cy-(paint.ascent()+paint.descent())/2,paint)
        }
    }
}
@Composable fun Rack(d:Studio)=PenRoom(d)
class PaletteView(val studio:Studio):android.opengl.GLSurfaceView(studio.host),android.opengl.GLSurfaceView.Renderer {
    private lateinit var gpu:CanvasRenderer
    private val bowls=List(6){LiquidSimulation(false,80)}
    private var w=0
    private var h=0
    init{
        setEGLContextClientVersion(3)
        setRenderer(this);renderMode=RENDERMODE_WHEN_DIRTY
    }
    override fun onSurfaceCreated(gl:javax.microedition.khronos.opengles.GL10?,cfg:javax.microedition.khronos.egl.EGLConfig?){
        gpu=CanvasRenderer(studio.art,256)
        bowls.forEachIndexed{i,b->b.touch(-.37f+i*.09f,.21f,.1f,-.07f,0f);b.touch(if(i%2==0).61f else -.61f,-.42f,.04f,.08f,0f)}
    }
    override fun onSurfaceChanged(gl:javax.microedition.khronos.opengles.GL10?,width:Int,height:Int){w=width;h=height}
    override fun onDrawFrame(gl:javax.microedition.khronos.opengles.GL10?){
        android.opengl.GLES30.glClearColor(.95f,.937f,.897f,1f)
        android.opengl.GLES30.glClear(android.opengl.GLES30.GL_COLOR_BUFFER_BIT)
        val n=min(w/2,h/3)
        bowls.forEachIndexed{i,b->
            b.step();gpu.porcelain(b,Area((w/2-n)/2+w/2*(i%2),h/3*(i/2),n,n),h,palette[i],1f)
        }
        if(bowls.any{it.remaining>0})requestRender()
    }
    private var selected=0
    override fun performClick():Boolean{
        super.performClick()
        studio.color(palette[selected])
        return true
    }
    override fun onTouchEvent(e:android.view.MotionEvent):Boolean{
        val i=((e.y*3/height).toInt()*2+(e.x*2/width).toInt()).coerceIn(0,5)
        if(e.actionMasked==android.view.MotionEvent.ACTION_DOWN)selected=i
        if(e.actionMasked==android.view.MotionEvent.ACTION_UP && i==selected) {
            performClick()
            val x=(e.x*2/width-i%2-.5f)*2
            val y=(e.y*3/height-i/2-.5f)*2
            queueEvent{bowls[i].touch(x,y,.11f,.04f,0f);requestRender()}
        }
        return true
    }
}
