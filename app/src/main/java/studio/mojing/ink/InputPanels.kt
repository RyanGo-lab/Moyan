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

@Composable fun ErasePanel(d:Studio){
    val r=d.rubber
    val p=d.page
    when(d.panel){
        "橡皮"->{
            val edits=d.history.lines.rubEdits(p)
            if(edits.isNotEmpty()){
                Action("恢复上次擦除",true){d.recoverRub(edits.first())}
                if(edits.size>1)FoldSection("找回更早的擦除"){
                    var limit by remember{mutableIntStateOf(8)}
                    for(edit in edits.drop(1).take(limit)){
                        Action("${edit.location} · 之后写了 ${edit.later} 笔"){d.recoverRub(edit)}
                    }
                    if(edits.size>limit+1)Action("更多"){limit+=12}
                }
            }
            Rule("擦除范围 · ${r.diameter.roundToInt()} dp")
            Box(Modifier.fillMaxWidth().height(166.dp),contentAlignment=Alignment.Center){
                Box(Modifier.size(r.diameter.dp).background(Color(0x18a03224),CircleShape).border(1.dp,scarlet,CircleShape))
            }
            Scale("直径",r.diameter,4f,160f){r.diameter=it;r.save()}
            FlowRow{listOf("极细","小","中","大","超大").forEachIndexed{i,n->
                val width=listOf(5f,18f,44f,86f,150f)[i]
                Action(n,r.diameter==width){r.diameter=width;r.save()}
            }}
            FlowRow{
                Action("局部擦除",!r.whole){r.whole=false;r.save()}
                Action("整笔擦除",r.whole){r.whole=true;r.save()}
            }
            Toggle("固定屏幕直径",r.fixed){r.fixed=it;r.save()}
            Toggle("跨所有可编辑墨层",r.all){r.all=it;r.save()}
            Rule("停止拖动 1 秒后恢复书写")
            FlowRow{
                Action("开始擦除",true){d.eraser=true;d.move=false;d.writeNow()}
                Action("返回书写"){d.eraser=false;d.writeNow()}
            }
        }
        "清屏选项"->{
            Action("清除当前墨层"){d.clear(p.layers.editMask(false))}
            Action("清除全部手写内容"){d.clear()}
            Action("清除未锁定的墨层"){d.clear(p.layers.clearMask())}
            if(p.image.isNotEmpty())Action("移除参考图片"){d.panel="确认移图"}
            Action("重置整张画布"){d.panel="确认重置"}
        }
        "确认移图"->{
            Rule("保留笔迹与原图文件")
            Action("确认从本卷移除",true){d.edit(p.copy(image=""));d.writeNow()}
        }
        else->{
            Rule("保留旧卷，另开同尺寸空白卷")
            Action("确认重置",true){d.create(Page(p.name+" · 重置",p.w,p.h))}
        }
    }
}
@Composable fun PressurePanel(d:Studio){
    val dev=d.devices
    val p=dev.profile
    fun apply(v:Response){dev.profile=v;dev.save()}
    Label(dev.label,14,stone)
    Rule("压力与笔宽")
    FlowRow{styles.forEachIndexed{i,n->Action(n,p.preset==i){apply(Response.preset(i).copy(minRaw=p.minRaw,maxRaw=p.maxRaw))}}}
    Canvas(Modifier.fillMaxWidth().height(70.dp).background(Color(0xfffaf7ee))){
        val normalizer=PressureNormalizer()
        for(i in 0..160){
            val t=i/160f
            val v=normalizer.map(mix(p.minRaw,p.maxRaw,t),t*3f,p)
            val radius=v*p.base*size.height*.24f
            drawLine(soot,Offset(t*size.width,center.y-radius),Offset(t*size.width,center.y+radius),size.width/156)
        }
    }
    FlowRow{
        Action("三步校准",true){dev.groups.forEach{it.clear()};dev.startCalibration(0);d.writeNow();d.move=false;d.eraser=false}
        Action("试写"){dev.startCalibration(3);d.writeNow();d.move=false;d.eraser=false}
        Action("恢复推荐"){apply(Response())}
    }
    FoldSection("输入设备"){
        FlowRow{inputModes.forEachIndexed{i,n->Action(n,dev.mode==i){dev.changeMode(i);if(i!=0 && d.options.input==2)d.hand(0)}}}
    }
    FoldSection("高级压感曲线"){
    Scale("最细",p.floor,.02f,.38f){apply(p.copy(floor=it))}
    Scale("常态",p.middle,.39f,.8f){apply(p.copy(middle=it))}
    Scale("最宽",p.peak,.81f,1f){apply(p.copy(peak=it))}
    Scale("倍率",p.base,.5f,2f){apply(p.copy(base=it))}
    Scale("灵敏度",p.sensitivity,.4f,2f){apply(p.copy(sensitivity=it))}
    Scale("平滑",p.smooth,0f,.8f){apply(p.copy(smooth=it))}
    Toggle("恒定粗细",p.constant){apply(p.copy(constant=it,off=false))}
    Toggle("关闭压感 · 随速度变化",p.off){apply(p.copy(off=it,constant=false))}
    }
}
@Composable fun CalibrationBar(d:Studio,modifier:Modifier){
    val dev=d.devices
    val step=dev.calibration
    fun leave(){dev.startCalibration(-1);d.stage.refresh(d.work);if(!d.navigation.restoreTools())d.panel="校准"}
    BackHandler{leave()}
    Column(modifier.fillMaxWidth().background(linen).padding(9.dp),horizontalAlignment=Alignment.CenterHorizontally){
        Label(listOf("轻轻写一笔","按平常力度写","稍重即可，请勿用力按压","自由试写 · 不会保存")[step],17,scarlet)
        Label("原始 %.3f   映射 %.2f   采样 %d".format(dev.raw,dev.normalized,dev.samples),13)
        FlowRow{
            Action("跳过"){leave()}
            Action("推荐值"){dev.profile=Response();dev.save();leave()}
            Action("重来"){dev.startCalibration(0);d.stage.refresh(d.work)}
            Action(if(step<2)"下一步" else "保存",true){
                when {
                    step==3->leave()
                    dev.samples<5->d.message("未取得足够笔压，可选推荐值或速度模式")
                    step<2->{dev.startCalibration(step+1);d.stage.refresh(d.work)}
                    else->{
                        val v=PressureNormalizer.calibrate(dev.groups,dev.profile)
                        if(v==null)d.message("压力差异过小，请重来或使用推荐值")
                        else{dev.profile=v;dev.save();leave()}
                    }
                }
            }
        }
    }
}
