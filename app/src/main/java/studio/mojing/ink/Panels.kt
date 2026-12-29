@file:OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class, androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
package studio.mojing.ink

import android.graphics.BitmapFactory
import android.graphics.Typeface
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.*
import androidx.compose.animation.*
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

@Composable fun Field(value:String,hint:String,onChange:(String)->Unit){
    Box(Modifier.fillMaxWidth().padding(vertical=9.dp).background(Color(0x10ae8651)).padding(12.dp)){
        if(value.isEmpty())Label(hint,16,stone)
        BasicTextField(value,onChange,Modifier.fillMaxWidth(),textStyle=TextStyle(color=soot,fontFamily=FontFamily.Serif,fontSize=18.sp),maxLines=6)
    }
}
@Composable fun Toggle(name:String,b:Boolean,change:(Boolean)->Unit){
    Row(Modifier.fillMaxWidth().heightIn(min=54.dp).inkTap{change(!b)}.padding(10.dp),horizontalArrangement=Arrangement.SpaceBetween,verticalAlignment=Alignment.CenterVertically){
        Label(name,17,soot,Modifier.weight(1f,fill=false))
        val axis by animateFloatAsState(if(b)1f else 0f,tween(170),label="开关")
        Canvas(Modifier.size(40.dp,22.dp)){
            drawRoundRect(if(b)scarlet else Color(0xffb6aea1),cornerRadius=androidx.compose.ui.geometry.CornerRadius(size.height/2))
            drawCircle(linen,size.height*.375f,Offset(size.height*.5f+axis*(size.width-size.height),center.y))
        }
    }
}
@Composable fun Rule(s:String){
    Row(Modifier.fillMaxWidth().padding(vertical=10.dp),verticalAlignment=Alignment.CenterVertically){
        Label(s,19,scarlet,Modifier.padding(end=12.dp).weight(1f,fill=false),LocalDesk.current.art.kai)
        Spacer(Modifier.weight(1f).height(.5.dp).background(Color(0x454d3e32)))
    }
}
@Composable fun Panels(d:Studio){
    val page=d.panel
    val transition=remember(page){Animatable(0f)}
    LaunchedEffect(page){transition.animateTo(1f,tween(172))}
    val full=page=="文房器物" || page=="落款与分享" || page=="回收站" || page=="偏好" || (page=="颜料" && d.advanced) || page in setOf("藏帖","画谱","字帖库","卷册","寻字","诗句排帖","装裱成品","文房","新卷","偏好","笔架","专业笔架","笔位","落款")
    // The imprint editor tracks the keyboard in placement, outside the artwork measurement.
    val imprint=page=="落款与分享" || page=="装裱成品" || page=="落款"
    val keyboard=if(imprint)Modifier else Modifier.imePadding()
    Box(Modifier.fillMaxSize().background(night).blockThrough().displayCutoutPadding().then(keyboard)){
        if(page=="字帖")Gallery(d)
        else Column(Modifier.fillMaxSize()){
            Heading(d)
            key(page){
                Box(Modifier.weight(1f).fillMaxWidth().graphicsLayer{
                    alpha=.5f+transition.value*.5f
                    translationY=(1f-transition.value)*8.dp.toPx()
                },contentAlignment=Alignment.TopCenter){
                    if(full)Column(Modifier.fillMaxSize()){Content(d)}
                    else if(page=="颜料" || page=="水墨")Column(Modifier.fillMaxHeight().widthIn(max=730.dp).fillMaxWidth().background(linen)
                        .verticalScroll(rememberScrollState()).padding(horizontal=20.dp,vertical=14.dp)){Content(d);Spacer(Modifier.height(32.dp))}
                    else Parchment(d){Content(d)}
                }
            }
        }
    }
}
@Composable fun Content(d:Studio) {
    val p=d.page
    val c=d.config
    when(d.panel){
        "文房"->Salon(d)
        "偏好"->Preferences(d)
        "文房器物"->WareRoom(d)
        "书写习惯"->HandOptions(d)
        "布局与声音"->LayoutOptions(d)
        "快捷键"->EdgeEditor(d)
        "笔位"->PenRoom(d,true)
        "橡皮","清屏选项","确认重置","确认移图"->ErasePanel(d)
        "新卷"->NewCanvas(d)
        "题名"->{
            var value by androidx.compose.runtime.saveable.rememberSaveable{mutableStateOf(p.name)}
            Field(value,"卷名"){value=it.take(36)}
            Action("保存",true){d.edit(p.copy(name=value.ifBlank{"未题卷"}));d.flush();d.backPanel()}
        }
        "卷册"->Album(d)
        "回收站"->DeletedWorks(d)
        "另存"->{
            var name by androidx.compose.runtime.saveable.rememberSaveable{mutableStateOf(p.name+" · 副本")}
            Field(name,"另存卷名"){name=it.take(36)}
            Action("另存并继续编辑",true){d.duplicate(d.work,name.ifBlank{"未题卷"})}
        }
        "墨层"->{
            val layers=p.layers
            fun applyLayers(next:Layers)=d.edit(p.copy(layers=next))
            if(!layers.enabled)Action("添一层",true){applyLayers(layers.copy(enabled=true,active=1))}
            else Action("上下互换"){applyLayers(layers.copy(flipped=!layers.flipped))}
            val stack=if(!layers.enabled)listOf(0) else if(layers.flipped)listOf(0,1) else listOf(1,0)
            stack.forEach{i->
                val mask=1 shl i
                Rule("墨层"+if(i==0)"壹" else "贰")
                FlowRow{
                    Action(if(i==layers.active)"当前层" else "在此书写",i==layers.active){applyLayers(layers.copy(active=i))}
                    Action("锁定",layers.locked(i)){applyLayers(layers.copy(locked=layers.locked xor mask))}
                    Action("隐藏",!layers.visible(i)){applyLayers(layers.copy(hidden=layers.hidden xor mask))}
                }
                Scale("浓度",if(i==0)layers.first else layers.second){
                    applyLayers(if(i==0)layers.copy(first=it) else layers.copy(second=it))
                }
            }
            if(layers.enabled){
                FlowRow{
                    Action("复制当前层"){d.panel="确认复制图层"}
                    Action("合并两层"){d.panel="确认合并"}
                    Action("删除当前层"){d.panel="确认删层"}
                }
            }
            Rule("导出保留可见层，在文房的「橡皮」设置范围")
        }
        "确认复制图层","确认合并","确认删层"->{
            val l=p.layers
            val active=l.active
            Rule("在新副本中执行，原卷将完整保留")
            Label(when(d.panel){"确认复制图层"->"用当前层的内容替换另一层";"确认合并"->"按现在的显示顺序及浓度合并到墨层壹";else->"删除当前层内容，保留可重新使用的空层"},14,stone)
            Action("确认并打开副本",true){
                if(l.locked!=0){d.message("请先解除墨层锁定")}
                else{
                    val op=when(d.panel){
                        "确认复制图层"->command(COPY_LAYER,active)
                        "确认合并"->command(MERGE,if(l.flipped)1 else 0).copy(ink=l.alpha(0),water=l.alpha(1))
                        else->command(CLEAR_LAYER,1 shl active)
                    }
                    val layers=when(op.layer){
                        MERGE->Layers(enabled=true)
                        COPY_LAYER->l.copy(hidden=0,active=1-active,first=l.alpha(active),second=l.alpha(active))
                        else->l.copy(active=1-active)
                    }
                    d.duplicate(d.work.copy(page=p.copy(layers=layers),lines=d.history.lines+op))
                }
            }
        }
        "落款"->Inscription(d)
        "笔架","专业笔架"->Rack(d)
        "笔法"->WritingPanel(d)
        "字帖库"->LessonPanel(d)
        "藏帖"->Books(d)
        "展帖"->EntryView(d)
        "寻字","诗句排帖"->Finder(d)
        "装裱成品"->MountPanel(d)
        "落款与分享"->AlbumMount(d)
        "进度"->ProgressPanel(d)
        "画谱"->StudyPanel(d)
        "校正图片"->AdjustImage(d)
        "调锋"->{
            TipSetting(d)
            Rule(penShelf[d.activePen].label)
            WidthPanel(d)
            if(d.advanced)FoldSection("锋面与配方"){
                Scale("扁度",c.flatness,0f,.93f){d.config=c.copy(flatness=it)}
                Scale("角度",c.nibAngle,0f,180f){d.config=c.copy(nibAngle=it)}
                Recipes(d)
            }
            FoldSection("笔锋与墨色"){
            Scale("压力曲线",c.gamma,.25f,2.4f){d.config=c.copy(gamma=it)}
            Scale("硬度",c.stiffness){d.config=c.copy(stiffness=it)}
            Scale("蓄墨",c.load,.03f){d.config=c.copy(load=it);d.ink=it}
            Scale("含水",c.water){d.config=c.copy(water=it);d.water=it}
            Scale("飞白",c.scratch){d.config=c.copy(scratch=it)}
            Scale("防抖",c.smooth){d.config=c.copy(smooth=it)}
            Scale("扩散",c.bleed){d.config=c.copy(bleed=it)}
            }
            FlowRow{
                Action("恢复默认"){d.setup=penShelf[d.activePen].custom?:PenSetup.preset(c.pen,d.mode);d.keepBrush();d.water=d.config.water;d.ink=d.config.load;d.wash=0f}
                Action("笔尖校准"){d.panel="校准"}
            }
        }
        "校准"->{
            PressurePanel(d)
            FoldSection("笔尖偏移与防抖"){
            Toggle("预测笔尖位置 · 仅预览",d.preview){d.preview=it}
            Scale("水平偏移",d.offsetX,-18f,18f){d.offsetX=it}
            Scale("垂直偏移",d.offsetY,-18f,18f){d.offsetY=it}
            Scale("压力曲线",c.gamma,.25f,2.4f){d.config=c.copy(gamma=it)}
            Scale("防抖",c.smooth){d.config=c.copy(smooth=it)}
            Action("归零"){d.offsetX=0f;d.offsetY=0f}
            }
        }
        "水墨"->{
            Label(writingModes[d.mode],18,scarlet,face=d.art.kai)
            Rule("笔上余墨 ${(d.ink*100).toInt()}%    含水 ${(d.water*100).toInt()}%")
            FlowRow{
                Action("换墨"){d.renewBowl(0)}
                Action("换水"){d.renewBowl(1)}
                Action("调色"){d.panel="颜料"}
            }
            Label(if(d.real)"左碟蘸墨，右碟润笔。余墨用尽后请重新蘸墨。" else "左碟蘸墨，右碟洗笔。",13,stone,Modifier.padding(vertical=15.dp))
        }
        "颜料"->if(d.advanced)ColorStudio(d) else{
            Box(Modifier.fillMaxWidth(),contentAlignment=Alignment.Center){
                AndroidView({PaletteView(d)},Modifier.width(244.dp).height(366.dp))
            }
            Box(Modifier.fillMaxWidth().background(night)){BasinKeys(d,true)}
            Rule(colors.getOrNull(palette.indexOf(d.pigment))?:"自调")
            MixTray(d)
        }
        "原帖"->{
            if(p.effect and TRAINING!=0){
                Rule("范字与描写")
                Scale("描写深浅",p.opacity){d.edit(p.copy(opacity=it))}
                Toggle("描红",p.cinnabar){d.edit(p.copy(cinnabar=it))}
            }else{
            var value by androidx.compose.runtime.saveable.rememberSaveable{mutableStateOf(p.text)}
            Field(value,"输入临写文字"){value=it}
            FlowRow{
                Action("应用文字",true){if(value.length>48)d.startCopy(value,p.font,p.grid,p.cinnabar,!p.vertical,6,1) else d.edit(p.copy(text=value,effect=p.effect or 32))}
                Action("永"){value="永";d.edit(p.copy(text=value,size=min(p.w,p.h)*.81f,grid=1))}
                Action("空白"){value="";d.edit(p.copy(text="",grid=0))}
            }
            }
            Rule("界格")
            FlowRow{listOf("无格","米字","田字","九宫").forEachIndexed{i,s->Action(s,p.grid==i){d.edit(p.copy(grid=i))}}}
            if(p.effect and TRAINING==0){
            FoldSection("更换字体"){
            FlowRow{
                for((label,font) in fontsForStudy)Action(label,p.font==font){d.edit(p.copy(font=font))}
                Action("导入字体"){d.host.pick(true)}
            }
            }
            FlowRow{
                Action("描红",p.cinnabar){d.edit(p.copy(cinnabar=!p.cinnabar))}
                Action(if(p.vertical)"竖排" else "横排",p.vertical){d.edit(p.copy(vertical=!p.vertical))}
            }
            Scale("原帖浓度",p.opacity){d.edit(p.copy(opacity=it))}
            Scale("字号",p.size,60f,min(p.w,p.h)*.94f){d.edit(p.copy(size=it))}
            FoldSection("行距与字距"){
            Scale("行距",p.leading,.9f,2f){d.edit(p.copy(leading=it))}
            Scale("字距",p.tracking,.9f,2f){d.edit(p.copy(tracking=it))}
            }
        }
        }
        "临摹"->{
            FlowRow{Action("导入照片或碑帖",true){d.host.pick(false)};Action("内置画谱"){d.panel="画谱"}}
            if(p.image.isNotEmpty()){
                TraceModes(d)
                Toggle("显示原图",p.imageVisible){d.edit(p.copy(imageVisible=it))}
                Toggle("锁定原图",p.fixed){d.edit(p.copy(fixed=it))}
                Toggle("去色",p.effect and 1!=0){d.edit(p.copy(effect=if(it)p.effect or 1 else p.effect and 1.inv()))}
                Scale("透明度",p.photoAlpha){d.edit(p.copy(photoAlpha=it))}
                Scale("缩放",p.scale,.1f,6f){d.edit(p.copy(scale=it))}
                FlowRow{
                    Action("原图归位"){d.edit(p.copy(ox=0f,oy=0f,scale=1f))}
                    Action("移除原图"){d.panel="确认移图"}
                }
                Label("解锁原图后，手指可平移与缩放参考图",13,stone)
            }
            FlowRow{Action("左右对照"){d.panel="对照"};Action("透明笔迹"){d.host.export.save(3)}}
        }
        "对照"->{
            Toggle("分屏临习",d.split){d.split=it;d.reset()}
            Toggle("同步缩放",d.sync){d.sync=it;if(it)d.stage.other=d.stage.cam}
            Toggle("上下分屏",d.across){d.across=it;d.split=true;d.reset()}
            Action("复位"){d.reset()}
        }
        "导出"->{
            var side by androidx.compose.runtime.saveable.rememberSaveable{mutableIntStateOf(3840)}
            var mode by androidx.compose.runtime.saveable.rememberSaveable{mutableIntStateOf(2)}
            MenuLine("装裱成品","换纸 · 盖印"){d.panel="装裱成品"}
            Rule("保存图片")
            FlowRow{
                listOf(2 to "净稿",0 to "带原帖",1 to "仅原帖",3 to "透明笔迹").forEach{(i,name)->
                    Action(name,mode==i){mode=i}
                }
            }
            Label(listOf("原帖和你的笔迹叠在一起","只保存临摹范本","保留纸张、笔迹和落款","只保留墨迹，背景透明")[mode],14,stone,Modifier.padding(vertical=14.dp))
            Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
                Label("PNG · 长边 ${side} px",14,stone)
                Spacer(Modifier.weight(1f))
                Seal("存入相册"){d.host.export.save(mode,side=side)}
            }
            FoldSection("更多图片选项"){
                if(d.advanced){
                    FlowRow{for(px in listOf(1280,2048,3000,3840))Action("$px",side==px){side=px}}
                    if(p.layers.enabled)FlowRow{
                        Action("底层透明图"){d.host.export.save(3,side=side,layer=0)}
                        Action("上层透明图"){d.host.export.save(3,side=side,layer=1)}
                    }
                }
                Action("保存当前视图 · 2048 px"){d.host.export.save(0,side=2048,guide=!d.clean)}
            }
            if(d.history.lines.isNotEmpty())FoldSection("回放与视频"){
                var fps by androidx.compose.runtime.saveable.rememberSaveable{mutableIntStateOf(30)}
                var guide by androidx.compose.runtime.saveable.rememberSaveable{mutableStateOf(!d.clean)}
                Toggle("视频显示原帖",guide){guide=it}
                FlowRow{
                    Action("播放"){d.startReplay()}
                    for(n in listOf(30,60))Action("$n fps",fps==n){fps=n}
                }
                FlowRow{
                    for(n in listOf(1280,1920,3840))Action(if(n==3840)"4K UHD" else "${n*9/16}p"){
                        d.host.export.save(0,true,n,fps,guide)
                    }
                }
            }
        }
        "验收"->{
            Rule("测试轨迹会新建独立验收卷")
            FlowRow{
                Action("永字用笔"){d.load(yong());d.startReplay()}
                scenes.forEachIndexed{i,s->Action(s){d.load(scene(i));d.startReplay()}}
                Action("蘸墨与洗笔"){d.selectMode(1,if(d.config.pen<4)d.config.pen else 0);d.panel=""}
                Action(if(d.advanced)"彩墨" else "六色"){d.panel="颜料"}
                Action("描红"){d.create(Page("验收 · 永",h=1600,text="永",grid=1,size=1300f,cinnabar=true))}
                Action("自由绘画"){d.create(Page("验收 · 自由绘画"))}
            }
        }
    }
}
