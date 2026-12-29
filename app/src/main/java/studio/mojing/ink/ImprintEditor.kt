package studio.mojing.ink

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.*
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.*
import kotlin.math.*

@Composable internal fun FooterKey(title:String,primary:Boolean=false,onClick:()->Unit){
    Box(Modifier.heightIn(min=44.dp).inkTap(onClick).padding(vertical=3.dp)
        .background(if(primary)scarlet else Color.Transparent)
        .padding(horizontal=if(primary)19.dp else 10.dp,vertical=7.dp),contentAlignment=Alignment.Center){
        Label(title,17,if(primary)linen else gold,face=LocalDesk.current.art.kai)
    }
}

@Composable internal fun InkChoices(labels:List<String>,index:Int,choose:(Int)->Unit){
    Row(Modifier.fillMaxWidth().heightIn(min=44.dp),verticalAlignment=Alignment.CenterVertically){
        labels.forEachIndexed{i,s->
            if(i!=0)Spacer(Modifier.size(.65.dp,15.dp).background(stone.copy(.31f)))
            Box(Modifier.weight(1f).height(44.dp).inkTap{choose(i)},contentAlignment=Alignment.Center){
                Label(s,16,if(index==i)scarlet else stone,face=LocalDesk.current.art.kai)
                if(index==i)Spacer(Modifier.align(Alignment.BottomCenter).padding(bottom=3.dp).size(22.dp,1.2.dp).background(scarlet))
            }
        }
    }
}

@Composable private fun LetterLine(title:String,content:String,limit:Int,change:(String)->Unit){
    Row(Modifier.fillMaxWidth().heightIn(min=55.dp),verticalAlignment=Alignment.CenterVertically){
        Label(title,17,soot,Modifier.padding(end=15.dp),LocalDesk.current.art.kai)
        BasicTextField(content,{change(it.firstCells(limit))},Modifier.weight(1f).padding(vertical=10.dp),singleLine=true,
            cursorBrush=SolidColor(scarlet),textStyle=TextStyle(fontSize=19.sp,color=soot,fontFamily=FontFamily(LocalDesk.current.art.kai)),
            decorationBox={field->
                Box(contentAlignment=Alignment.CenterStart){
                    if(content.isEmpty())Label(if(limit==4)"输入印文" else "输入署名",15,stone.copy(.75f))
                    field()
                }
            })
        Label("${content.codePointCount(0,content.length)} / $limit",12,stone)
    }
    Spacer(Modifier.fillMaxWidth().height(.65.dp).background(stone.copy(.32f)))
}

@Composable internal fun ImprintEditor(
    d:Studio,value:Imprint,fan:Boolean=false,update:(Imprint)->Unit,
    preview:@Composable ()->Unit,paper:(@Composable ()->Unit)?=null,
    actions:@Composable RowScope.()->Unit,bottom:(@Composable RowScope.()->Unit)?=null
){
    val tabs=if(paper==null)listOf("署名","印章","排布") else listOf("纸笺","署名","印章","排布")
    var tab by rememberSaveable{mutableStateOf(tabs.first())}
    val flags=value.flags
    fun change(mask:Int,v:Int)=update(value.copy(flags=(flags and mask.inv()) or v))
    val scrolls=tabs.map{rememberScrollState()}
    val state=scrolls[tabs.indexOf(tab).coerceAtLeast(0)]
    val format=windowFormat()
    val windowWide=format==DeskFormat.LANDSCAPE
    val openPortrait=format==DeskFormat.OPEN_PORTRAIT
    val density=LocalDensity.current
    val ime=WindowInsets.ime
    val nav=WindowInsets.navigationBars
    val keyboard=remember(ime,nav){ime.exclude(nav)}
    // Samsung's default adjustPan otherwise translates the whole window a second time.
    // Android 10 needs resize to dispatch its legacy keyboard insets.
    DisposableEffect(d.host){
        val window=d.host.window
        val previous=window.attributes.softInputMode
        val mode=if(android.os.Build.VERSION.SDK_INT>=30)
            android.view.WindowManager.LayoutParams.SOFT_INPUT_ADJUST_NOTHING
        else @Suppress("DEPRECATION") android.view.WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE
        val mask=android.view.WindowManager.LayoutParams.SOFT_INPUT_MASK_ADJUST
        window.setSoftInputMode((previous and mask.inv()) or mode)
        onDispose{window.setSoftInputMode(previous)}
    }
    val focus=LocalFocusManager.current
    val controls:@Composable (Modifier)->Unit={viewport->
        Column(Modifier.fillMaxSize()){
            Box(Modifier.fillMaxWidth().height(48.dp)){
              Row(Modifier.fillMaxSize().padding(horizontal=if(openPortrait)56.dp else 0.dp)
                  .padding(end=if(openPortrait)0.dp else 50.dp),verticalAlignment=Alignment.CenterVertically){
                for(title in tabs)Column(Modifier.weight(1f).fillMaxHeight().inkTap{if(tab!=title){focus.clearFocus();tab=title}},
                    horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.Center){
                    Label(title,18,if(tab==title)gold else dim,face=d.art.kai)
                    Spacer(Modifier.padding(top=5.dp).size(22.dp,1.4.dp).background(if(tab==title)gold else Color.Transparent))
                }
              }
              Box(Modifier.align(Alignment.CenterEnd).size(50.dp,48.dp),contentAlignment=Alignment.Center){
                  val editing by remember(keyboard,density){derivedStateOf{keyboard.getBottom(density)>0}}
                  if(editing)Box(Modifier.fillMaxSize().inkTap{focus.clearFocus()},contentAlignment=Alignment.Center){
                      Label("完成",16,linen,Modifier.background(scarlet).padding(horizontal=7.dp,vertical=5.dp),d.art.kai)
                  }
              }
            }
            Box(Modifier.weight(1f).fillMaxWidth().background(linen)){
                Asset("pulp",m=Modifier.matchParentSize().alpha(.095f))
                key(tab){
                    Column(Modifier.fillMaxSize().then(viewport).verticalScroll(state).padding(horizontal=17.dp,vertical=9.dp)){
                        when(tab){
                            "纸笺"->paper?.invoke()
                            "署名"->{
                                LetterLine("署名",value.name,20){update(value.copy(name=it))}
                                LetterLine("印文",value.seal,4){update(value.copy(seal=it))}
                                val selected=scriptIndex((flags and SCRIPT) shr 10)
                                Row(Modifier.fillMaxWidth().padding(vertical=13.dp),horizontalArrangement=Arrangement.spacedBy(5.dp)){
                                    scripts.forEachIndexed{i,item->
                                        val on=i==selected
                                        Column(Modifier.weight(1f).background(if(on)Color(0x12a33225) else Color.Transparent)
                                            .border(.75.dp,if(on)scarlet else Color(0x33826a45))
                                            .inkTap{change(SCRIPT,scriptIds[i] shl 10)}.padding(vertical=9.dp),
                                            horizontalAlignment=Alignment.CenterHorizontally){
                                            Label(value.name.practiceText().ifEmpty{"墨"}.firstCells(1),31,soot,face=d.art.font(item.second))
                                            Label(item.first,13,if(on)scarlet else stone,face=d.art.kai)
                                        }
                                    }
                                }
                                StampShelf(d,value,update)
                            }
                            "印章"->{
                                LetterLine("印文",value.seal,4){update(value.copy(seal=it))}
                                SealTray(d,value.seal,flags){update(value.copy(flags=it))}
                            }
                            else->{
                                if(fan)Label("扇面随弧线落款",16,stone) else{
                                    Rule("纸上位置")
                                    InkChoices(listOf("左下","右下"),if(flags and SIGN_RIGHT==0)0 else 1){change(SIGN_RIGHT,it*SIGN_RIGHT)}
                                    Rule("署名方向")
                                    val flows=listOf(SIGN_DOWN,SIGN_ACROSS,SIGN_BACK)
                                    val def=if(paper==null)0 else 1
                                    InkChoices(listOf("竖书","横书向右","横书向左"),flows.indexOf(flags and SIGN_FLOW).let{if(it<0)def else it}){change(SIGN_FLOW,flows[it])}
                                }
                                Rule("款印大小")
                                InkChoices(listOf("适中","小款"),if(flags and SIGN_SMALL==0)0 else 1){change(SIGN_SMALL,it*SIGN_SMALL)}
                            }
                        }
                    }
                }
            }
            Row(Modifier.fillMaxWidth().heightIn(min=56.dp).padding(horizontal=4.dp),verticalAlignment=Alignment.CenterVertically){
                if(openPortrait && bottom!=null && !d.separating){
                    Row(Modifier.weight(1f),verticalAlignment=Alignment.CenterVertically,content=actions)
                    Spacer(Modifier.padding(horizontal=12.dp).size(1.dp,18.dp).background(gold.copy(.42f)))
                    Row(Modifier.weight(1f),verticalAlignment=Alignment.CenterVertically,content=bottom)
                }else actions()
            }
            if(bottom!=null && (!openPortrait || d.separating))Row(Modifier.fillMaxWidth().padding(horizontal=4.dp,vertical=4.dp),verticalAlignment=Alignment.CenterVertically,content=bottom)
        }
    }
    var origin by remember{mutableStateOf(androidx.compose.ui.geometry.Offset.Zero)}
    BoxWithConstraints(Modifier.fillMaxSize().onGloballyPositioned{origin=it.positionInWindow()}){
        val hinge=d.hinge
        val cx=with(density){((hinge?.centerX()?:0)-origin.x).toDp()}
        val cy=with(density){((hinge?.centerY()?:0)-origin.y).toDp()}
        // One stable viewport for the preview, the field and its scroll state, even at IME height 0.
        val vertical=hinge!=null && !d.across && (d.separating || windowWide) && cx>=282.dp && maxWidth-cx>=302.dp
        val horizontal=hinge!=null && d.across && d.separating && cy>90.dp && maxHeight-cy>198.dp
        val dual=!horizontal && (vertical || maxWidth>=610.dp && windowWide)
        val previewFrame:Modifier
        val editorFrame:Modifier
        val lift:()->Int
        val editorHeight:Int
        if(dual){
            lift={0}
            editorHeight=constraints.maxHeight
            val gap=if(vertical)maxOf(16.dp,with(density){hinge!!.width().toDp()}+12.dp) else 20.dp
            val half=if(vertical)cx else maxWidth-minOf(475.dp,maxWidth*.49f)
            previewFrame=Modifier.align(Alignment.CenterStart).padding(start=10.dp,end=maxWidth-half+gap/2,top=13.dp,bottom=13.dp)
            editorFrame=Modifier.align(Alignment.CenterEnd).padding(start=half+gap/2,end=10.dp)
        }else{
            val gap=if(horizontal)maxOf(12.dp,with(density){hinge!!.height().toDp()}+10.dp) else 0.dp
            val height=when{
                horizontal->cy-gap/2
                maxHeight<310.dp->0.dp
                openPortrait && paper!=null->minOf(maxHeight*.45f,(maxHeight-438.dp).coerceAtLeast(128.dp),620.dp)
                openPortrait->minOf(maxHeight*.35f,425.dp)
                paper!=null->minOf(maxHeight*.37f,360.dp)
                else->minOf(maxHeight*.255f,245.dp)
            }
            val room=with(density){height.roundToPx()}
            editorHeight=with(density){(maxHeight-height-gap).roundToPx()}
            val fields=with(density){194.dp.roundToPx()}
            lift={
                if(horizontal)0 else imprintLift(keyboard.getBottom(density),room,editorHeight,fields)
            }
            previewFrame=Modifier.align(Alignment.TopCenter).padding(horizontal=10.dp).widthIn(max=if(openPortrait)840.dp else 710.dp).height(height).padding(top=7.dp)
            editorFrame=Modifier.align(Alignment.TopCenter).offset{IntOffset(0,-lift())}.padding(start=10.dp,end=10.dp,top=height+gap).widthIn(max=if(openPortrait)840.dp else 710.dp)
        }
        val showPreview=dual || maxHeight>=310.dp || horizontal
        // Transform a recorded layer instead of re-running paper, mark inspection and seal painting.
        Box(previewFrame.fillMaxSize().graphicsLayer{
            transformOrigin=TransformOrigin(.5f,0f)
            val scale=if(size.height>0f)(1f-lift()/size.height).coerceIn(0f,1f) else 1f
            scaleX=scale
            scaleY=scale
        },contentAlignment=Alignment.Center){
            if(showPreview)preview()
        }
        // On a short landscape window only the scroll viewport may need to shrink.
        // The paper, tabs and footer never take part in this remeasurement.
        val viewport=remember(keyboard,density,lift,editorHeight){
            val limit=derivedStateOf{
                val visible=editorHeight+lift()-keyboard.getBottom(density)
                if(visible>=with(density){194.dp.roundToPx()})Int.MAX_VALUE
                else (visible-with(density){48.dp.roundToPx()}).coerceAtLeast(1)
            }
            Modifier.layout{item,bounds->
                val h=minOf(limit.value,bounds.maxHeight)
                val child=item.measure(bounds.copy(minHeight=h,maxHeight=h))
                layout(child.width,bounds.maxHeight){child.place(0,0)}
            }
        }
        Box(editorFrame.fillMaxSize().background(night)){controls(viewport)}
    }
}

// Keep both lines clear of the keyboard. Never lift beyond the keyboard or the preview.
internal fun imprintLift(keyboard:Int,preview:Int,editor:Int,fields:Int):Int{
    val needed=keyboard-(editor-fields).coerceAtLeast(0)
    return maxOf((keyboard*.4f).roundToInt(),needed).coerceIn(0,minOf(preview,keyboard))
}
