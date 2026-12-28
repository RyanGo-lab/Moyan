package studio.mojing.ink

import android.content.Intent
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Looper
import android.os.SystemClock
import android.view.MotionEvent
import androidx.core.content.FileProvider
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
class Album110Test{
    @Test fun selectAndFinish(){
        val ctl=Robolectric.buildActivity(MainActivity::class.java).setup()
        val host=ctl.get()
        val d=host.d
        val loop=Shadows.shadowOf(Looper.getMainLooper())
        val root=host.window.decorView
        fun waitFrames(n:Int=22){repeat(n){loop.idleFor(Duration.ofMillis(32));Thread.sleep(14)}}
        waitFrames()
        val surface=Bitmap.createBitmap(root.width,root.height,Bitmap.Config.ARGB_8888)
        val canvas=Canvas(surface)
        fun proof(name:String){
            root.draw(canvas);waitFrames(8);root.draw(canvas)
            File("build/proofs").mkdirs()
            File("build/proofs/$name.png").outputStream().use{surface.compress(Bitmap.CompressFormat.PNG,100,it)}
        }
        d.audio=false;d.haptic=false
        val mark=scene(0).lines.first{!it.erase && it.layer>=0 && it.path.isNotEmpty()}
        val keys=(1..18).map{d.newWorkId()}
        for((i,key) in keys.withIndex())d.store.save(Work(key,Page("临帖 · ${i+1}",h=1600,paper=i%5),listOf(mark)))
        val rec=d.store.snapshot().sortedBy{it.id}
        assertEquals(18,rec.size)
        assertEquals(keys.take(3).toSet(),selectionRange(emptySet(),rec,2,0,1))
        assertEquals(keys.take(6).toSet(),selectionRange(emptySet(),rec,0,4,2))
        assertEquals(setOf(keys[7]),selectionRange(keys.take(8).toSet(),rec,0,6,1))
        val id=keys.last()
        d.completed(id,true)
        assertTrue(d.protectedWork(id))
        assertFalse(d.store.moveToTrash(id))
        d.completed(id,false);assertFalse(d.protectedWork(id))
        d.protect(id,true);d.completed(id,true);d.completed(id,false)
        assertTrue(d.protectedWork(id))
        d.completed(id,true)
        val style=MountStyle(3,"林雨欣","雨欣",SIGN_NEW)
        d.saveMount(id,style)
        assertEquals(style,d.mountFor(id))
        assertNull(d.mountFor(keys.first()))
        assertEquals("",d.store.existingWork(id)!!.page.seal)
        val folder=File(host.cacheDir,"shared-works").apply{mkdirs()}
        val file=File(folder,"proof.png").apply{writeBytes(byteArrayOf(1))}
        val authority=host.packageName+".sharedworks"
        val provider=host.packageManager.resolveContentProvider(authority,android.content.pm.PackageManager.GET_META_DATA)!!
        assertFalse(provider.exported);assertTrue(provider.grantUriPermissions)
        val xml=provider.loadXmlMetaData(host.packageManager,"android.support.FILE_PROVIDER_PATHS")!!
        val paths=mutableListOf<String>()
        while(xml.next()!=org.xmlpull.v1.XmlPullParser.END_DOCUMENT){
            if(xml.eventType==2 && xml.name!="paths")paths.add(xml.name+":"+xml.getAttributeValue(null,"name")+":"+xml.getAttributeValue(null,"path"))
        }
        xml.close()
        assertEquals(listOf("cache-path:art:shared-works/"),paths)
        // AndroidX compares canonical paths with '/' even when the host JVM
        // is Windows. Exercise the real URI factory on Android/Linux hosts.
        val uri=if(File.separatorChar=='/')FileProvider.getUriForFile(host,authority,file)
            else android.net.Uri.parse("content://$authority/art/proof.png")
        assertEquals("content",uri.scheme)
        assertTrue(runCatching{FileProvider.getUriForFile(host,host.packageName+".sharedworks",File(host.filesDir,"works/current"))}.isFailure)
        val send=imageSend(uri,true)
        assertEquals(Intent.ACTION_SEND,send.action)
        assertEquals("com.tencent.mm",send.`package`)
        assertEquals("image/png",send.type)
        assertEquals(uri,send.clipData!!.getItemAt(0).uri)
        assertEquals(Intent.FLAG_GRANT_READ_URI_PERMISSION,send.flags)
        assertNull(imageSend(uri,false).`package`)
        d.panel="卷册";waitFrames(30);proof("album-wall")
        val m=d.album
        assertEquals(AlbumTab.ALL,m.tab)
        assertEquals(12,studyColors.distinct().size)
        assertEquals(12,studyColors.map{inkTones[it]}.distinct().size)
        assertEquals(m.records.sortedByDescending{it.modified},m.records)
        m.tab=AlbumTab.DRAFT;waitFrames(8)
        assertEquals(17,m.filtered(d).size);assertTrue(m.filtered(d).none{it.id==id})
        m.tab=AlbumTab.DONE;waitFrames(8)
        assertEquals(id,m.filtered(d).single().id)
        m.save();assertEquals(AlbumTab.DONE,AlbumMemory(d.prefs).tab)
        m.tab=AlbumTab.ALL;waitFrames(8)
        var down=SystemClock.uptimeMillis()
        fun event(a:Int,x:Float,y:Float){
            if(a==0)down=SystemClock.uptimeMillis()
            val e=MotionEvent.obtain(down,SystemClock.uptimeMillis(),a,1,
                arrayOf(MotionEvent.PointerProperties().apply{this.id=1;toolType=1}),
                arrayOf(MotionEvent.PointerCoords().apply{this.x=x*d.density;this.y=y*d.density;pressure=.6f;touchMajor=19f;touchMinor=12f}),
                0,0,1f,1f,0,0,android.view.InputDevice.SOURCE_TOUCHSCREEN,0)
            e.source=android.view.InputDevice.SOURCE_TOUCHSCREEN
            host.dispatchTouchEvent(e);e.recycle()
        }
        fun hold(x:Float){
            event(0,x,197f);waitFrames(23)
            event(2,x,204f);waitFrames(3)
        }
        hold(79f)
        assertTrue("long press",m.selecting)
        assertEquals(1,m.chosen.size)
        event(2,276f,447f);waitFrames(3);event(1,276f,447f);waitFrames(6)
        assertEquals(4,m.chosen.size);assertNull(m.focus)
        proof("album-selection")
        // Keep holding at the bottom to select past the visible window.
        d.backPanel();assertFalse(m.selecting)
        waitFrames(6);hold(79f)
        event(2,280f,835f);waitFrames(38);event(1,280f,835f);waitFrames(5)
        assertTrue("auto-scroll: ${m.chosen.size} index=${m.grid(m.records).firstVisibleItemIndex}",m.chosen.size>8)
        d.backPanel()
        val grid=m.grid(m.records)
        val place=grid.firstVisibleItemIndex to grid.firstVisibleItemScrollOffset
        assertTrue(place.first>0)
        m.tab=AlbumTab.DRAFT;waitFrames(6)
        assertEquals(0,m.grid(m.filtered(d)).firstVisibleItemIndex)
        m.tab=AlbumTab.ALL;waitFrames(6)
        assertEquals(place,grid.firstVisibleItemIndex to grid.firstVisibleItemScrollOffset)
        host.lifecycleScope.launch{grid.scrollToItem(0)}
        waitFrames(9);hold(19f);event(1,19f,204f);waitFrames(4)
        assertEquals(2,m.chosen.size)
        m.askDelete=true
        d.backPanel();assertTrue(m.selecting);assertFalse(m.askDelete)
        d.backPanel();assertEquals("卷册",d.panel)
        waitFrames(6);hold(19f);event(1,19f,204f);waitFrames(5)
        assertEquals(2,m.chosen.size)
        val removal=m.chosen.first{it!=id}
        fun tap(x:Float,y:Float){event(0,x,y);waitFrames(2);event(1,x,y);waitFrames(6)}
        tap(353f,31f);assertTrue(m.askDelete)
        tap(337f,86f);waitFrames(14)
        assertFalse(m.selecting);assertFalse(d.store.exists(removal))
        assertTrue(d.store.exists(id));assertTrue(d.store.restore(removal))
        m.focus=rec.last()
        val active=d.id
        waitFrames();proof("album-finished")
        d.startReplay(id);waitFrames(12)
        assertTrue(d.replay && d.albumReplay && d.clean)
        d.playing=false;d.rate=1.37f;d.seek(.61f);waitFrames();proof("album-replay")
        d.exitReplay()
        assertEquals(active,d.id);assertEquals("卷册",d.panel);assertEquals(id,m.focus!!.id)
        assertEquals(1.37f,d.prefs.getFloat("playRate",0f),.001f)
        val original=checkNotNull(d.mountFor(id))
        val book=d.signatures
        val pres=Imprint("青山居士","青山",SIGN_NEW or SIGN_RIGHT or SIGN_OUTLINE)
        book.keep(pres);book.keep(pres)
        assertEquals(2,SignatureBook(d.prefs).entries.size)
        assertEquals(pres,SignatureBook(d.prefs).entries.first())
        assertEquals(original,d.mountFor(id))
        d.panel="落款与分享";waitFrames();proof("album-share")
        assertEquals(active,d.id)
        d.backPanel();assertEquals(id,m.focus!!.id)
        d.backPanel();assertNull(m.focus)
        d.switchAdvanced(true);d.panel="颜料";waitFrames();proof("album-inks")
        for(i in dyes.indices){
            d.selectDye(i+6)
            for(pen in listOf(0,3,5,1,0)){
                d.quick(pen);assertEquals(pen,d.activePen)
                assertEquals(i+6,d.strokeFinish);assertEquals(dyes[i].tone,d.strokeTone)
            }
        }
        d.storeFormula(1,"霁月小楷");d.solidInk(palette[1]);assertEquals(0,d.strokeFinish)
        d.useFormula(1);assertEquals(11,d.strokeFinish)
        d.switchAdvanced(false);assertEquals(0,d.strokeFinish)
        d.switchAdvanced(true);assertEquals(11,d.strokeFinish)
        d.panel="笔架";waitFrames(12);proof("album-brush")
        d.panel="书写习惯";waitFrames(12);proof("album-input")
        d.panel="颜料";d.color(0xff532c39.toInt(),true)
        d.backPanel()
        assertEquals(0xff532c39.toInt(),d.strokeTone)
        assertEquals(d.strokeTone,d.prefs.getInt("inkColor",0))
        assertEquals(listOf(d.strokeTone),d.pinColor(d.strokeTone))
        assertEquals(listOf(d.strokeTone),d.savedColors())
        assertTrue(d.pinColor(d.strokeTone).isEmpty())
        d.quick(1);d.selectDye(7)
        assertEquals(dyes[1].light,d.stage.second)
        val before=d.tipTone
        d.dip(1,0f,0f,0f,0f,80f)
        assertTrue(d.wash>.6f)
        assertNotEquals(before,d.tipTone)
        d.dip(0,0f,0f,0f,0f,80f)
        assertEquals(before,d.tipTone)
        assertEquals("山𠮷青","青𠮷山".forInscription(SIGN_BACK))
        for(flow in listOf(SIGN_DOWN,SIGN_BACK,SIGN_ACROSS)){
            val item=Imprint("青山客","山",SIGN_NEW or flow)
            book.keep(item)
            assertEquals(item,SignatureBook(d.prefs).entries.first())
        }
        val group=Bitmap.createBitmap(900,630,Bitmap.Config.ARGB_8888)
        val tools=Canvas(group)
        tools.drawColor(0xff202124.toInt())
        for(i in 4..6)tools.drawBitmap(hardTool(i,d.strokeTone,d.highlighted),0f,210f*(i-4),null)
        File("build/proofs/album-tools.png").outputStream().use{group.compress(Bitmap.CompressFormat.PNG,100,it)}
        d.quick(4);d.panel="笔架";waitFrames(14);proof("album-hard")
        d.hand(3);assertEquals(3,DeskOptions(d.prefs).input)
        d.hand(0);assertFalse(d.view.penSeen)
        ctl.pause().stop().destroy()
    }
}
