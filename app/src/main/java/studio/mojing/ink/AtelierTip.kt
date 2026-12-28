package studio.mojing.ink

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Shader
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.Dp
import kotlin.math.*

@Composable fun AtelierTip(index:Int,w:Dp,tint:Int,fill:Float,second:Int?=null){
    val tone=tint
    val wet=(fill*4).roundToInt().coerceIn(0,4)
    val image=remember(index,tone,wet,second){paintTool(index,tone,wet,second).asImageBitmap()}
    Image(image,null,Modifier.size(w,w*.233f),contentScale=ContentScale.FillBounds)
}

// One small illustration per visible tool. Design coordinates follow the shaft.
internal fun paintTool(id:Int,tone:Int,wet:Int,second:Int?=null):Bitmap{
    val img=Bitmap.createBitmap(600,140,Bitmap.Config.ARGB_8888)
    val c=Canvas(img)
    c.translate(0f,70f)
    val p=Paint(Paint.ANTI_ALIAS_FLAG)
    val rand=java.util.Random(524L+id)
    fun col(s:String)=Color.parseColor("#"+s)
    fun solid(v:Int,stroke:Float=0f){
        p.shader=null;p.color=v;p.strokeWidth=stroke
        p.style=if(stroke==0f)Paint.Style.FILL else Paint.Style.STROKE
    }
    fun shade(x:Float,y:Float,x2:Float,y2:Float,vararg stops:Int){
        solid(Color.WHITE)
        p.shader=LinearGradient(x,y,x2,y2,stops,null,Shader.TileMode.CLAMP)
    }
    val r=listOf(27f,48f,37f,23f,17f,28f,39f,53f,40f,32f)[id-PRO_START]
    val root=when(id){13->146f;17->297f;16->262f;AZURE->199f;else->213f}
    val h=r*.82f
    val axis=if(id==14)-r*.85f else 0f
    val flat=id<=15
    val edge=when(id){12->39f;13->5f;14->61f;15->24f;else->0f}
    fun hair(t:Float):Path{
        val dy=r*t
        val from=if(flat)axis*.4f+dy else axis
        val x=8f+edge*(1f-t)*.5f
        return Path().apply{
            moveTo(x,from)
            cubicTo(root*.37f,if(flat)dy*1.04f else axis+dy*.42f,root*.63f,dy*(if(flat).92f else 1.25f),root,dy*.83f)
        }
    }
    val shape=hair(-1f).apply{
        lineTo(root,h)
        cubicTo(root*.63f,r*(if(flat).92f else 1.25f),root*.37f,if(flat)r*1.04f else axis+r*.42f,8f,if(flat)axis*.4f+r else axis)
        close()
    }
    val shaft=listOf("548284","bb784c","ddbb75","738caa","ae5833","729d89","94baba","a47748","cc7951","578cb9")[id-PRO_START]
    val gold=intArrayOf(col("482211"),col("edbd72"),col("ffefc2"),col("b47533"),col("542c13"),col("cb9554"))
    val b=max(18f,h)
    fun band(x:Float,w:Float,size:Float,vararg colors:Int){
        shade(0f,-size,0f,size,*colors)
        c.drawRect(x,-size,x+w,size,p)
    }
    band(root,606f,b,col("130f12"),col(shaft),col(shaft),col("513124"),col("1a1312"))
    c.save()
    c.clipRect(root,-b,604f,b)
    repeat(84){
        val y=rand.nextFloat()*2*b-b
        solid(if(it%3==0)0x21ffead1 else 0x2820120c,.35f+rand.nextFloat())
        c.drawPath(Path().apply{moveTo(root,y);cubicTo(330f,y+rand.nextFloat()*6,480f,y-4f,602f,y+1)},p)
    }
    shade(0f,-b,0f,b,0x00000000,0x39ffffff,0x00120404,0x88100704.toInt(),0x21241307)
    c.drawRect(root,-b,604f,b,p)
    c.restore()
    val tip=if(second!=null)tone else when(id){ROSE->col("ec739b");AZURE->col("27a8c4");else->tone}
    val mid=when(id){ROSE->col("ffbdd4");AZURE->col("245297");13,18,19->col("e2d5ae");else->col("b18558")}
    c.save()
    c.clipPath(shape)
    if(second!=null)shade(7f,-r*.5f,root,r*.5f,tip,second,tip,second,col("ecd5ad"),col("896742"))
    else shade(7f,0f,root,0f,tip,if(wet>=2 || id>=ROSE)tip else mid,mid,if(id==AZURE)col("95dfea") else col("f8e9c9"),col("937250"))
    c.drawRect(0f,-70f,root,70f,p)
    repeat(152){
        solid(if(it%3==0)0x51ffefd2 else if(id>=ROSE)0x1d321036 else 0x381e1111,.32f+rand.nextFloat()*.84f)
        c.drawPath(hair(rand.nextFloat()*2-1),p)
    }
    shade(0f,-r,0f,r,0x98230c08.toInt(),0x39ffffff,0x00ffffff,0x602a1517,0x9c150b0a.toInt())
    c.drawRect(0f,-70f,root,70f,p)
    if(id==AZURE){
        repeat(39){
            solid(0xa8d2f9ff.toInt())
            c.drawCircle(25+rand.nextFloat()*170f,(rand.nextFloat()-.5f)*48f,.6f+rand.nextFloat()*1.3f,p)
        }
        for(i in 0..5){
            val y=(i-3)*r/3f
            solid(if(i%2==0)0x5fbcfbff else 0x481e346d)
            c.drawPath(Path().apply{moveTo(5f,0f);lineTo(133f,y);lineTo(root,y+9f);lineTo(123f,y+6f);close()},p)
        }
    }
    c.restore()
    band(root-1,79f,b+1,col("110e0e"),col("645344"),col("312827"),col("120d0d"),col("282322"))
    for((x,w) in listOf(0f to 5f,9f to 1.8f,60f to 2f,66f to 12f,89f to 2f,95f to 1f)){
        band(root+x,w,b+1,*gold)
    }
    c.save()
    c.translate(root+35f,0f)
    val z=min(13f,b*.58f)
    repeat(5){
        solid(col("deb06f"),1.25f)
        c.drawPath(Path().apply{moveTo(0f,0f);quadTo(-z*.79f,-z*.76f,0f,-z);quadTo(z*.79f,-z*.76f,0f,0f)},p)
        c.rotate(72f)
    }
    solid(col("fbe2a7"));c.drawCircle(0f,0f,2.7f,p);c.restore()
    return img
}
