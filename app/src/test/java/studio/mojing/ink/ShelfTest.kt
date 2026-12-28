package studio.mojing.ink
import org.junit.Test
import org.junit.Assert.*
import org.junit.runner.RunWith
import org.robolectric.*
import org.robolectric.annotation.*
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Rect
import java.io.File
import kotlin.math.*

@RunWith(RobolectricTestRunner::class)
@Config(sdk=[34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ShelfTest {
    @Test fun completeIndex(){
        val ctx=RuntimeEnvironment.getApplication()
        val shelf=Shelf(ctx)
        val art=ArtAssets(ctx)
        val matcher=BrushMatcher(art)
        val all=shelf.search("","全部","全书体",2000)
        assertEquals(1222,all.size)
        val batches=(all.indices step 40).flatMap{offset->shelf.search("","全部","全书体",40,offset=offset)}
        assertEquals(all,batches)
        assertEquals(160,all.count{it.group=="唐诗"})
        assertEquals(90,all.count{it.group=="宋词"})
        assertEquals(49,all.count{it.group=="绘画"})
        assertEquals(38,all.count{it.group=="书迹"})
        val keys=HashSet<String>()
        var count=0
        var chars=""
        for(e in all){
            if(e.file!=""){
                assertTrue(keys.add(e.file))
                assertTrue(matcher.measure(e.imagePage())!! in 1f..45f)
                val img=checkNotNull(art.photo(e.file)){e.title}
                assertEquals(e.width,img.width);assertEquals(e.height,img.height)
                continue
            }
            for(trad in listOf(false,true)){
                val text=shelf.text(e.id,trad)
                val han=text.han()
                assertTrue(e.title,han.length>=2)
                if(!trad){
                    assertTrue(e.title,keys.add(han))
                    if(e.group=="常用字")chars+=han
                }
                for(ch in han)assertTrue("missing $ch",art.has("serif.otf",ch))
                for(size in listOf(1,2,6,14,20)){
                    val plan=Session(e.id,0,0,size,trad,!trad,1,false,"serif.otf",1,-1,1)
                    val pages=plan.pages(text)
                    assertEquals(plan,Session.decode(plan.encode()))
                    assertEquals(han,pages.joinToString(""))
                    if(size==6)count+=pages.size
                    for(body in pages){
                        val p=plan.page(e,body)
                        assertTrue(p.text.length<=(p.w/(p.size*p.leading)).toInt()*(p.h/(p.size*p.tracking)).toInt())
                    }
                }
            }
        }
        assertEquals(3500,chars.toSet().size)
        println("checked entries ${all.size}, pages in both scripts at 6 columns $count")
        assertTrue(shelf.search("李白","唐诗","全书体",100).any{it.title=="静夜思"})
        assertTrue(shelf.search("明月几时有","全部","全书体",100).any{it.author=="苏轼"})
        assertEquals(1,shelf.search("","收藏","全书体",1,listOf(all.first().id)).size)
        assertTrue(shelf.forms("永").map{it.entry.author}.distinct().size>=2)
        val paths=shelf.db.rawQuery("select group_concat(ch,'') from glyph",null).use{it.moveToFirst();it.getString(0)}
        val forms=shelf.forms(paths)
        assertEquals(180,forms.size)
        assertEquals(148,forms.map{it.char}.distinct().size)
        assertEquals(15,forms.map{it.entry.file}.distinct().size)
        val atlas=Bitmap.createBitmap(1500,1200,Bitmap.Config.ARGB_8888)
        val c=Canvas(atlas);c.drawColor(0xfff8f5ee.toInt())
        for((i,f) in forms.withIndex()){
            assertTrue(f.x>=0 && f.y>=0 && f.x+f.w<=f.entry.width && f.y+f.h<=f.entry.height)
            assertNotNull(art.strokeWidth(f.uri+"|1|0"))
            val photo=checkNotNull(art.photo(f.entry.file))
            val x=i%15*100;val y=i/15*100
            val z=92f/max(f.w,f.h)
            c.drawBitmap(photo,Rect(f.x,f.y,f.x+f.w,f.y+f.h),Rect(x,y,x+(f.w*z).toInt(),y+(f.h*z).toInt()),null)
        }
        val folder=File("build/proofs").apply{mkdirs()}
        File(folder,"glyphs.png").outputStream().use{atlas.compress(Bitmap.CompressFormat.PNG,100,it)}
        val form=forms.first()
        assertEquals(1600,art.photo(form.uri+"|2|1")!!.width)
        shelf.db.close()
    }
}
