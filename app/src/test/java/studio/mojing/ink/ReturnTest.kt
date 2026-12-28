package studio.mojing.ink

import android.os.Looper
import android.view.MotionEvent
import android.view.MotionEvent.*
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch
import org.junit.Test
import org.junit.Assert.*
import org.junit.runner.RunWith
import org.robolectric.*
import org.robolectric.annotation.*
import java.time.Duration
import java.io.File
import android.graphics.Bitmap

@RunWith(RobolectricTestRunner::class)
@Config(sdk=[34],qualifiers="w700dp-h840dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ReturnTest{
    fun deepAlbumReturn(host:MainActivity){
        val d=host.d
        val looper=Shadows.shadowOf(Looper.getMainLooper())
        val canvas=android.graphics.Canvas(Bitmap.createBitmap(8,8,Bitmap.Config.ARGB_8888))
        fun tick(n:Int=18){repeat(n){looper.idleFor(Duration.ofMillis(32));if(it%5==0)host.window.decorView.draw(canvas);Thread.sleep(12)}}
        tick()
        val stub=Bitmap.createBitmap(12,12,Bitmap.Config.ARGB_8888)
        fun preview(id:Long){
            for(side in listOf(480,820)){
                val file=File(host.cacheDir,"prev5-$id-$side.png")
                file.outputStream().use{stub.compress(Bitmap.CompressFormat.PNG,100,it)}
                file.setLastModified(System.currentTimeMillis()+90000)
            }
        }
        preview(d.id)
        val example=scene(1).lines.take(1)
        for(i in 1L..96L){
            d.store.save(Work(i,Page("习作$i",h=1400+(i%4).toInt()*300),example))
            preview(i)
        }
        for(j in 0..1000){if(File(d.store.root,"96/index").exists())break;tick(1)}
        d.panel="文房";tick()
        d.panel="卷册";tick(35)
        for(i in 1..70){if(d.album.records.size>=96)break;tick(2)}
        val mem=d.album
        assertTrue("files ${d.store.list().size}, grid ${mem.records.size}, panel ${d.panel}",mem.records.size>=96)
        val state=mem.grid(mem.records)
        host.lifecycleScope.launch{state.scrollToItem(63,27)}
        tick()
        val index=state.firstVisibleItemIndex
        assertTrue("scrolled to $index",index>45)
        val offset=state.firstVisibleItemScrollOffset
        val original=mem.records[index].id
        val record=mem.records[index+3]
        mem.focus=record;tick()
        host.onBackPressedDispatcher.onBackPressed();tick()
        assertEquals("卷册",d.panel);assertNull(mem.focus)
        assertEquals(index,state.firstVisibleItemIndex)
        mem.focus=record;tick()
        host.open(record.id);tick(30)
        assertEquals(record.id,d.id);assertEquals("",d.panel)
        host.onBackPressedDispatcher.onBackPressed();tick(30)
        assertEquals("卷册",d.panel)
        assertEquals(original,mem.records[state.firstVisibleItemIndex].id)
        assertEquals(offset,state.firstVisibleItemScrollOffset)
        mem.save()
        val restored=AlbumMemory(d.prefs)
        restored.update(d.store.list())
        val grid=restored.grid(restored.records)
        assertEquals(original,restored.records[grid.firstVisibleItemIndex].id)
        assertEquals(offset,grid.firstVisibleItemScrollOffset)
        host.onBackPressedDispatcher.onBackPressed();tick()
        assertEquals("文房",d.panel)
        d.panel="";tick()
    }
    @Test fun galleryReturnAndExit(){
        val ctl=Robolectric.buildActivity(MainActivity::class.java).setup()
        val host=ctl.get()
        val d=host.d
        val looper=Shadows.shadowOf(Looper.getMainLooper())
        val root=host.window.decorView
        val bitmap=Bitmap.createBitmap(root.width,root.height,Bitmap.Config.ARGB_8888)
        val canvas=android.graphics.Canvas(bitmap)
        fun tick(){repeat(25){looper.idleFor(Duration.ofMillis(32));if(it%5==0)root.draw(canvas);Thread.sleep(12)}}
        tick()
        d.panel="字帖";tick()
        repeat(5){if(d.features.isEmpty())tick()}
        assertTrue("found ${d.features.size}, panel ${d.panel}",d.features.size>300)
        File("build/proofs").mkdirs()
        File("build/proofs/featured-count.txt").writeText((15+d.features.size).toString())
        val entry=d.features.first{it.file.isEmpty()}
        host.lifecycleScope.launch{d.featuredScroll.scrollToItem(58,12)}
        tick()
        File("build/proofs/featured.png").outputStream().use{bitmap.compress(Bitmap.CompressFormat.PNG,100,it)}
        val index=d.featuredScroll.firstVisibleItemIndex
        assertTrue(index>25)
        d.go(Session(entry.id,0,1,4,false,false,0,false,WENKAI,1,-1,System.currentTimeMillis()))
        tick()
        assertEquals("",d.panel);assertTrue(d.fromGallery)
        host.onBackPressedDispatcher.onBackPressed();tick()
        assertEquals("字帖",d.panel);assertEquals(index,d.featuredScroll.firstVisibleItemIndex)
        host.onBackPressedDispatcher.onBackPressed();tick()
        assertEquals("",d.panel)
        host.onBackPressedDispatcher.onBackPressed()
        assertFalse(host.isFinishing)
        host.onBackPressedDispatcher.onBackPressed()
        assertTrue(host.isFinishing)
        ctl.pause().stop().destroy()
    }
    @Test fun projectedNibAndSavedInk(){
        val cfg=Settings(1,size=60f,gamma=0f,engine=1,finish=3,flatness=.76f,nibAngle=0f)
        val ink=Stroke(cfg,inkTones[8],1f,.1f,1)
        fun run(x:Float,y:Float):Float{
            val b=BristleSimulator(ink)
            val mesh=Mesh()
            for(i in 0..80)b.feed(Sample(i*x,i*y,i*10L),mesh)
            return b.diameter
        }
        assertTrue(run(0f,4f)>run(4f,0f)*3f)
        val out=java.io.ByteArrayOutputStream()
        java.io.ObjectOutputStream(out).use{it.writeObject(ink)}
        val restored=java.io.ObjectInputStream(out.toByteArray().inputStream()).use{it.readObject()} as Stroke
        assertEquals(ink,restored)
        assertEquals(36,inkTones.distinct().size)
    }
    @Test fun smoothStepAndButton(){
        val router=TouchRouter()
        val hit=android.graphics.RectF(0f,0f,124f,124f)
        val events=mutableListOf<Int>()
        for(action in 0..1){
            val e=obtain(1,1L+action*70,action,1,arrayOf(PointerProperties().apply{id=0;toolType=1}),
                arrayOf(PointerCoords().apply{x=58f;y=52f;touchMajor=70f;touchMinor=43f}),0,0,1f,1f,0,0,android.view.InputDevice.SOURCE_TOUCHSCREEN,0)
            router.route(e,2f,hit){events.add(it.actionMasked);true}
            e.recycle()
        }
        assertEquals(listOf(0,1),events)
        assertEquals(1f,pinchDelta(4f,100f,0f,0f,8f,2f).first,0f)
        assertTrue(pinchDelta(61f,510f,3.13f,-3.13f,8f,2f).first<1.14f)
        assertTrue(kotlin.math.abs(pinchDelta(110f,116f,3.13f,-3.13f,8f,2f).second)<.03f)
    }
    @Test fun contactRouting(){
        val router=TouchRouter()
        val seen=mutableListOf<Pair<Int,Int>>()
        var armed=false
        fun send(action:Int,time:Long,vararg tools:Int,big:Boolean=false){
            val props=Array(tools.size){j->PointerProperties().apply{id=if(tools.size==1 && tools[j]==2)1 else j;toolType=tools[j]}}
            val coords=Array(tools.size){j->PointerCoords().apply{x=100f;y=200f;pressure=.41f;touchMajor=if(big && j==0)86f else 10f}}
            val e=obtain(100,time,action,tools.size,props,coords,0,0,1f,1f,0,0,android.view.InputDevice.SOURCE_TOUCHSCREEN,0)
            router.route(e,2f,allowRub=armed){seen+=it.actionMasked to it.getToolType(0);true}
            e.recycle()
        }
        send(ACTION_DOWN,100,1,big=true)
        send(ACTION_POINTER_DOWN or 256,105,1,2,big=true)
        send(ACTION_MOVE,110,1,2,big=true)
        send(ACTION_POINTER_UP or 256,125,1,2,big=true)
        send(ACTION_UP,128,1,big=true)
        assertEquals(listOf(0 to 2,2 to 2,1 to 2),seen)
        seen.clear()
        send(ACTION_DOWN,130,1);send(ACTION_MOVE,144,1,big=true);send(ACTION_UP,150,1)
        assertEquals(listOf(0 to 1,3 to 1),seen)
        seen.clear()
        send(ACTION_DOWN,152,1);send(ACTION_POINTER_DOWN or 256,160,1,2)
        send(ACTION_POINTER_UP,165,1,2);send(ACTION_UP,170,2)
        assertEquals(listOf(0 to 1,3 to 1,0 to 2,1 to 2),seen)
        armed=true;seen.clear()
        send(ACTION_DOWN,180,1,big=true)
        send(ACTION_POINTER_DOWN or 256,185,1,1,big=true)
        send(ACTION_MOVE,190,1,1,big=true)
        send(ACTION_POINTER_UP or 256,205,1,1,big=true)
        send(ACTION_UP,210,1,big=true)
        assertEquals(listOf(0 to 1,2 to 1,1 to 1),seen)
    }
}
