package studio.mojing.ink

import android.graphics.RectF
import android.os.Build
import android.view.MotionEvent
import android.view.MotionEvent.*
import androidx.compose.ui.geometry.Offset
import kotlin.math.hypot

// These larger contacts are accepted only on the rail, never on the paper.
class RailInput{
    val undo=RectF()
    val range=RectF()
    private var target=0
    private var owner=-1
    private var started=0L
    private var start=Offset.Zero
    private var from=Offset.Zero
    private var work=0L
    private var invalid=false
    private var fringe=false
    private var broad=false
    private var large=false
    private var moving=false
    private var sideTap=false
    private var compact=false
    private var palmOnly=false
    private var maxVertical=0f
    private var maxTravel=0f
    private fun holdExpired(now:Long)=!moving && (invalid || now-started>1450)
    fun route(e:MotionEvent,d:Studio):Boolean{
        val a=e.actionMasked
        val den=d.density
        val allowed=d.ready && d.panel.isEmpty() && !d.replay && d.task.isEmpty() &&
            d.devices.calibration<0
        val ai=e.actionIndex
        if(a==ACTION_DOWN || a==ACTION_CANCEL || !allowed || d.id!=work){
            target=0;d.railDragging=false
        }
        if(!allowed || a==ACTION_CANCEL)return false
        if(a==ACTION_DOWN || a==ACTION_POINTER_DOWN){
            // A resting contact can precede the thumb by minutes. The Android
            // gesture's first pointer is not necessarily the button's owner.
            if(e.isNib(ai))d.view.rememberNib()
            val x=e.getX(ai);val y=e.getY(ai)
            val key=d.view.eraserHit
            val near=!key.isEmpty && x>=key.left-13*den && x<=key.right+13*den &&
                y>=key.top-13*den && y<=key.bottom+2*den
            val pick=when{
                undo.contains(x,y) && (d.immersive || "撤销" in d.options.normal)->2
                (e.getToolType(ai)==TOOL_TYPE_FINGER || e.getToolType(ai)==TOOL_TYPE_UNKNOWN || e.isNib(ai)) && near->1
                else->0
            }
            if(pick==0){
                if(target!=0 && holdExpired(e.eventTime))target=0
                return target!=0 && !e.isNib(ai)
            }
            // A second resting finger must not steal a quick press already in progress.
            if(target!=0 && !invalid && e.eventTime-started<380 && !e.isNib(ai))return true
            if(a==ACTION_POINTER_DOWN)d.view.takeRail()
            target=pick;owner=e.getPointerId(ai)
            start=Offset(x,y);from=d.railOffset;started=e.eventTime;work=d.id
            fringe=target==1 && !key.contains(x,y)
            sideTap=pick==1 && (x<key.left+21*den || x>key.right-21*den)
            maxVertical=0f;compact=false;palmOnly=true
            broad=false;large=false;invalid=false;moving=false;maxTravel=0f
        }
        if(target==0)return false
        val i=e.findPointerIndex(owner)
        if(i<0){target=0;d.railDragging=false;return false}
        if(a==ACTION_POINTER_UP && ai!=i)return false
        val hold=e.eventTime-started
        val major=e.getTouchMajor(i)/den;val minor=e.getTouchMinor(i)/den
        // Thumb pads roll horizontally against a case. Their axis lengths may
        // peak briefly, while a palm stays wide on both axes throughout.
        if(target==1){
            if(d.view.penSeen && !fringe && major<=82f && minor<=42f && (minor<30f || major>minor*1.8f)){
                compact=true;palmOnly=false
            }
            if(major>0f || a==ACTION_DOWN || a==ACTION_POINTER_DOWN){
                if(major<=68f && minor<=36f)compact=true
                if(major<56f || minor in .01f..32f || sideTap && (minor<=0f || minor*2.1f<=major))palmOnly=false
            }
            if(major>126f || minor>74f)invalid=true
        }else if(major>68f || minor>36f || (major>49f && minor>29f))invalid=true
        if(major>40f || minor>26f)broad=true
        if(major>30f)large=true
        if(Build.VERSION.SDK_INT>=33 && ai==i && (a==ACTION_UP || a==ACTION_POINTER_UP) && e.flags and FLAG_CANCELED!=0)invalid=true
        val delta=Offset(e.getX(i),e.getY(i))-start
        fun moved(dx:Float,dy:Float){
            maxTravel=maxOf(maxTravel,hypot(dx,dy)/den)
            maxVertical=maxOf(maxVertical,kotlin.math.abs(dy)/den)
        }
        for(h in 0 until e.historySize)moved(e.getHistoricalX(i,h)-start.x,e.getHistoricalY(i,h)-start.y)
        moved(delta.x,delta.y)
        if(hold<390 && maxTravel>15f)invalid=true
        if(target==2 && !invalid && !broad && hold>=390 && maxTravel>=3f){
            if(!moving){moving=true;d.railDragging=true;d.cue(3)}
            val offset=from+delta
            d.railOffset=Offset(offset.x.coerceIn(range.left,range.right),offset.y.coerceIn(range.top,range.bottom))
        }
        if(a==ACTION_UP || a==ACTION_POINTER_UP){
            val button=target
            target=0;d.railDragging=false
            if(invalid || moving || maxTravel>15f)return true
            if(button==1){
                if(palmOnly || (!compact && (!sideTap || hold>300 || maxTravel>12f)))return true
                if((broad || fringe) && maxVertical>10f)return true
            }else if(broad && maxTravel>11f)return true
            if(button==1 && !large && !fringe && hold in 480..1450 && (!sideTap || e.isNib(i) || start.x in (d.view.eraserHit.left+8*den)..(d.view.eraserHit.right-8*den))){
                d.toggleLock()
            }else if(hold in 0..(if(broad || fringe)380L else 450L)){
                if(button==2)d.undo()
                else if(d.clock.state!=ToolState.ERASER_ACTIVE){
                    d.tapRubber()
                }
            }
        }
        return a!=ACTION_MOVE || (0 until e.pointerCount).none{it!=i && e.isNib(it)}
    }
}
