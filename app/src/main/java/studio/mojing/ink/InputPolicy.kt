package studio.mojing.ink

import android.content.SharedPreferences
import android.os.SystemClock
import android.view.MotionEvent
import android.view.MotionEvent.*
import androidx.compose.runtime.*
import kotlin.math.*

val inputModes=listOf("自动识别","三星手写笔","通用手写笔","兼容手写笔","手指","儿童易写")
val styles=listOf("自然书写","轻压易写","传统书法","精细绘画","儿童易写")
data class Response(val preset:Int=1,val light:Float=.025f,val normal:Float=.14f,val heavy:Float=.53f,
    val floor:Float=.105f,val middle:Float=.61f,val peak:Float=.99f,val base:Float=1.06f,
    val sensitivity:Float=1f,val smooth:Float=.19f,val constant:Boolean=false,val off:Boolean=false,
    val calibrated:Long=0,val minRaw:Float=0f,val maxRaw:Float=1f) {
    fun encode()=listOf(preset,light,normal,heavy,floor,middle,peak,base,sensitivity,smooth,constant,off,calibrated,minRaw,maxRaw).joinToString(",")
    companion object {
        fun preset(i:Int)=when(i){
            0->Response(0,.04f,.27f,.76f,.075f,.57f,.98f,1f)
            2->Response(2,.022f,.23f,.66f,.05f,.53f,1f,1.14f,1.13f)
            3->Response(3,.05f,.32f,.9f,.04f,.46f,.88f,.84f)
            4->Response(4,.01f,.10f,.35f,.29f,.7f,1f,1.22f,1f,.4f)
            else->Response()
        }
        fun parse(s:String?,fallback:Int):Response=runCatching{
            val v=s!!.split(",")
            Response(v[0].toInt(),v[1].toFloat(),v[2].toFloat(),v[3].toFloat(),v[4].toFloat(),
                v[5].toFloat(),v[6].toFloat(),v[7].toFloat(),v[8].toFloat(),v[9].toFloat(),
                v[10].toBoolean(),v[11].toBoolean(),v[12].toLong(),v[13].toFloat(),v[14].toFloat())
        }.getOrElse{preset(fallback)}
    }
}
class PressureNormalizer {
    private var previous=-1f
    private var last=-2f
    private var same=0
    private var movement=0f
    var fallback=false
        private set
    fun reset(){previous=-1f;last=-2f;same=0;movement=0f;fallback=false}
    var normalized=0f
    private var prior=-1f
    private var candidate=-1f
    fun map(raw:Float,speed:Float,p:Response,end:Boolean=false,ignore:Boolean=false,dt:Float=8f,flex:Boolean=false):Float{
        val ms=dt.coerceIn(1f,32f)
        val valid=raw.isFinite() && raw>0f && !ignore && !p.off
        val u=if(valid)((raw-p.minRaw)/max(.00001f,p.maxRaw-p.minRaw)).coerceIn(0f,1f) else 0f
        normalized=u
        if(end && previous>=0f)return previous
        if(previous<0){candidate=-1f;prior=-1f}
        if(abs(u-last)<.0001f && speed>.01f)same++ else if(abs(u-last)>.0001f)same=0
        last=u
        movement=mix(movement,speed.coerceIn(0f,12f),1-exp(-ms/24))
        fallback=!valid || same>=9
        // Zero can be an isolated missing pressure sample, even during contact.
        if(!valid && !ignore && !p.off && previous>=0f)return previous
        fun span(a:Float,b:Float,x:Float,y:Float):Float{
            val f=((u-a)/max(.0001f,b-a)).coerceIn(0f,1f)
            return mix(x,y,f+f*(1-f)*(2*f-1)*.34f)
        }
        val curve=when{
            p.constant->p.middle
            !valid && !ignore && !p.off && raw==0f->p.floor
            !valid && flex->p.middle*(1.18f-.66f*movement/(1.88f+movement))
            !valid->p.middle*(1.025f-.39f*movement/(2f+movement))
            u<p.light->span(0f,p.light,.018f,p.floor)
            u<p.normal->span(p.light,p.normal,p.floor,p.middle)
            else->span(p.normal,p.heavy,p.middle,p.peak)
        }
        // Preserve a steady light hand. Fixed pressure axes only add gentle velocity modulation.
        val weak=(same-8).coerceIn(0,24)/24f
        val value=if(p.constant)p.middle else curve.coerceIn(.001f,1f).pow(1/p.sensitivity)*(1-.12f*weak*movement/(2f+movement))
        if(previous<0f || p.constant){previous=value;prior=value;candidate=value;return value}
        if(flex){
            val tau=if(value<previous)2f+6*p.smooth else 3f+9*p.smooth
            previous+=((value-previous)*(1-exp(-ms/tau))).coerceIn(-.11f*ms,.10f*ms)
            prior=candidate;candidate=value
            return previous
        }
        val median=max(min(prior,candidate),min(max(prior,candidate),value))
        val reliable=if(abs(value-candidate)>.13f || abs(candidate-prior)>.13f)median+(value-median).coerceIn(-.024f,.024f) else value
        prior=candidate;candidate=value
        val tau=4f+18*p.smooth
        val limit=.024f*ms
        previous+=((reliable-previous)*(1-exp(-ms/tau))).coerceIn(-limit,limit)
        return previous
    }
    companion object {
        fun calibrate(groups:List<List<Float>>,p:Response):Response?{
            val m=groups.map{g->
                val seq=g.filter{it.isFinite() && it>0}.sorted()
                if(seq.size<5)return null
                seq[seq.size/2]
            }
            if(m.size!=3 || m[1]-m[0]<.005f || m[2]-m[1]<.005f)return null
            return p.copy(light=m[0],normal=m[1],heavy=m[2],calibrated=System.currentTimeMillis(),off=false,constant=false)
        }
    }
}

class DevicePolicy(private val prefs:SharedPreferences) {
    var mode by mutableIntStateOf(prefs.getInt("deviceMode",0))
    var rack by mutableIntStateOf(prefs.getInt("rackTap",if(prefs.getInt("rackPolicy",0)==1)1 else 2))
    var key by mutableStateOf(prefs.getString("lastDevice","default")!!)
    var profile by mutableStateOf(Response.parse(prefs.getString(if(key=="default")"defaults.$mode" else "pressure.$key",null),1))
    var label by mutableStateOf(prefs.getString("lastDeviceName","手写笔 · 推荐曲线")!!)
    var grade by mutableStateOf("待采样")
    var raw by mutableFloatStateOf(-1f)
    var normalized by mutableFloatStateOf(0f)
    var calibration by mutableIntStateOf(-1)
    val groups=List(3){ArrayList<Float>()}
    var samples by mutableIntStateOf(0)
    val norm=PressureNormalizer()
    private var calibrationKey=""
    var hasAxis=false
    var inputPen=false
    fun forcedTouch()=mode in 1..3
    fun select(e:MotionEvent,i:Int) {
        val dev=e.device
        val tool=e.getToolType(i)
        val genuine=tool==TOOL_TYPE_STYLUS || tool==TOOL_TYPE_ERASER
        inputPen=genuine || forcedTouch() || mode==5
        val axis=dev?.getMotionRange(AXIS_PRESSURE,e.source)?:dev?.getMotionRange(AXIS_PRESSURE)
        hasAxis=(genuine || mode==2 || mode==1) && axis!=null && axis.max>axis.min && mode!=3 && mode!=4
        val fallback=when(mode){5->4;1->1;2->0;3->1;4->0;else->if(genuine)1 else 0}
        val id=listOf(dev?.vendorId,dev?.productId,dev?.descriptor?:dev?.name,tool,mode).joinToString("/")
        if(calibration in 0..2 && calibrationKey.isNotEmpty() && calibrationKey!=id){
            norm.reset();hasAxis=false;return
        }
        if(calibration in 0..2 && hasAxis)calibrationKey=id
        val changed=key!=id
        val next=Response.parse(prefs.getString("pressure.$id",null)?:prefs.getString("defaults.$mode",null),fallback)
        profile=next.copy(minRaw=axis?.min?:0f,maxRaw=axis?.max?:1f)
        key=id
        label=(dev?.name?:"输入设备").take(20)+" · "+when(tool){
            TOOL_TYPE_STYLUS->"笔";TOOL_TYPE_ERASER->"擦头";TOOL_TYPE_FINGER->"触摸";TOOL_TYPE_MOUSE->"鼠标";else->"其他"
        }
        grade=when{genuine && hasAxis->"笔压";genuine->"B · 速度";forcedTouch()->"C · 触摸映射";else->"D · 速度"}
        norm.reset()
        if(changed)save()
    }
    fun changeMode(i:Int){
        mode=i;key="default";label=inputModes[i]
        profile=Response.parse(prefs.getString("defaults.$mode",null),when(i){2,4->0;5->4;else->1})
        save()
    }
    fun save(){
        prefs.edit().putInt("deviceMode",mode).putInt("rackTap",rack).putString("lastDevice",key)
            .putString("lastDeviceName",label).putString(if(key=="default")"defaults.$mode" else "pressure.$key",profile.encode()).apply()
    }
    fun capture(v:Float){
        if(calibration in 0..2 && v>0 && hasAxis){
            val group=groups[calibration]
            if(group.size<4096)group.add(((v-profile.minRaw)/(profile.maxRaw-profile.minRaw)).coerceIn(0f,1f))
            samples=group.size
        }
    }
    fun startCalibration(step:Int){if(step<=0)calibrationKey="";calibration=step;samples=0;if(step in 0..2)groups[step].clear()}
}

class RackGuard {
    private var time=-5000L
    private var x=0f
    private var y=0f
    fun reset(){time=-5000L}
    fun accept(tool:Int,now:Long,elapsed:Long,px:Float,py:Float,travel:Float,major:Float,near:Long,policy:Int):Boolean {
        if(elapsed>750 || travel>19f){reset();return false}
        if(tool==TOOL_TYPE_STYLUS || tool==TOOL_TYPE_ERASER || tool==TOOL_TYPE_MOUSE){reset();return true}
        if(policy==1 || tool!=TOOL_TYPE_FINGER || major>=30f || (policy==0 && now-near<350) || elapsed>650){reset();return false}
        if(policy==2)return true
        val yes=now-time in 60L..410L && hypot(x-px,y-py)<34f
        time=if(yes)-5000L else now;x=px;y=py
        return yes
    }
}
class EraseOptions(val prefs:SharedPreferences) {
    var diameter by mutableFloatStateOf(prefs.getFloat("eraserSize",44f))
    var fixed by mutableStateOf(prefs.getBoolean("screenEraser",true))
    var whole by mutableStateOf(prefs.getBoolean("whole",false))
    var all by mutableStateOf(prefs.getBoolean("allLayers",false))
    fun size(scale:Float,den:Float,child:Boolean)=max(if(child)68f else 4f,diameter)*(if(fixed)den/scale else 2.5f)
    fun save(){prefs.edit().putFloat("eraserSize",diameter).putBoolean("screenEraser",fixed)
        .putBoolean("whole",whole).putBoolean("allLayers",all).remove("eraseDelay").apply()}
}
fun Page.clean()=copy(text="",grid=0,imageVisible=false)
fun Layers.editMask(all:Boolean):Int {
    var m=0
    for(i in 0..(if(enabled)1 else 0))if((all || i==active) && visible(i) && !locked(i) && alpha(i)>0)m=m or (1 shl i)
    return m
}
fun Layers.clearMask()=(if(enabled)3 else 1) and locked.inv()

