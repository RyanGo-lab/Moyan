package studio.mojing.ink

import android.os.Looper
import android.os.SystemClock
import android.view.MotionEvent
import java.io.File
import java.io.ObjectOutputStream
import java.time.Duration
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.*
import org.robolectric.annotation.*

@RunWith(RobolectricTestRunner::class)
@Config(sdk=[34],qualifiers="w700dp-h840dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class OriginalsTest{
    @Test fun protectAndContinue(){
        val ctl=Robolectric.buildActivity(MainActivity::class.java).setup()
        val host=ctl.get()
        val d=host.d
        val looper=Shadows.shadowOf(Looper.getMainLooper())
        fun settle(){repeat(25){looper.idleFor(Duration.ofMillis(32));Thread.sleep(13)}}
        settle()
        d.audio=false;d.haptic=false
        assertTrue(d.ready)
        val store=d.store
        val emptyIds=mutableListOf(d.id)
        repeat(5){d.create(exercisePage(it,1));emptyIds+=d.id;d.flush()}
        assertTrue(store.snapshot().isEmpty())
        assertTrue(emptyIds.none{File(store.root,it.toString()).exists()})
        val old=File(store.root,"42").apply{mkdirs()}
        ObjectOutputStream(File(old,"index").outputStream()).use{it.writeObject(Record(42,Page(),emptyList()))}
        assertTrue(store.snapshot().isEmpty())
        val id=d.id
        val ink=scene(0).lines.first{!it.erase && it.layer>=0 && it.path.isNotEmpty()}
        d.store.save(Work(45,Page(),listOf(ink.copy(erase=true))))
        assertTrue(store.snapshot().isEmpty())
        assertFalse(store.exists(45))
        d.penOnly(true)
        assertEquals(1,DeskOptions(d.prefs).input)
        val sheet=checkNotNull(d.stage.layout).sheet
        fun write(tool:Int,cancel:Boolean=false){
            val t=SystemClock.uptimeMillis()
            for((j,a) in listOf(0,2,if(cancel)3 else 1).withIndex()){
                val e=MotionEvent.obtain(t,t+j*40,a,1,
                    arrayOf(MotionEvent.PointerProperties().apply{this.id=0;toolType=tool}),
                    arrayOf(MotionEvent.PointerCoords().apply{x=sheet.x+sheet.w*.42f+30*j;y=sheet.y+sheet.h*.5f;touchMajor=14f;pressure=.6f}),
                    0,0,1f,1f,0,0,android.view.InputDevice.SOURCE_TOUCHSCREEN,0)
                d.view.onTouchEvent(e);e.recycle()
            }
        }
        write(MotionEvent.TOOL_TYPE_FINGER)
        write(MotionEvent.TOOL_TYPE_STYLUS,true)
        assertTrue(d.history.lines.isEmpty())
        write(MotionEvent.TOOL_TYPE_STYLUS)
        assertEquals(1,d.history.lines.size)
        assertEquals(id,store.snapshot().single().id)
        d.protect(id,true)
        assertTrue(d.protectedWork(id))
        assertEquals(id,store.snapshot().single().id)
        val index=File(store.root,"$id/index")
        val original=index.readBytes()
        val before=store.open(id)!!
        d.edit(d.page.copy(paper=2))
        d.undo();d.flush();d.persist();settle()
        assertEquals(id,d.id)
        store.save(before.copy(page=Page("overwrite")))
        store.archive(id)
        assertEquals(1,store.snapshot().size)
        assertArrayEquals(original,index.readBytes())
        write(MotionEvent.TOOL_TYPE_STYLUS,true)
        assertEquals(id,d.id)
        write(MotionEvent.TOOL_TYPE_STYLUS)
        val copy=d.id
        assertNotEquals(id,copy)
        assertFalse(d.protectedWork(copy))
        assertEquals(2,store.snapshot().size)
        assertEquals(2,store.open(copy)!!.lines.size)
        assertEquals(2,store.open(copy)!!.page.paper)
        d.undo();d.flush()
        assertEquals("history",1,d.history.lines.size)
        assertEquals(copy,d.id)
        val rows=store.snapshot()
        assertEquals(2,rows.size)
        assertEquals("index, last toast: "+org.robolectric.shadows.ShadowToast.getTextOfLatestToast(),1,rows.first{it.id==copy}.ids.size)
        assertEquals(before.lines,store.open(copy)!!.lines)
        d.load(before)
        d.clear()
        assertNotEquals(id,d.id)
        assertEquals(3,store.snapshot().size)
        assertArrayEquals(original,index.readBytes())
        assertEquals(before,store.open(id))
        d.load(before)
        write(MotionEvent.TOOL_TYPE_FINGER)
        assertEquals(id,d.id)
        assertEquals(before.lines,d.history.lines)
        d.eraser=true
        val armedUntil=d.clock.due
        write(MotionEvent.TOOL_TYPE_FINGER)
        assertEquals(id,d.id)
        assertEquals(before.lines,d.history.lines)
        assertEquals(armedUntil,d.clock.due)
        write(MotionEvent.TOOL_TYPE_STYLUS)
        d.eraser=false
        assertNotEquals(id,d.id)
        assertTrue(d.history.lines.last().erase)
        assertEquals(4,store.snapshot().size)
        assertArrayEquals(original,index.readBytes())
        d.load(before);d.protect(id,false);d.penOnly(false)
        assertEquals(0,DeskOptions(d.prefs).input)
        d.commit(ink.copy(id=100))
        assertEquals(id,d.id)
        assertEquals(4,store.snapshot().size)
        assertEquals(2,store.open(id)!!.lines.size)
        ctl.pause().stop().destroy()
    }
}
