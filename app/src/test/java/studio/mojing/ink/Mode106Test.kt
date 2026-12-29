package studio.mojing.ink

import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Looper
import android.os.SystemClock
import android.view.MotionEvent
import java.io.File
import java.time.Duration
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.*
import org.robolectric.annotation.*

@RunWith(RobolectricTestRunner::class)
@Config(sdk=[34],qualifiers="w390dp-h850dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class Mode106Test{
    @Test fun switchHoldAndDip(){
        val ctl=Robolectric.buildActivity(MainActivity::class.java).setup()
        val host=ctl.get()
        val d=host.d
        val looper=Shadows.shadowOf(Looper.getMainLooper())
        fun settle(frames:Int=22){repeat(frames){looper.idleFor(Duration.ofMillis(32));Thread.sleep(13)}}
        settle()
        d.audio=false;d.haptic=false
        val root=host.window.decorView
        val frame=Bitmap.createBitmap(root.width,root.height,Bitmap.Config.ARGB_8888)
        fun draw(name:String){
            root.draw(Canvas(frame));settle(9);root.draw(Canvas(frame))
            val dir=File("build/proofs").apply{mkdirs()}
            File(dir,"$name.png").outputStream().use{frame.compress(Bitmap.CompressFormat.PNG,100,it)}
        }
        val den=d.density
        fun press(px:Float,py:Float,hold:Boolean=false){
            val now=SystemClock.uptimeMillis()
            for(action in 0..1){
                val e=MotionEvent.obtain(now,SystemClock.uptimeMillis(),action,1,
                    arrayOf(MotionEvent.PointerProperties().apply{id=0;toolType=1}),
                    arrayOf(MotionEvent.PointerCoords().apply{x=px*den;y=py*den;touchMajor=15f}),
                    0,0,1f,1f,0,0,android.view.InputDevice.SOURCE_TOUCHSCREEN,0)
                host.dispatchTouchEvent(e);e.recycle()
                if(action==0)settle(if(hold)23 else 2)
            }
            settle(12)
        }
        assertEquals(2,writingModes.size);assertFalse(d.responsive)
        d.panel="笔架";settle();draw("phone-brush-natural")
        press(77f,85f)
        draw("phone-brush-real")
        assertEquals("笔架",d.panel);assertTrue(d.real)
        press(77f,85f);assertFalse(d.real)
        press(77f,85f,true)
        draw("phone-brush-settings")
        assertEquals("笔法",d.panel);assertFalse(d.real)
        press(321f,163f);assertTrue(d.responsive)
        d.switchWriting()
        assertTrue(d.prefs.getBoolean("responsiveTip",false))
        assertTrue(d.real)
        d.panel=""
        d.autoSelect(true)
        d.create(Page(text="永",size=800f),true)
        assertTrue(d.real);assertNotNull(d.matched)
        d.switchWriting();assertNotNull(d.matched);assertFalse(d.real)
        d.switchWriting();assertNotNull(d.matched);assertTrue(d.real)
        d.immersive=true;assertTrue(d.corner);settle(29);assertFalse(d.corner)
        val area=checkNotNull(d.stage.layout).sheet
        val t=SystemClock.uptimeMillis()
        fun send(a:Int,dt:Long,dx:Float,p:Float){
            val e=MotionEvent.obtain(t,t+dt,a,1,
                arrayOf(MotionEvent.PointerProperties().apply{id=0;toolType=2}),
                arrayOf(MotionEvent.PointerCoords().apply{x=area.x+area.w*.5f+dx;y=area.y+area.h*.5f;pressure=p}),
                0,0,1f,1f,0,0,android.view.InputDevice.SOURCE_STYLUS,0)
            d.view.onTouchEvent(e);e.recycle()
        }
        d.dip(1,0f,0f,0f,0f,55f)
        val wet=d.water
        send(0,0,0f,.10f)
        d.devices.hasAxis=true
        send(2,20,0f,.83f)
        send(2,32,44f,.72f)
        send(1,56,88f,0f)
        val s=d.history.lines.single()
        assertEquals(4,s.path.size)
        assertEquals(FLEX,s.cfg.engine)
        assertFalse(s.infinite)
        assertTrue(s.path[1].pressure>s.path[0].pressure)
        assertTrue(d.water<wet && d.ink<1f && s.cfg.wash>.7f)
        val b=BristleSimulator(s);val mesh=Mesh()
        s.path.forEach{b.feed(it,mesh)}
        assertEquals(d.ink,b.ink,.0001f);assertEquals(d.water,b.water,.0001f)
        val saved=d.store.existingWork(d.id)!!.lines.single()
        assertEquals(s,saved)
        d.dip(0,0f,0f,0f,0f,55f)
        assertEquals(0f,d.wash,0f);assertEquals(d.config.load,d.ink,.001f)
        d.chooseTip(false)
        send(0,200,0f,.1f);send(1,230,45f,.0f)
        assertEquals(CHARGED_FITTED,d.history.lines.last().cfg.engine)
        d.switchWriting()
        d.dip(1,0f,0f,0f,0f,55f)
        val constant=d.ink to d.water
        repeat(8){send(0,300+it*100L,0f,.2f);send(1,345+it*100L,70f,0f)}
        assertEquals(constant,d.ink to d.water)
        d.autoSelect(false);d.switchWriting();d.quick(7)
        assertTrue(d.real)
        d.choose(1);d.choose(4);assertFalse(d.real)
        d.switchWriting();assertEquals(1,d.config.pen)
        val camera=Camera(factor=1.36f,dx=10f,dy=-24f)
        d.stage.cam=camera
        val initial=checkNotNull(d.stage.layout).sheet
        d.ink=0f;d.corner=false;settle();draw("phone-brush-dry")
        press(355f,84f)
        assertEquals(d.config.load,d.ink,.001f)
        d.corner=true;settle();press(175f,35f)
        assertEquals("随身笔墨",d.panel)
        draw("phone-brush-pocket")
        press(307f,95f);assertTrue(d.wash>.7f)
        assertTrue(d.immersive);assertEquals("",d.panel)
        press(175f,35f)
        d.stage.level=.1f;d.stage.dirty=palette[2]
        val before=d.ink to d.water
        press(302f,146f)
        assertEquals(palette[0],d.stage.dirty);assertEquals(.1f,d.stage.level,.001f)
        press(183f,146f)
        assertEquals(1f,d.stage.level,.001f);assertEquals(before,d.ink to d.water)
        press(291f,202f)
        assertEquals(0,d.activePen);assertTrue(d.immersive)
        assertEquals(initial,d.stage.layout!!.sheet);assertEquals(camera,d.stage.cam)
        d.immersive=false;settle()
        d.stage.level=.24f
        press(191f,818f)
        assertEquals("颜料",d.panel)
        draw("phone-brush-bowls")
        d.backPanel();settle()
        press(191f,766f)
        assertEquals("颜料",d.panel)
        d.renewBowl(0)
        assertEquals(1f,d.stage.level,.001f);d.backPanel()
        d.persist()
        assertEquals(1,d.prefs.getInt("writingMode",-1))
        ctl.pause().stop().destroy()
    }
}
