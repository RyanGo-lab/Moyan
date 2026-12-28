package studio.mojing.ink

import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Looper
import android.os.SystemClock
import android.view.MotionEvent
import android.view.WindowInsetsController
import android.view.WindowManager
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch
import org.junit.Test
import org.junit.Assert.*
import org.junit.runner.RunWith
import org.robolectric.*
import org.robolectric.annotation.*
import java.io.File
import java.time.Duration

@RunWith(RobolectricTestRunner::class)
@Config(sdk=[34],qualifiers="w700dp-h1040dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class WayfindingTest {
    @Test fun pagesNotCommands(){
        val ctl=Robolectric.buildActivity(MainActivity::class.java).setup()
        val host=ctl.get()
        val d=host.d
        val root=host.window.decorView
        val looper=Shadows.shadowOf(Looper.getMainLooper())
        val frame=Bitmap.createBitmap(root.width,root.height,Bitmap.Config.ARGB_8888)
        val canvas=Canvas(frame)
        fun settle(n:Int=18){repeat(n){looper.idleFor(Duration.ofMillis(32));if(it%4==0)root.draw(canvas);Thread.sleep(16)}}
        fun view(name:String){
            root.draw(canvas)
            File("build/proofs").mkdirs()
            File("build/proofs/$name.png").outputStream().use{frame.compress(Bitmap.CompressFormat.PNG,100,it)}
        }
        fun back(name:String){
            host.onBackPressedDispatcher.onBackPressed()
            settle()
            assertEquals(name,d.panel)
            assertFalse(host.isFinishing)
        }
        fun tap(x:Float,y:Float){
            val t=SystemClock.uptimeMillis()
            for(i in 0..1){
                val e=MotionEvent.obtain(t,t+i*55,i,1,
                    arrayOf(MotionEvent.PointerProperties().apply{id=0;toolType=MotionEvent.TOOL_TYPE_FINGER}),
                    arrayOf(MotionEvent.PointerCoords().apply{this.x=x*d.density;this.y=y*d.density;touchMajor=13f}),
                    0,0,1f,1f,0,0,android.view.InputDevice.SOURCE_TOUCHSCREEN,0)
                host.dispatchTouchEvent(e);e.recycle()
            }
            settle()
        }
        settle(26)
        d.audio=false;d.haptic=false
        assertTrue(d.ready)
        d.panel="文房";settle()
        tap(90f,82f)
        assertEquals("笔墨",d.salonTab)
        view("tools")
        d.salonTab="画布";settle();view("canvas-tools")
        d.salonTab="笔墨";settle()
        val parent=d.navigation.path.last()
        d.panel="笔法";settle();view("mode")
        d.panel="调锋";settle()
        d.config=d.config.copy(size=54f)
        d.config=d.config.copy(size=55f)
        back("笔法");back("文房")
        assertSame(parent,d.navigation.path.last())
        assertEquals("笔墨",d.salonTab)
        assertEquals(55f,d.config.size,0f)
        d.panel="偏好";settle();view("simple-settings")
        assertFalse(d.showStatus)
        tap(610f,155f);assertTrue(d.responsive)
        tap(610f,155f);assertFalse(d.responsive)
        tap(610f,264f);assertEquals(1,d.options.input)
        tap(610f,264f);assertEquals(0,d.options.input)
        tap(490f,374f);assertTrue(d.sideUndo)
        tap(205f,374f);assertFalse(d.sideUndo)
        val statusCenter=896f + if(d.friction)45f else 0f // default paper audio adds a volume slider
        tap(604f,statusCenter);assertTrue(d.showStatus)
        assertTrue(d.prefs.getBoolean("showStatus",false))
        assertEquals(0,host.window.attributes.flags and WindowManager.LayoutParams.FLAG_FULLSCREEN)
        d.panel="书写习惯";settle();view("input-choice")
        d.panel="校准";settle()
        back("书写习惯");back("偏好")
        assertEquals(0,host.window.attributes.flags and WindowManager.LayoutParams.FLAG_FULLSCREEN)
        val inWindow=IntArray(2);d.view.getLocationInWindow(inWindow)
        tap(540f,statusCenter+inWindow[1]/d.density);assertFalse(d.showStatus)
        assertFalse(d.prefs.getBoolean("showStatus",true))
        back("文房")
        d.panel="笔架";settle()
        d.quick(4);d.writeNow();settle()
        back("笔架");back("文房");assertEquals("笔墨",d.salonTab)
        d.panel="纸笺";settle()
        back("文房");back("")
        d.panel="导出";settle();view("save-image");back("")
        repeat(3){
            tap(322f,25f)
            assertEquals("字帖",d.panel)
            back("")
            assertTrue(host.window.attributes.flags and WindowManager.LayoutParams.FLAG_FULLSCREEN!=0)
            root.windowInsetsController?.let{assertEquals(WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE,it.systemBarsBehavior)}
        }
        d.panel="字帖";settle()
        d.panel="字帖库";settle();view("beginner")
        val lesson=d.navigation.path.last()
        tap(90f,241f)
        assertEquals("",d.panel)
        assertEquals("横 · 笔画",d.page.name)
        val page=d.art.guide(d.page,800,800)
        fun count(x:Int)= (35..200).sumOf{y->(x+5 until x+176).count{j->page.getPixel(j,y) ushr 24>180}}
        assertTrue(count(28)>100)
        assertEquals(0,count(580))
        val paper=Bitmap.createBitmap(800,800,Bitmap.Config.ARGB_8888)
        Canvas(paper).apply{drawColor(0xfff8f6ec.toInt());drawBitmap(page,0f,0f,null)}
        File("build/proofs/exercise.png").outputStream().use{paper.compress(Bitmap.CompressFormat.PNG,100,it)}
        back("字帖库");assertSame(lesson,d.navigation.path.last())
        d.basics.tab="单字";settle()
        host.lifecycleScope.launch{d.basics.words.scrollToItem(8,17)};settle()
        val position=d.basics.words.firstVisibleItemIndex to d.basics.words.firstVisibleItemScrollOffset
        d.create(exercisePage(19,2),true);settle()
        back("字帖库")
        assertEquals("单字",d.basics.tab)
        assertEquals(position,d.basics.words.firstVisibleItemIndex to d.basics.words.firstVisibleItemScrollOffset)
        back("字帖")
        d.collection("唐诗","长恨歌");settle(34)
        d.selectedEntry=d.shelf.search("长恨歌","唐诗","全书体",1).first()
        d.panel="展帖";settle();view("entry")
        val entry=d.selectedEntry!!
        d.go(Session(entry.id,0,1,4,false,false,0,false,WENKAI,1,-1,System.currentTimeMillis()))
        settle(25)
        back("展帖");back("藏帖");back("字帖");back("")
        for(i in 0..23){
            val p=exercisePage(i,1)
            val clean=d.art.guide(p.clean(),160,160)
            for(y in 0 until 160 step 8)for(x in 0 until 160 step 8)assertEquals(0,clean.getPixel(x,y) ushr 24)
        }
        ctl.pause().stop().destroy()
    }
}
