package studio.mojing.ink

import android.graphics.Bitmap
import android.os.Looper
import android.view.WindowManager
import java.io.File
import java.time.Duration
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.*
import org.robolectric.annotation.*

@RunWith(RobolectricTestRunner::class)
@Config(sdk=[35],qualifiers="w390dp-h850dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Suppress("DEPRECATION")
class PreferenceTest{
    @Test fun keepsOriginalAndStatusOnRelaunch(){
        val looper=Shadows.shadowOf(Looper.getMainLooper())
        fun tick(){repeat(32){looper.idleFor(Duration.ofMillis(32));Thread.sleep(14)}}
        val first=Robolectric.buildActivity(MainActivity::class.java).setup()
        tick()
        val d=first.get().d
        assertTrue(d.ready)
        d.penOnly(true);d.chooseStatus(true)
        d.commit(scene(1).lines.first())
        val original=d.id
        d.protect(original,true)
        assertEquals(original,d.store.snapshot().single().id)
        first.pause().stop().destroy()
        val next=Robolectric.buildActivity(MainActivity::class.java).setup()
        tick()
        val host=next.get()
        val ink=host.d
        assertEquals(original,ink.id)
        assertTrue(ink.showStatus)
        assertTrue(ink.protectedWork(original))
        assertEquals(1,ink.options.input)
        val mask=WindowManager.LayoutParams.FLAG_FULLSCREEN
        for(visible in listOf(true,false)){
            ink.chooseStatus(visible)
            ink.panel="字帖";tick()
            host.onBackPressedDispatcher.onBackPressed();tick()
            assertEquals("",ink.panel)
            assertEquals(visible,host.window.attributes.flags and mask==0)
            assertEquals(visible,ink.showStatus)
        }
        val file=File(ink.store.root,"$original/index")
        val frozen=file.readBytes()
        ink.commit(scene(2).lines.first().copy(id=1000))
        assertEquals(2,ink.store.snapshot().size)
        assertNotEquals(original,ink.id)
        assertArrayEquals(frozen,file.readBytes())
        next.pause().stop().destroy()
    }
}
