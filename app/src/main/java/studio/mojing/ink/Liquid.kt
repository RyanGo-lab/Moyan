package studio.mojing.ink

import java.nio.ByteBuffer
import kotlin.math.*

/** Cell centres are in [-1,1]². RG = slope, B = pigment, A = wiped rim. */
class LiquidSimulation(val wash:Boolean,val n:Int=112) {
    private val size=n*n
    private var u=FloatArray(size)
    private var v=FloatArray(size)
    var dye=FloatArray(size)
    private var nextU=FloatArray(size)
    private var nextV=FloatArray(size)
    private var nextD=FloatArray(size)
    private val h=FloatArray(size)
    private val wave=FloatArray(size)
    val film=WallFilm(n)
    private val curl=FloatArray(size)
    private val divergence=FloatArray(size)
    private var pressure=FloatArray(size)
    private var otherP=FloatArray(size)
    // Premultiplied pigment travels through the same field as its concentration.
    private var colors=Array(if(wash)3 else 0){FloatArray(size)}
    private var nextColors=Array(colors.size){FloatArray(size)}
    val colorPixels:ByteBuffer=ByteBuffer.allocateDirect(if(wash)size*4 else 0)
    private var retained=0f
    
    private var wallActive=false
    private val live=BooleanArray(size){i->
        hypot((i%n+.5f)*2/n-1,(i/n+.5f)*2/n-1)<.674f
    }
    var remaining=0
    var revision=0
    val pixels:ByteBuffer=ByteBuffer.allocateDirect(size*4)
    init { pack() }
    fun reset() {
        for(a in arrayOf(u,v,dye,h,wave,curl,divergence,pressure,otherP,nextU,nextV,nextD))a.fill(0f)
        for(c in colors+nextColors)c.fill(0f)
        film.clear();wallActive=false;retained=0f
        remaining=1
        pack()
    }
    fun touch(x:Float,y:Float,dx:Float,dy:Float,amount:Float,load:Float=1f,force:Float=.58f,brush:Float=55f,dt:Float=16f,tone:Int=0xff100f12.toInt()) {
        val len=hypot(dx,dy)
        val width=(.062f+sqrt(brush/55f)*.068f+force*.053f-.015f*min(2f,len*6)).coerceIn(.068f,.26f)
        val steps=ceil(len/(width*.38f)).toInt().coerceIn(1,32)
        if(hypot(x,y)+len+width>.64f && load>.002f){
            wallActive=true
            val volume=(dt.coerceIn(3f,65f)*.013f+len*5.4f)*(.73f+force)*load/steps
            for(j in 1..steps){
                val t=1-j.toFloat()/steps
                film.deposit(x-t*dx,y-t*dy,width,volume,if(wash).48f else .97f)
            }
        }
        remaining=if(wallActive)360 else if(wash)240 else 145
        val px=(x+1)*n*.5f
        val py=(y+1)*n*.5f
        val vx=(dx*n*.48f).coerceIn(-5f,5f)
        val vy=(dy*n*.48f).coerceIn(-5f,5f)
        val total=amount.coerceAtLeast(0f)*177f
        var injected=0f
        for(j in max(1,py.toInt()-25)..min(n-2,py.toInt()+25))for(i in max(1,px.toInt()-25)..min(n-2,px.toInt()+25)) {
            val k=j*n+i
            val a=i+.5f-px
            val b=j+.5f-py
            val d=a*a+b*b
            if(live[k]){
                val f=exp(-d/69)
                val swirl=(a*vy-b*vx)*.021f+.045f*sin(a*.51f+b*.33f)
                u[k]=(u[k]+f*(vx*.72f-b*swirl+a*.045f)).coerceIn(-4f,4f)
                v[k]=(v[k]+f*(vy*.72f+a*swirl+b*.045f)).coerceIn(-4f,4f)
                wave[k]=(wave[k]+.41f*(1-d/18)*exp(-d/18)).coerceIn(-1f,1f)
                if(wash && total>0f){
                    val across=(a*vy-b*vx)/max(.5f,hypot(vx,vy))
                    val line=exp(-d/16f)*(.53f+.33f*cos(2.15f*across+.18f*a)+.14f*sin(a*1.1f+b*.34f))
                    val added=min(1f-dye[k],line*total*.032f)
                    dye[k]+=added;injected+=added
                    for(channel in colors.indices)colors[channel][k]+=added*((tone shr (16-8*channel)) and 255)/255f
                }
            }
        }
        if(wash)retained+=injected
    }
    private fun sample(a:FloatArray,p:Int,x:Float,y:Float)=mix(mix(a[p],a[p+1],x),mix(a[p+n],a[p+n+1],x),y)
    fun step() {
        if(remaining<=0)return
        remaining--
        if(wallActive)film.step(wave)
        for(k in n+1 until size-n-1)if(live[k]) {
            val x=(k%n-u[k]).coerceIn(0f,n-2f)
            val y=(k/n-v[k]).coerceIn(0f,n-2f)
            var p=y.toInt()*n+x.toInt()
            if(!live[p])p=k
            val fx=x-x.toInt()
            val fy=y-y.toInt()
            curl[k]=(v[k+1]-v[k-1]-u[k+n]+u[k-n])*.5f
            val dh=h[k-1]+h[k+1]+h[k-n]+h[k+n]-4*h[k]
            wave[k]=(wave[k]+.32f*dh)*.956f
            nextU[k]=sample(u,p,fx,fy)*.972f+.045f*(h[k-1]-h[k+1])
            nextV[k]=sample(v,p,fx,fy)*.972f+.045f*(h[k-n]-h[k+n])
            val avg=(dye[k-1]+dye[k+1]+dye[k-n]+dye[k+n])*.25f
            nextD[k]=mix(sample(dye,p,fx,fy),avg,.035f)
            for(channel in colors.indices){
                val c=colors[channel]
                nextColors[channel][k]=mix(sample(c,p,fx,fy),(c[k-1]+c[k+1]+c[k-n]+c[k+n])*.25f,.035f)
            }
        }
        if(wash){
            var mass=0f
            for(k in n+1 until size-n-1)if(live[k]){
                val dx=abs(curl[k+1])-abs(curl[k-1]);val dy=abs(curl[k+n])-abs(curl[k-n])
                val spin=.13f*curl[k]/sqrt(dx*dx+dy*dy+.0001f)
                nextU[k]+=spin*dy;nextV[k]-=spin*dx
                divergence[k]=.5f*(nextU[k+1]-nextU[k-1]+nextV[k+n]-nextV[k-n])
                mass+=nextD[k]
            }
            repeat(5){
                for(k in n+1 until size-n-1)if(live[k])
                    otherP[k]=(pressure[k-1]+pressure[k+1]+pressure[k+n]+pressure[k-n]-divergence[k])*.25f
                val temp=pressure;pressure=otherP;otherP=temp
            }
            val scale=if(mass>.00001f)(retained/mass).coerceIn(.8f,1.25f) else 1f
            var actual=0f
            for(k in n+1 until size-n-1)if(live[k]){
                nextU[k]=(nextU[k]-.5f*(pressure[k+1]-pressure[k-1])).coerceIn(-4f,4f)
                nextV[k]=(nextV[k]-.5f*(pressure[k+n]-pressure[k-n])).coerceIn(-4f,4f)
                val weight=if(nextD[k]*scale>1f)1f/nextD[k] else scale
                nextD[k]=min(1f,nextD[k]*scale)
                for(channel in colors.indices)nextColors[channel][k]*=weight
                actual+=nextD[k]
            }
            retained=actual
            val prevColors=colors;colors=nextColors;nextColors=prevColors
        }
        for(i in 0 until size)h[i]=(h[i]+wave[i]).coerceIn(-2f,2f)
        var t=u;u=nextU;nextU=t
        t=v;v=nextV;nextV=t
        t=dye;dye=nextD;nextD=t
        pack()
    }
    private fun pack() {
        revision++
        pixels.clear();colorPixels.clear()
        for(k in 0 until size) {
            val fade=min(1f,remaining/32f)
            val x=if(live[k])h[k-1]-h[k+1]+u[k]*.09f else 0f
            val y=if(live[k])h[k-n]-h[k+n]+v[k]*.09f else 0f
            pixels.put((128+x*165*fade).toInt().coerceIn(0,255).toByte())
            pixels.put((128+y*165*fade).toInt().coerceIn(0,255).toByte())
            if(wash){
                val factor=255f/max(.00001f,dye[k])
                for(channel in colors.indices)colorPixels.put((colors[channel][k]*factor+.5f).toInt().coerceIn(0,255).toByte())
                colorPixels.put(if(dye[k]>.0001f) (-1).toByte() else 0.toByte())
            }
            pixels.put((255*dye[k]).toInt().toByte()).put((255*film.opacity[k]).toInt().toByte())
        }
        pixels.flip();colorPixels.flip()
    }
}
