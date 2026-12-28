package studio.mojing.ink

import android.os.Looper
import android.os.SystemClock
import android.view.MotionEvent
import androidx.compose.ui.geometry.Offset
import java.time.Duration
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.*
import org.robolectric.annotation.*

@RunWith(RobolectricTestRunner::class)
@Config(sdk=[34],qualifiers="w700dp-h840dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class Revision105Test{
    @Test fun palmTimerRecoveryAndDesk(){
        val ctl=Robolectric.buildActivity(MainActivity::class.java).setup()
        val host=ctl.get()
        val d=host.d
        val looper=Shadows.shadowOf(Looper.getMainLooper())
        fun settle(n:Int=25){repeat(n){looper.idleFor(Duration.ofMillis(32));Thread.sleep(13)}}
        settle()
        d.audio=false;d.haptic=false
        assertTrue(d.ready)
        val root=host.window.decorView
        val frame=android.graphics.Canvas(android.graphics.Bitmap.createBitmap(root.width,root.height,android.graphics.Bitmap.Config.ARGB_8888))
        fun draw(){root.draw(frame);settle(7);root.draw(frame)}
        val store=d.store
        val den=d.density
        val sheet=checkNotNull(d.stage.layout).sheet
        val y=sheet.y+sheet.h*.5f
        val x=sheet.x+sheet.w*.5f
        val pen=MotionEvent.TOOL_TYPE_STYLUS
        fun event(start:Long,dt:Long,a:Int,px:Float,py:Float,tool:Int=1,rail:Boolean=false,major:Float=11f){
            val e=MotionEvent.obtain(start,start+dt,a,1,
                arrayOf(MotionEvent.PointerProperties().apply{id=0;toolType=tool}),
                arrayOf(MotionEvent.PointerCoords().apply{this.x=px;this.y=py;touchMajor=major*den;touchMinor=12*den;pressure=.6f}),
                0,0,1f,1f,0,0,android.view.InputDevice.SOURCE_TOUCHSCREEN,0)
            if(rail)host.dispatchTouchEvent(e) else d.view.onTouchEvent(e)
            e.recycle()
        }
        fun stroke(tool:Int,w:Float=35f){
            val t=SystemClock.uptimeMillis()
            for((j,a) in listOf(0,2,1).withIndex())event(t,40L*j,a,x+w*j,y,tool)
        }
        d.create(Page())
        d.immersive=true;settle(12);draw()
        d.switchAdvanced(true)
        d.quick(ROSE);stroke(pen)
        d.quick(AZURE);stroke(pen)
        d.switchAdvanced(false);stroke(pen)
        assertEquals(listOf(6,7,0),d.history.lines.map{it.cfg.finish})
        assertEquals(0xffd95e8b.toInt(),d.history.lines[0].tone)
        assertEquals(0xff13428e.toInt(),d.history.lines[1].tone)
        d.switchAdvanced(true)
        d.selectDye(6);d.quick(0);stroke(pen)
        val small=d.history.lines.last()
        d.quick(3);stroke(pen)
        val big=d.history.lines.last()
        assertTrue(small.cfg.size<big.cfg.size)
        assertEquals(6,small.cfg.finish);assertEquals(6,big.cfg.finish)
        d.switchAdvanced(false)
        d.hand(3);stroke(1);assertEquals(1,d.history.lines.last().path.last().tool)
        d.hand(0);stroke(pen);val written=d.history.lines.size;stroke(1)
        assertEquals(written,d.history.lines.size)
        d.create(Page());d.immersive=true;settle(12);draw()
        val key=d.view.eraserHit
        assertFalse(key.isEmpty)
        fun thumb(ms:Long,drift:Float){
            val t=SystemClock.uptimeMillis()
            event(t,0,0,key.left-5*den,key.centerY(),rail=true,major=54f)
            event(t,ms,1,key.left-5*den+drift*den,key.centerY(),rail=true,major=54f)
        }
        thumb(720,1f);assertFalse(d.eraser)
        thumb(100,19f);assertFalse(d.eraser)
        thumb(94,3f);assertTrue(d.eraser)
        val due=d.clock.due
        stroke(1,1f)
        assertEquals(due,d.clock.due)
        assertTrue(d.history.lines.isEmpty())
        looper.idleFor(Duration.ofMillis(1001));assertFalse(d.eraser)
        val t=SystemClock.uptimeMillis()
        val ux=d.rail.undo.centerX();val uy=d.rail.undo.centerY()
        val old=key.centerX()
        val cam=d.stage.cam
        event(t,0,0,ux,uy,rail=true)
        event(t,420,2,ux+70*den,uy+20*den,rail=true)
        event(t,490,1,ux+70*den,uy+20*den,rail=true)
        settle(9);draw()
        assertEquals(70*den,d.railOffset.x,1f)
        assertEquals(old+70*den,key.centerX(),1f)
        assertEquals(cam,d.stage.cam)
        d.create(Page())
        assertEquals(Offset.Zero,d.railOffset)
        d.hand(0);d.choose(1);d.selectMode(0)
        stroke(1,0f);stroke(1,1f)
        val palmStart=SystemClock.uptimeMillis()
        event(palmStart,0,0,x,y)
        event(palmStart,410,2,x+1,y)
        event(palmStart,500,1,x+60,y)
        assertTrue(d.history.lines.isEmpty())
        settle(8);draw()
        fun restingTap(px:Float,py:Float,palm:Float,major:Float,pad:Float=19f,minor:Float=12f,roll:Float=0f,canceled:Boolean=false){
            val start=SystemClock.uptimeMillis()
            for((j,a) in listOf(0,261,262,1).withIndex()){
                val count=if(a>1)2 else 1
                val e=MotionEvent.obtain(start,start+listOf(0L,640L,722L,840L)[j],a,count,
                    Array(count){k->MotionEvent.PointerProperties().apply{id=k+3;toolType=1}},
                    Array(count){k->MotionEvent.PointerCoords().apply{
                        this.x=if(k==0)palm else px+if(j==2)roll*den else 0f;this.y=if(k==0)y else py
                        touchMajor=(if(k==0)major else pad)*den;touchMinor=minor*den
                    }},0,0,1f,1f,0,0,android.view.InputDevice.SOURCE_TOUCHSCREEN,if(canceled && j==2)32 else 0)
                host.dispatchTouchEvent(e);e.recycle()
            }
        }
        for(full in listOf(false,true)){
            d.immersive=full;settle(10);draw()
            val edge=key.left-3*den
            fun tap(pad:Float,minor:Float,roll:Float,cancel:Boolean=false)=
                restingTap(edge,key.centerY(),d.view.width-32f,73f,pad,minor,roll,cancel)
            tap(85f,56f,1f);assertFalse(d.eraser)
            tap(64f,22f,19f);assertFalse(d.eraser)
            tap(64f,22f,3f,true);assertFalse(d.eraser)
            tap(86f,0f,4f);assertTrue(d.eraser);d.eraser=false
            tap(84f,21f,11f);assertTrue(d.eraser);d.eraser=false
            tap(52f,32f,13f);assertTrue(d.eraser);d.eraser=false
            assertTrue(d.history.lines.isEmpty())
        }
        restingTap(key.centerX(),key.centerY(),d.view.width-32f,58f)
        assertTrue(d.eraser);d.eraser=false
        stroke(pen)
        restingTap(d.rail.undo.centerX(),d.rail.undo.centerY(),17f,13f)
        assertTrue(d.history.lines.isEmpty())
        d.dip(1,0f,0f,0f,0f,55f)
        val wash=d.water to d.ink
        assertTrue(d.water>.8f && d.ink<.9f)
        repeat(6){stroke(pen)}
        assertEquals(wash,d.water to d.ink)
        assertTrue(d.history.lines.all{it.infinite && it.cfg.engine in 4..6})
        d.dip(0,0f,0f,0f,0f,55f)
        assertEquals(d.config.water,d.water,.0001f)
        d.eraser=true
        val armed=d.clock.due
        looper.idleFor(Duration.ofMillis(670))
        stroke(1)
        assertEquals(6,d.history.lines.size)
        assertEquals(armed,d.clock.due)
        stroke(pen)
        assertEquals(7,d.history.lines.size)
        assertTrue(d.history.lines.last().erase)
        val newDeadline=d.clock.due
        assertTrue(newDeadline>armed)
        stroke(pen,1f);assertEquals(newDeadline,d.clock.due)
        looper.idleFor(Duration.ofMillis(680))
        stroke(pen);assertTrue(d.history.lines.last().erase)
        assertTrue(d.clock.due>newDeadline)
        stroke(pen);assertTrue(d.history.lines.last().erase)
        assertTrue(d.eraser)
        looper.idleFor(Duration.ofMillis(1001))
        stroke(pen);assertFalse(d.history.lines.last().erase)
        stroke(1);assertEquals(10,d.history.lines.size)
        assertFalse(d.eraser)
        // Keep a single recovery transaction for the archival test below.
        d.history.load(d.history.lines.take(6))
        d.hand(1);d.eraser=true
        val n=d.history.lines.size
        val deadline=d.clock.due
        stroke(1)
        assertEquals(n,d.history.lines.size)
        assertEquals(deadline,d.clock.due)
        stroke(pen)
        assertEquals(n+1,d.history.lines.size)
        assertTrue(d.history.lines.last().erase)
        val start=SystemClock.uptimeMillis()
        event(start,0,0,x,y,pen)
        looper.idleFor(Duration.ofMillis(1001))
        event(start,1010,2,x+50,y,pen);event(start,1030,1,x+70,y,pen)
        assertEquals(n+1,d.history.lines.size)
        assertFalse(d.eraser)
        d.selectMode(1);stroke(pen)
        assertTrue(d.ink<d.config.load)
        assertFalse(d.history.lines.last().infinite)
        val line=d.history.lines.last()
        val id=d.id
        val many=List(152){line.copy(id=1000L+it)}
        d.history.change(d.history.lines+many);d.changed()
        val before=store.existingWork(id)!!
        d.create(Page())
        d.load(before)
        val edit=d.history.lines.rubEdits(d.page).single()
        assertEquals(153,edit.later)
        d.recoverRub(edit)
        assertEquals(before.lines.filterNot{it.erase},d.history.lines)
        assertEquals(many,store.existingWork(id)!!.lines.takeLast(152))
        d.undo();assertEquals(before.lines,d.history.lines)
        d.redo();assertTrue(d.history.lines.none{it.erase})
        val ref=store.snapshot().first{it.id==id}
        d.flush();assertEquals(ref.modified,store.snapshot().first{it.id==id}.modified)
        d.protect(id,true);assertFalse(store.moveToTrash(id));d.protect(id,false)
        d.create(Page());assertTrue(store.moveToTrash(id))
        assertFalse(store.exists(id));assertTrue(store.restore(id))
        assertEquals(many,store.existingWork(id)!!.lines.takeLast(152))
        assertTrue(store.moveToTrash(id));assertTrue(store.permanentlyRemove(id))
        assertFalse(store.restore(id))
        d.create(Page(h=1600,text="永",size=1300f))
        d.selectMode(1,3);d.hand(1)
        assertEquals(266.5f,d.pageBrush().brush.size,.01f)
        d.ink=0f
        event(SystemClock.uptimeMillis(),0,0,key.centerX(),key.centerY(),pen,true)
        event(SystemClock.uptimeMillis(),36,1,key.centerX(),key.centerY(),pen,true)
        assertTrue(d.eraser)
        stroke(1);stroke(pen);stroke(1)
        assertEquals(1,d.history.lines.size)
        assertTrue(d.history.lines.all{it.erase})
        assertEquals(0f,d.ink,0f)
        val ending=d.clock.due
        looper.idleFor(Duration.ofMillis(880))
        stroke(pen,1f)
        assertTrue(d.eraser)
        assertEquals(ending,d.clock.due)
        looper.idleFor(Duration.ofMillis(130))
        assertFalse(d.eraser)
        d.dip(1,0f,0f,0f,0f,55f)
        val trace=d.ink
        assertTrue(trace in .12f.. .18f)
        val drift=Settings(2,148f,engine=CHARGED,flowRevision=2,cell=1600f,wash=d.wash)
        var fading=trace
        assertTrue(chargeOpacity(trace,d.wash,2)<.28f)
        repeat(2){index->
            for(part in yong().lines){
                var prev:Sample?=null
                for(pt in part.path){
                    fading=maxOf(0f,fading-drift.drawCost(1,prev,pt))
                    prev=pt
                }
            }
            if(index==0)assertTrue(fading in .01f.. .08f) else assertEquals(0f,fading,0f)
        }
        repeat(90){d.dip(1,0f,0f,0f,0f,16f)}
        assertEquals(trace,d.ink,0f)
        d.ink=0f
        d.dip(1,0f,0f,0f,0f,55f);assertEquals(0f,d.ink,0f)
        d.dip(0,0f,0f,0f,0f,55f);assertEquals(d.config.load,d.ink,0f)
        d.ink=.43f
        d.dip(1,0f,0f,0f,0f,55f);assertEquals(.43f,d.ink,0f)
        stroke(1);assertEquals(1,d.history.lines.size)
        stroke(pen);assertFalse(d.history.lines.last().erase)
        assertTrue(d.history.lines.last().cfg.wash>.7f)
        assertTrue(d.history.lines.last().cfg.rinse>.7f)
        assertEquals(2,d.history.lines.last().cfg.flowRevision)
        d.stage.cam=Camera(factor=3f)
        d.startReplay();settle(12)
        assertTrue(d.replay)
        assertEquals(1f,d.stage.cam.factor,0f)
        d.seek(.5f);d.seek(.1f);d.exitReplay()
        assertEquals(3f,d.stage.cam.factor,0f)
        d.panel="字帖";val visit=d.featureVisit
        d.panel="";d.panel="字帖";assertSame(visit,d.featureVisit)
        val list=d.features
        assertTrue(list.isNotEmpty())
        val order=featureOrder(list,visit.seed)
        assertEquals(order,featureOrder(list,visit.seed))
        assertNotEquals(order.take(10),featureOrder(list,visit.seed+1).take(10))
        assertEquals(list.size+wall.flatten().size,order.toSet().size)
        ctl.pause().stop().destroy()
    }
    @Test fun reservoirAndCompositeCuts(){
        for(j in 0..3){
            val cfg=Settings(pen=j)
            var ink=1f
            repeat(20){n->
                repeat(36){ink-=brushLoss(cfg,1,ink,cfg.size,8f,.55f)}
                if(n==2)assertTrue("early $j $ink",ink>.80f)
            }
            assertTrue("later $j $ink",ink in .21f.. .68f)
        }
        val a=scene(0).lines.first{!it.erase && it.layer>=0}
        val b=a.copy(id=5L)
        val list=listOf(a,b,cutCommand(1,a.id,29),cutCommand(1,b.id,29),a.copy(id=7L))
        assertEquals(2..3,list.rubEdits(Page()).single().range)
        val rub=a.copy(erase=true,id=20)
        assertEquals(1..2,listOf(a,rub,rub.copy(layer=1,id=21),b).rubEdits(Page()).single().range)
    }
}
