package studio.mojing.ink

import androidx.compose.animation.*
import androidx.compose.animation.core.tween
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.*
import androidx.compose.ui.geometry.*

@Composable internal fun InkLevel(d:Studio,modifier:Modifier){
    Canvas(modifier){
        val level=(d.ink/d.config.load.coerceAtLeast(.01f)).coerceIn(0f,1f)
        drawRect(linen.copy(.19f))
        drawRect(if(level<.2f)Color(0xffef7962) else gold,size=Size(size.width*level,size.height))
    }
}
internal fun Studio.pocketDip(waterOnly:Boolean){
    view.finish()
    eraser=false;move=false
    if(!waterOnly && stage.level<=0f)stage.level=1f
    val bowl=if(waterOnly)1 else 0
    dip(bowl,0f,0f,0f,0f,65f)
    cue(bowl+1)
    if(panel=="随身笔墨")backPanel()
}

@Composable internal fun BoxScope.InkPocket(d:Studio){
    val opened=d.panel=="随身笔墨"
    val low=d.real && d.config.pen<4 && d.ink<=d.config.load*.16f && !d.eraser && !d.view.writing
    val shape=RoundedCornerShape(6.dp)
    // Offer ink only at a stroke boundary, never steal a running contact.
    androidx.compose.animation.AnimatedVisibility(low && d.panel.isEmpty(),Modifier.align(Alignment.TopEnd).padding(top=64.dp),
        enter=fadeIn(tween(140))+slideInHorizontally{it},exit=fadeOut(tween(90))){
        Box(Modifier.size(58.dp,46.dp).clip(RoundedCornerShape(topStart=5.dp,bottomStart=5.dp))
            .background(scarlet).semantics{contentDescription="余墨不足，蘸墨"}.inkTap{d.pocketDip(false)},
            contentAlignment=Alignment.Center){Label("蘸墨",17,linen,face=d.art.kai)}
    }
    if(!opened)return
    Box(Modifier.fillMaxSize().inkTap{d.backPanel()})
    Column(Modifier.align(Alignment.TopEnd).padding(top=9.dp,end=8.dp,bottom=10.dp)
        .widthIn(max=282.dp).fillMaxWidth().clip(shape).background(night.copy(.98f))
        .border(.8.dp,gold.copy(.56f),shape).verticalScroll(rememberScrollState()).padding(horizontal=12.dp,vertical=7.dp)){
        Row(Modifier.fillMaxWidth().height(46.dp),verticalAlignment=Alignment.CenterVertically){
            Label(penShelf[d.activePen].label,20,linen,Modifier.padding(end=10.dp),d.art.kai)
            Label(d.materialName,14,tea,Modifier.weight(1f))
            BarKey("更多笔"){d.backPanel();d.panel="笔架"}
            BarKey("返回"){d.backPanel()}
        }
        if(d.config.pen<4){
            if(d.real)InkLevel(d,Modifier.fillMaxWidth().height(2.dp))
            Row(Modifier.fillMaxWidth().padding(vertical=9.dp),horizontalArrangement=Arrangement.spacedBy(8.dp)){
                for(i in 0..1)Box(Modifier.weight(1f).height(51.dp).clip(shape)
                    .background(if(i==0)scarlet else Color(0xff345451))
                    .inkTap{d.pocketDip(i==1)},contentAlignment=Alignment.Center){
                    Label(if(i==0)"蘸墨" else "润笔",19,linen,face=d.art.kai)
                }
            }
        }
        BasinKeys(d)
        Spacer(Modifier.fillMaxWidth().height(.7.dp).background(gold.copy(.26f)))
        for(i in d.deskPens){
            val on=d.activePen==i
            Row(Modifier.fillMaxWidth().height(53.dp).clip(shape).background(if(on)gold.copy(.13f) else Color.Transparent)
                .inkTap{d.quick(i);d.backPanel()}.padding(horizontal=10.dp),verticalAlignment=Alignment.CenterVertically){
                Label(penShelf[i].label,16,if(on)gold else linen,Modifier.weight(1f),d.art.kai)
                ToolImage(i,151.dp,d.tipTone,if(on)d.ink else .08f,d.tipLight)
            }
        }
        Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
            BarKey("调色"){d.backPanel();d.panel="颜料"}
            Spacer(Modifier.weight(1f))
            Label(if(d.activePen in 4..6)"回毛笔" else writingModes[d.mode],15,tea,Modifier.inkTap{if(d.activePen in 4..6)d.restoreSoft() else d.switchWriting()}.padding(12.dp))
        }
    }
}
// Change only the contents of the selected vessel. The brush is not dipped.
internal fun Studio.renewBowl(index:Int){
    if(index==0){
        stage.level=1f
        stage.color=if(strokeFinish!=0)strokeTone else pigment
    }else stage.dirty=palette[0]
    stage.post{stage.tubs[index].reset()}
    cue(index+6)
}

@Composable internal fun BasinKeys(d:Studio,compact:Boolean=false){
    Row(Modifier.fillMaxWidth().height(if(compact)45.dp else 48.dp),verticalAlignment=Alignment.CenterVertically){
        for(i in 0..1){
            if(i==1)Spacer(Modifier.size(.6.dp,17.dp).background(gold.copy(.38f)))
            var count by remember{mutableIntStateOf(0)}
            LaunchedEffect(count){if(count>0){kotlinx.coroutines.delay(680);count=0}}
            val label=if(i==0)"换墨" else "换水"
            Box(Modifier.weight(1f).fillMaxHeight().semantics{contentDescription=label}
                .inkTap{d.renewBowl(i);count++},contentAlignment=Alignment.Center){
                val shade=if(count>0)gold else if(i==0)linen else Color(0xffbbd3d2)
                Label(if(count>0)"已换" else label,if(compact)15 else 16,shade,face=d.art.kai)
            }
        }
    }
}
