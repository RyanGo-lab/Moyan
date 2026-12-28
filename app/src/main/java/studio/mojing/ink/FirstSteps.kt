package studio.mojing.ink

import android.graphics.Paint
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke as Outline
import androidx.compose.ui.unit.*
import kotlin.math.min

class BeginnerState{
    var tab by mutableStateOf("笔画")
    var grid by mutableIntStateOf(1)
    val strokes=LazyGridState()
    val words=LazyGridState()
}
data class FirstStep(val title:String,val words:String,val hint:String,val vector:String){
    val shape by lazy{androidx.core.graphics.PathParser.createPathFromPathData(vector)}
}
val firstSteps=listOf(
    FirstStep("横","一二三王","从左到右，微微上扬","M10 48 Q30 48 78 40 Q87 39 91 50 L20 57 Q13 58 10 48Z"),
    FirstStep("竖","丨十中川","从上往下，稳住笔锋","M41 10 Q49 9 58 17 Q54 26 54 70 Q53 86 49 93 Q44 83 44 68 Q46 19 41 10Z"),
    FirstStep("撇","丿人大小","向左下行笔，渐渐提起","M66 10 Q75 12 81 22 C64 56 39 78 13 84 C40 66 64 34 66 10Z"),
    FirstStep("捺","㇏八木文","向右下按，再向右收","M11 19 C33 23 43 60 94 74 Q74 82 64 78 C45 66 33 35 11 19Z"),
    FirstStep("点","丶六主心","轻落笔，向右下按","M32 24 C66 36 79 68 62 74 C48 77 48 47 32 24Z"),
    FirstStep("提","㇀江河海","从左下向右上提笔","M16 67 Q31 66 84 24 Q63 51 26 81 Q19 76 16 67Z"),
    FirstStep("横折","𠃍口日田","先横，再停笔向下折","M14 23 L68 17 Q72 13 84 25 Q80 31 77 78 L71 88 L65 78 L69 28 L24 33Z"),
    FirstStep("竖钩","亅小寸水","竖到末端，向左上钩","M46 9 Q57 10 63 16 Q60 22 61 73 Q62 85 50 93 L29 70 L48 75 Q52 27 46 9Z")
)
val wordSteps=listOf("一二三十","人大小天","山川日月","田目口中","木林森本","水火土石","上下左右","方正平安",
    "春夏秋冬","风花雪月","清风明月","山高水长","日月星辰","书山有路","学无止境","心平气和")
const val TRAINING=1 shl 15
fun exercisePage(index:Int,grid:Int):Page{
    val line=firstSteps.getOrNull(index)
    val text=line?.words?:wordSteps[index-firstSteps.size]
    return Page(line?.let{it.title+" · 笔画"}?:text,h=1600,text=text,grid=grid,
        effect=TRAINING or 32 or (if(line==null)0 else (index+1) shl 16),
        font="MaShanZheng-Regular.ttf",size=368f/1.1f,vertical=false,leading=1.1f,tracking=1.1f,opacity=.32f)
}
fun drawExample(canvas:android.graphics.Canvas,i:Int,x:Float,y:Float,side:Float,ink:Paint){
    canvas.save()
    canvas.translate(x-side/2,y-side/2);canvas.scale(side/100f,side/100f)
    canvas.drawPath(firstSteps[i].shape,ink);canvas.restore()
}
@Composable fun FirstSteps(d:Studio){
    val b=d.basics
    val letters=b.tab=="单字"
    val count=if(letters)wordSteps.size else firstSteps.size
    val wide=androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp>=600
    val state=if(letters)b.words else b.strokes
    var choosing by remember{mutableStateOf(false)}
    val grids=listOf("无格","米字格","田字格","九宫格")
    Column(Modifier.fillMaxSize().padding(horizontal=14.dp)){
        Row(Modifier.fillMaxWidth().height(48.dp),verticalAlignment=Alignment.CenterVertically){
            Label("先看，再描，最后独写",if(wide)16 else 13,tea,Modifier.weight(1f))
            Label(grids[b.grid]+if(choosing)"  −" else "  ＋",15,gold,Modifier.inkTap{choosing=!choosing}.padding(10.dp))
        }
        if(choosing)Rail(grids,grids[b.grid]){b.grid=grids.indexOf(it);choosing=false}
        LazyVerticalGrid(GridCells.Adaptive(144.dp),state=state,verticalArrangement=Arrangement.spacedBy(8.dp),
            horizontalArrangement=Arrangement.spacedBy(8.dp),contentPadding=PaddingValues(bottom=26.dp)){
            items(count){i->
                val item=if(letters)null else firstSteps[i]
                val title=item?.title?:wordSteps[i]
                val index=if(letters)i+firstSteps.size else i
                Box(Modifier.fillMaxWidth().aspectRatio(.82f).background(if(i%3==1)paperColors[3] else linen)
                    .inkTap{d.split=false;d.create(exercisePage(index,b.grid),curated=true)}){
                    Asset("pulp",m=Modifier.matchParentSize().alpha(.13f))
                    Column(Modifier.fillMaxSize().padding(9.dp)){
                        Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
                            Label((i+1).toString().padStart(2,'0'),12,stone)
                            Spacer(Modifier.weight(1f))
                            Label(title,19,soot,face=d.art.kai)
                        }
                        Canvas(Modifier.fillMaxWidth().weight(1f).padding(6.dp)){
                            val side=min(size.width,size.height)
                            val color=Color(0x558b5140)
                            val a=center-Offset(side/2,side/2)
                            if(b.grid!=0){
                                drawRect(color,a,androidx.compose.ui.geometry.Size(side,side),style=Outline(1.dp.toPx()))
                                val dash=PathEffect.dashPathEffect(floatArrayOf(3.dp.toPx(),3.dp.toPx()))
                                fun guide(x:Float,y:Float,w:Float,h:Float)=drawLine(color,a+Offset(x,y)*side,a+Offset(w,h)*side,.6.dp.toPx(),pathEffect=dash)
                                val n=if(b.grid==3)3 else 2
                                for(j in 1 until n){val f=j.toFloat()/n;guide(f,0f,f,1f);guide(0f,f,1f,f)}
                                if(b.grid==1){guide(0f,0f,1f,1f);guide(1f,0f,0f,1f)}
                            }
                            val paint=Paint(3).apply{this.color=soot.toArgb();typeface=d.art.kai;textAlign=Paint.Align.CENTER;textSize=side*.8f}
                            val c=drawContext.canvas.nativeCanvas
                            if(item!=null)drawExample(c,i,center.x,center.y,side*.9f,paint)
                            else c.drawText(title.take(1),center.x,center.y-(paint.ascent()+paint.descent())/2,paint)
                        }
                        Label(item?.hint?:"四字一组",12,if(i==0)scarlet else stone,Modifier.fillMaxWidth())
                    }
                }
            }
        }
    }
}
