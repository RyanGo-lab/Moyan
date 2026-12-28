package studio.mojing.ink

import java.nio.*
import java.io.*
import org.junit.Assert.*
import org.junit.Test
import kotlin.math.*

class FlowTest{
    private val dir=File("build/proofs").apply{mkdirs()}
    private fun save(m:Mesh,name:String){
        val buf=ByteBuffer.allocate(m.buffer.position()*4).order(ByteOrder.LITTLE_ENDIAN)
        m.buffer.flip();buf.asFloatBuffer().put(m.buffer)
        File(dir,"$name.bin").writeBytes(buf.array())
    }
    @Test fun directHand(){
        val span=Settings(1,42f).flexible(Response(),true,false,2.65f)
        val classic=span.copy(flowRevision=2)
        assertEquals(classic.tipWidth(span.pivot),span.tipWidth(span.pivot),.0001f)
        assertEquals(classic.tipWidth(.01f),span.tipWidth(.01f),.0001f)
        assertTrue(span.tipWidth(.8f)>classic.tipWidth(.8f)*1.15f)
        for(c in listOf(classic,span)){
            val m=Mesh()
            fun line(block:(Float)->Triple<Float,Float,Float>){
                val sim=BristleSimulator(Stroke(c,0xff1e1917.toInt(),1f,.41f,1,infinite=true,id=703L))
                repeat(65){i->
                    val (x,y,p)=block(i/64f)
                    sim.feed(Sample(x,y,i*5L,p,.38f,.55f,end=i==64),m)
                    assertTrue(sim.diameter.isFinite())
                    if(i==64){assertEquals(x,sim.centerX,.001f);assertEquals(y,sim.centerY,.001f)}
                }
            }
            line{t->Triple(54+45*t,62+61*t,.16f+.73f*sin(2.0f*t))}
            line{t->Triple(187+232*t,109-26*t+9*sin(t*3f),.33f+.5f*abs(2*t-1).pow(2))}
            line{t->Triple(571f+38*t-93*max(0f,(t-.78f)/.22f).pow(1.5f),49+214*t-82*max(0f,(t-.8f)/.2f).pow(1.8f),.26f+.60f*sin(2.38f*t)-.58f*max(0f,(t-.8f)/.2f))}
            line{t->Triple(694+300*t,67+176*t-52*t*t,.12f+.76f*sin(2.05f*t)-.76f*max(0f,(t-.77f)/.23f))}
            save(m,"hand-"+c.flowRevision)
        }
    }
    @Test fun screenBudgets(){
        assertEquals(1792,deskResolution(900,1800,true,384))
        assertEquals(2048,deskResolution(1080,2340,false,256))
        assertEquals(2304,deskResolution(1812,2176,false,512))
        assertEquals(2560,deskResolution(1600,2560,false,512))
    }
    @Test fun compareCharges(){
        val marks=yong().lines
        for(engine in listOf(CHARGED,FLEX,CHARGED_FITTED))for(wash in listOf(0f,.78f)){
            var ink=1f;var water=if(wash==0f).41f else .86f
            val after=mutableListOf<Float>()
            val cfg=Settings(2,148f,engine=engine,flowRevision=2,cell=1600f,wash=wash)
            repeat(8){i->
                val mesh=Mesh()
                val ends=mutableListOf<Int>()
                for(s in marks){
                    val sim=BristleSimulator(s.copy(cfg=cfg,ink=ink,water=water,paper=1,infinite=false))
                    var prev:Sample?=null
                    for(q in s.path){
                        ink=max(0f,ink-cfg.drawCost(1,prev,q))
                        prev=q
                        sim.feed(q,mesh)
                    }
                    assertEquals(ink,sim.ink,.00001f)
                    water=sim.water;ends+=mesh.buffer.position()/5
                }
                after+=ink
                if(engine!=CHARGED_FITTED){
                    val name="flow-$engine-${if(wash>0)1 else 0}-$i"
                    save(mesh,name);File(dir,"$name.ends").writeText(ends.joinToString(" "))
                }
            }
            println("engine=$engine wash=$wash remaining=$after")
            assertTrue(after.toString(),after[3] in .49f.. .54f)
            assertTrue(after.toString(),after[6] in .13f.. .18f)
            assertTrue(after.toString(),after[7] in .01f.. .055f)
            val density=after.map{chargeOpacity(it,wash,2)/chargeOpacity(1f,wash,2)}
            assertEquals(1f,density[3],.02f)
            assertTrue(density[4] in .7f.. .88f)
            assertTrue(density[5] in .45f.. .69f)
            assertTrue(density[6] in .24f.. .43f)
            assertTrue(density[7] in .01f.. .10f)
            assertEquals(0f,chargeOpacity(0f,wash,2),0f)
        }
    }
    @Test fun pressAndRelease(){
        val profile=Response()
        val cfg=Settings(1,58f).flexible(profile,true,false,2.7f)
        val sim=BristleSimulator(Stroke(cfg,palette[0],1f,.41f,1,infinite=true))
        val m=Mesh()
        sim.feed(Sample(100f,100f,0,.05f),m)
        val fine=sim.diameter
        repeat(5){sim.feed(Sample(100f,100f,8L*(it+1),1f),m)}
        val heavy=sim.diameter
        assertTrue("stationary $fine $heavy",heavy>fine*3 && heavy>cfg.size*1.5f)
        repeat(38){i->sim.feed(Sample(100f+9f*i,100f,50L+i*8,1f-i/38f),m)}
        sim.feed(Sample(449f,100f,359,0f,end=true),m)
        assertTrue(sim.diameter in cfg.size*.1f..heavy*.29f)
        assertEquals(449f,sim.centerX,.001f)
        assertEquals(1f,sim.ink,0f)
        for(i in 0 until m.buffer.position())assertTrue(m.buffer[i].isFinite())
        save(m,"pressure-release")
    }
    @Test fun sameBrushCanExceedNormalWidth(){
        for(i in 0..4)for(w in listOf(7f,22f,56f,144f)){
            val r=Response.preset(i)
            val cfg=Settings(matchPen(w).brush.pen,size=w).flexible(r,true,true,2.7f)
            val ref=cfg.tipWidth(cfg.pivot)*cfg.size
            assertEquals(w,ref,.01f)
            assertTrue(cfg.tipWidth(.04f)*cfg.size in w*.43f..w*.85f)
            assertTrue(cfg.tipWidth(r.peak)*cfg.size>w*1.9f)
        }
    }
    @Test fun pressureChangesAndSampling(){
        val norm=PressureNormalizer()
        val dev=Response()
        val a=norm.map(.02f,0f,dev,flex=true)
        val b=norm.map(.8f,0f,dev,dt=16f,flex=true)
        assertTrue(a<.2f && b>.90f)
        val cfg=Settings(1,30f,engine=FLEX,cell=365f)
        fun used(n:Int):Float{
            var last:Sample?=null;var spent=0f
            repeat(n+1){i->
                val q=Sample(360f*i/n,0f,120L*i/n,.57f)
                spent+=cfg.drawCost(1,last,q);last=q
            }
            return spent
        }
        assertEquals(used(1),used(120),.00001f)
    }
}
