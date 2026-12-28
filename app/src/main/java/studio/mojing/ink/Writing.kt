package studio.mojing.ink
import android.content.SharedPreferences
import android.os.SystemClock
import androidx.compose.runtime.*
import kotlin.math.*

val writingModes=listOf("自然书写","真实毛笔")
data class PenSetup(val brush:Settings,val screen:Boolean=false,val auto:Boolean=false,val steady:Boolean=false){
    fun encode()=with(brush){listOf(size,gamma,stiffness,load,water,scratch,smooth,bleed,screen,auto,steady,flatness,nibAngle).joinToString(",")}
    fun document(scale:Float,density:Float,profile:Response,mode:Int,child:Boolean):Settings{
        val fixed=steady || profile.constant
        val width=if(screen)brush.size*density/scale else brush.size
        return brush.copy(size=width*profile.base,engine=mode+1,flowRevision=1,gamma=if(fixed)0f else brush.gamma,
            smooth=if(child)max(.45f,brush.smooth) else brush.smooth)
    }
    companion object {
        fun preset(i:Int,m:Int):PenSetup{
            val s=Settings(i)
            return when(m){
                1->PenSetup(s)
                2->PenSetup(s.copy(size=listOf(1.15f,1.8f,2.4f,3.2f,.55f,.8f,1.2f)[i],scratch=0f,smooth=.12f,bleed=.02f),true)
                else->PenSetup(s.copy(size=s.size*.78f,scratch=.08f,bleed=.23f))
            }
        }
        fun load(p:SharedPreferences,i:Int,m:Int,custom:Int=-1):PenSetup{
            val fallback=if(m==0)p.getString("brush.$i",null) else null
            val default=penShelf.getOrNull(custom)?.custom?:preset(i,m)
            val raw=if(custom>=7)p.getString("recipe.$custom",null)?:return default else p.getString("style.$m.$i",fallback)?:return default
            return decode(raw,i,default)
        }
        fun decode(raw:String,i:Int,default:PenSetup=preset(i,0)):PenSetup{
            return runCatching{
                val a=raw.split(",")
                PenSetup(Settings(i,a[0].toFloat(),a[1].toFloat(),a[2].toFloat(),a[3].toFloat(),a[4].toFloat(),a[5].toFloat(),a[6].toFloat(),a[7].toFloat(),
                    flatness=a.getOrNull(11)?.toFloatOrNull()?:0f,nibAngle=a.getOrNull(12)?.toFloatOrNull()?:0f),
                    a.getOrNull(8).toBoolean(),a.getOrNull(9).toBoolean(),a.getOrNull(10).toBoolean())
            }.getOrElse{default}
        }
    }
}

// Only enlarge factory presets on large grids. Manual widths and fixed-screen
// brushes keep their chosen units and are independent of screen zoom.
fun Studio.pageBrush():PenSetup{
    val current=setup
    if(matched!=null || custom>=7 || current.screen || config.pen !in 2..3 ||
        (page.text.isBlank() && page.grid==0))return current
    val factory=PenSetup.preset(config.pen,mode).brush.size
    if(config.size!=factory)return current
    val diameter=page.inkCell(config.size)*(if(config.pen==3).205f else .116f)
    return if(diameter>factory)current.copy(brush=config.copy(size=min(320f,diameter))) else current
}

enum class ToolState { WRITING, ERASER_ARMED, ERASER_ACTIVE, ERASER_GRACE }
class EraseClock {
    var state by mutableStateOf(ToolState.WRITING)
        private set
    var revision by mutableLongStateOf(0L)
    var due=0L
    private var lastDeadline=0L
    fun expiredContact(event:Long)=event<lastDeadline
    val interval=1000L
    val enabled get()=state!=ToolState.WRITING
    fun stop(){
        revision++;due=0;state=ToolState.WRITING
    }
    fun arm(now:Long){
        revision++;state=ToolState.ERASER_ARMED;due=now+interval
    }
    // A contact alone is never evidence of rubbing. Keep the previous deadline.
    fun down(now:Long,button:Boolean):Boolean{
        expire(now,revision)
        return button || enabled
    }
    fun drag(now:Long):Boolean{
        expire(now,revision)
        if(!enabled)return false
        state=ToolState.ERASER_ACTIVE
        due=now+interval
        return true
    }
    fun up(now:Long){
        expire(now,revision)
        if(state==ToolState.ERASER_ACTIVE)state=ToolState.ERASER_GRACE
    }
    fun expire(now:Long,token:Long){
        if(revision==token && due!=0L && now>=due){lastDeadline=due;stop()}
    }
}
fun Studio.scheduleErase(){
    val token=clock.revision
    fun check(){
        if(clock.revision!=token || !clock.enabled)return
        val now=SystemClock.uptimeMillis()
        clock.expire(now,token)
        if(clock.enabled)view.postDelayed({check()},max(1L,clock.due-now))
        else view.expireRub()
    }
    check()
}
fun Studio.tapRubber(){
    clock.expire(SystemClock.uptimeMillis(),clock.revision)
    if(!eraser)armErase()
    cue(3)
}
fun Studio.armErase(){
    if(clock.state==ToolState.ERASER_ACTIVE)return
    view.finish()
    clock.arm(SystemClock.uptimeMillis());move=false;scheduleErase()
}
fun Studio.selectMode(m:Int,pen:Int=config.pen){
    releaseMatch();keepBrush()
    custom=-1;mode=if(m==1 && pen<4)1 else 0
    setup=PenSetup.load(prefs,pen,mode)
    clock.stop();move=false
    water=config.water;ink=config.load;wash=0f;tint=pigment
    keepBrush()
}
fun Studio.switchWriting(){
    val fitted=matched!=null
    releaseMatch()
    val next=1-mode
    if(custom>=7 && config.pen<4){
        mode=next;keepBrush()
        water=config.water;ink=config.load;wash=0f;tint=pigment
    }else{
        if(config.pen<4)prefs.edit().putInt("lastBrush",config.pen).apply()
        val pen=if(next==1 && config.pen>=4)prefs.getInt("lastBrush",0).coerceIn(0,3) else config.pen
        selectMode(next,pen)
    }
    if(fitted)fitCurrent()
    cue(3)
}
fun Studio.recommend(){
    if(template){
        releaseMatch()
        if(autoPen){fitCurrent();return}
    }
    val units=if(page.text.isNotBlank())page.size else min(page.w,page.h)*.24f
    val fitted=art.strokeWidth(page.image)?.times(if(config.pen>=4).46f else 1.35f)
    val size=(fitted?:units*when(config.pen){4,5,6->.017f;0->.056f;else->.08f}).coerceIn(.1f,250f)
    val z=stage.layout?.let{stage.cam.scale(page,it.sheet)}?:density
    setup=setup.copy(brush=config.copy(size=if(setup.screen)(size*z/density).coerceIn(.15f,32f) else size),auto=false)
    keepBrush()
}
