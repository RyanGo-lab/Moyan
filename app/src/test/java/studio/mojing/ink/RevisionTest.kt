package studio.mojing.ink
import org.junit.Test
import org.junit.Assert.*
import java.io.*
import kotlin.math.*

class RevisionTest {
    @Test fun loadFirstRelease(){
        fun read(f:String)=ObjectInputStream(javaClass.getResourceAsStream("/v1/$f")).use{it.readObject()}
        val r=read("index") as Record
        val lines=r.ids.map{read("s$it") as Stroke}
        assertEquals(12345L,r.id)
        assertEquals(scene(2).lines,lines)
    }
    @Test fun profiles(){
        val norm=PressureNormalizer()
        val p=Response()
        val a=norm.map(.025f,.3f,p)
        val b=norm.map(.14f,.3f,p)
        val c=norm.map(.58f,.3f,p)
        assertTrue(a<b && b<c)
        norm.reset()
        val finger=norm.map(-1f,1f,Response.preset(0))
        norm.reset()
        assertTrue(abs(finger-norm.map(.14f,1f,p))<.1f)
        repeat(15){norm.map(.11f,1f,p)}
        assertTrue(norm.fallback)
        assertEquals(5,(0..4).map{PressureNormalizer().map(.1f,.5f,Response.preset(it))}.distinct().size)
        val g=listOf(.025f,.14f,.46f).map{x->List(9){x}+1f}
        assertEquals(.14f,PressureNormalizer.calibrate(g,p)!!.normal,0f)
        assertNull(PressureNormalizer.calibrate(List(3){g[0]},p))
        assertEquals(p,Response.parse(p.encode(),0))
    }
    @Test fun accidentalTouch(){
        val r=RackGuard()
        fun tap(t:Long,tool:Int=1,major:Float=7f,near:Long=0)=r.accept(tool,t,85,20f,53f,1f,major,near,0)
        assertFalse(tap(2000,major=31f))
        assertFalse(tap(2200))
        assertTrue(tap(2410))
        assertFalse(tap(3200,near=3100))
        assertTrue(tap(3400,2))
        assertFalse(r.accept(1,5100,300,20f,53f,26f,8f,0,0))
    }
    @Test fun clearUndo(){
        val s=scene(2).lines
        val cmd=Stroke(Settings(),3,1f,0f,0,layer=CLEAR_LAYER,path=arrayListOf(Sample(0f,0f,0L)))
        val h=HistoryManager()
        h.load(s);h.change(s+cmd)
        assertTrue(h.lines.visibleInk().isEmpty());h.back();assertEquals(s,h.lines)
        h.forward();assertEquals(0,h.lines.visibleInk().size)
        val a=s[0].path[43]
        assertTrue(HitTest.touches(s[0],a,a,30f))
        assertFalse(HitTest.touches(s[3],a,a,30f))

        val removed=cmd.copy(layer=REMOVE_STROKE,path=arrayListOf(a.copy(ms=s[0].id)))
        assertEquals(s.drop(1),(s+removed).visibleInk())
        assertEquals(3,Layers(enabled=true).editMask(true))
        assertEquals(1,Layers(enabled=true,locked=2).editMask(true))
    }
    @Test fun layerCopiesAndReplay(){
        val lines=scene(2).lines.map{it.copy(layer=0)}
        val first=lines.first()
        val copy=first.copy(layer=COPY_LAYER,tone=0)
        val remove=first.copy(layer=REMOVE_STROKE,tone=2,path=arrayListOf(first.path.first().copy(ms=first.id)))
        val timeline=lines+copy+remove
        val marks=timeline.currentMarks()
        assertEquals(lines.size*2-1,marks.size)
        assertEquals(0,marks.single{it.id==first.id}.layer)
        val plan=timeline.resolveCuts()
        assertTrue(plan.any{it.layer==SAVE_LAYER})
        assertEquals(1,plan.count{it.layer>=0 && it.id==first.id})
        assertEquals(2,plan.count{it.layer>=0 && it.id==lines.last().id})
        val both=(lines+copy+remove.copy(tone=3)).resolveCuts()
        assertFalse(both.any{it.layer==SAVE_LAYER || it.layer>=0 && it.id==first.id})
        val merged=timeline+copy.copy(layer=MERGE)
        assertTrue(merged.currentMarks().all{it.layer==0})
        val events=mutableListOf<Sample>()
        val end=ReplayEngine.duration(merged)
        var prev=-1L
        while(prev<end){
            val t=min(end,prev+34)
            ReplayEngine.range(merged,prev,t){_,p->events.addAll(p)}
            prev=t
        }
        assertEquals(merged.flatMap{it.path},events)
    }
    @Test fun lessonsAndPressure(){
        val constant=Response().copy(constant=true)
        val n=PressureNormalizer()
        assertEquals(n.map(.02f,4f,constant),n.map(.9f,.1f,constant),0f)
        val off=Response().copy(off=true)
        assertTrue(n.map(-1f,.2f,off)>.1f)
        assertTrue(n.fallback)
        val a=lessonPage(lessons.first(),2,"")
        assertEquals(lessons.first().copy.repeat(2),a.text)
        assertEquals(2,lessons.count{it.image.isNotBlank()})
        assertEquals(23,studies.size)
        for(l in lessons){
            val p=lessonPage(l,4,"山川")
            val capacity=max(1,(p.w/(p.size*p.tracking)).toInt())*max(1,(p.h/(p.size*p.leading)).toInt())
            assertTrue(l.title,capacity>=p.text.length)
        }
    }
    @Test fun wallFlux(){
        val sim=LiquidSimulation(false)
        val f=sim.film
        val folder=File("build/proofs").apply{mkdirs()}
        fun write(i:Int){File(folder,"return-$i.bin").writeBytes(ByteArray(sim.pixels.remaining()).also{sim.pixels.duplicate().get(it)})}
        for(i in 0..46){
            val a=i*.039f-1.71f
            sim.touch(.82f*cos(a),.82f*sin(a),-.032f*sin(a),.032f*cos(a),0f)
            sim.step()
        }
        val mass=f.supplied
        assertTrue(mass>1f)
        println("supplied $mass returned ${f.returned}")
        write(0)
        val initial=f.returned
        for(i in 1..360){
            sim.step()
            if(i in listOf(36,100,210,360)){write(i);println("frame $i returned ${f.returned} left ${f.pigmentMass.sum()} residue ${f.residualPigment.sum()}")}
        }
        assertTrue(f.returned>initial && f.returned>mass*.34f)
        assertEquals(mass,f.returned+f.pigmentMass.sum()+f.residualPigment.sum(),mass*.001f)
        assertTrue(f.residualPigment.sum()>0 && f.filmThickness.all{it>=0 && it.isFinite()})
        sim.reset();assertEquals(0f,f.supplied,0f)
    }
    @Test fun colorAdvection(){
        val sim=LiquidSimulation(true)
        val out=File("build/proofs").apply{mkdirs()}
        fun dump(i:Int){
            for((name,b) in listOf("" to sim.pixels,"-rgb" to sim.colorPixels))
                File(out,"pigment-$i$name.bin").writeBytes(ByteArray(b.remaining()).also{b.duplicate().get(it)})
        }
        sim.touch(-.3f,0f,0f,.03f,.15f,tone=0xffba2020.toInt())
        sim.touch(.3f,0f,0f,-.03f,.15f,tone=0xff2030ba.toInt())
        sim.step()
        fun at(x:Int,c:Int)=sim.colorPixels.get((56*112+x)*4+c).toInt() and 255
        assertTrue(at(39,0)>at(39,2)*3)
        assertTrue(at(73,2)>at(73,0)*3)
        dump(0)
        repeat(84){i->
            val a=i*.096f
            if(i<50)sim.touch(-.3f*cos(a),.3f*sin(a),.05f*sin(a),.05f*cos(a),0f,0f)
            sim.step()
            if(i==24 || i==83)dump(i)
        }
        assertTrue(sim.dye.all{it in 0f..1f})
        sim.reset()
        assertEquals(0,sim.colorPixels.get((56*112+39)*4).toInt())
    }
    @Test fun lowPressureBrushSpread(){
        fun width(p:Float,pen:Int):Float{
            val normalized=PressureNormalizer()
            val profile=if(p<0)Response.preset(0) else Response()
            val b=BristleSimulator(Stroke(Settings(pen),0xff101010.toInt(),1f,.4f,0,id=9))
            val mesh=Mesh()
            for(i in 0..7)b.feed(Sample(200f+i*8,100f,8L*i,normalized.map(p,1f,profile)),mesh)
            return b.spread*profile.base*nibs[pen].size
        }
        for(pen in 0..1){
            val widths=listOf(-1f,.025f,.14f,.55f).map{width(it,pen)}
            println("brush $pen, finger / light / normal / heavy = $widths")
            assertTrue(widths[1]>0 && widths[1]<widths[2] && widths[2]<widths[3])
            assertTrue(widths[2]/widths[0] in .8f..1.3f)
        }
    }
    @Test fun cleanBrush(){
        val s=LiquidSimulation(true)
        repeat(30){s.touch(.2f,.2f,.12f,-.08f,0f,0f);s.step()}
        assertEquals(0f,s.dye.sum(),0f)
        s.touch(.2f,.2f,.05f,-.08f,.06f);s.step()
        val m=s.dye.sum()
        s.touch(-.2f,-.2f,.01f,.05f,.05f);s.step()
        assertTrue(s.dye.sum()>m && m>0f)
        s.reset();assertEquals(0f,s.dye.sum(),0f)
    }
    @Test fun cleanPreservesComposition(){
        val p=Page(text="永",grid=2,seal="墨",image="bamboo",signature="兰")
        val c=p.clean()
        assertTrue(c.text.isEmpty() && c.grid==0 && !c.imageVisible)
        assertEquals(p,c.copy(text="永",grid=2,imageVisible=true))
    }
}
