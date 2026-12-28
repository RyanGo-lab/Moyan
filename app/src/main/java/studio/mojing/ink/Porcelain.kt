package studio.mojing.ink
import kotlin.math.*

/** Fixed 1/60 s film step on the sampled paraboloid. Outward normal is the
 * normal of z(r); the tangential part of -g points toward the pool. */
class WallFilm(val n:Int){
    private val count=n*n
    val radius=FloatArray(count)
    val height=FloatArray(count)
    val surfaceGradient=FloatArray(count)
    val normalX=FloatArray(count)
    val normalY=FloatArray(count)
    val surfaceVelocity=FloatArray(count)
    val filmThickness=FloatArray(count)
    val pigmentMass=FloatArray(count)
    val wetness=FloatArray(count)
    val residualPigment=FloatArray(count)
    val opacity=FloatArray(count)
    private val mobility=FloatArray(count)
    private val delta=FloatArray(count)
    private val massDelta=FloatArray(count)
    private val indices:IntArray
    var viscosity=1.14f
    var adhesion=.041f
    var surfaceTension=.082f
    var contactAngle=.56f
    var supplied=0f
    var returned=0f
    init {
        for(k in 0 until count){
            val x=(k%n+.5f)*2/n-1;val y=(k/n+.5f)*2/n-1
            val r=hypot(x,y)
            radius[k]=r
            val t=((r-.59f)/.34f).coerceIn(0f,1f)
            val a=atan2(y,x)
            mobility[k]=1f+.17f*sin(a*18f+3f*r)+.12f*cos(a*37f-6f*r)+.08f*sin(a*61f+13f*r)
            height[k]=.021f*r*r+.17f*t*t
            val slope=.042f*r+t
            surfaceGradient[k]=slope
            val scale=-slope/max(.001f,r)/sqrt(1+slope*slope)
            normalX[k]=x*scale
            normalY[k]=y*scale
        }
        indices=(0 until count).filter{radius[it] in .643f.. .943f}.toIntArray()
    }
    fun clear(){
        for(a in arrayOf(filmThickness,pigmentMass,surfaceVelocity,wetness,residualPigment,opacity))a.fill(0f)
        supplied=0f;returned=0f
    }
    fun deposit(x:Float,y:Float,width:Float,volume:Float,concentration:Float){
        if(volume<=0f || hypot(x,y)<.643f-width || hypot(x,y)>.95f+width)return
        val px=(x+1)*n*.5f;val py=(y+1)*n*.5f
        val reach=ceil(width*n*.5f).toInt()
        for(j in max(1,py.toInt()-reach)..min(n-2,py.toInt()+reach))
            for(i in max(1,px.toInt()-reach)..min(n-2,px.toInt()+reach)){
                val k=j*n+i
                if(radius[k] !in .643f.. .943f)continue
                val dr=((i+.5f-px).let{it*it}+(j+.5f-py).let{it*it})/(width*width*n*n*.25f)
                if(dr>=1)continue
                val add=min(3.4f-filmThickness[k],volume*(1-dr)*(1-dr)*(.9f+.1f*sin(i*1.8f+j*2.73f))).coerceAtLeast(0f)
                filmThickness[k]+=add;wetness[k]=1f
                pigmentMass[k]+=add*concentration;supplied+=add*concentration
            }
    }
    fun step(wave:FloatArray){
        val h=filmThickness
        for(k in indices){
            val thickness=h[k]
            if(thickness<.00001f)continue
            val nx=normalX[k];val ny=normalY[k]
            val gradient=surfaceGradient[k]
            val gravity=gradient/(1+gradient*gradient)
            val mobile=max(0f,thickness-adhesion*(1+contactAngle))
            val speed=gravity*mobility[k]*(.06f+mobile*1.68f)/(viscosity+.68f*mobile)
            val velocity=mix(surfaceVelocity[k],speed,.23f).coerceIn(0f,.68f)
            surfaceVelocity[k]=velocity
            val partial=velocity*mobile/(abs(nx)+abs(ny)+.0001f)
            val share=pigmentMass[k]/thickness
            var budget=thickness
            for(side in 0..3){
                val j=when(side){0->k-1;1->k+1;2->k-n;else->k+n}
                if(radius[j]>.943f)continue
                val projection=when(side){0->-nx;1->nx;2->-ny;else->ny}
                val downhill=partial*max(0f,projection)
                val curvature=thickness-h[j]
                val capillary=surfaceTension*max(0f,curvature-.025f)*(.38f+wetness[j]*.62f)
                val q=min(budget,downhill+capillary)
                budget-=q
                if(q<=0f)continue
                val m=q*share
                delta[k]-=q;massDelta[k]-=m
                if(radius[j]<.643f){
                    returned+=m
                    wave[j]=(wave[j]+q*.125f).coerceAtMost(.8f)
                }else{delta[j]+=q;massDelta[j]+=m}
            }
        }
        for(k in indices){
            h[k]=max(0f,h[k]+delta[k]);delta[k]=0f
            val mass=max(0f,pigmentMass[k]+massDelta[k]);massDelta[k]=0f
            val stain=mass*if(h[k]<.115f).036f else .00044f
            residualPigment[k]+=stain; pigmentMass[k]=mass-stain
            h[k]*=if(h[k]<.115f).969f else .9985f
            wetness[k]=max(min(1f,h[k]*3),wetness[k]*.988f)
            val optical=pigmentMass[k]*3.6f+residualPigment[k]*(.16f+wetness[k]*1.17f)
            opacity[k]=1f-1f/(1f+optical*(1+optical))
        }
    }
}
