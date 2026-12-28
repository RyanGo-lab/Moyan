package studio.mojing.ink

import android.graphics.*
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
class VesselTest{
    private val out=File("build/proofs").apply{mkdirs()}
    private fun save(name:String,b:Bitmap)=File(out,"ware-$name.png").outputStream().use{b.compress(Bitmap.CompressFormat.PNG,100,it)}
    @Test fun launcherMasks(){
        val ctx=RuntimeEnvironment.getApplication()
        val logo=ctx.getDrawable(R.mipmap.moyan) as android.graphics.drawable.AdaptiveIconDrawable
        val png=Bitmap.createBitmap(920,200,Bitmap.Config.ARGB_8888)
        val canvas=Canvas(png)
        canvas.drawColor(0xff212229.toInt())
        val mask=RectF(0f,0f,166f,166f)
        for(i in 0..4){
            canvas.save();canvas.translate(9f+i*184,17f)
            val path=android.graphics.Path()
            if(i==2){
                path.moveTo(83f,0f);path.cubicTo(158f,0f,166f,8f,166f,83f)
                path.cubicTo(166f,158f,158f,166f,83f,166f)
                path.cubicTo(8f,166f,0f,158f,0f,83f);path.cubicTo(0f,8f,8f,0f,83f,0f)
            }else{
                val r=when(i){0,4->83f;1->36f;else->12f}
                path.addRoundRect(mask,r,r,android.graphics.Path.Direction.CW)
            }
            canvas.clipPath(path);canvas.drawColor(ctx.getColor(R.color.xuan))
            val art=if(i==4)checkNotNull(logo.monochrome) else logo.foreground
            art.setBounds(-42,-42,208,208);art.draw(canvas);canvas.restore()
        }
        assertNotEquals(png.getPixel(90,90),png.getPixel(0,0))
        save("icons",png)
    }
    @Test fun textures(){
        val ctx=RuntimeEnvironment.getApplication()
        for(i in 0..11){
            val b=Potter.render(ctx,Clay(i))
            assertEquals(0,b.getPixel(0,0))
            assertEquals(255,b.getPixel(192,192) ushr 24)
            save("clay-$i",b)
        }
        assertEquals(6,pairs.size)
    }
    @Test fun wetSound(){
        val touch=WaterTouch()
        assertEquals(2,touch.begin(.17f,0))
        assertEquals(0,touch.move(.17f,.0001f,0f,35f,35))
        assertEquals(0f,touch.level,0f)
        assertEquals(12,touch.dipCue());assertEquals(0,touch.dipCue())
        touch.begin(.17f,36)
        touch.move(.3f,.06f,.01f,20f,55)
        assertEquals(0,touch.dipCue())
        val slow=touch.level
        touch.move(.49f,.15f,.01f,17f,72)
        assertTrue(slow>0 && touch.level>slow)
        assertEquals(8,touch.move(.71f,.21f,0f,40f,112))
        assertEquals(0,touch.move(.73f,.02f,0f,33f,145))
        assertEquals(0,touch.move(.66f,-.07f,0f,33f,178))
        assertEquals(0,touch.move(.72f,.06f,0f,33f,211))
        assertEquals(2,touch.move(.36f,-.36f,0f,95f,306))
        assertEquals(8,touch.move(.78f,.42f,0f,74f,380))
        val clips=RuntimeEnvironment.getApplication().resources.openRawResource(R.raw.desk).use{it.readBytes()}
        val audio=DeskSamples(clips)
        val pcm=java.nio.ByteBuffer.allocate(24000*2*10).order(java.nio.ByteOrder.LITTLE_ENDIAN)
        var peak=0
        repeat(240000){i->
            when(i){0->audio.trigger(2);15500->audio.trigger(2);19460->audio.trigger(12);35300->audio.trigger(2);103000->audio.trigger(23);123000->audio.trigger(7)}
            if(i>=150000 && (i-150000)%15000==0)audio.trigger(20+(i-150000)/15000*2)
            val flow=if(i in 37500..101000).57f+.34f*sin(i*.00018f) else 0f
            val v=deskPcm(0f,audio.next(flow,0f)*.82f)
            peak=max(peak,abs(v.toInt()));pcm.putShort(v)
        }
        assertTrue(peak in 2800..22000)
        repeat(25000){audio.next(0f,0f)};assertFalse(audio.active)
        val tones=(20..31).map{id->
            val voice=DeskSamples(clips);voice.trigger(id)
            ShortArray(24000){deskPcm(0f,voice.next(0f,0f))}.contentHashCode()
        }
        assertEquals(12,tones.distinct().size)
        File(out,"basin.pcm").writeBytes(pcm.array())
    }
    @Test fun cabinetAndTools(){
        val ctl=Robolectric.buildActivity(MainActivity::class.java).setup()
        val host=ctl.get();val d=host.d
        val main=Shadows.shadowOf(Looper.getMainLooper())
        fun settle(n:Int=22){repeat(n){main.idleFor(Duration.ofMillis(32));Thread.sleep(14)}}
        settle();d.audio=false;d.haptic=false
        val root=host.window.decorView
        val frame=Bitmap.createBitmap(root.width,root.height,Bitmap.Config.ARGB_8888)
        fun shot(name:String){settle();root.draw(Canvas(frame));settle(5);root.draw(Canvas(frame));save(name,frame)}
        val customs=d.options.slots
        d.quick(4);assertEquals(listOf(4,5,6),d.deskPens)
        shot("hard")
        val view=d.view
        val layout=checkNotNull(d.stage.layout)
        val top=layout.sheet.y+layout.sheet.h
        for(i in listOf(1,2,0)){
            val x=view.width*.88f;val y=top+(view.height-top)*(.056f+.888f*(i+.5f)/3)
            val at=SystemClock.uptimeMillis()
            for(a in 0..1){
                val e=MotionEvent.obtain(at,at+a*85,a,1,
                    arrayOf(MotionEvent.PointerProperties().apply{id=0;toolType=if(i==2)MotionEvent.TOOL_TYPE_FINGER else MotionEvent.TOOL_TYPE_STYLUS}),
                    arrayOf(MotionEvent.PointerCoords().apply{this.x=x;this.y=y;touchMajor=14f;touchMinor=10f;pressure=.6f}),
                    0,0,1f,1f,0,0,android.view.InputDevice.SOURCE_TOUCHSCREEN,0)
                view.onTouchEvent(e);e.recycle()
            }
            assertEquals(i+4,d.activePen);settle(4)
        }
        d.restoreSoft();assertEquals(customs,d.deskPens)
        d.panel="偏好";d.panel="文房器物"
        val m=d.cabinet;assertEquals(2,m.selected)
        shot("pairs")
        for(i in 0..5){m.pair(i);assertEquals(m.desk,Cabinet(d.prefs).desk)}
        m.pair(1);settle(32)
        assertEquals(listOf(Clay(2),Clay(3)),m.desk)
        assertEquals(m.desk,d.stage.wares.map{it.clay})
        d.backPanel();assertEquals("偏好",d.panel)
        ctl.pause().stop().destroy()
    }
}
