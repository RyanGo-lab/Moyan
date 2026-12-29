package studio.mojing.ink

import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Looper
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import org.junit.Test
import org.junit.Assert.*
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import androidx.activity.compose.setContent
import androidx.compose.runtime.CompositionLocalProvider
import java.io.File
import java.time.Duration
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

private fun capture(host:MainActivity,name:String){
    val root=host.window.decorView
    val layout=checkNotNull(host.d.stage.layout)
    val b=Bitmap.createBitmap(root.width,root.height,Bitmap.Config.ARGB_8888)
    root.draw(Canvas(b))
    repeat(8){Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(32));Thread.sleep(15)}
    root.draw(Canvas(b))
    if(name in setOf("phone-name","phone-paper","writing","paper")){
        val colors=HashSet<Int>()
        // Native Robolectric can publish the first Compose layer a few frames late
        // when the build and lint workers share the host. Check one complete frame.
        for(frame in 0..45){
            colors.clear()
            for(y in root.height/5 until root.height*4/5 step 3)for(x in 0 until root.width step 3)colors.add(b.getPixel(x,y))
            if(colors.size>90)break
            Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(32))
            Thread.sleep(20)
            b.eraseColor(0)
            root.draw(Canvas(b))
        }
        if(colors.size<=90)File("build/proofs/$name-not-ready.png").outputStream().use{b.compress(Bitmap.CompressFormat.PNG,100,it)}
        assertTrue("$name missing content: ${colors.size} colors",colors.size>90)
    }
    val dir=File("build/proofs").apply{mkdirs()}
    File(dir,"$name.png").outputStream().use{b.compress(Bitmap.CompressFormat.PNG,100,it)}
    File(dir,"$name.txt").writeText((listOf(layout.sheet)+layout.bowls).joinToString("\n"){"${it.x} ${it.y} ${it.w} ${it.h}"})
    val p=host.d.page
    val guide=host.d.art.guide(p,p.w,p.h)
    File(dir,"$name-guide.png").outputStream().use{guide.compress(Bitmap.CompressFormat.PNG,100,it)}
}
// A separate worker keeps Activity destruction and Compose frame clocks isolated.
@RunWith(RobolectricTestRunner::class)
@Config(sdk=[34],qualifiers="w390dp-h850dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class PhoneTest {
    @Test fun phone(){
        val controller=Robolectric.buildActivity(MainActivity::class.java).setup()
        val host=controller.get()
        val looper=Shadows.shadowOf(Looper.getMainLooper())
        for(i in 0..20){looper.idleFor(Duration.ofMillis(32));Thread.sleep(14)}
        assertTrue(host.d.ready)
        capture(host,"phone")
        host.d.query="林雨欣"
        val root=host.window.decorView
        val canvas=Canvas(Bitmap.createBitmap(root.width,root.height,Bitmap.Config.ARGB_8888))
        for((dest,proof) in listOf("偏好" to "phone-settings","字帖库" to "phone-start","文房" to "phone-salon","落款" to "phone-sign","寻字" to "phone-name")){
            host.d.panel=dest
            repeat(32){looper.idleFor(Duration.ofMillis(32));if(it%4==0)root.draw(canvas);Thread.sleep(16)}
            assertEquals(dest,host.d.panel)
            capture(host,proof)
            host.onBackPressedDispatcher.onBackPressed()
            repeat(13){looper.idleFor(Duration.ofMillis(32));Thread.sleep(12)}
            assertEquals("",host.d.panel)
        }
        assertEquals(5,listOf("settings","start","salon","sign","name").map{File("build/proofs/phone-$it.png").readBytes().contentHashCode()}.distinct().size)
        host.d.panel="纸笺"
        host.setContentView(androidx.compose.ui.platform.ComposeView(host).apply{setContent{CompositionLocalProvider(LocalDesk provides host.d){ Box(Modifier.fillMaxSize().background(androidx.compose.ui.graphics.Color.Transparent)){PaperPicker(host.d,104.dp)} }}})
        repeat(22){looper.idleFor(Duration.ofMillis(32));Thread.sleep(14)};capture(host,"phone-paper")
        host.setContent{};host.d.panel="";looper.idleFor(Duration.ofMillis(300))
        controller.pause().stop().destroy()
    }
}
@RunWith(RobolectricTestRunner::class)
@Config(sdk=[34],qualifiers="w700dp-h840dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class StudioTest {
    @Test fun touchAndGallery(){
        val controller=Robolectric.buildActivity(MainActivity::class.java).setup()
        val host=controller.get()
        val d=host.d
        val looper=Shadows.shadowOf(Looper.getMainLooper())
        for(i in 0..15){looper.idleFor(Duration.ofMillis(32));Thread.sleep(12)}
        assertTrue(d.ready)
        d.audio=false;d.haptic=false
        val area=checkNotNull(d.stage.layout).sheet
        capture(host,"expanded")
        val hit=d.view.eraserHit
        assertTrue(hit.width()>=120f)
        val touchTime=SystemClock.uptimeMillis()
        for(action in 0..1){
            val tap=MotionEvent.obtain(touchTime,touchTime+action*70,action,1,
                arrayOf(MotionEvent.PointerProperties().apply{id=0;toolType=1}),
                arrayOf(MotionEvent.PointerCoords().apply{x=hit.centerX();y=hit.centerY();touchMajor=69f;touchMinor=45f}),
                0,0,1f,1f,0,0,android.view.InputDevice.SOURCE_TOUCHSCREEN,0)
            host.dispatchTouchEvent(tap);tap.recycle()
        }
        looper.idleFor(Duration.ofMillis(85));assertTrue("left eraser",d.eraser);d.eraser=false
        val beforePaper=d.stage.cam
        d.panel="纸笺"
        repeat(26){looper.idleFor(Duration.ofMillis(32));Thread.sleep(15)}
        capture(host,"paper")
        d.panel=""
        for(index in papers.indices){
            d.edit(d.page.copy(paper=index))
            assertEquals(beforePaper,d.stage.cam)
            assertEquals(index,d.page.paper)
        }
        d.edit(d.page.copy(paper=1))
        d.immersive=true
        d.toggleLock()
        assertTrue(d.corner)
        repeat(25){looper.idleFor(Duration.ofMillis(32));Thread.sleep(12)}
        assertFalse(d.corner)
        fun tapHandle(inset:Float=21f){
            val start=SystemClock.uptimeMillis()
            for(action in 0..1){
                val tap=MotionEvent.obtain(start,start+action*70,action,1,
                    arrayOf(MotionEvent.PointerProperties().apply{id=0;toolType=1}),
                    arrayOf(MotionEvent.PointerCoords().apply{x=d.view.width-inset*d.density;y=34*d.density;touchMajor=12f}),
                    0,0,1f,1f,0,0,android.view.InputDevice.SOURCE_TOUCHSCREEN,0)
                host.dispatchTouchEvent(tap);tap.recycle()
            }
            repeat(19){looper.idleFor(Duration.ofMillis(32));Thread.sleep(14)}
        }
        tapHandle()
        looper.idleFor(Duration.ofMillis(3100))
        assertTrue(d.corner)
        capture(host,"corner")
        tapHandle(149f)
        assertTrue(d.clean);assertTrue(d.corner)
        tapHandle(149f)
        assertFalse(d.clean);assertTrue(d.corner)
        tapHandle()
        assertFalse(d.corner)
        capture(host,"immersive")
        tapHandle()
        assertTrue(d.corner);assertTrue(d.history.lines.isEmpty())
        d.toggleLock();tapHandle(87f)
        assertFalse(d.immersive)
        d.immersive=true;assertTrue(d.corner);d.immersive=false
        looper.idleFor(Duration.ofMillis(340))
        val t=SystemClock.uptimeMillis()+1000
        fun event(action:Int,dt:Long,x:Float,tool:Int=MotionEvent.TOOL_TYPE_FINGER,buttons:Int=0){
            val prop=MotionEvent.PointerProperties().apply{id=0;toolType=tool}
            val coord=MotionEvent.PointerCoords().apply{this.x=x;y=area.y+area.h*.5f}
            val e=MotionEvent.obtain(t,t+dt,action,1,arrayOf(prop),arrayOf(coord),0,buttons,1f,1f,0,0,android.view.InputDevice.SOURCE_TOUCHSCREEN,0)
            e.source=android.view.InputDevice.SOURCE_TOUCHSCREEN
            d.view.onTouchEvent(e)
            e.recycle()
        }
        event(0,0,390f);event(2,9,410f)
        assertTrue(d.view.waitingForPinch)
        event(3,20,440f)
        assertFalse(d.view.waitingForPinch)
        assertEquals(0,d.history.lines.size)
        fun fingers(a:Int,ms:Long,vararg xs:Float){
            val e=MotionEvent.obtain(t,t+ms,a,xs.size,Array(xs.size){i->MotionEvent.PointerProperties().apply{id=i;toolType=1}},
                Array(xs.size){i->MotionEvent.PointerCoords().apply{x=xs[i];y=area.y+area.h*.5f;touchMajor=17f}},
                0,0,1f,1f,0,0,android.view.InputDevice.SOURCE_TOUCHSCREEN,0)
            d.view.onTouchEvent(e);e.recycle()
        }
        fingers(0,25,600f);fingers(2,44,589f)
        assertTrue(d.view.waitingForPinch)
        fingers(261,53,589f,811f);fingers(2,65,565f,835f);fingers(262,73,565f,835f);fingers(1,79,565f)
        assertTrue(d.stage.cam.factor in 1.01f..1.2f)
        assertTrue(d.history.lines.isEmpty());assertFalse(d.view.waitingForPinch)
        d.reset()
        event(0,100,360f);event(2,112,460f);event(1,125,490f)
        assertEquals(1,d.history.lines.size)
        assertEquals(3,d.history.lines.first().path.size)
        d.hand(2)
        event(0,141,380f);event(2,151,400f);event(1,161,424f)
        assertTrue(d.history.lines.last().erase);assertFalse(d.eraser)
        d.undo();d.hand(0)
        d.edit(d.page.copy(layers=Layers(enabled=true,active=1)))
        d.eraser=true
        event(0,200,360f);event(2,212,460f);event(1,225,490f)
        assertEquals(1,d.history.lines.last().layer)
        assertTrue(d.history.lines.last().erase)
        assertEquals(ToolState.ERASER_GRACE,d.clock.state)
        d.eraser=false
        val first=d.history.lines[0]
        val old=d.page
        val camera=d.stage.cam
        d.toggleGuide();assertTrue(d.stage.clean)
        d.clear()
        assertTrue(d.history.lines.visibleInk().isEmpty())
        assertEquals(old,d.page)
        assertEquals(camera,d.stage.cam)
        d.undo()
        assertEquals(first,d.history.lines.first())
        d.toggleGuide()
        assertFalse(d.stage.clean)
        d.history.back();d.changed()
        assertEquals(0,d.history.lines.single().layer)
        d.dip(1,0f,0f,.22f,.1f,80f)
        val low=d.ink
        assertTrue(low<1f)
        d.dip(0,.1f,0f,.22f,.1f,80f)
        assertTrue(d.ink>low)
        assertEquals(44f,d.rubber.size(2f,2f,false),0f)
        d.rubber.diameter=80f
        assertEquals(160f,d.rubber.size(1f,2f,false),0f)
        d.edit(d.page.copy(layers=Layers()))
        d.eraser=true;d.rubber.whole=true
        event(0,500,380f);event(1,512,401f)
        assertTrue(d.history.lines.visibleInk().isEmpty())
        d.undo()
        assertEquals(first,d.history.lines.single())
        d.rubber.whole=false;d.eraser=false
        d.toggleGuide()
        event(0,540,360f);event(1,558,450f)
        d.toggleGuide()
        assertEquals(2,d.history.lines.size)
        assertEquals(old.text,d.page.text)
        val held=MotionEvent.BUTTON_STYLUS_PRIMARY
        val pen=MotionEvent.TOOL_TYPE_STYLUS
        event(0,570,355f,pen,held);event(2,580,367f,pen,held)
        event(2,591,390f,pen);event(1,600,430f,pen)
        assertTrue(d.history.lines.last().erase)
        // The button arms the same clock as the rail. Release does not end a drag.
        assertEquals(4,d.history.lines.last().path.size)
        assertEquals(ToolState.ERASER_GRACE,d.clock.state)
        assertEquals(1000L,d.clock.interval)
        val savedLines=d.history.lines
        d.sideUndo=true
        d.view.sideChange(true,1,false)
        val once=d.history.lines
        assertEquals(savedLines.size-1,once.size)
        d.view.sideChange(true,1,false)
        assertSame(once,d.history.lines)
        d.view.sideChange(false,1,false)
        d.sideUndo=false
        d.redo()
        assertEquals(savedLines,d.history.lines)
        d.eraser=false
        val stable=d.work
        d.split=true
        val split=arrange(1400,1680,2f,100,270,d)
        val left=checkNotNull(split.left)
        assertEquals(left.w,split.sheet.w)
        assertEquals(40,split.sheet.x-left.x-left.w)
        d.toggleGuide()
        assertNull(arrange(1400,1680,2f,100,270,d).left)
        d.toggleGuide()
        assertEquals(split,arrange(1400,1680,2f,100,270,d))
        d.split=false
        assertEquals(stable,d.work)
        // Palm reaches the shelf before pen down. It must neither open the
        // chooser on lift nor steal the stylus stream from the sheet.
        fun two(action:Int,dt:Long,withPen:Boolean){
            val props=Array(if(withPen)2 else 1){i->MotionEvent.PointerProperties().apply{
                id=i;toolType=if(i==0)MotionEvent.TOOL_TYPE_FINGER else pen
            }}
            val coords=Array(props.size){i->MotionEvent.PointerCoords().apply{
                x=if(i==0)d.view.width*.9f else dt-360f
                y=if(i==0)d.view.height*.9f else area.y+area.h*.5f
            }}
            val e=MotionEvent.obtain(t+700,t+dt,action,props.size,props,coords,0,0,1f,1f,0,0,android.view.InputDevice.SOURCE_TOUCHSCREEN,0)
            d.view.onTouchEvent(e);e.recycle()
        }
        two(0,700,false)
        two(MotionEvent.ACTION_POINTER_DOWN or (1 shl MotionEvent.ACTION_POINTER_INDEX_SHIFT),720,true)
        two(2,730,true)
        two(MotionEvent.ACTION_POINTER_UP or (1 shl MotionEvent.ACTION_POINTER_INDEX_SHIFT),742,true)
        two(1,781,false)
        assertEquals("",d.panel)
        assertEquals(stable.lines.size+1,d.history.lines.size)
        assertEquals(3,d.history.lines.last().path.size)
        assertTrue(d.history.lines.last().path.all{it.tool==pen})
        fun rack(timing:Long,tool:Int,duration:Long=80L,yPos:Float=.90f,attached:Boolean=true){
            for(action in 0..1){
                val prop=MotionEvent.PointerProperties().apply{id=0;toolType=tool}
                val coord=MotionEvent.PointerCoords().apply{x=d.view.width*.9f;y=d.view.height*yPos}
                val e=MotionEvent.obtain(t+timing,t+timing+action*duration,action,1,arrayOf(prop),arrayOf(coord),0,0,1f,1f,0,0,android.view.InputDevice.SOURCE_TOUCHSCREEN,0)
                if(attached)host.dispatchTouchEvent(e) else d.view.onTouchEvent(e)
                e.recycle()
            }
        }
        d.locked=true
        rack(1500,MotionEvent.TOOL_TYPE_FINGER)
        assertEquals(2,d.activePen);assertTrue(d.locked);d.locked=false
        assertEquals("",d.panel)
        rack(1730,MotionEvent.TOOL_TYPE_FINGER)
        assertEquals("",d.panel)
        rack(1920,MotionEvent.TOOL_TYPE_STYLUS,yPos=.81f)
        assertEquals(0,d.activePen);assertEquals("",d.panel)
        rack(2280,MotionEvent.TOOL_TYPE_STYLUS,530)
        assertEquals("笔架",d.panel)
        d.panel=""
        ReturnTest().deepAlbumReturn(host)
        host.setContent{CompositionLocalProvider(LocalDesk provides d){Gallery(d)}}
        looper.idleFor(Duration.ofMillis(320))
        val root=host.window.decorView
        val b=Bitmap.createBitmap(root.width,root.height,Bitmap.Config.ARGB_8888)
        root.draw(Canvas(b))
        val f=File("build/proofs/gallery.png")
        f.parentFile!!.mkdirs()
        f.outputStream().use{b.compress(Bitmap.CompressFormat.PNG,100,it)}
        val extras=d.shelf.featured()
        assertTrue("featured count "+extras.size,extras.size>300)
        assertEquals(extras.size,extras.distinctBy{it.id}.size)
        assertTrue(d.art.has(WENKAI,'张'))
        val absent="张昕涵睿欣彤玥".first{!d.art.has("LXGWSeal-Regular.ttf",it) && d.art.has(WENKAI,it)}
        assertEquals(WENKAI,d.art.faceFor("LXGWSeal-Regular.ttf",absent.code))
        d.query="王小明"
        d.panel="寻字"
        host.setContent{CompositionLocalProvider(LocalDesk provides d){
            if(d.panel!="")Panels(d)
        }}
        fun settle(){repeat(32){looper.idleFor(Duration.ofMillis(32));Thread.sleep(18)}}
        settle()
        capture(host,"finder")
        host.setContent{CompositionLocalProvider(LocalDesk provides d){
            if(d.panel=="寻字")Box(Modifier.fillMaxSize().background(night)){FontWall(d,fontsForStudy,d.query,WENKAI,{}){}}
            else Panels(d)
        }}
        settle();capture(host,"fonts")
        d.panel="";d.panel="文房";settle();capture(host,"settings")
        d.panel="笔法";settle();capture(host,"writing")
        d.panel="笔架";settle();capture(host,"rack")
        d.panel="";d.panel="快捷键";settle();capture(host,"edge")
        d.panel="";d.panel="落款";settle();capture(host,"sign")
        assertFalse(d.advanced)
        val basic=d.activePen
        val slots=d.options.slots
        d.switchAdvanced(true);d.panel="";d.panel="颜料";settle();capture(host,"ink-colors")
        assertEquals(5,fontsForStudy.size)
        assertSame(d.art.font(WENKAI),d.art.font("Xiaolai-Regular.ttf"))
        assertEquals(papers.indices.toList(),(everydayPapers+studioPapers).sorted())
        assertEquals(papers.size,stock.size)
        assertEquals(papers.size,paperColors.size)
        val oldTone=d.tint
        d.quick(ROSE);assertEquals(6,d.strokeFinish);assertNotEquals(oldTone,d.strokeTone)
        d.quick(AZURE);assertEquals(7,d.strokeFinish);assertEquals(0xff13428e.toInt(),d.strokeTone)
        d.quick(12);assertEquals(7,d.strokeFinish);assertEquals(12,d.activePen)
        d.solidInk(oldTone);assertEquals(oldTone,d.strokeTone);assertEquals(0,d.strokeFinish)
        d.options.put(2,12)
        d.inkFinish=2;d.color(inkTones[27])
        d.storeFormula(0,"金笺")
        d.quick(13);d.inkFinish=0;d.useFormula(0)
        assertEquals(12,d.activePen);assertEquals(0,d.inkFinish);assertEquals(0,d.strokeFinish)
        assertEquals(.81f,d.config.flatness,.001f)
        d.panel="";d.panel="专业笔架";settle();capture(host,"pro-pens")
        d.panel="";d.panel="偏好";settle();capture(host,"advanced")
        d.switchAdvanced(false)
        assertEquals(slots,d.options.slots);assertEquals(basic,d.activePen)
        d.quick(ROSE);assertEquals(basic,d.activePen);assertEquals(0,d.strokeFinish)
        d.switchAdvanced(true);assertEquals(12,d.options.slots[2]);d.switchAdvanced(false)
        d.panel="笔位";settle();capture(host,"slots")
        assertTrue("automatic matching is the initial setting",d.autoPen)
        val manual=d.setup
        d.autoSelect(true)
        d.create(Page("永字八法",h=1600,text="永",size=1300f),curated=true)
        assertNotNull(d.matched)
        val single=d.config.size
        d.panel="";d.panel="偏好";settle();capture(host,"match")
        d.persist()
        assertEquals(manual.brush.pen,d.prefs.getInt("lastNib",-1))
        d.create(Page("小字",text="静夜思",size=165f),curated=true)
        assertTrue(single>d.config.size*3)
        d.create(Page("自选",text="林雨欣"))
        assertNull(d.matched);assertEquals(manual,d.setup)
        d.create(Page("墨竹",image="bamboo"))
        assertNotNull(d.matched)
        d.autoSelect(false)
        assertEquals(manual,d.setup)
        d.autoSelect(true)
        assertNotNull(d.matched)
        d.locked=true
        rack(2950,MotionEvent.TOOL_TYPE_FINGER,attached=false)
        assertTrue(d.locked);assertNull(d.matched);assertEquals(2,d.activePen)
        d.locked=false
        d.options.put(1,9)
        d.quick(9);assertEquals(9,d.activePen)
        val custom=d.setup
        d.choose(0);d.quick(9)
        assertEquals(custom,d.setup)
        d.options.put(1,1)
        d.choose(5)
        assertNull(d.matched)
        assertEquals(5,d.config.pen)
        d.autoSelect(false)
        d.choose(manual.brush.pen)
        d.panel="";d.panel="画谱";settle();capture(host,"studies-wall")
        d.panel="";d.panel="字帖库";settle();capture(host,"lessons")
        d.panel="";d.collection("唐诗");settle();capture(host,"poems")
        d.startCopy("王小明",d.page.font,1,false,true,3,3);settle()
        assertEquals("王小明".repeat(3),d.page.text)
        assertEquals(1600,d.page.h)
        assertTrue(d.session!!.key<0)
        val form=d.shelf.forms("永").first()
        d.charPractice("永",d.page.font,form,1,1,false,false)
        assertTrue(d.art.strokeWidth(d.page.image)!! in 10f..200f)
        d.history.change(listOf(Stroke(Settings(engine=1),d.tint,1f,.5f,1,path=arrayListOf(Sample(800f,800f,1),Sample(810f,820f,8)))))
        d.changed()
        d.writeBack()
        settle()
        assertEquals(form.entry.file,d.page.image)
        assertEquals(1,d.history.lines.size)
        val scale=minOf(d.page.w.toFloat()/form.entry.width,d.page.h.toFloat()/form.entry.height)
        assertEquals((form.x+form.w*.5f)*scale,d.history.lines.first().path.first().x,1f)
        d.undo()
        assertEquals(0,d.history.lines.size)
        d.collection("绘画")
        settle()
        capture(host,"shelf")
        d.panel="";d.collection("书迹");settle();capture(host,"rubbings")
        d.collection("唐诗","长恨歌")
        settle()
        val book=d.shelf.search(d.lookup,d.category,"全书体",8).first()
        val plan=Session(book.id,0,0,6,false,false,1,true,d.page.font,1,-1,System.currentTimeMillis())
        d.go(plan)
        settle()
        val leaf=checkNotNull(d.session)
        assertTrue(leaf.count>1)
        val firstPage=d.id
        d.go(leaf.copy(index=1))
        settle()
        assertNotEquals(firstPage,d.id)
        assertEquals(1,Session.decode(d.prefs.getString("location.${book.id}",null))!!.index)
        d.go(leaf)
        settle()
        assertEquals(firstPage,d.id)
        assertFalse(d.store.snapshot().any{it.id==firstPage})
        d.commit(scene(1).lines.first())
        d.go(leaf.copy(index=1));settle()
        d.go(leaf);settle()
        assertEquals(firstPage,d.id)
        assertEquals(1,d.history.lines.size)
        assertTrue(d.store.snapshot().any{it.id==firstPage})
        controller.pause().stop().destroy()
    }
}
