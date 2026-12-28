package studio.mojing.ink

import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke as Line
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.sync.withPermit
import kotlin.math.*

private val previewSlots=kotlinx.coroutines.sync.Semaphore(2)

private val slate=Color(0xff15171a)
@Composable private fun Vessel(c:Clay,modifier:Modifier=Modifier,ink:Boolean=false){
    val d=LocalDesk.current
    val side=224
    var bitmap by remember(c,side){ mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(c,side){
        bitmap=previewSlots.withPermit{withContext(Dispatchers.Default){Potter.render(d.host,c,side).asImageBitmap()}}
    }
    Box(modifier.aspectRatio(1f),contentAlignment=Alignment.Center){
        Canvas(Modifier.fillMaxSize()){
            val r=size.minDimension
            drawCircle(Brush.radialGradient(listOf(Color.Black.copy(.78f),Color.Black.copy(.49f),Color.Transparent),
                center+Offset(.02f*r,.05f*r),.51f*r),.51f*r,center+Offset(.02f*r,.05f*r))
            val img=bitmap?:return@Canvas
            drawImage(img,dstSize=IntSize(size.width.roundToInt(),size.height.roundToInt()),filterQuality=FilterQuality.Medium)
            if(ink){
                val dye=Brush.radialGradient(listOf(Color(0xff242023),Color(0xff100f11),Color(0xff070609)),center,r*.31f)
                drawCircle(dye,r*.287f)
                drawArc(linen.copy(.36f),213f,26f,false,Offset(.25f*r,.26f*r),Size(.51f*r,.50f*r),style=Line(r*.019f))
            }
        }
    }
}
@Composable internal fun WareRoom(d:Studio){
    val m=d.cabinet
    val wide=LocalConfiguration.current.screenWidthDp>=560
    Column(Modifier.widthIn(max=960.dp).fillMaxSize().padding(horizontal=12.dp)){
        val cols=if(wide)2 else 1
        val state=rememberLazyGridState(m.selected/cols*cols)
        LazyVerticalGrid(GridCells.Fixed(if(wide)2 else 1),Modifier.weight(1f),state=state,
                    horizontalArrangement=Arrangement.spacedBy(9.dp),verticalArrangement=Arrangement.spacedBy(10.dp),
                    contentPadding=PaddingValues(bottom=16.dp)){
                    items(pairs.size){i->
                        val current=m.selected==i
                        Column(Modifier.fillMaxWidth().background(slate).border(.8.dp,if(current)gold else Color.Transparent)
                            .inkTap{m.pair(i);d.cue(3)}.padding(13.dp)){
                            Row(verticalAlignment=Alignment.CenterVertically){
                                Label("0${i+1}",13,gold,Modifier.padding(end=10.dp))
                                Label(pairs[i].name,21,linen,Modifier.weight(1f),d.art.kai)
                                Label(if(current)"在用" else "选用",14,if(current)linen else gold,
                                    Modifier.background(if(current)scarlet else Color.Transparent).padding(horizontal=9.dp,vertical=4.dp))
                            }
                            Row(Modifier.fillMaxWidth()){
                                for(j in 0..1)Column(Modifier.weight(1f),horizontalAlignment=Alignment.CenterHorizontally){
                                    val clay=Clay(2*i+j)
                                    Vessel(clay,Modifier.fillMaxWidth(),j==0)
                                    Label(clay.title,14,tea)
                                }
                            }
                        }
                    }
                }
        Row(Modifier.height(56.dp).fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
            Label(pairs[m.selected].name,18,gold,Modifier.weight(1f),d.art.kai)
            Seal("回书案"){d.writeNow()}
        }
    }
}
