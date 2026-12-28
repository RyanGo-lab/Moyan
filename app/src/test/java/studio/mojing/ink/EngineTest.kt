package studio.mojing.ink

import org.junit.Test
import org.junit.Assert.*
import java.io.*
import java.nio.*
import kotlin.math.*

class EngineTest {
    private val out=File("build/proofs").apply{mkdirs()}
    private fun mesh(s:Stroke):FloatArray{
        val m=Mesh()
        val sim=BristleSimulator(s)
        s.path.forEach{sim.feed(it,m)}
        val a=FloatArray(m.buffer.position())
        m.buffer.flip();m.buffer.get(a)
        return a
    }
    @Test fun deterministic(){
        for(i in listOf(0,1,2,3,4,5,6,7,8,9,10)){
            val work=scene(i)
            work.lines.forEachIndexed{j,s->
                val a=mesh(s)
                assertTrue("scene $i/$j",a.size>30 && a.all{it.isFinite()})
                assertArrayEquals(a,mesh(s),0f)
                val b=ByteBuffer.allocate(a.size*4).order(ByteOrder.LITTLE_ENDIAN)
                b.asFloatBuffer().put(a)
                File(out,"mesh-$i-$j.bin").writeBytes(b.array())
            }
        }
    }
    @Test fun permanentExercise(){
        yong().lines.forEachIndexed{i,s->
            val a=mesh(s)
            assertTrue(a.all{it.isFinite()})
            val b=ByteBuffer.allocate(a.size*4).order(ByteOrder.LITTLE_ENDIAN)
            b.asFloatBuffer().put(a)
            File(out,"mesh-11-$i.bin").writeBytes(b.array())
        }
    }
    @Test fun instruments(){
        val s=scene(2).lines.first()
        assertEquals(7,(0..6).map{mesh(s.copy(cfg=Settings(it))).contentHashCode()}.toSet().size)
        assertNotEquals(mesh(s.copy(cfg=s.cfg.copy(bleed=0f))).contentHashCode(),mesh(s).contentHashCode())
        val sim=BristleSimulator(s)
        val m=Mesh()
        s.path.forEach{sim.feed(it,m)}
        assertTrue(sim.ink in 0f..0.99f)
        assertTrue(sim.water<s.water)
    }
    @Test fun wash(){
        for(dir in listOf(-1,1)){
            val v=LiquidSimulation(true)
            for(j in 0..30){
                val a=j*.135f
                v.touch(dir*cos(a)*.36f,sin(a)*.36f,-dir*.06f*sin(a),.06f*cos(a),.48f)
                v.step()
                if(j in listOf(0,10,30))File(out,"liquid-$dir-$j.bin").writeBytes(ByteArray(v.pixels.remaining()).also{v.pixels.duplicate().get(it)})
            }
            assertTrue(v.dye.sum()>1)
            assertTrue(v.dye.all{it in 0f..1f})
            repeat(260){v.step()}
            assertEquals(0,v.remaining)
            assertTrue(v.dye.sum()>0)
            v.reset();assertEquals(0f,v.dye.sum(),0f)
        }
        val v=LiquidSimulation(false)
        for(i in 0..14){v.touch(.39f+i*.028f,-.53f+i*.035f,.08f,.04f,0f);v.step()}
        File(out,"dip.bin").writeBytes(ByteArray(v.pixels.remaining()).also{v.pixels.duplicate().get(it)})
    }
    @Test fun playback(){
        val s=scene(0).lines
        val out=ArrayList<Sample>()
        val end=ReplayEngine.duration(s)
        var from=-1L
        while(from<end){
            ReplayEngine.range(s,from,from+29){_,p->out.addAll(p)}
            from+=29
        }
        assertEquals(s.flatMap{it.path},out)
        val h=HistoryManager()
        h.change(s);h.change(emptyList());h.back();assertEquals(s,h.lines);h.forward();assertTrue(h.lines.isEmpty())
    }
    @Test fun camera(){
        val a=Area(73,51,1420,1123)
        val p=Page()
        val c=Camera(-97f,54f,2.2f,.4f)
        val (x,y)=c.map(502f,614f,p,a)
        val u=(x-p.w/2)*c.scale(p,a)
        val v=(y-p.h/2)*c.scale(p,a)
        assertEquals(502f,a.x+a.w*.5f+c.dx+u*cos(c.rotation)-v*sin(c.rotation),.001f)
        assertEquals(614f,a.y+a.h*.5f+c.dy+u*sin(c.rotation)+v*cos(c.rotation),.001f)
    }
    @Test fun layers(){
        val a=Layers(enabled=true,active=1,locked=2)
        assertFalse(a.canWrite())
        assertTrue(a.copy(active=0).canWrite())
        assertFalse(a.copy(locked=0,hidden=2).canWrite())
        assertEquals(0f,a.copy(hidden=1).alpha(0),0f)
        assertEquals(.48f,a.copy(second=.48f).alpha(1),0f)
    }
    @Test fun sustained(){
        val s=scene(0).lines.last().copy(infinite=true)
        val buffer=Mesh()
        val sim=BristleSimulator(s)
        repeat(10000){i->
            val p=Sample(700+300*sin(i*.016f),800+490*cos(i*.022f),i*8L,.55f,.3f,.8f)
            buffer.clear()
            sim.feed(p,buffer)
            assertTrue(buffer.buffer.position()>0)
        }
        assertEquals(1f,sim.ink,0f)
        assertTrue(buffer.buffer.capacity()<200000)
    }
    @Test fun persistence(){
        val s=scene(8).lines
        val buf=ByteArrayOutputStream()
        ObjectOutputStream(buf).use{it.writeObject(s)}
        assertEquals(s,ObjectInputStream(buf.toByteArray().inputStream()).use{it.readObject()})
    }
}
