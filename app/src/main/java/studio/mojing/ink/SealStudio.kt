package studio.mojing.ink

import android.graphics.Bitmap
import android.graphics.Paint
import android.graphics.RectF
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlin.math.*

// Coordinates match drawImprint's 122 x 122 die. At contact the base is centered
// on (61,61), in the same paper transform as the final exported mark.
internal fun drawPaperSeal(c:android.graphics.Canvas,art:ArtAssets,word:String,flags:Int,model:Bitmap,t:Float){
    if(word.isBlank())return
    if(t>=.37f)drawImprint(c,art.font(signatureFace(flags)),word,flags and SIGN_OUTLINE!=0,flags,art)
    if(t<=0f || t>=1f)return
    val lift=if(t<.37f)1-t/.37f else ((t-.5f)/.5f).coerceIn(0f,1f)
    val fade=min(1f,min(t*10,(1f-t)*2.8f))
    val pen=Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    c.save()
    c.translate(61f,61f)
    pen.color=0xff35160d.toInt()
    pen.alpha=((1f-lift)*66*fade).roundToInt()
    val r=65f+lift*17f
    c.drawOval(-r,-26f-lift*5f,r,31f+lift*5f,pen)
    c.translate(lift*13f,-lift*122f)
    c.rotate(-8f*lift)
    val size=1f+lift*.55f
    c.scale(size,size)
    pen.alpha=(255*fade).roundToInt()
    c.drawBitmap(model,null,RectF(-90f,-193f,90f,23f),pen)
    c.restore()
}

private val LocalTrial=staticCompositionLocalOf<()->Unit>{ {} }
private val LocalDies=staticCompositionLocalOf<(Int)->Bitmap>{::sealModel}

private suspend fun Animatable<Float,AnimationVector1D>.strike(d:Studio){
    snapTo(0f)
    animateTo(.37f,tween(185,easing=FastOutLinearInEasing))
    d.cue(5)
    animateTo(.50f,tween(78,easing=LinearEasing))
    animateTo(1f,tween(290,easing=LinearOutSlowInEasing))
}

@Composable internal fun StampStage(
    d:Studio,seal:String,flags:Int,
    content:@Composable (commit:(()->Unit)->Unit,paintSeal:(android.graphics.Canvas)->Unit)->Unit
){
    val progress=remember{Animatable(1f)}
    val scope=rememberCoroutineScope()
    val dies=remember{List(5){index->lazy(LazyThreadSafetyMode.NONE){sealModel(index)}}}
    val die=remember{ {index:Int->dies[index].value} }
    val selected=sealForms.indexOf(flags and FORMS).coerceAtLeast(0)
    val word=seal.practiceText().firstCells(4)
    val model=die(selected)
    var active by remember{mutableStateOf(false)}
    var trial by remember{mutableStateOf<Job?>(null)}
    val tryPrint:()->Unit=remember(word){
        {
            if(!active){
                trial?.cancel()
                if(word.isEmpty())d.message("先填写印文")
                else trial=scope.launch{progress.strike(d)}
            }
        }
    }
    val commit: (()->Unit)->Unit={done->
        if(!active){
            trial?.cancel()
            if(word.isEmpty())done()
            else{
                active=true
                scope.launch{
                    try{progress.strike(d);done()}finally{active=false}
                }
            }
        }
    }
    CompositionLocalProvider(LocalTrial provides tryPrint,LocalDies provides die){
        Box(Modifier.fillMaxSize()){
            content(commit){canvas->drawPaperSeal(canvas,d.art,word,flags,model,progress.value)}
            if(active)Box(Modifier.matchParentSize().inkTap{})
        }
    }
}

@Composable internal fun SealTray(d:Studio,seal:String,flags:Int,set:(Int)->Unit){
    val tryPrint=LocalTrial.current
    val die=LocalDies.current
    val selected=sealForms.indexOf(flags and FORMS).coerceAtLeast(0)
    val word=seal.practiceText().ifBlank{"印"}
    Row(Modifier.fillMaxWidth().padding(vertical=6.dp).background(Brush.verticalGradient(
        listOf(Color(0xff24262a),Color(0xff131517)))).padding(horizontal=5.dp,vertical=8.dp)){
        sealNames.forEachIndexed{i,name->
            val on=selected==i
            Column(Modifier.weight(1f).inkTap{set((flags and FORMS.inv()) or sealForms[i]);tryPrint()},
                horizontalAlignment=Alignment.CenterHorizontally){
                Image(die(i).asImageBitmap(),name,Modifier.height(65.dp).fillMaxWidth())
                Label(name,14,if(on)gold else dim,face=d.art.kai)
                Spacer(Modifier.padding(top=5.dp).size(19.dp,1.dp).background(if(on)gold else Color.Transparent))
            }
        }
    }
    Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
        val titles=listOf("随款","小篆","方篆","圆篆")
        titles.forEachIndexed{i,label->
            val mode=i shl 27
            val on=flags and CARVING==mode
            val candidate=(flags and CARVING.inv()) or mode
            Column(Modifier.weight(1f).inkTap{set(candidate);tryPrint()}.padding(vertical=7.dp),
                horizontalAlignment=Alignment.CenterHorizontally){
                Canvas(Modifier.size(39.dp)){
                    val c=drawContext.canvas.nativeCanvas
                    c.save();c.scale(size.width/122f,size.width/122f)
                    drawImprint(c,d.art.font(signatureFace(flags)),word,flags and SIGN_OUTLINE!=0,candidate,d.art)
                    c.restore()
                }
                Label(label,15,if(on)scarlet else stone,Modifier.padding(top=6.dp),d.art.kai)
                Spacer(Modifier.padding(top=5.dp).size(19.dp,1.dp).background(if(on)scarlet else Color.Transparent))
            }
        }
    }
    if(flags and CARVING!=0){
        val fallback=remember(word,flags){word.codePoints().toArray().map{String(Character.toChars(it))}
            .filter{d.art.sealGlyph(it,flags)==null}.distinct().joinToString("、")}
        if(fallback.isNotBlank())Label("「"+fallback+"」暂无篆字，沿用署名字体",13,stone)
    }
    Row(Modifier.fillMaxWidth().height(70.dp),verticalAlignment=Alignment.CenterVertically){
        Box(Modifier.weight(1f)){
            InkChoices(listOf("白文","朱文"),if(flags and SIGN_OUTLINE==0)0 else 1){i->
                set((flags and SIGN_OUTLINE.inv()) or (i*SIGN_OUTLINE));tryPrint()
            }
        }
        Row(Modifier.inkTap{tryPrint()}.padding(start=10.dp),verticalAlignment=Alignment.CenterVertically){
            Canvas(Modifier.padding(end=9.dp).size(32.dp)){
                val c=drawContext.canvas.nativeCanvas
                c.save();c.scale(size.width/122f,size.width/122f)
                drawImprint(c,d.art.font(signatureFace(flags)),word,flags and SIGN_OUTLINE!=0,flags,d.art)
                c.restore()
            }
            Label("试印",16,scarlet,face=d.art.kai)
        }
    }
}
