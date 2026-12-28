package studio.mojing.ink

import kotlin.math.*
import java.nio.ByteBuffer
import java.nio.ByteOrder

// Distances in bowl space. Hysteresis keeps the tiny involuntary motions
// of a resting stylus from retriggering the ceramic rim.
internal class WaterTouch{
    private var rim=false
    private var lastHit=-1000L
    private var vx=0f
    private var vy=0f
    private var travel=0f
    var level=0f
        private set
    private var soaking=false
    fun dipCue():Int{
        val dip=soaking && !rim && travel<.028f
        soaking=false
        return if(dip)12 else 0
    }
    fun begin(radius:Float,time:Long):Int{
        rim=radius>=.675f
        travel=0f;level=0f;vx=0f;vy=0f
        soaking=!rim
        if(rim)lastHit=time
        return if(rim)8 else 2
    }
    fun move(radius:Float,dx:Float,dy:Float,dt:Float,time:Long):Int{
        val d=hypot(dx,dy)
        if(radius>=.692f){
            level=0f;travel=0f
            soaking=false
            val hit=!rim && time-lastHit>190
            rim=true
            if(hit){lastHit=time;return 8}
            return 0
        }
        if(rim && radius<.625f){
            rim=false
            travel=0f
            vx=0f;vy=0f
            return 2
        }
        if(rim || d<.002f){level=0f;return 0}
        travel+=d
        val reversal=if(dx*vx+dy*vy<0f).15f else 0f
        vx=dx;vy=dy
        val speed=d*1000/dt.coerceIn(5f,96f)
        level=if(travel<.028f)0f else ((speed-.22f)/7f+reversal).coerceIn(0f,1f)
        return 0
    }
}

// All samples share the original 24 kHz paper voice clock. No media player,
// decoder, or buffer allocation on pointer moves.
internal class DeskSamples(bytes:ByteArray){
    private val clips=arrayOfNulls<ShortArray>(13)
    init{
        val src=ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        while(src.hasRemaining()){
            val i=src.int;val count=src.int
            val clip=ShortArray(count)
            src.asShortBuffer().get(clip)
            src.position(src.position()+2*count)
            if(i==8)for(j in clip.indices)clip[j]=(clip[j]*.52f).toInt().toShort()
            clips[i]=clip
        }
    }
    private var body:ShortArray?=null
    private var index=0
    private var trail:ShortArray?=null
    private var release=0
    private var fade=0
    private var flow=0f
    private var wave=0f
    private var hair=0f
    private var rimPosition=0f
    private var rimPitch=1f
    private var rimDecay=1f
    private var rimGain=0f
    fun trigger(id:Int){
        if(id in 20..31){
            val pair=pairs[(id-20)/2]
            val ru=id==23
            rimPitch=if(ru)1.02f else pair.pitch*(if(id%2==1)1.045f else 1f)
            val decay=if(ru).78f else pair.decay
            rimDecay=exp(-5f/(24000f*decay))
            rimGain=if(pair==pairs[4]).86f else 1f
            rimPosition=0f
            return
        }
        val c=clips.getOrNull(id)?:return
        if(body!=null){trail=body;release=index;fade=336}
        body=c;index=0
    }
    val active get()=rimGain>0f || body!=null || fade>0 || flow>.0002f
    fun next(level:Float,friction:Float):Float{
        var out=0f
        if(rimGain>0f){
            val clip=clips[8]!!
            val i=rimPosition.toInt()
            out=mix(clip[i].toFloat(),clip[i+1].toFloat(),rimPosition-i)*rimGain
            rimPosition+=rimPitch;rimGain*=rimDecay
            if(rimPosition>=clip.size-1 || rimGain<.0008f)rimGain=0f
        }
        val c=body
        if(c!=null){
            out+=c[index++].toFloat()
            if(index>=c.size)body=null
        }
        val old=trail
        if(old!=null && fade>0){
            if(release<old.size)out+=old[release++]*min(1f,fade/336f)
            fade--
        }
        flow+=(level-flow)*if(level>flow).003f else .00091f
        if(flow>.0002f){
            val a=clips[10]!!
            out+=a[wave.toInt()]*sqrt(flow)*1.04f
            wave+=.74f+.49f*flow
            if(wave>=a.size)wave-=a.size
        }
        if(friction>.0001f){
            val a=clips[11]!!
            out+=a[hair.toInt()]*friction*1.23f
            hair+=.71f+friction
            if(hair>=a.size)hair-=a.size
        }
        return out/16384f
    }
}
