package studio.mojing.ink

import android.graphics.*
import androidx.compose.ui.graphics.asAndroidBitmap
import java.io.File
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.*
import org.robolectric.annotation.*

// Deliberately test-only. Compare portal lettering at toolbar scale before choosing a design.
@RunWith(RobolectricTestRunner::class)
@Config(sdk=[34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class PortalProofTest{
    @Test fun proof(){
        val art=ArtAssets(RuntimeEnvironment.getApplication())
        val image=Bitmap.createBitmap(1310,844,Bitmap.Config.ARGB_8888)
        val c=Canvas(image)
        val paper=art.decoration("pulp").asAndroidBitmap()
        val p=Paint(3)
        val red=0xffa33225.toInt()
        val white=0xfff5eddf.toInt()
        val gold=0xffdbb977.toInt()
        val black=0xff272629.toInt()
        val kai=art.kai
        val xing=art.xing
        val cao=art.font("LiuJianMaoCao-Regular.ttf")
        fun solid(color:Int,width:Float=0f){
            p.shader=null;p.style=if(width>0)Paint.Style.STROKE else Paint.Style.FILL
            p.strokeWidth=width;p.color=color
        }
        fun label(s:String,x:Float,y:Float,n:Float,color:Int,face:Typeface){
            solid(color);p.typeface=face;p.textSize=n;p.textAlign=Paint.Align.LEFT
            c.drawText(s,x,y-(p.ascent()+p.descent())*.5f,p)
        }
        fun glyph(s:String,x:Float,y:Float,w:Float,h:Float,font:Typeface,base:Int,metal:Boolean=false){
            p.typeface=font;p.textSize=160f;p.textAlign=Paint.Align.LEFT
            val glyph=Path();p.getTextPath(s,0,s.length,0f,0f,glyph)
            val b=RectF();glyph.computeBounds(b,true)
            if(b.isEmpty)return
            c.save();c.translate(x,y);c.scale(w/b.width(),h/b.height());c.translate(-b.left,-b.top)
            solid(base)
            if(metal)p.shader=LinearGradient(b.left,b.top,b.right,b.bottom,
                intArrayOf(0xffd6a361.toInt(),0xfffce7ac.toInt(),0xffc8a06a.toInt(),0xfff1d8a0.toInt()),null,Shader.TileMode.CLAMP)
            c.drawPath(glyph,p);c.restore()
        }
        c.drawColor(0xffefe8d7.toInt())
        p.alpha=32;c.drawBitmap(paper,null,RectF(0f,0f,1310f,844f),p)
        glyph("文房",45f,29f,139f,63f,xing,black)
        label("书案入口",211f,62f,30f,0xff72624b.toInt(),kai)
        solid(0x55836539,1f);c.drawLine(364f,62f,1258f,62f,p)
        for(i in 0..2){
            c.save();c.translate(42f,117f+i*232f)
            label(listOf("甲   行草 · 金笺","乙   狂草 · 青玉","丙   行书 · 朱印")[i],2f,25f,30f,black,kai)
            c.translate(0f,59f)
            solid(0xff202125.toInt());c.drawRect(0f,0f,1226f,121f,p)
            solid(0x55e6cf8c,1f);c.drawLine(0f,120f,1226f,120f,p)
            glyph("墨砚",27f,34f,98f,50f,xing,white)
            solid(red);c.drawRect(131f,47f,141f,72f,p)
            for(j in 0..1){
                c.save();c.translate(201f+71*j,58f)
                if(j==1)c.scale(-1f,1f)
                solid(0xffaaa9a4.toInt(),3.5f);p.strokeCap=Paint.Cap.ROUND;p.strokeJoin=Paint.Join.ROUND
                c.drawPath(Path().apply{
                    moveTo(-5f,-13f);lineTo(-16f,-3f);lineTo(-5f,7f)
                    moveTo(-15f,-3f);lineTo(0f,-3f);quadTo(17f,-3f,17f,15f)
                },p);c.restore()
            }
            solid(red);c.drawRect(397f,23f,508f,98f,p)
            label("字帖",412f,59f,41f,white,kai)
            for((j,s) in listOf("净稿","笔架","清屏","复位","全屏").withIndex()){
                label(s,539f+j*99,59f,33f,0xffccc7c0.toInt(),Typeface.SERIF)
            }
            solid(0x667d776e,1.3f);c.drawLine(1030f,37f,1030f,84f,p)
            when(i){
                0->{
                    glyph("文房",1059f,34f,100f,54f,xing,gold,true)
                    for(j in 0..2){
                        solid(gold,2f);val x=1175f+j*9
                        c.drawLine(x,47f,x,76f,p);solid(gold)
                        c.drawCircle(x,listOf(57f,68f,53f)[j],3.4f,p)
                    }
                }
                1->{
                    solid(0xff2c453f.toInt())
                    p.shader=LinearGradient(1050f,21f,1204f,96f,intArrayOf(0xff223b38.toInt(),0xff395450.toInt(),0xff263e3a.toInt()),null,Shader.TileMode.CLAMP)
                    c.drawRoundRect(1052f,22f,1205f,99f,5f,5f,p)
                    solid(0xaaadbc9c.toInt(),1.3f);c.drawRoundRect(1057f,27f,1200f,94f,3f,3f,p)
                    glyph("文房",1073f,36f,107f,50f,cao,white)
                }
                else->{
                    glyph("文房",1058f,33f,96f,51f,kai,white)
                    c.save();c.translate(1166f,48f);c.scale(.262f,.262f)
                    drawImprint(c,kai,"文",false,XIAO,art);c.restore()
                }
            }
            c.restore()
        }
        val mark=Bitmap.createBitmap(558,204,Bitmap.Config.ARGB_8888)
        val target=Canvas(mark)
        p.typeface=kai;p.textSize=160f;p.textAlign=Paint.Align.LEFT
        val path=Path();p.getTextPath("文房",0,2,0f,0f,path)
        val bounds=RectF();path.computeBounds(bounds,true)
        target.save();target.scale(384f/bounds.width(),204f/bounds.height())
        target.translate(-bounds.left,-bounds.top)
        solid(white);target.drawPath(path,p);target.restore()
        target.translate(432f,60f);target.scale(1.03f,1.03f)
        drawImprint(target,kai,"文",false,XIAO,art)
        val out=File("build/proofs/portal-ink.png")
        out.parentFile?.mkdirs()
        out.outputStream().use{mark.compress(Bitmap.CompressFormat.PNG,100,it)}
        val f=File("build/proofs/portal-choices.png")
        f.parentFile?.mkdirs()
        f.outputStream().use{image.compress(Bitmap.CompressFormat.PNG,100,it)}
    }
}
