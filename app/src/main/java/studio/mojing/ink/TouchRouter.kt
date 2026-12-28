package studio.mojing.ink

import android.os.Build
import android.view.MotionEvent
import android.view.MotionEvent.*

fun MotionEvent.isNib(index:Int)=getToolType(index)==TOOL_TYPE_STYLUS || getToolType(index)==TOOL_TYPE_ERASER

// Device contact measurements are hints, not a fixed physical palm size.
// TouchMajor and TouchMinor are reported in screen pixels, and may be absent.
fun MotionEvent.broad(index:Int,density:Float):Boolean {
    if(getToolType(index)!=TOOL_TYPE_FINGER)return false
    val major=getTouchMajor(index)/density
    val minor=getTouchMinor(index)/density
    return major>=32f || (major>=25f && minor>0f && (minor>=20f || major>minor*2.5f))
}

// Above both Compose controls and the GL surface. In a mixed stream, give the
// stylus its own valid gesture, retaining the original history and timestamps.
class TouchRouter{
    private var suppressed=false
    private var nib=-1
    private var rubbing=false
    private var began=0L
    private val properties=arrayOf(PointerProperties())
    private val coords=arrayOf(PointerCoords())
    fun route(e:MotionEvent,density:Float,eraser:android.graphics.RectF?=null,allowRub:Boolean=false,send:(MotionEvent)->Boolean):Boolean{
        val a=e.actionMasked
        val index=e.actionIndex
        if(a==ACTION_DOWN){suppressed=false;nib=-1}
        if(a==ACTION_CANCEL){nib=-1;suppressed=false;return send(e)}
        fun cancel(){
            if(!suppressed){
                val old=MotionEvent.obtain(e)
                try{old.action=ACTION_CANCEL;send(old)}finally{old.recycle()}
            }
            suppressed=true
        }
        val pen=e.isNib(index)
        val rub=allowRub && e.getToolType(index)==TOOL_TYPE_FINGER && !e.broad(index,density)
        if((a==ACTION_DOWN || a==ACTION_POINTER_DOWN) && (pen || rub) &&
            (nib<0 || rubbing && (pen || e.findPointerIndex(nib)<0 || e.broad(e.findPointerIndex(nib),density)))){
            rubbing=!pen
            if(a==ACTION_POINTER_DOWN)cancel()
            nib=e.getPointerId(index);began=e.eventTime;suppressed=false
        }
        if(nib>=0){
            val i=e.findPointerIndex(nib)
            if(i<0 || rubbing && e.broad(i,density)){cancel();nib=-1;return true}
            val finish=a==ACTION_UP || (a==ACTION_POINTER_UP && index==i)
            if(e.pointerCount==1 && e.downTime==began){
                if(finish)nib=-1
                return send(e)
            }
            if(a!=ACTION_MOVE && index!=i)return true
            val action=when{finish->ACTION_UP;a==ACTION_POINTER_DOWN->ACTION_DOWN;else->ACTION_MOVE}
            e.getPointerProperties(i,properties[0])
            val history=if(action==ACTION_MOVE)e.historySize else 0
            fun at(j:Int):Long{
                if(j==history){e.getPointerCoords(i,coords[0]);return e.eventTime}
                e.getHistoricalPointerCoords(i,j,coords[0]);return e.getHistoricalEventTime(j)
            }
            val one=MotionEvent.obtain(began,at(0),action,1,properties,coords,e.metaState,e.buttonState,
                e.xPrecision,e.yPrecision,e.deviceId,e.edgeFlags,e.source,e.flags)
            try{
                for(j in 1..history)one.addBatch(at(j),coords,e.metaState)
                send(one)
            }finally{one.recycle()}
            if(finish){nib=-1;suppressed=true}
            return true
        }
        if(suppressed)return true
        val keyTap=e.pointerCount==1 && eraser?.contains(e.x,e.y)==true && e.touchMajor/density<44f
        if((!keyTap && (0 until e.pointerCount).any{e.broad(it,density)}) ||
            (Build.VERSION.SDK_INT>=33 && e.flags and FLAG_CANCELED!=0 && (a==ACTION_UP || a==ACTION_POINTER_UP))){
            if(a==ACTION_DOWN)suppressed=true else cancel()
            return true
        }
        return send(e)
    }
}

// A time-based filter on the logarithmic span keeps pinch-in and pinch-out symmetric.
fun pinchDelta(old:Float,new:Float,angle:Float,next:Float,ms:Float,density:Float):Pair<Float,Float>{
    if(kotlin.math.min(old,new)<=24*density)return 1f to 0f
    val dt=ms.coerceIn(1f,48f)
    val alpha=1f-kotlin.math.exp(-dt/7f)
    val cap=.045f+.009f*dt
    val dz=(kotlin.math.ln(new/old)*alpha).coerceIn(-cap,cap)
    val turn=kotlin.math.atan2(kotlin.math.sin(next-angle),kotlin.math.cos(next-angle))
    return kotlin.math.exp(dz) to (turn*alpha).coerceIn(-cap,cap)
}
