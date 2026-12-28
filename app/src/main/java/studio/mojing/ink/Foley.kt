package studio.mojing.ink

import android.media.*
import android.os.SystemClock
import kotlin.math.*

// Two bands of filtered noise. The lower band follows the fibres and the
// higher band adds pressure-dependent paper rasp without a repeating sample.
class PaperVoice {
    private var low=0f
    private var band=0f
    private var fine=0f
    private var volume=0f
    private var grain=0f
    fun sample(n:Float,level:Float,cut:Float):Float{
        grain+=(abs(n)-grain)*.006f
        volume+=(level-volume)*.008f
        low+=(n-low)*.027f
        band+=(n-band)*cut
        fine+=(n-fine)*.77f
        return ((band-low)+(fine-band)*cut*.37f)*volume*(.52f+grain)
    }
}

fun paperVoice(speed:Float,p:Float,pen:Int,grain:Float,erase:Boolean,water:Float,volume:Float):Pair<Float,Float>{
    val rate=speed.coerceIn(0f,12f)
    val pace=rate/(rate+.85f)
    val pressure=p.coerceIn(0f,1f)
    val damp=if(pen<4 && !erase)water.coerceIn(0f,1f) else 0f
    val cut=when{erase->.14f;pen>=4->.44f+.18f*pace;else->.17f+.09f*grain+.085f*pace-.085f*damp}
    val force=(.15f+.27f*pressure)*(.6f+.4f*grain)*sqrt(pace)
    return cut to force*volume*(if(erase).48f else if(pen>=4).64f else 1f-.31f*damp)
}

// One-shot resonances at 24 kHz. A dip is a short viscous contact,
// a rinse has two rising bubbles and a longer wash against the rim.
internal class VesselVoice{
    private var low=0f
    private var mid=0f
    fun sample(e:Int,t:Float,k:Float,n:Float):Float{
        if(e==0 || t>.44f)return 0f
        mid+=(n-mid)*.38f
        low+=(mid-low)*.064f
        val noise=mid-low
        fun drop(at:Float,f:Float,glide:Float,damp:Float):Float{
            val u=t-at
            if(u<0f)return 0f
            val a=u*6.283185f*k*(f+glide*u)
            return (sin(a)+.19f*sin(2.03f*a))*exp(-u*damp)*min(1f,680*u)
        }
        fun gust(at:Float,w:Float):Float{
            val x=(t-at)/w
            return exp(-x*x)
        }
        val v=when(e){
            1,2,6,7->{
                val clear=e==2 || e==7
                val pour=e>=6
                val rim=.081f*drop(0f,if(clear)2320f else 1730f,0f,23f)+.032f*drop(0f,3470f,0f,39f)
                val dip=if(clear).31f*drop(.013f,490f,2450f,24f)+.19f*drop(.096f,740f,3200f,33f)
                    else .37f*drop(.006f,284f,1050f,28f)+.13f*drop(.055f,421f,1120f,41f)
                val swish=if(clear)noise*(.51f*gust(.048f,.035f)+.29f*gust(.139f,.057f))
                    else (low+.29f*noise)*.73f*gust(.044f,.039f)
                val tail=if(pour).21f*drop(.18f,if(clear)830f else 365f,1620f,29f)+noise*.57f*gust(.23f,.082f) else 0f
                rim+dip+swish+tail
            }
            3->.19f*drop(0f,915f,0f,52f)+.075f*drop(0f,1680f,0f,50f)+n*.08f*exp(-t*65)
            4->noise*(.73f*gust(.052f,.031f)+.39f*gust(.148f,.044f))+low*.67f*gust(.148f,.038f)
            5->.66f*drop(0f,147f,-80f,55f)+.32f*noise*exp(-t*56)
            else->0f
        }
        return v*min(1f,930*t)*min(1f,(.44f-t)*33f)
    }
}
internal fun deskPcm(rub:Float,effect:Float):Short{
    val a=.76f*rub+.54f*effect
    return (30500*a/(1f+abs(a))).roundToInt().toShort()
}

// A pressure-driven stream of filtered friction noise and decaying resonances.
class Foley(private val host:android.content.Context) {
    @Volatile private var stirUntil=0L
    @Volatile private var current=0f

    @Volatile var vesselVolume=.82f
    fun stir(amount:Float){
        current=amount
        stirUntil=if(amount>0f)SystemClock.elapsedRealtime()+78 else 0
        if(amount>0f)start()
    }


    @Volatile private var until=0L
    @Volatile private var gain=0f
    @Volatile private var tone=.26f
    private val gate=Object()
    @Volatile private var event=0
    @Volatile private var alive=true
    private var thread:Thread?=null
    @Volatile private var soft=false
    fun lift(){until=0L}
    fun stroke(speed:Float,p:Float,pen:Int,grain:Float,erase:Boolean,water:Float,volume:Float){
        val (cut,level)=paperVoice(speed,p,pen,grain,erase,water,volume)
        if(level<.001f){lift();return}
        soft=true;tone=cut;gain=level
        until=SystemClock.elapsedRealtime()+48
        start()
    }
    fun rub(speed:Float,p:Float,pen:Int,grain:Float,erase:Boolean) {
        soft=false
        tone=when{erase->.145f;pen>=4->.57f;else->.19f+.1f*grain}
        gain=(.055f+.15f*p.coerceIn(0f,1f))*min(speed,2f)*(.62f+.43f*grain)
        until=SystemClock.elapsedRealtime()+52
        start()
    }
    fun effect(e:Int){event=e;start()}
    private fun start(){
        if(thread!=null){synchronized(gate){gate.notifyAll()};return}
        thread=kotlin.concurrent.thread(isDaemon=true,name="Paper sound"){
            runCatching{
                val library=DeskSamples(host.resources.openRawResource(R.raw.desk).use{it.readBytes()})
                val min=AudioTrack.getMinBufferSize(24000,AudioFormat.CHANNEL_OUT_MONO,AudioFormat.ENCODING_PCM_16BIT)
                val track=AudioTrack.Builder().setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION).build())
                    .setAudioFormat(AudioFormat.Builder().setSampleRate(24000).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).setEncoding(AudioFormat.ENCODING_PCM_16BIT).build())
                    .setBufferSizeInBytes(max(min,2048)).build()
                try{
                val b=ShortArray(288)
                val r=java.util.Random()
                val voice=PaperVoice();val bowl=VesselVoice()
                var lower=0f;var a=0f;var f=0f;var t=0f;var e=0;var k=0f
                while(alive) {
                    if(event!=0){
                        val cmd=event;event=0
                        if(cmd in 3..5){e=cmd;t=0f;k=.95f+r.nextFloat()*.1f}
                        else library.trigger(cmd)
                    }

                    val flow=if(SystemClock.elapsedRealtime()<stirUntil)current else 0f
                    val target=if(SystemClock.elapsedRealtime()<until)gain else 0f
                    if(flow==0f && !library.active && target==0f && a<.001f && (e==0 || t>.45f)){
                        if(track.playState==AudioTrack.PLAYSTATE_PLAYING)track.pause()
                        synchronized(gate){
                            if(alive && event==0 && SystemClock.elapsedRealtime()>=max(until,stirUntil))gate.wait()
                        }
                        continue
                    }
                    if(track.playState!=AudioTrack.PLAYSTATE_PLAYING)track.play()
                    val silk=soft;val cutoff=tone
                    for(i in b.indices){
                        val n=r.nextFloat()*2-1
                        a+=(target-a)*.012f
                        f+=(n-f)*tone
                        lower+=(f-lower)*.048f
                        val fx=bowl.sample(e,t,k,n)+library.next(flow,a)*vesselVolume
                        val rub=if(silk)voice.sample(n,target,cutoff) else (f-lower)*a
                        b[i]=deskPcm(rub*.72f,fx);if(t<.46f)t+=1f/24000
                    }
                    track.write(b,0,b.size)
                }
                }finally{track.release()}
            }
        }
    }
    fun stop(){alive=false;synchronized(gate){gate.notifyAll()}}
}
