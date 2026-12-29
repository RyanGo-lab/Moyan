package studio.mojing.ink

import android.graphics.*
import java.io.File
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.*
import org.robolectric.annotation.*

@RunWith(RobolectricTestRunner::class)
@Config(sdk=[34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class StampTest{
    @Test @Config(qualifiers="w390dp-h850dp-xhdpi") fun phone()=editor(false)
    fun editor(land:Boolean){
        val ctl=Robolectric.buildActivity(MainActivity::class.java).setup()
        val host=ctl.get()
        val d=host.d
        val looper=Shadows.shadowOf(android.os.Looper.getMainLooper())
        fun waitFrames(n:Int){repeat(n){looper.idleFor(java.time.Duration.ofMillis(32));Thread.sleep(10)}}
        waitFrames(25)
        d.audio=false;d.haptic=false
        val root=host.window.decorView
        val img=Bitmap.createBitmap(root.width,root.height,Bitmap.Config.ARGB_8888)
        fun proof(title:String){
            waitFrames(28);root.draw(Canvas(img));waitFrames(12);root.draw(Canvas(img))
            val file=File("build/proofs/"+(if(land)"wide-" else "phone-")+title+".png")
            file.parentFile?.mkdirs()
            file.outputStream().use{img.compress(Bitmap.CompressFormat.PNG,100,it)}
        }
        d.create(Page(signature="子安",seal="子安之印",effect=SIGN_NEW or XIAO),true)
        proof("desk112")
        val header=Bitmap.createBitmap(root.width,(50*d.density).toInt(),Bitmap.Config.ARGB_8888)
        root.draw(Canvas(header))
        File("build/proofs/"+(if(land)"wide" else "phone")+"-bar112.png").outputStream().use{header.compress(Bitmap.CompressFormat.PNG,100,it)}
        d.panel="落款"
        proof("sign112")
        assertEquals("落款",d.panel)
        fun tap(x:Float,y:Float){
            val now=android.os.SystemClock.uptimeMillis()
            for(action in 0..1){
                val event=android.view.MotionEvent.obtain(now,android.os.SystemClock.uptimeMillis(),action,x*d.density,y*d.density,0)
                event.source=android.view.InputDevice.SOURCE_TOUCHSCREEN
                host.dispatchTouchEvent(event)
                event.recycle()
                waitFrames(if(action==0)2 else 23)
            }
        }
        if(land)tap(717f,88f) else tap(194f,285f)
        proof("seal112")
        if(land){
            d.hinge=Rect(0,root.height/2,root.width,root.height/2+4)
            d.across=true;d.separating=true
            proof("tabletop112")
            d.separating=false;d.across=false;d.hinge=null
            waitFrames(14)
        }
        if(land){
            tap(893f,226f);tap(772f,322f);tap(557f,88f);tap(901f,346f)
        }else{
            tap(328f,430f);tap(237f,512f);tap(70f,285f);tap(333f,555f)
        }
        proof("saved112")
        val saved=d.signatures.entries.first()
        assertEquals("子安之印",saved.seal)
        assertEquals(CUT or SQUARE_SCRIPT,saved.flags and (FORMS or CARVING))
        assertEquals(saved,SignatureBook(d.prefs).entries.first())
        d.panel="装裱成品"
        proof("mount112")
        assertEquals("装裱成品",d.panel)
        if(land){
            d.panel="文房";proof("salon112")
            d.panel="偏好";proof("prefs112")
            d.panel="笔架";proof("pens112")
        }
        ctl.pause().stop().destroy()
    }
    @Test fun impressionLandsOnExportedMark(){
        val art=ArtAssets(RuntimeEnvironment.getApplication())
        val model=sealModel(0)
        val ink=Bitmap.createBitmap(360,540,Bitmap.Config.ARGB_8888)
        Canvas(ink).drawRect(0f,385f,145f,540f,Paint())
        for(flags in listOf(SIGN_NEW,SIGN_RIGHT or SIGN_SMALL,SIGN_DOWN or ROUND,SIGN_OUTLINE or XIAO)){
            val style=MountStyle(3,"子安","墨砚",flags)
            fun frame(t:Float?):Bitmap{
                val bitmap=Bitmap.createBitmap(360,540,Bitmap.Config.ARGB_8888)
                val painter:((Canvas)->Unit)?=if(t==null)null else {canvas->
                    drawPaperSeal(canvas,art,style.seal,flags,model,t)
                }
                style.paint(Canvas(bitmap),art,ink,360f,540f,paintSeal=painter)
                return bitmap
            }
            val export=frame(null)
            assertTrue(export.sameAs(frame(1f)))
            assertFalse(export.sameAs(frame(0f)))
            assertFalse(export.sameAs(frame(.39f)))
        }
    }
    @Test fun collection(){
        val art=ArtAssets(RuntimeEnvironment.getApplication())
        val sheet=Bitmap.createBitmap(1080,1250,Bitmap.Config.ARGB_8888)
        val c=Canvas(sheet)
        val p=Paint(3).apply{textSize=32f;typeface=art.kai;color=0xffdbbb82.toInt()}
        c.drawColor(0xff1f2024.toInt())
        c.drawText("墨砚    /    款印与笔锋",34f,53f,p)
        val samples=listOf("墨砚之印","长乐未央","清风明月","吉祥如意","永受嘉福")
        val prints=mutableListOf<Bitmap>()
        for((i,form) in sealForms.withIndex()){
            val word=samples[i]
            val flags=form or (if(i%2==0)XIAO else SQUARE_SCRIPT) or SIGN_NEW or SIGN_RIGHT or SIGN_BACK
            assertEquals(flags,Imprint("名",word,flags).normalized().flags)
            assertTrue(word.all{art.sealGlyph(it.toString(),flags)!=null})
            c.save();c.translate(18f+i*210,65f)
            val die=sealModel(i)
            c.drawBitmap(die,12f,0f,p)
            p.textSize=27f;c.drawText(sealNames[i],75f,243f,p)
            p.color=0xfff6eddd.toInt();c.drawRect(7f,269f,197f,439f,p)
            p.color=0xffdbbb82.toInt()
            c.translate(41f,293f);drawImprint(c,art.kai,word,i==2 || i==4,flags,art)
            c.restore()
            val imprint=Bitmap.createBitmap(122,122,Bitmap.Config.ARGB_8888)
            drawImprint(Canvas(imprint),art.kai,"玉",false,flags,art)
            assertTrue(prints.none{it.sameAs(imprint)})
            prints.add(imprint)
        }
        for(i in 7..21){
            val x=25f+((i-7)%3)*350
            val y=545f+((i-7)/3)*137
            val brush=paintTool(i,0xff201d20.toInt(),3)
            c.drawBitmap(brush,null,RectF(x,y,x+321,y+75),p)
            c.drawText(penShelf[i].label,x+5,y+107,p)
        }
        fun save(img:Bitmap,name:String){
            val f=File("build/proofs/$name.png")
            f.parentFile?.mkdirs()
            f.outputStream().use{img.compress(Bitmap.CompressFormat.PNG,100,it)}
        }
        save(sheet,"seal-tools")
        val sample=Bitmap.createBitmap(980,464,Bitmap.Config.ARGB_8888)
        val surface=Canvas(sample)
        surface.drawColor(0xfff6eddd.toInt())
        val die=sealModel(0)
        for((i,phase) in listOf(.12f,.28f,.41f,.68f,1f).withIndex()){
            surface.save();surface.translate(i*196f+37f,133f);drawPaperSeal(surface,art,"清风明月",XIAO,die,phase);surface.restore()
        }
        for((i,script) in listOf(0,XIAO,SQUARE_SCRIPT,CARVING).withIndex()){
            surface.save();surface.translate(i*222+87f,290f);drawImprint(surface,art.kai,"清风明月",false,script,art);surface.restore()
        }
        save(sample,"seal-motion")
    }
}
