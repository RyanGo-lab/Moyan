package studio.mojing.ink

import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Looper
import android.os.SystemClock
import android.view.MotionEvent
import java.io.File
import java.time.Duration
import kotlin.math.*
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.*
import org.robolectric.annotation.*

@RunWith(RobolectricTestRunner::class)
@Config(sdk=[34],qualifiers="w390dp-h850dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class Atelier108Test{
    private fun bitmap(name:String,b:Bitmap){
        val root=File("build/proofs").apply{mkdirs()}
        File(root,"$name.png").outputStream().use{b.compress(Bitmap.CompressFormat.PNG,100,it)}
    }
    @Test fun desk(){
        val ctl=Robolectric.buildActivity(MainActivity::class.java).setup()
        val host=ctl.get()
        val d=host.d
        val main=Shadows.shadowOf(Looper.getMainLooper())
        fun settle(n:Int=21){repeat(n){main.idleFor(Duration.ofMillis(32));Thread.sleep(12)}}
        settle();d.audio=false;d.haptic=false
        val marks=Bitmap.createBitmap(500,700,Bitmap.Config.ARGB_8888)
        val markCanvas=Canvas(marks)
        val black=android.graphics.Paint().apply{color=android.graphics.Color.BLACK}
        markCanvas.drawRect(242f,90f,258f,120f,black)
        fun stamped():Bitmap{
            val dst=Bitmap.createBitmap(500,700,Bitmap.Config.ARGB_8888)
            MountStyle(3,"","墨砚",SIGN_NEW).paint(Canvas(dst),d.art,marks,500f,700f)
            return dst
        }
        val free=stamped()
        assertEquals(android.graphics.Color.BLACK,free.getPixel(250,90))
        assertTrue(android.graphics.Color.green(free.getPixel(21,650))<160)
        markCanvas.drawRect(0f,430f,90f,700f,black)
        val other=stamped()
        assertEquals(android.graphics.Color.BLACK,other.getPixel(21,650))
        assertTrue(android.graphics.Color.green(other.getPixel(450,650))<160)
        markCanvas.drawRect(410f,430f,500f,700f,black)
        val full=stamped()
        assertNotEquals(android.graphics.Color.BLACK,full.getPixel(21,690))
        assertTrue(android.graphics.Color.green(full.getPixel(21,650))<160)
        val root=host.window.decorView
        val frame=Bitmap.createBitmap(root.width,root.height,Bitmap.Config.ARGB_8888)
        fun page(id:String,f:String){
            d.panel=id;settle(14)
            root.draw(Canvas(frame));settle(6);root.draw(Canvas(frame));bitmap(f,frame)
        }
        assertFalse(d.responsive);assertTrue(d.friction)
        d.setFrictionSound(true);d.setFrictionVolume(.35f)
        page("偏好","atelier-settings")
        d.setFrictionSound(false)
        d.query="明月松间照清泉石上流"
        page("诗句排帖","atelier-poem")
        d.panel="偏好"
        d.create(Page(h=1600,size=1280f,text="永"),true)
        page("装裱成品","atelier-frame")
        d.panel=""
        d.autoSelect(true)
        val original=d.setup
        val index=d.activePen
        assertNotNull(d.matched)
        d.prefs.edit().putString("style.0.$index",PenSetup(Settings(index,size=.15f),screen=true).encode()).apply()
        for(i in listOf(index,(index+1)%4,4,7,5,3,1,index)){
            d.quick(i);d.quick(index)
            assertNotNull(d.matched)
            assertEquals(original,d.setup)
            assertEquals(index,d.activePen)
        }
        d.immersive=true;settle(8)
        val area=checkNotNull(d.stage.layout).sheet
        fun draw(on:Boolean):Stroke{
            d.chooseTip(on)
            val t=SystemClock.uptimeMillis()
            for((j,a) in listOf(0,2,2,1).withIndex()){
                val event=MotionEvent.obtain(t,t+j*16L,a,1,
                    arrayOf(MotionEvent.PointerProperties().apply{id=0;toolType=2}),
                    arrayOf(MotionEvent.PointerCoords().apply{x=area.x+.4f*area.w+j*20f;y=area.y+area.h*.5f;pressure=.01f}),
                    0,0,1f,1f,0,0,android.view.InputDevice.SOURCE_STYLUS,0)
                d.view.onTouchEvent(event);event.recycle()
            }
            return d.history.lines.last()
        }
        val base=draw(false);val sprung=draw(true);val back=draw(false)
        assertEquals(0f,base.cfg.gamma,0f);assertEquals(3,base.cfg.engine);assertEquals(base.cfg,back.cfg)
        assertEquals(FLEX,sprung.cfg.engine);assertEquals(3,sprung.cfg.flowRevision)
        assertFalse(d.prefs.getBoolean("responsiveTip",true))
        assertEquals(original,d.setup)
        val width=original.brush.size
        d.create(Page(text="春风又绿江南岸",size=240f),true)
        assertTrue(d.config.size<width*.5f)
        ctl.pause().stop().destroy()
    }
    @Test fun noNeedle(){
        for(pen in 0..3)for(scale in listOf(12f,85f,266.5f))for(fit in listOf(false,true)){
            val c=Settings(pen,scale).flexible(Response(),true,fit,2.65f)
            val sim=BristleSimulator(Stroke(c,0,1f,.5f,1,infinite=true))
            val m=Mesh()
            val floor=c.size*c.contactFloor()
            val normal=c.size*c.tipWidth(c.pivot)
            assertTrue(floor>=normal*.45f)
            if(pen==3)assertTrue(floor>=normal*.63f)
            var last=0f
            for(i in 0..1000){
                val w=c.tipWidth(i/1000f)
                assertTrue(w>=last && w.isFinite())
                last=w
            }
            repeat(40){i->
                sim.feed(Sample(25f*i,80f,4L*i,if(i<20).0001f else .98f),m)
                assertTrue(sim.diameter>=floor-.0001f)
            }
            assertTrue(sim.diameter>normal*1.6f)
            if(scale==266.5f && fit)println("pen=$pen light=$floor mid=$normal heavy="+sim.diameter)
        }
    }
    @Test fun customPage(){
        val file=File(RuntimeEnvironment.getApplication().cacheDir,"copy108.bin")
        val raw="春江潮水连海平海上明月共潮生"
        assertEquals(7,verseSpan(raw,14))
        assertEquals(5,verseSpan("明月松间照清泉石上流",10))
        assertEquals(6,verseSpan("明月松间照，清泉石上流。",12))
        val source=CopySource(file);source.write(raw)
        val spec=Session(-22,0,1,2,false,false,2,true,WENKAI,1,-1,22,.53f)
        assertEquals(.31f,Session.decode(spec.encode().substringBeforeLast('|'))!!.trace,0f)
        val first=source.page(Session.decode(spec.encode())!!)
        val output=(0 until first.first.count).joinToString(""){i->
            val p=source.page(spec.copy(index=i)).second
            assertTrue(p.vertical && p.cinnabar);assertEquals(2,p.grid)
            assertEquals(.53f,p.opacity,0f);p.text
        }
        assertEquals(raw,output)
    }
    @Test fun samePaperToEdges(){
        val art=ArtAssets(RuntimeEnvironment.getApplication())
        val ink=Bitmap.createBitmap(360,480,Bitmap.Config.ARGB_8888)
        val paper=Bitmap.createBitmap(360,480,Bitmap.Config.ARGB_8888)
        for(color in listOf(0xfffafaf9.toInt(),0xff90201a.toInt())){
            paper.eraseColor(color)
            val style=MountStyle(3,"清和","清和",SIGN_NEW)
            for(export in listOf(true,false)){
                val sheet=Bitmap.createBitmap(360,480,Bitmap.Config.ARGB_8888)
                if(export)sheet.eraseColor(color)
                style.paint(Canvas(sheet),art,ink,360f,480f,if(export)null else paper,1,export)
                for(x in listOf(0,3,18,90,171,359))for(y in listOf(0,5,230,479))assertEquals(color,sheet.getPixel(x,y))
            }
        }
    }
    @Test fun signatureRoutes(){
        val art=ArtAssets(RuntimeEnvironment.getApplication())
        val ink=Bitmap.createBitmap(640,640,Bitmap.Config.ARGB_8888)
        ink.eraseColor(0xff21464a.toInt())
        for(flow in listOf(SIGN_DOWN,SIGN_ACROSS,SIGN_BACK))for(side in listOf(0,SIGN_RIGHT)){
            val output=Bitmap.createBitmap(800,800,Bitmap.Config.ARGB_8888)
            val style=MountStyle(3,"甲辰秋日于松风堂临古帖二十字落款试验清和","清和",SIGN_NEW or flow or side)
            style.paint(Canvas(output),art,ink,800f,800f)
            for(i in 80..660 step 4){
                val x=if(flow!=SIGN_DOWN)i else if(side==0)80 else 720
                val y=if(flow==SIGN_DOWN)i else 720
                assertNotEquals(0xff21464a.toInt(),output.getPixel(x,y))
            }
            assertEquals(0xff21464a.toInt(),output.getPixel(400,400))
            bitmap("atelier-sign-${flow shr 24}-$side",output)
        }
    }
    @Test fun mounted(){
        val art=ArtAssets(RuntimeEnvironment.getApplication())
        val s=Page(h=1600,text="永",opacity=1f,size=1310f)
        val ink=art.guide(s,700,700)
        for(i in 0..3){
            val style=MountStyle(i,"清和","清和",if(i==2)SIGN_RIGHT else 0)
            val output=Bitmap.createBitmap(800,800,Bitmap.Config.ARGB_8888)
            style.paint(Canvas(output),art,ink,800f,800f)
            assertEquals("",style.source(Work(1,s,emptyList())).page.text)
            // The seal can move up or switch corners to avoid the final ink.
            val reds=(540..765 step 2).sumOf{y->(35..765 step 2).count{x->
                val pixel=output.getPixel(x,y)
                (x<118 || x>682) && android.graphics.Color.red(pixel)>android.graphics.Color.green(pixel)+65
            }}
            assertTrue("missing seal for paper $i",reds>150)
            bitmap("atelier-paper-$i",output)
        }
    }
    @Test fun friction(){
        fun voice(v:Float,tool:Int,p:Float=.6f)=paperVoice(v,p,tool,.85f,false,.4f,.52f)
        assertEquals(0f,voice(0f,0).second,0f)
        assertTrue(voice(3f,4).first>voice(3f,1).first)
        assertTrue(voice(2f,0).second>voice(.1f,0).second)
        assertTrue(voice(2f,0,.8f).second>voice(2f,0,.1f).second)
        val filter=PaperVoice();val r=java.util.Random(108)
        var peak=0f
        repeat(24000){
            val out=filter.sample(r.nextFloat()*2f-1f,if(it<12000).18f else 0f,.37f)
            peak=max(peak,abs(out))
            if(it>18000)assertTrue(abs(out)<.001f)
        }
        assertTrue(peak in .04f.. .34f)
    }
}
