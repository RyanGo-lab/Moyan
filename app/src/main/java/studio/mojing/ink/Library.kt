@file:OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class, androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
package studio.mojing.ink

import android.graphics.BitmapFactory
import androidx.compose.foundation.lazy.staggeredgrid.*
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

data class Lesson(val title:String,val type:String,val copy:String,val level:Int=1,val script:String="MaShanZheng-Regular.ttf",
                  val grid:Int=1,val vertical:Boolean=true,val image:String="")
val lessons=listOf(
    Lesson("横竖撇捺","基础笔画","一丨丿丶乙亅八入"),
    Lesson("点与折","基础笔画","小心乙刀力乃七了"),
    Lesson("永字八法","单字","永"),Lesson("水木山川","单字","水木山川"),
    Lesson("左右结构","偏旁部首","亻氵扌忄口木日月石女土禾"),
    Lesson("起居日用","常用汉字","天地人和日月山水春风花鸟读书写字"),
    Lesson("清风明月","楷书","清风明月高山流水",2),
    Lesson("山居秋暝","行书","空山新雨后天气晚来秋明月松间照清泉石上流",2,"ZhiMangXing-Regular.ttf",0),
    Lesson("兰亭序 · 神龙本","行书","",3,image="lanting"),
    Lesson("曹全碑 · 拓本","隶书","",3,image="cao"),
    Lesson("四时","篆书","春夏秋冬日月水火天地人和",2,"LXGWSeal-Regular.ttf"),
    Lesson("吉语","篆书","吉祥如意平安喜乐".replace('乐','福'),2,"LXGWSeal-Regular.ttf"),
    Lesson("静夜思","古诗","床前明月光疑是地上霜举头望明月低头思故乡"),
    Lesson("登鹳雀楼","古诗","白日依山尽黄河入海流欲穷千里目更上一层楼"),
    Lesson("如梦令","宋词","常记溪亭日暮沉醉不知归路兴尽晚回舟误入藕花深处争渡争渡惊起一滩鸥鹭",3,"ZhiMangXing-Regular.ttf",0),
    Lesson("水调歌头 · 节选","宋词","明月几时有把酒问青天不知天上宫阙今夕是何年",2),
    Lesson("人之初","三字经","人之初性本善性相近习相远苟不教性乃迁教之道贵以专"),
    Lesson("天地玄黄","千字文","天地玄黄宇宙洪荒日月盈昃辰宿列张寒来暑往秋收冬藏"),
    Lesson("日常短句","硬笔书法","一日之计在于晨一年之计在于春",vertical=false,grid=2),
    Lesson("大写字母","英文","ABCDEFGHIJKLMNOPQRSTUVWXYZ",vertical=false,grid=2),
    Lesson("小写字母","英文","abcdefghijklmnopqrstuvwxyz",vertical=false,grid=2),
    Lesson("数字","数字","0123456789",vertical=false,grid=2),
    Lesson("签名","个人签名","",vertical=false,grid=0),Lesson("素笺","空白练习纸","",grid=0),
    Lesson("田字格","空白练习纸","",grid=2),Lesson("九宫格","空白练习纸","",grid=3)
)
fun lessonPage(l:Lesson,reps:Int,signature:String):Page{
    if(l.image!="")return Page(l.title,w=if(l.image=="cao")1400 else 3500,h=if(l.image=="cao")2932 else 1148,
        image=l.image,photoAlpha=.55f)
    val copy=(if(l.type=="个人签名")signature else l.copy).repeat(reps)
    val count=max(copy.length,if(copy.isEmpty())20 else 1)
    val cols=if(count==1)1 else max(2,ceil(sqrt(count*.8f)).toInt())
    val rows=if(count==1)1 else ceil(count.toFloat()/cols).toInt()
    val step=1536f/cols
    return Page(l.title,h=(step*rows+64).toInt(),text=copy,grid=l.grid,font=l.script,size=step/1.1f,
        leading=1.1f,tracking=1.1f,vertical=l.vertical,opacity=.29f)
}
@Composable fun LessonPanel(d:Studio) {
    val b=d.basics
    Row(Modifier.fillMaxWidth().padding(horizontal=5.dp),verticalAlignment=Alignment.CenterVertically){
        Box(Modifier.weight(1f)){Rail(listOf("笔画","单字","全部练习"),b.tab){b.tab=it}}
        Label("练名字",16,gold,Modifier.inkTap{d.query="";d.panel="寻字"}.padding(12.dp),d.art.kai)
    }
    if(b.tab!="全部练习"){FirstSteps(d);return}
    AllLessons(d)
}
@Composable private fun AllLessons(d:Studio){
    var filter by androidx.compose.runtime.saveable.rememberSaveable{mutableStateOf("")}
    var category by androidx.compose.runtime.saveable.rememberSaveable{mutableStateOf("全部")}
    var level by androidx.compose.runtime.saveable.rememberSaveable{mutableIntStateOf(0)}
    var repeatCount by androidx.compose.runtime.saveable.rememberSaveable{mutableIntStateOf(1)}
    var revision by remember{mutableIntStateOf(0)}
    SearchStrip(filter,"查找字词、篇名"){filter=it}
    Rail(listOf("全部","收藏","最近")+lessons.map{it.type}.distinct(),category){category=it}
    Row(verticalAlignment=Alignment.CenterVertically){
        BarKey("写 $repeatCount 遍"){repeatCount=repeatCount%4+1}
        val levels=listOf("不限","入门","进阶","研习")
        Rail(levels,levels[level]){level=levels.indexOf(it)}
    }
    val results=remember(filter,category,revision,level){
        lessons.filter{
            (filter.isBlank() || (it.type+it.title+it.copy).contains(filter,true)) &&
            (level==0 || it.level==level) && when(category){
                "全部"->true
                "收藏"->d.prefs.getBoolean("star."+it.title,false)
                "最近"->d.prefs.contains("used."+it.title)
                else->it.type==category
            }
        }.sortedByDescending{if(category=="最近")d.prefs.getLong("used."+it.title,0) else 0L}
    }
    if(results.isEmpty())Label("暂无符合条件的练习",16,tea,Modifier.fillMaxWidth().padding(24.dp))
    Wall{n->
        LazyVerticalStaggeredGrid(columns=StaggeredGridCells.Fixed(n),horizontalArrangement=Arrangement.spacedBy(5.dp),verticalItemSpacing=6.dp){
            items(results.size,key={results[it].title}){i->
                val l=results[i]
                val star=d.prefs.getBoolean("star."+l.title,false)
                ScrollTile(d,i,l.title,l.type,l.copy,l.image,paper=listOf(1,3,0,7)[i%4],star=star,collect={
                    d.prefs.edit().putBoolean("star."+l.title,!star).apply();revision++
                }){
                    d.prefs.edit().putLong("used."+l.title,System.currentTimeMillis()).apply()
                    if(l.type=="个人签名"){d.query="";d.panel="寻字"}
                    else d.create(lessonPage(l,repeatCount,""),curated=l.copy.isNotBlank() || l.image!="")
                }
            }
        }
    }
}
@Composable fun StudyPanel(d:Studio){
    var group by androidx.compose.runtime.saveable.rememberSaveable{mutableStateOf("全部")}
    val names=listOf("全部","馆藏绘画","花鸟山水","童趣","素描","生灵")
    Rail(names,group){if(it=="馆藏绘画")d.collection("绘画")else group=it}
    val range=when(group){"花鸟山水"->0..6;"童趣"->7..16;"素描"->17..20;"生灵"->21..22;else->studies.indices}
    Wall{n->
        LazyVerticalStaggeredGrid(columns=StaggeredGridCells.Fixed(n),horizontalArrangement=Arrangement.spacedBy(5.dp),verticalItemSpacing=6.dp){
            items(range.count(),key={range.first+it}){j->
                val i=j+range.first
                val src=if(i==2)"bamboo" else "study:$i"
                ScrollTile(d,i,studies[i],"",file=src,paper=if(i%3==0)3 else 1,aspect=listOf(.86f,1f,.74f)[i%3]){
                    d.create(Page(studies[i],h=1600,image=src,photoAlpha=.52f))
                }
            }
        }
    }
}
@Composable fun NewCanvas(d:Studio){
    var name by androidx.compose.runtime.saveable.rememberSaveable{mutableStateOf("")}
    SearchStrip(name,"给新作起名（可选）"){name=it.take(48)}
    val pages=listOf(Triple("方笺",1600,1600),Triple("竖幅",1600,2200),Triple("横卷",2400,1320),Triple("扇面",2500,1450),
        Triple("春联",640,3200),Triple("长卷",3600,1000),Triple("直屏",1400,2680),Triple("永字练习",1600,1600))
    Wall{n->
        LazyVerticalStaggeredGrid(columns=StaggeredGridCells.Fixed(n.coerceAtMost(4)),horizontalArrangement=Arrangement.spacedBy(6.dp),verticalItemSpacing=6.dp){
            items(pages.size){i->
                val (label,w,h)=pages[i]
                FormatCard(d,i,label,w,h){
                    d.create(if(i==7)Page("永字八法",h=1600,text="永",grid=1,size=1370f) else Page(name.ifBlank{label},w,h,effect=if(i==3)16 else 0,paper=if(i==4)2 else d.page.paper),curated=i==7)
                }
            }
        }
    }
}
@Composable private fun FormatCard(d:Studio,i:Int,title:String,w:Int,h:Int,go:()->Unit){
    Column(Modifier.fillMaxWidth().background(Color(0xff2b2d30)).inkTap(go).padding(10.dp),horizontalAlignment=Alignment.CenterHorizontally){
        Box(Modifier.fillMaxWidth().aspectRatio(1.22f),contentAlignment=Alignment.Center){
            if(i==3)Canvas(Modifier.fillMaxSize()){
                val radius=size.width*.64f
                drawArc(paperColors[d.page.paper],-132f,84f,false,
                    Offset(center.x-radius,size.height*.93f-radius),androidx.compose.ui.geometry.Size(radius*2,radius*2),style=Outline(radius*.64f))
            }
            else Box(Modifier.aspectRatio(w.toFloat()/h).background(paperColors[if(i==4)2 else d.page.paper]),contentAlignment=Alignment.Center){
                Asset("pulp",m=Modifier.matchParentSize().alpha(.19f))
                if(i==7)Label("永",43,soot,face=d.art.kai)
                else Box(Modifier.align(Alignment.BottomStart).padding(5.dp).size(6.dp,9.dp).background(if(i==4)gold else scarlet))
            }
        }
        Label(title,20,linen,Modifier.padding(top=10.dp),d.art.kai)
        Label("$w × $h",12,dim)
    }
}
