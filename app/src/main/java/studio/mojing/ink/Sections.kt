@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
package studio.mojing.ink

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.semantics.*
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.*

@Composable fun SectionHeader(d:Studio,page:String){
    if(page=="卷册" && d.album.selecting){SelectionHeader(d);return}
    val parent=d.navigation.path.dropLast(1).lastOrNull()?.name
    val to=if(d.navigation.pickingFont)"自选文字" else if(page=="卷册" && d.album.focus!=null)"我的作品" else when(parent){
        null->"书案";"字帖"->"精选";else->panelNames[parent]?:parent
    }
    val compact=LocalConfiguration.current.screenWidthDp<400
    val title=if(d.navigation.pickingFont)"选字体" else if(page=="卷册" && d.album.focus!=null)"作品预览" else panelNames[page]?:page
    Box(Modifier.fillMaxWidth().height(if(LocalConfiguration.current.screenHeightDp<445)48.dp else 62.dp)){
        Row(Modifier.align(Alignment.CenterStart).heightIn(min=46.dp).widthIn(min=50.dp,max=if(compact)92.dp else 152.dp)
            .semantics{contentDescription="返回"+to}.inkTap{d.backPanel()}.padding(horizontal=12.dp),verticalAlignment=Alignment.CenterVertically){
            Label(if(to.length>(if(compact)3 else 6))"返回" else "回$to",16,gold,face=d.art.kai)
        }
        Row(Modifier.align(Alignment.Center),verticalAlignment=Alignment.CenterVertically){
            Label(title,if(compact && title.length>5)19 else 24,linen,face=d.art.kai)
            Box(Modifier.padding(start=6.dp).size(5.dp,12.dp).background(scarlet))
        }
        Row(Modifier.align(Alignment.CenterEnd),verticalAlignment=Alignment.CenterVertically){
            if(page=="文房")Box(Modifier.heightIn(min=46.dp).inkTap{d.panel="偏好"},contentAlignment=Alignment.Center){Label("设置",17,linen,Modifier.background(scarlet).padding(horizontal=if(compact)8.dp else 13.dp,vertical=6.dp),d.art.kai)}
            else if(parent!=null && !compact)Label("回书案",14,dim,Modifier.inkTap{d.panel=""}.padding(12.dp))
            Label("返回",16,gold,Modifier.semantics{contentDescription="返回上一级"}.inkTap{d.backPanel()}.padding(horizontal=if(compact)9.dp else 15.dp,vertical=14.dp))
        }
        Spacer(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(.7.dp).background(gold.copy(.22f)))
    }
}

@Composable fun Parchment(d:Studio,content:@Composable ColumnScope.()->Unit){
    val wide=LocalConfiguration.current.screenWidthDp>=620
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal=if(wide)24.dp else 10.dp,vertical=12.dp),
        horizontalAlignment=Alignment.CenterHorizontally){
        Box(Modifier.widthIn(max=690.dp).fillMaxWidth().background(linen)){
            Asset("pulp",m=Modifier.matchParentSize().alpha(.075f))
            Box(Modifier.matchParentSize().padding(5.dp).border(.6.dp,Color(0x339c8056)))
            Column(Modifier.fillMaxWidth().padding(horizontal=if(wide)27.dp else 16.dp,vertical=16.dp),content=content)
        }
        Spacer(Modifier.height(18.dp))
    }
}

@Composable fun Preferences(d:Studio){
    BoxWithConstraints(Modifier.fillMaxSize()){
        if(maxWidth>=730.dp && windowFormat()==DeskFormat.LANDSCAPE){
            val hinge=d.hinge
            val center=with(androidx.compose.ui.platform.LocalDensity.current){(hinge?.centerX()?:0).toDp()}
            val divider=if(!d.across && center>=340.dp && center<=maxWidth-340.dp)center else maxWidth/2
            Row(Modifier.fillMaxSize()){
                Box(Modifier.width(divider)){Parchment(d){WritingOptions(d)}}
                Box(Modifier.weight(1f)){Parchment(d){DeskOptionsPage(d)}}
            }
        }else Parchment(d){WritingOptions(d);DeskOptionsPage(d)}
    }
}
@Composable private fun WritingOptions(d:Studio){
        Rule("书写")
        Toggle("拟真笔锋",d.responsive){d.chooseTip(it)}
        Toggle("跟随字帖选笔",d.autoPen){d.autoSelect(it)}
        Toggle("只用笔写",d.options.input==1){d.penOnly(it)}
        Toggle("手写笔侧键",d.sideEnabled){
            d.sideEnabled=it;d.view.clearSide()
            d.prefs.edit().putBoolean("sideEraser",it).apply()
        }
        if(d.sideEnabled)Row(Modifier.fillMaxWidth().padding(horizontal=10.dp,vertical=4.dp).selectableGroup().background(Color(0x0f784e26)).padding(2.dp)){
            listOf("单按擦除","单按撤回").forEachIndexed{i,title->
                val selected=d.sideUndo==(i==1)
                Box(Modifier.weight(1f).background(if(selected)scarlet else Color.Transparent)
                    .selectable(selected,role=Role.RadioButton,onClick={
                        d.view.clearSide();d.sideUndo=i==1
                        d.prefs.edit().putBoolean("sideUndo",d.sideUndo).apply()
                    }).heightIn(min=46.dp),contentAlignment=Alignment.Center){
                    Label(title,16,if(selected)linen else soot)
                }
            }
        }
        MenuLine("毛笔设置",writingModes[d.mode]){d.panel="笔法"}
        MenuLine("触控与防误触",if(d.options.input==0)if(d.view.penSeen)"自动 · 笔写" else "自动 · 可手写" else handChoices[d.options.input].first){d.panel="书写习惯"}
        MenuLine("橡皮",if(d.rubber.whole)"整笔擦除" else "局部擦除"){d.panel="橡皮"}
        if(d.history.lines.any{it.erase || it.layer==REMOVE_STROKE})MenuLine("找回误擦","保留后写的字"){d.panel="橡皮"}
}
@Composable private fun DeskOptionsPage(d:Studio){
        Rule("纸上体验")
        MenuLine("文房器物","墨碟 · 笔洗"){d.panel="文房器物"}
        Toggle("纸笔声 · ASMR",d.friction){d.setFrictionSound(it)}
        if(d.audio)Scale("器物音量",d.vesselGain,0f,1f){d.adjustVessels(it)}
        if(d.friction)Scale("轻响音量",d.frictionLevel,.05f,1f){d.setFrictionVolume(it)}
        MenuLine("诗句排帖","输入文字 · 描红"){d.query="";d.panel="诗句排帖"}
        MenuLine("装裱成品","纸笺 · 款印"){d.panel="装裱成品"}
        Rule("书案")
        StatusChoice(d)
        MenuLine("常用笔位","自定笔架"){d.panel="笔位"}
        MenuLine("侧栏按键",listOf("随惯用手","左侧","右侧")[d.options.side]){d.panel="快捷键"}
        MenuLine("布局与声音",if(d.leftHand)"左手" else "右手"){d.panel="布局与声音"}
        Rule("进阶")
        Toggle("进阶模式",d.advanced){d.switchAdvanced(it)}
        if(d.advanced){
            MenuLine("进阶笔架","笔锋 · 笔墨配方"){d.panel="专业笔架"}
            MenuLine("彩墨","国色 · 彩毫"){d.panel="颜料"}
            MenuLine("笔锋细调",""){d.panel="调锋"}
            MenuLine("分层导出","PNG"){d.panel="导出"}
        }else Label("开启后可用专业笔、彩墨、纸笺与分层导出",13,stone,Modifier.padding(10.dp))
}

@Composable private fun StatusChoice(d:Studio){
    Row(Modifier.fillMaxWidth().heightIn(min=55.dp).padding(horizontal=10.dp),verticalAlignment=Alignment.CenterVertically){
        Label("状态栏",17,soot)
        Spacer(Modifier.weight(1f))
        Row(Modifier.selectableGroup().background(Color(0x0f784e26)).padding(2.dp)){
            listOf("隐藏","常显").forEachIndexed{i,name->
                val on=i==1
                val selected=on==d.showStatus
                Box(Modifier.background(if(selected)scarlet else Color.Transparent)
                    .selectable(selected,role=Role.RadioButton,onClick={d.chooseStatus(on)})
                    .heightIn(min=44.dp).widthIn(min=63.dp).padding(horizontal=9.dp),contentAlignment=Alignment.Center){
                    Label(name,16,if(selected)linen else stone,face=d.art.kai)
                }
            }
        }
    }
    Spacer(Modifier.fillMaxWidth().height(.6.dp).background(Color(0x287d5e3c)))
}

@Composable fun HandOptions(d:Studio){
    Rule("用什么写字")
    val options=handChoices
    options.forEachIndexed{i,(name,tip)->
        Row(Modifier.fillMaxWidth().inkTap{d.hand(i)}.padding(vertical=14.dp,horizontal=6.dp),verticalAlignment=Alignment.CenterVertically){
            Column(Modifier.weight(1f)){
                Label(name,19,if(i==d.options.input)scarlet else soot,face=d.art.kai)
                Label(tip,14,stone,Modifier.padding(top=4.dp))
            }
            if(i==d.options.input)Label("选",15,linen,Modifier.background(scarlet).padding(3.dp),d.art.kai)
        }
        Spacer(Modifier.fillMaxWidth().height(.6.dp).background(stone.copy(.2f)))
    }
    MenuLine("笔压校准","试写"){d.panel="校准"}
    FoldSection("笔架防误触"){RackPolicy(d)}
}
@Composable fun LayoutOptions(d:Studio){
    Rule("布局")
    Toggle("左手布局",d.leftHand){d.leftHand=it}
    Toggle("落笔后全屏",d.auto){d.auto=it}
    FoldSection("墨碟位置"){
        Scale("偏移",d.dock){d.dock=it}
        Action("恢复居中"){d.dock=0f}
    }
    Rule("反馈")
    Toggle(if(d.friction)"器物与按键声" else "书写与器物声",d.audio){d.audio=it;if(it)d.cue(3)}
    Toggle("触觉反馈",d.haptic){d.haptic=it}
}
