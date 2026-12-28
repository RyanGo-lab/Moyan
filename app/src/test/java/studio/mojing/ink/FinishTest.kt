package studio.mojing.ink
import kotlin.math.*
import java.io.*
import java.nio.*
import org.junit.Test
import org.junit.Assert.*

class FinishTest {
    private val dir=File("build/proofs").apply{mkdirs()}
    @Test fun foldGrace(){
        val c=EraseClock()
        c.arm(0)
        c.expire(1000,c.revision)
        assertFalse(c.enabled)
        for(wait in listOf(100L,500L,999L,1000L,1001L,1400L)){
            c.arm(0)
            assertTrue(c.down(10,false))
            assertEquals(1000L,c.due)
            assertTrue(c.drag(710))
            assertEquals(ToolState.ERASER_ACTIVE,c.state)
            c.up(900)
            assertEquals(1710L,c.due)
            val old=c.revision
            assertEquals(wait<1000,c.down(710+wait,false))
            c.arm(5010)
            c.expire(6000,old)
            assertTrue(c.enabled)
        }
        c.stop();assertTrue(c.down(50,true));c.up(90);assertFalse(c.enabled)
        val token=c.revision;c.stop();c.arm(100)
        c.expire(1090,token);assertTrue(c.enabled)
        c.expire(1100,c.revision);assertFalse(c.enabled)
        c.arm(0)
        repeat(10){
            assertTrue(c.down(it*100L,false))
            c.up(it*100L+1)
            assertEquals(1000L,c.due)
        }
    }
    @Test fun documentScale(){
        val screen=PenSetup.preset(0,2)
        val sheet=screen.copy(screen=false)
        val p=Page(w=1600,h=1600)
        val area=Area(0,0,1200,1200)
        for(n in listOf(1,2,4,8,16)){
            val z=Camera(factor=n.toFloat(),rotation=.425f).scale(p,area)
            val w=screen.document(z,2f,Response(base=1f),2,false)
            assertEquals(2.3f,w.size*z,.0001f)
            assertEquals(1.15f,sheet.document(z,2f,Response(base=1f),2,false).size,0f)
            val line=scene(2).lines.first().copy(cfg=w)
            val data=ByteArrayOutputStream()
            ObjectOutputStream(data).use{it.writeObject(line)}
            val saved=ObjectInputStream(data.toByteArray().inputStream()).use{it.readObject()} as Stroke
            val h=HistoryManager();h.change(listOf(saved));h.back();h.forward()
            val b=BristleSimulator(h.lines.single())
            val mesh=Mesh()
            ReplayEngine.range(h.lines,-1,600000){_,samples->samples.forEach{b.feed(it,mesh)}}
            assertEquals(line,h.lines.single())
            assertTrue(b.diameter>0f)
            println("scale $n doc ${w.size} effective ${w.size*z} final ${b.diameter*z}")
        }
    }
    @Test fun geometry(){
        val names=listOf("line","circle","S","loops","retrace","reverse","micro","duplicate","same-time","spike","press","zero","tiny","turn","cross180")
        val csv=File(dir,"curves.csv").printWriter()
        csv.println("case,t,raw,normalized,filtered,speed,target,actual,spread,offset,tilt,direction,zoom")
        for((index,name) in names.withIndex()){
            val cfg=Settings(1,55f,engine=1)
            val b=BristleSimulator(Stroke(cfg,palette[0],1f,.35f,1,id=42L))
            val norm=PressureNormalizer()
            var low=200f;var high=0f
            val m=Mesh()
            for(i in 0..179){
                val t=i/179f
                val x=when(index){
                    1->300+120*cos(t*2*PI.toFloat())
                    2->300+120*sin(t*2*PI.toFloat())
                    3->300+30*sin(t*14*PI.toFloat())
                    4->120f+abs(i%40-20)*10
                    5->200f+abs(i-90)*3
                    6->300+i*.004f
                    12->300+2*sin(t*12*PI.toFloat())
                    13->min(390f,100f+i*3f)
                    14->640f-i*3f
                    else->300f
                }
                val y=when(index){
                    1->300+120*sin(t*2*PI.toFloat())
                    3->150+30*cos(t*14*PI.toFloat())+t*300
                    4,5,6->245f
                    7->40f+i/3*9f
                    12->40+i*.2f
                    13->130f+max(i-96,0)*3f
                    14->300+sin(i.toFloat())*.02f
                    else->40f+i*3
                }
                val raw=when{
                    index==9 && i%7==0->.41f
                    index==10->if(i%40<20).31f else .02f
                    index==11 && i%7==0->0f
                    else->.023f
                }
                val pressure=norm.map(raw,.38f,Response(),dt=if(index==8)1f else 8f)
                val pt=Sample(x,y,if(index==8)i/3L else i*8L,pressure,.51f,if(i%2==0)0f else 3.14f,tool=2)
                val px=b.centerX;val py=b.centerY
                b.feed(pt,m)
                for(j in 0 until m.buffer.position() step 5){
                    val vx=m.buffer[j];val vy=m.buffer[j+1]
                    val r=min(hypot(vx-px,vy-py),hypot(vx-x,vy-y))
                    assertTrue(name,r.isFinite() && r<cfg.size*.59f)
                }
                m.clear()
                if(i>=32){low=min(low,b.diameter);high=max(high,b.diameter)}
                csv.println(listOf(name,pt.ms,raw,norm.normalized,pressure,b.speed,b.goal,b.diameter,b.spread,hypot(b.centerX-x,b.centerY-y),pt.tilt,b.angle,1).joinToString(","))
            }
            if(index in listOf(0,9,11))assertTrue(name,high/low<1.08f)
            if(index==10)assertTrue(high>low*1.25f)
            println("$name $low..$high")
        }
        csv.close()
    }
    @Test fun visual(){
        fun export(name:String,m:Mesh){
            val n=m.buffer.position()
            val bytes=ByteBuffer.allocate(n*4).order(ByteOrder.LITTLE_ENDIAN)
            m.buffer.flip();bytes.asFloatBuffer().put(m.buffer)
            File(dir,"$name.bin").writeBytes(bytes.array())
        }
        for(version in 0..1){
            val m=Mesh()
            for(j in 0..4){
                val b=BristleSimulator(Stroke(Settings(1,55f,engine=version),palette[0],1f,.4f,1,id=42L))
                val n=PressureNormalizer()
                var old=-1f
                for(i in 0..179){
                    val raw=if(i%7==0 && i>5)if(j==0)0f else .41f else .023f+.0003f*(i%2)
                    val mapped=if(version==0){
                        val p=if(raw==0f).61f*(1.07f-.49f*.38f/3.8f) else if(raw<.025f)mix(.014f,.105f,raw/.025f) else mix(.61f,.99f,(raw-.14f)/.39f)
                        old=if(old<0)p else mix(p,old,.19f);old
                    }else n.map(raw,.38f,Response())
                    val dx=when(j){1->sin(i*.044f)*29;2->min(40f,i*2f-50f);3->abs(i-90)*.77f-38;else->0f}
                    b.feed(Sample(62f+j*124+dx,40+i*3f,i*8L,mapped,.51f,0f,.38f,1.57f,2,i==179),m)
                }
            }
            export("contact-$version",m)
        }
        val detail=Mesh()
        for((i,n) in listOf(1,2,4,8,16).withIndex()){
            val style=PenSetup.preset(0,2).document(.75f*n,2f,Response(base=1f),2,false)
            for(j in 0..5)for(s in yong().lines){
                val line=s.copy(cfg=style,ink=1f,infinite=true)
                val b=BristleSimulator(line,1600f/3840)
                for(sample in s.path)b.feed(sample.copy(x=75f+j*247+sample.x*.14f,y=71f+i*302+sample.y*.14f),detail)
            }
        }
        export("fine",detail)
        for(mode in 1..3){
            val m=Mesh()
            for(s in yong().lines){
                val b=BristleSimulator(s.copy(cfg=s.cfg.copy(engine=mode)))
                s.path.forEach{b.feed(it,m)}
            }
            export("yong-$mode",m)
        }
    }
}
