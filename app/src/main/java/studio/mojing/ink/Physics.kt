package studio.mojing.ink

import java.io.Serializable
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.*

val pens = listOf("小楷","中楷","大楷","斗笔","钢笔","中性笔","铅笔")
val papers = listOf("毛边纸","生宣","洒金红宣","半熟宣","熟宣","蝉翼笺","竹料纸","豆青笺","桃花笺","云母笺","洒金素宣","仿古洒金","烟青绢","月白云笺","星河金笺")
val everydayPapers=listOf(1,3,4,0,2,10)
val studioPapers=listOf(12,13,14,5,6,7,8,9,11)
val colors = listOf("墨黑","朱红","靛蓝","赭石","石绿","流金")
val palette = intArrayOf(0xff100f12.toInt(),0xffbc2b22.toInt(),0xff20416a.toInt(),0xff925035.toInt(),0xff197360.toInt(),0xffffdc58.toInt())
fun mix(a:Float,b:Float,t:Float) = a+(b-a)*t
fun pigment(a:Int,b:Int,t:Float):Int {
    var c = -0x1000000
    for(i in 0..16 step 8) {
        val u = (a shr i and 255)+1f
        val v = (b shr i and 255)+1f
        c = c or ((u.pow(1-t)*v.pow(t)-1).roundToInt().coerceIn(0,255) shl i)
    }
    return c
}
data class Paper(val drag:Float,val absorb:Float,val grain:Float,val dry:Float)
val stock = listOf(Paper(.68f,.38f,.81f,4.3f),Paper(.82f,.93f,1f,2.8f),
    Paper(.49f,.25f,.64f,7.6f),Paper(.37f,.46f,.43f,5.2f),
    Paper(.26f,.19f,.32f,7.4f),Paper(.29f,.23f,.49f,6.7f),
    Paper(.73f,.62f,1.16f,3.8f),Paper(.46f,.38f,.62f,5.6f),
    Paper(.48f,.41f,.64f,5.4f),Paper(.28f,.27f,.53f,6.9f),
    Paper(.57f,.57f,.78f,4.5f),Paper(.58f,.43f,.91f,5.8f),
    Paper(.56f,.27f,.81f,6.4f),Paper(.29f,.21f,.39f,7f),Paper(.44f,.25f,.64f,6.6f))
data class Nib(val size:Float,val clusters:Int,val spring:Float,val belly:Float,val split:Float,val reserve:Float)
val nibs = listOf(Nib(25f,13,.82f,.56f,.13f,980f),Nib(55f,23,.58f,.83f,.26f,1910f),
    Nib(108f,32,.39f,1.08f,.35f,3120f),Nib(204f,46,.29f,1.14f,.61f,4600f),
    Nib(9f,2,.92f,.42f,.05f,18000f),Nib(6f,1,1f,.2f,0f,50000f),Nib(15f,9,.95f,.5f,.43f,14000f))
data class Settings(val pen:Int=1,val size:Float=nibs[pen].size,val gamma:Float=.83f,
    val stiffness:Float=nibs[pen].spring,val load:Float=1f,val water:Float=.41f,
    val scratch:Float=.36f,val smooth:Float=.22f,val bleed:Float=.55f,val engine:Int=0,val finish:Int=0,
    val flatness:Float=0f,val nibAngle:Float=0f,
    val cell:Float=0f,val wash:Float=0f,val pivot:Float=0f,val bloom:Float=0f,val flowRevision:Int=if(engine==0)0 else 1,
    val rinse:Float=0f):Serializable {
    companion object { private const val serialVersionUID:Long=-1390420828644983100L }
}
data class Sample(val x:Float,val y:Float,val ms:Long,val pressure:Float=-1f,
    val tilt:Float=0f,val azimuth:Float=0f,val speed:Float=0f,val heading:Float=0f,
    val tool:Int=0,val end:Boolean=false):Serializable
data class Stroke(val cfg:Settings,val tone:Int,val ink:Float,val water:Float,val paper:Int,
    val erase:Boolean=false,val infinite:Boolean=false,val id:Long=System.nanoTime(),
    val path:ArrayList<Sample> = arrayListOf(),val layer:Int=0):Serializable

object StrokeSampler {
    fun measure(p:Sample, prev:Sample?):Sample {
        if(prev==null)return p
        val dx=p.x-prev.x
        val dy=p.y-prev.y
        return p.copy(speed=hypot(dx,dy)/max(1L,p.ms-prev.ms),heading=atan2(dy,dx))
    }
}
object StrokePredictor {
    fun preview(a:Sample,b:Sample):Sample {
        val f=min(1f,5f/max(1L,b.ms-a.ms))
        return b.copy(x=b.x+(b.x-a.x)*f,y=b.y+(b.y-a.y)*f,ms=b.ms+5)
    }
}

// Interleaved swept-ribbon triangles. No disc stamps, no saved predicted points.
class Mesh {
    var buffer=ByteBuffer.allocateDirect(65536).order(ByteOrder.nativeOrder()).asFloatBuffer()
    fun vertex(x:Float,y:Float,u:Float,opacity:Float,grain:Float) {
        if(buffer.remaining()<5) {
            val b=ByteBuffer.allocateDirect(buffer.capacity()*8).order(ByteOrder.nativeOrder()).asFloatBuffer()
            buffer.flip()
            b.put(buffer)
            buffer=b
        }
        buffer.put(x).put(y).put(u).put(opacity).put(grain)
    }
    fun clear() { buffer.clear() }
}
private class Tuft(val lateral:Float,val depth:Float,val bias:Float,val resilience:Float) {
    var bendX=0f
    var bendY=0f
    var local=1f
    var ax=0f
    var ay=0f
    var bx=0f
    var by=0f
    var alpha=0f
}
class LegacyBrush(val stroke:Stroke) {
    private val c=stroke.cfg
    private val n=nibs[c.pen]
    private val paper=stock[stroke.paper]
    private val rng=java.util.Random(stroke.id)
    private val count=if(stroke.erase)1 else n.clusters
    private val hairs=Array(count){ i ->
        val u=(i+.5f)*2/count-1
        Tuft(u,(rng.nextFloat()*2-1)*sqrt(1-u*u),rng.nextFloat(),.93f+.14f*rng.nextFloat())
    }
    var ink=stroke.ink
    var water=stroke.water
    var spread=0f
    var skew=0f
    var speed=0f
    var centerX=0f
    var centerY=0f
    private var last:Sample?=null
    private var sx=0f
    private var sy=0f
    private var direction=0f
    private var travel=0f
    private var pool=0f
    private val soft=c.pen<4 && !stroke.erase
    private fun sweep(m:Mesh,x:Float,y:Float,dx:Float,dy:Float,p:Float,dt:Float,s:Sample,first:Boolean) {
        val dist=hypot(dx,dy)
        speed=mix(speed,dist/max(.1f,dt),1-exp(-dt/17))
        val pace=min(1f,speed/3.9f)
        val flex=1-c.stiffness
        val press=if(p<0f) .65f-.39f*pace else p.coerceIn(0f,1f).pow(c.gamma)
        val touch=if(stroke.erase || c.gamma==0f)1f else when(c.pen) {
            4 -> .55f+.45f*press
            5 -> .9f+.1f*press
            6 -> .32f+.46f*press+.38f*s.tilt
            else -> (.033f+press*(.86f+.31f*flex))*(1-.22f*pace)
        }
        if(first) {
            direction=if(s.tilt>.04f)s.azimuth-1.57f else -.4f
            spread=touch*(if(soft).38f else 1f)
        }
        val lag=1-exp(-(dt+dist*.6f)/(2+flex*14*paper.drag))
        spread=mix(spread,touch,lag)
        if(dist>.0001f) {
            val delta=atan2(dy,dx)-direction
            val turn=atan2(sin(delta),cos(delta))
            direction+=turn*(1-exp(-dist/(.55f+c.size*spread*(.06f+.28f*flex))))
        }
        skew=if(soft) sin(s.azimuth-direction-1.57f)*sin(s.tilt) else 0f
        val angle=when {
            c.pen==4 && !stroke.erase -> -.82f+.18f*direction
            else -> direction+skew*.57f
        }
        val ex=cos(angle)
        val ey=sin(angle)
        if(soft)pool=if(dist<.3f)min(1f,pool+dt/440f) else pool*exp(-dist*.083f)
        val r=max(.055f,c.size*.5f*spread*(1+.28f*abs(skew))*(1+pool*paper.absorb*water*.48f))
        val drag=if(soft)r*paper.drag*(.26f+.65f*flex)*min(1f,speed*2) else 0f
        centerX=x-drag*cos(direction)
        centerY=y-drag*sin(direction)
        travel+=dist
        val soak=if(soft)paper.absorb*(.4f+water) else .08f
        val lost=(dist+.21f*dt)*(.2f+spread)*(.48f+soak)*sqrt(c.size/n.size)/n.reserve
        if(soft && !stroke.infinite && !first) {
            ink=max(0f,ink-lost)
            water=max(0f,water-lost*.55f)
        }
        val dry=if(soft) ((1-ink)*.77f+(1-water)*.25f+pace*c.scratch*.95f).coerceIn(0f,1f) else 0f
        val grain=when {
            stroke.erase -> 0f
            c.pen==6 -> .46f+.42f*(1-press)
            soft -> dry*.51f*paper.grain
            else -> .02f
        }
        for(h in hairs) {
            val q=h.lateral
            val fringe=abs(q)
            val cohesion=(1f-dry*dry).coerceIn(.05f,1f)
            val split=if(soft)n.split*dry*dry*(.54f*sin(travel/79f+q*8)+.46f*sin(travel/(38+45*h.bias)+h.bias*20)) else 0f
            val side=r*(q+split*.16f+skew*h.depth*(.34f-.29f*cohesion))
            val along=r*(n.belly*h.depth*(.43f-.34f*cohesion)-.25f*q*q+skew*q)
            val response=min(1f,lag*h.resilience)
            h.bendX=mix(h.bendX,if(soft) -drag*h.depth*(.57f-.45f*cohesion)+along else 0f,response)
            h.bendY=mix(h.bendY,side,if(first || !soft)1f else response)
            val cx=centerX+ex*h.bendX-ey*h.bendY
            val cy=centerY+ey*h.bendX+ex*h.bendY
            h.local=mix(h.local,ink, min(1f,dt*.065f*h.resilience))
            val contact=((h.local*1.1f+.46f-dry*(.18f+.95f*h.bias+fringe*.23f)+split*.25f)*4).coerceIn(0f,1f)
            val a=when {
                stroke.erase -> 1f
                c.pen==6 -> .19f+.52f*press
                !soft -> .95f
                else -> (.99f-water*water*.51f)*(1-.19f*fringe)*contact*min(1f,ink*5)*(.91f+.09f*h.bias)
            }
            val w=if(count==1)r else max(.22f,r/count*(if(soft)3.55f-dry*1.71f else 1.72f))*(if(soft)1f+c.bleed*paper.absorb*.42f+min(.78f,dt*.03f)*(1-pace) else 1f)
            val ax=cx-ey*w
            val ay=cy+ex*w
            val bx=cx+ey*w
            val by=cy-ex*w
            if(first) {
                h.ax=ax-ex*r*.32f
                h.ay=ay-ey*r*.32f
                h.bx=bx-ex*r*.32f
                h.by=by-ey*r*.32f
                h.alpha=a*.88f
            }
            if(a>0 || h.alpha>0) {
                m.vertex(h.ax,h.ay,1f,h.alpha,grain)
                m.vertex(h.bx,h.by,-1f,h.alpha,grain)
                m.vertex(ax,ay,1f,a,grain)
                m.vertex(ax,ay,1f,a,grain)
                m.vertex(h.bx,h.by,-1f,h.alpha,grain)
                m.vertex(bx,by,-1f,a,grain)
            }
            h.ax=ax;h.ay=ay;h.bx=bx;h.by=by;h.alpha=a
        }
    }
    fun feed(s:Sample,m:Mesh) {
        val prev=last
        last=s
        if(prev==null) {
            sx=s.x;sy=s.y
            sweep(m,sx,sy,0f,0f,s.pressure,1f,s,true)
            return
        }
        val dt=(s.ms-prev.ms).coerceIn(1,120).toFloat()
        val follow=if(s.end)1f else (1-c.smooth*.86f*exp(-s.speed*.65f))
        val dx=(s.x-sx)*follow
        val dy=(s.y-sy)*follow
        val len=hypot(dx,dy)
        val steps=ceil(max(dt/10,len/max(1.6f,c.size*.095f))).toInt().coerceIn(1,320)
        for(i in 1..steps) {
            sx+=dx/steps;sy+=dy/steps
            val t=i.toFloat()/steps
            val p=if(s.end && soft && len>1 && speed>.3f) mix(if(prev.pressure<0).44f else prev.pressure,0f,t)
                  else if(s.pressure<0)-1f else mix(max(0f,prev.pressure),s.pressure,t)
            sweep(m,sx,sy,dx/steps,dy/steps,p,dt/steps,s,false)
        }
        if(s.end && soft && c.gamma!=0f && speed>.58f) {
            val length=min(c.size*.31f,c.size*.14f*speed)*spread
            for(i in 1..5) {
                spread*=.64f
                val dx2=cos(direction)*length/5
                val dy2=sin(direction)*length/5
                sx+=dx2;sy+=dy2
                sweep(m,sx,sy,dx2,dy2,0f,2f,s,false)
            }
        }
    }
}
