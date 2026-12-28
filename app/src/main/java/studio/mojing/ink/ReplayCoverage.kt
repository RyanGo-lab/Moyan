package studio.mojing.ink

import kotlin.math.*

// Timing only. The GL stencil remains authoritative for every surviving pixel.
// Sample the swept triangles, not the configured maximum width of a brush.
internal class ReplayCoverage {
    private val mesh=Mesh()
    private class Capsule(a:Sample,b:Sample,val r:Float){
        val x=a.x;val y=a.y;val dx=b.x-x;val dy=b.y-y
        val inv=1f/max(.000001f,dx*dx+dy*dy)
        fun contains(px:Float,py:Float):Boolean{
            val u=px-x;val v=py-y
            val t=((u*dx+v*dy)*inv).coerceIn(0f,1f)
            val i=u-t*dx;val j=v-t*dy
            return i*i+j*j<=r*r
        }
    }
    fun timed(mark:Presentation.Mark):BooleanArray?{
        val stroke=mark.stroke
        if(mark.cuts.isEmpty()){
            if(stroke.infinite || stroke.cfg.pen>=4 || stroke.cfg.engine<CHARGED)return null
            // The controller may still report motion after the final pigment.
            var ink=stroke.ink
            for(i in stroke.path.indices){
                val before=ink
                ink-=stroke.cfg.drawCost(stroke.paper,stroke.path.getOrNull(i-1),stroke.path[i])
                val amount=if(i==0)ink else before
                if(chargeOpacity(amount.coerceAtLeast(0f),stroke.cfg.wash,stroke.cfg.flowRevision)<.01f)
                    return BooleanArray(stroke.path.size){it<i}
            }
            return null
        }
        val sim=BristleSimulator(stroke)
        val pitch=max(16f,mark.cuts.maxOf{it.cfg.size})
        val cells=HashMap<Int,MutableList<Capsule>>()
        fun bin(x:Float)=floor(x/pitch).toInt()
        for(c in mark.cuts){
            var a=c.path.first()
            val r=c.cfg.size*.5f
            for(b in c.path){
                val part=Capsule(a,b,r)
                for(y in bin(min(a.y,b.y)-r)..bin(max(a.y,b.y)+r))
                    for(x in bin(min(a.x,b.x)-r)..bin(max(a.x,b.x)+r))
                        cells.getOrPut(y*65537+x){ArrayList()}.add(part)
                a=b
            }
        }
        var last:Capsule?=null
        fun open(x:Float,y:Float):Boolean{
            if(last?.contains(x,y)==true)return false
            val pieces=cells[bin(y)*65537+bin(x)]?:return true
            for(i in pieces.indices)if(pieces[i].contains(x,y)){last=pieces[i];return false}
            return true
        }
        return BooleanArray(stroke.path.size){i->
            mesh.clear()
            sim.feed(stroke.path[i],mesh)
            val b=mesh.buffer
            var exposed=false
            for(j in 0 until b.position() step 15){
                if(maxOf(b[j+3],b[j+8],b[j+13])*mark.weight<.01f)continue
                val x=(b[j]+b[j+5]+b[j+10])/3
                val y=(b[j+1]+b[j+6]+b[j+11])/3
                if(open(x,y)){exposed=true;break}
                for(k in j..j+10 step 5){
                    if(open(mix(b[k],x,.08f),mix(b[k+1],y,.08f))){exposed=true;break}
                }
                if(exposed)break
            }
            exposed
        }
    }
}
