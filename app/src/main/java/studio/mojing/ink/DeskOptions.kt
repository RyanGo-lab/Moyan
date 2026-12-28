package studio.mojing.ink

import android.content.SharedPreferences
import androidx.compose.runtime.*

val shortcuts=listOf("撤销","重做","净稿","锁纸","复位","笔架","换纸","再练","寻字","设置")
class DeskOptions(private val prefs:SharedPreferences){
    private fun read(key:String,defaults:List<String>)=
        prefs.getString(key,null)?.split("|")?.filter{it in shortcuts}?.distinct()?.take(3)?:defaults
    var side by mutableIntStateOf(prefs.getInt("edgeSide",0))
    var level by mutableIntStateOf(prefs.getInt("edgeLevel",1))
    var normal by mutableStateOf(read("regularKeys",listOf("撤销")).let{if(it.isEmpty() && !prefs.contains("railConfigured"))listOf("撤销") else it})
    var focus by mutableStateOf(read("focusKeys",listOf("锁纸","撤销","净稿")))
    var input by mutableIntStateOf(prefs.getInt("handMode",if(prefs.getBoolean("pen",false))1 else 0).coerceIn(0,3))
    private var pro=prefs.getBoolean("advanced",false)
    private fun slotsKey()=if(pro)"advancedPens" else "quickPens"
    private fun readPens(fallback:List<Int>)=prefs.getString(slotsKey(),"")!!.split('|').mapNotNull{it.toIntOrNull()}
        .distinct().filter{it in penShelf.indices && (pro || it<PRO_START)}.takeIf{it.size==4}?:fallback
    var slots by mutableStateOf(readPens(listOf(0,1,2,3)))
    fun switchRack(enabled:Boolean){
        save()
        pro=enabled
        slots=readPens(if(enabled)slots else listOf(0,1,2,3))
        save()
    }
    fun save(){
        prefs.edit().putBoolean("railConfigured",true).putInt("edgeSide",side).putInt("edgeLevel",level)
            .putString("regularKeys",normal.joinToString("|")).putString("focusKeys",focus.joinToString("|"))
            .putInt("handMode",input).putString(slotsKey(),slots.joinToString("|")).apply()
    }
    fun resetRail(){
        normal=listOf("撤销");focus=listOf("锁纸","撤销","净稿");side=0;level=1;save()
    }
    fun put(slot:Int,pen:Int){
        val old=slots.indexOf(pen)
        slots=slots.toMutableList().also{if(old>=0)it[old]=slots[slot];it[slot]=pen}
        save()
    }
}

data class PenType(val base:Int,val label:String,val use:String,val mode:Int=0,val custom:PenSetup?=null)
private fun extra(n:Int,label:String,use:String,mode:Int,size:Float,curve:Float,water:Float,bleed:Float,scratch:Float,steady:Boolean=false)=
    PenType(n,label,use,mode,PenSetup(Settings(n,size,curve,water=water,bleed=bleed,scratch=scratch,
        smooth=if(steady).19f else .12f),steady=steady))
private fun broad(n:Int,label:String,use:String,width:Float,flatness:Float,angle:Float)=
    PenType(n,label,use,0,PenSetup(Settings(n,width,water=.22f,bleed=.03f,scratch=0f,
        smooth=.12f,flatness=flatness,nibAngle=angle),steady=true))
const val PRO_START=12
const val ROSE=20
const val AZURE=21
val penShelf=listOf(
    PenType(0,"小楷","小字 · 题款"),PenType(1,"中楷","日常 · 练字"),PenType(2,"大楷","榜书 · 大字"),PenType(3,"斗笔","单字 · 挥毫"),
    PenType(4,"钢笔","签名 · 行楷"),PenType(5,"中性笔","日用 · 笔记"),PenType(6,"铅笔","素描 · 起稿"),
    extra(0,"游丝","工笔 · 勾线",2,3.4f,.7f,.24f,.01f,0f,true),
    extra(0,"瘦金","细锋 · 挺秀",0,12f,1.26f,.28f,.06f,.015f),
    extra(1,"行草","连笔 · 提按",0,38f,1.18f,.49f,.18f,.12f),
    extra(2,"枯笔","飞白 · 山石",1,78f,.87f,.12f,.045f,.94f),
    extra(5,"细字","小格 · 笔记",2,3.1f,.9f,.27f,0f,0f,true),
    broad(4,"扁锋","美术字 · 斜切",42f,.81f,35f),
    broad(2,"排笔","宽画 · 铺色",118f,.63f,90f),
    broad(1,"侧锋","横细竖粗",63f,.71f,0f),
    broad(5,"标记","细长 · 划线",26f,.48f,60f),
    extra(0,"叶筋","细线 · 花鸟",1,8f,1.07f,.31f,.04f,.03f),
    extra(1,"长锋","提按 · 行草",1,50f,1.45f,.38f,.16f,.23f),
    extra(2,"水笔","淡墨 · 渲染",1,103f,.76f,.96f,.93f,.03f),
    extra(3,"榜书","铺毫 · 浓墨",0,261f,.51f,.18f,.08f,.07f),
    extra(2,"桃夭","粉白 · 彩毫",0,93f,.91f,.20f,.04f,.07f),
    extra(1,"青璃","蓝绿 · 晶彩",0,64f,.94f,.16f,.02f,.02f)
)
fun Studio.again(){
    val source=page
    val written=history.lines.hasWriting()
    create(source.copy(signature="",seal=""),template)
    if(written)message("原稿已保留，可在我的作品中查看")
}
fun Studio.penOnly(enabled:Boolean){
    hand(if(enabled)1 else prefs.getInt("priorTouch",0).takeIf{it==2 || it==3}?:0)
}
fun Studio.hand(value:Int){
    if(value==1 && options.input!=1)prefs.edit().putInt("priorTouch",options.input).apply()
    view.resetInput()
    options.input=value;options.save()
    if(devices.mode!=0)devices.changeMode(0)
}
fun Studio.quick(index:Int){
    if(!advanced && index>=PRO_START)return
    if(index==ROSE || index==AZURE){selectDye(legacyDye(index));return}
    val item=penShelf[index]
    if(index<7){choose(index);return}
    releaseMatch();keepBrush()
    if(item.base>=4)mode=0
    custom=index;setup=PenSetup.load(prefs,item.base,mode,index)
    ink=config.load;water=config.water;wash=0f;eraser=false;move=false
    keepBrush();cue(3)
}
