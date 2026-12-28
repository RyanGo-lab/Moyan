package studio.mojing.ink

import org.junit.Test
import org.junit.Assert.*
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk=[34])
class ArchiveTest {
    @Test @GraphicsMode(GraphicsMode.Mode.NATIVE) fun studiesAndCorrection(){
        val art=ArtAssets(RuntimeEnvironment.getApplication())
        val page=android.graphics.Bitmap.createBitmap(1050,1050,android.graphics.Bitmap.Config.ARGB_8888)
        val canvas=android.graphics.Canvas(page)
        canvas.drawColor(0xfffffaf0.toInt())
        for(i in studies.indices){
            val b=if(i==2)art.photo("bamboo")!! else study(i,280)
            for(axis in 0 until b.width){
                for(edge in listOf(0,b.width-1)){
                    assertTrue("edge ${studies[i]}",b.getPixel(axis,edge) ushr 24==0 && b.getPixel(edge,axis) ushr 24==0)
                }
            }
            val x=i%5*210
            val y=i/5*210
            canvas.drawBitmap(b,null,android.graphics.Rect(x,y,x+210,y+210),null)
        }
        val out=File("build/proofs/studies.png");out.parentFile!!.mkdirs()
        out.outputStream().use{page.compress(android.graphics.Bitmap.CompressFormat.PNG,100,it)}
        for(i in 0..4){
            val b=PhotoTools.adjust(study(8,240),PhotoTools.full,1,1.2f,i)
            assertEquals(240,b.width)
        }
        assertEquals(26,lessons.size)
        for(l in lessons){
            val p=lessonPage(l,1,"墨境")
            val b=art.guide(p,360,420)
            assertEquals(420,b.height)
        }
    }
    @Test fun atomicRestore(){
        val app=RuntimeEnvironment.getApplication()
        val root=File(app.filesDir,"test")
        val errors=mutableListOf<String>()
        val engine=DocumentEngine(root){errors.add(it)}
        val w=scene(7)
        engine.save(w)
        engine.save(w.copy(page=w.page.copy(name="second")))
        // Wait for the same single-writer barrier used when entering My Works.
        assertEquals("second",engine.snapshot().firstOrNull()?.page?.name)
        engine.close()
        assertEquals(w.id,engine.current())
        assertEquals(w.lines,engine.open(w.id)!!.lines)
        assertTrue(errors.toString(),errors.isEmpty())
        File(root,"${w.id}/index").writeText("damaged")
        val recovered=engine.open(w.id)!!
        assertNotEquals(w.id,recovered.id)
        assertEquals(w.page,recovered.page)
        assertEquals(w.lines,recovered.lines)
        assertTrue(errors.isNotEmpty())
        assertEquals("damaged",File(root,"${w.id}/index").readText())
    }
    @Test @GraphicsMode(GraphicsMode.Mode.NATIVE) fun tracings(){
        val art=ArtAssets(RuntimeEnvironment.getApplication())
        val trace=Page(h=1600,text="永",grid=1,size=1340f,opacity=.31f,cinnabar=true,signature="墨境",seal="習")
        val files=File("build/proofs").apply{mkdirs()}
        for((name,p) in listOf("with" to trace,"clean" to trace.clean())){
            val frame=art.guide(p,1600,1600)
            assertTrue(frame.getPixel(64,1415)!=0)
            if(name=="clean")assertEquals(0,frame.getPixel(800,800))
            File(files,"$name.png").outputStream().use{frame.compress(android.graphics.Bitmap.CompressFormat.PNG,100,it)}
        }
        for(name in listOf("MaShanZheng-Regular.ttf","ZhiMangXing-Regular.ttf")){
            val b=art.guide(Page(h=1600,text="永",size=1340f,grid=1,font=name),800,800)
            val px=IntArray(800*800)
            b.getPixels(px,0,800,0,0,800,800)
            assertTrue(px.count{it!=0}>16000)
            val f=File("build/proofs/$name.png")
            f.parentFile!!.mkdirs()
            f.outputStream().use{b.compress(android.graphics.Bitmap.CompressFormat.PNG,100,it)}
        }
    }
}
