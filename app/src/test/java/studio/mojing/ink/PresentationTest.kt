package studio.mojing.ink

import org.junit.Assert.*
import org.junit.Test

class PresentationTest{
    private fun mark(id:Long,x:Float=50f,y:Float=10f)=Stroke(Settings(1,9f),0,1f,.4f,1,id=id,
        path=ArrayList(List(61){Sample(x+it,y,it*1000L,.5f)}))
    private val rubber=mark(4).copy(erase=true,cfg=Settings(1,40f))
    @Test fun editedFilm(){
        val a=mark(1);val b=mark(2,y=80f);val c=mark(3,y=200f)
        val tail=mark(5)
        val part=rubber.copy(id=6,path=arrayListOf(Sample(50f,80f,130000)))
        val remove=mark(7).copy(layer=REMOVE_STROKE,tone=1,path=arrayListOf(Sample(0f,0f,3)))
        val plan=Presentation(Work(1,Page(),listOf(a,b,c,rubber,part,remove,tail)))
        assertEquals(listOf(2L,5L),plan.steps.map{it.mark.stroke.id})
        assertEquals(listOf(part),plan.steps.first().mark.cuts)
        assertTrue(plan.steps.last().mark.cuts.isEmpty())
        assertTrue(plan.duration in 350..1400)
        val seen=ArrayList<Sample>()
        var t=-1L
        while(t<plan.duration){
            plan.range(t,t+33){m,p->assertFalse(m.stroke.erase);seen.addAll(p)}
            t+=33
        }
        assertEquals(b.path+tail.path,seen)
        assertEquals(60000L,b.path.last().ms)
    }
    @Test fun readingOrderWithCorrections(){
        val p=Page(w=800,h=800,size=400f,leading=1f,tracking=1f,text="明月松间")
        val a=mark(1,540f,140f)
        val b=mark(2,520f,540f)
        val c=mark(3,190f,180f)
        val d=mark(4,160f,520f)
        val cut=b.copy(erase=true,id=5,cfg=Settings(1,55f))
        val corrected=mark(6,520f,570f)
        val dot=mark(7,620f,151f)
        val lines=listOf(a,b,c,d,cut,corrected,dot)
        fun order(page:Page)=Presentation(Work(12,page,lines)).steps.map{it.mark.stroke.id}
        assertEquals(listOf(1L,7L,6L,3L,4L),order(p))
        assertEquals(listOf(3L,1L,7L,4L,6L),order(p.copy(vertical=false)))
        assertEquals(listOf(1L,3L,4L,6L,7L),order(p.copy(text="",grid=0)))
    }
    @Test fun annotatedAndSeparatedCharacters(){
        val a=mark(1,560f,160f);val b=mark(2,570f,190f)
        val c=mark(3,540f,520f);val d=mark(4,540f,550f)
        val e=mark(5,140f,130f);val f=mark(6,155f,155f)
        val raw=Work(1,Page(w=800,h=800),listOf(a,c,d,e,f,b,rubber))
        val expected=listOf(1L,2L,3L,4L,5L,6L)
        assertEquals(expected,Presentation(raw).steps.map{it.mark.stroke.id})
        val regions=listOf(GlyphBox(600f,170f,160f,160f),GlyphBox(585f,535f,160f,160f),GlyphBox(180f,145f,160f,160f))
        assertEquals(expected,Presentation(raw,regions).steps.map{it.mark.stroke.id})
    }
    @Test fun layersAndEmpty(){
        val a=mark(1)
        val clear=mark(2).copy(layer=CLEAR_LAYER,tone=1)
        val hidden=Page(layers=Layers(enabled=true,hidden=1))
        val copy=mark(3).copy(layer=COPY_LAYER,tone=0)
        assertTrue(Presentation(Work(1,Page(),listOf(a,clear))).steps.isEmpty())
        assertTrue(Presentation(Work(1,hidden,listOf(a))).steps.isEmpty())
        assertEquals(1,Presentation(Work(1,hidden,listOf(a,copy,clear))).steps.single().mark.stroke.layer)
    }
    @Test fun oneSecondAcrossTools(){
        val timer=EraseClock()
        timer.arm(0)
        assertTrue(timer.down(999,false))
        timer.up(999)
        assertFalse(timer.down(1000,false))
        timer.arm(1200)
        assertTrue(timer.drag(1734))
        timer.up(1900)
        assertTrue(timer.down(2733,false))
        timer.up(2733)
        assertEquals(2734L,timer.due)
        assertFalse(timer.down(2734,false))
        assertTrue(timer.expiredContact(2733))
        assertFalse(timer.expiredContact(2734))
    }
    @Test fun largeNib(){
        val cfg=Settings(3,266.5f).flexible(Response(),true,false,2.65f)
        val p=PressureNormalizer().map(.022f,0f,Response(),flex=true)
        val low=cfg.tipWidth(p)*cfg.size
        val old=cfg.copy(flowRevision=0).tipWidth(p)*cfg.size
        println("large brush, paper units, light=$low legacy=$old normal="+cfg.tipWidth(cfg.pivot)*cfg.size)
        assertTrue(low>60f && low>old*2)
        assertTrue(cfg.tipWidth(.9f)*cfg.size>300f)
        assertEquals(.985f,chargeOpacity(.4f,0f),.001f)
        assertTrue(chargeOpacity(.4f,0f,0)<.85f)
    }

    @Test fun buriedStrokesCostNoViewingTime(){
        val page=Page(w=800,h=800,size=400f,leading=1f,tracking=1f,text="岁寒知松")
        val first=mark(1,540f,140f)
        val second=mark(2,540f,540f).copy(cfg=Settings(1,9f,engine=FLEX,flowRevision=2,bloom=2.65f,pivot=.61f))
        val cut=second.copy(erase=true,cfg=Settings(1,24f),id=12)
        val third=mark(3,140f,120f)
        val redo=mark(90,540f,540f)
        val plan=Presentation(Work(1,page,listOf(first)+List(18){second.copy(id=20L+it)}+listOf(third,cut,redo)))
        val active=plan.steps.filter{it.length>0}
        assertEquals(listOf(1L,90L,3L),active.map{it.mark.stroke.id})
        assertEquals(0L,active.first().start)
        assertEquals(164L,active[1].start-active[0].length)
        assertEquals(Presentation(Work(1,page,listOf(first,redo,third))).duration,plan.duration)
        val out=mutableListOf<Long>()
        plan.range(-1,0){m,_->out.add(m.stroke.id)}
        assertEquals(listOf(1L),out)
    }
    @Test fun inferAcrossGrid(){
        val p=Page(w=1200,h=1200,size=300f,leading=1f,tracking=1f,grid=1)
        val line=List(4){mark(it+1L,120f+300*it,140f)}
        for(a in listOf(line,line.reversed())){
            val seq=a+listOf(a[1].copy(id=22,erase=true,cfg=Settings(1,60f)),a[1].copy(id=77))
            assertEquals(listOf(a[0].id,77L,a[2].id,a[3].id),Presentation(Work(1,p,seq)).steps.map{it.mark.stroke.id})
        }
    }

    @Test fun soundProof(){
        val rng=java.util.Random(112)
        val synth=VesselVoice()
        val out=java.io.File("build/proofs").apply{mkdirs()}.resolve("vessels.pcm")
        val pcm=java.nio.ByteBuffer.allocate(24000*2*4).order(java.nio.ByteOrder.LITTLE_ENDIAN)
        for(id in listOf(1,2,6,7)){
            var energy=0.0
            for(i in 0 until 24000){
                val sample=deskPcm(0f,synth.sample(id,i/24000f,1f,2*rng.nextFloat()-1))
                assertTrue(kotlin.math.abs(sample.toInt())<30500)
                if(i>=10600)assertEquals(0,sample.toInt())
                energy+=sample.toDouble()*sample
                pcm.putShort(sample)
            }
            assertTrue(energy/10560>110000)
        }
        out.writeBytes(pcm.array())
    }

    @Test fun freehandCorrectionKeepsItsReadingPlace(){
        val manuscript=Page(w=1400,h=1200)
        val raw=List(3){i->listOf(mark(i*2L+1,115f+i*350,320f),mark(i*2L+2,118f+i*350,349f))}
        for(sequence in listOf(raw,raw.reversed())){
            val edited=sequence.flatten()+listOf(mark(20L,465f,334f).copy(erase=true,cfg=Settings(1,93f)))+
                listOf(mark(21L,465f,321f),mark(22L,468f,351f))
            val plan=Presentation(Work(1,manuscript,edited))
            assertEquals(sequence[0].map{it.id}+listOf(21L,22L)+sequence[2].map{it.id},plan.steps.map{it.mark.stroke.id})
        }
    }
}
