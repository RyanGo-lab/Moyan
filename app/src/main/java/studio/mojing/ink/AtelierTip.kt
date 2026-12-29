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
    val r=listOf(11f,18f,29f,40f,17f,31f,48f,37f,23f,17f,28f,39f,53f,40f,32f)[id-7]
    val root=listOf(239f,204f,258f,186f,174f,212f,163f,213f,159f,262f,297f,212f,190f,214f,199f)[id-7]
    val h=r*.82f
    val shaft=listOf("754a31","b08443","51302a","4c5753","365459","335858","a86432","bc864a","385264",
        "863d24","406354","567976","734224","913d47","255875")[id-7]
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
    val tip=if(second!=null)tone else when(id){ROSE->col("a23257");AZURE->col("194369");else->tone}
    val steel=intArrayOf(col("23292e"),col("939597"),col("fffbef"),col("969996"),col("4d4f52"),col("171919"),col("bbb7ac"))
    fun poly(vararg v:Float)=Path().apply{
        moveTo(v[0],v[1]);for(i in 2 until v.size step 2)lineTo(v[i],v[i+1]);close()
    }
    when(id){
        12->{ // Chisel nib, exposed feed and two ink channels.
            val nib=poly(8f,13f,29f,-15f,118f,-29f,156f,-28f,root,-21f,root,21f,137f,30f)
            c.save();c.clipPath(nib)
            shade(0f,-29f,3f,31f,*gold);c.drawPaint(p)
            shade(0f,0f,root,0f,0x55331305,0x00ffffff,0x85fff3ca.toInt(),0x00241103,0x99090402.toInt())
            c.drawPaint(p)
            solid(0x72fffde2);c.drawPath(poly(22f,-5f,112f,-25f,140f,-24f,98f,-16f),p)
            for(i in -1..1){
                val y=i*7f
                solid(col("361f11"),1.55f);c.drawLine(9f,y,123f,y,p)
                solid(col("241912"));c.drawCircle(125f,y,if(i==0)3.8f else 2.6f,p)
            }
            solid(tip,7f);c.drawLine(7f,14f,30f,-16f,p)
            solid(col("ffedaf"),1.5f);c.drawLine(14f,14f,37f,-16f,p)
            solid(0x7c47240f,2f)
            for(x in 155..165 step 5)c.drawPath(poly(x.toFloat(),-33f,x-22f,0f,x.toFloat(),33f,x+24f,0f),p)
            c.restore()
        }
        11,15->{
            if(id==11){
                band(10f,43f,4.6f,*steel)
                solid(tip);c.drawCircle(9f,0f,3.4f,p)
                c.save();c.clipPath(poly(28f,-5f,root,-17f,root,17f,28f,5f))
                band(28f,root,17f,*steel)
                for(i in 60..110 step 9)band(i.toFloat(),2f,17f,col("1d2020"),col("857967"),col("170d09"))
            }else{
                val felt=poly(8f,11f,33f,-11f,85f,-11f,85f,11f)
                c.save();c.clipPath(felt)
                shade(0f,-11f,0f,11f,tip,second?:tone,tip);c.drawPaint(p)
                shade(0f,-11f,0f,11f,0x0cffffff,0x56e8e1d5,0x0cffffff,0x28130f0a,0x46fbedd5);c.drawPaint(p)
                repeat(200){solid(if(it%2==0)0x36ebe2c9 else 0x3a110a03);c.drawCircle(rand.nextFloat()*85,rand.nextFloat()*22-11,.85f,p)}
                solid(0x96ffeed7.toInt(),4f);c.drawLine(9f,11f,33f,-11f,p);c.restore()
                c.save();c.clipPath(poly(66f,-12f,root,-22f,root,22f,66f,12f))
                band(66f,root,22f,*steel);band(67f,7f,18f,*gold)
                for(i in 116..148 step 6)band(i.toFloat(),2f,22f,col("343339"),col("808889"),col("181614"))
            }
            c.restore()
        }
        else->{
            val flat=id==13 || id==14
            val tilt=when(id){14->-.29f;9->-.33f;17->.14f;else->0f}*r
            fun x(t:Float)=when(id){13->8+abs(t)*4;14->35-t*28;10->9+abs(t)*17;else->7f}
            fun y(t:Float)=tilt+when{flat->r*t;id==10->r*t*.32f;else->0f}
            fun a(t:Float)=tilt+r*t*when(id){13->1.04f;14->.95f;7,16->.18f;19->.77f;18->.61f;else->.38f}
            fun z(t:Float)=r*t*when(id){13,14->.87f;17->1.04f;19->1.42f;else->1.24f}
            fun hair(t:Float,drift:Float=0f)=Path().apply{
                moveTo(x(t)+abs(drift),y(t)+drift*.3f)
                cubicTo(root*.39f,a(t)+drift,root*.70f,z(t)-drift*.64f,root,h*t)
            }
            val shape=hair(-1f).apply{
                lineTo(root,h);cubicTo(root*.70f,z(1f),root*.39f,a(1f),x(1f),y(1f))
                if(id==13 || id==10)lineTo(x(0f),y(0f))
                close()
            }
            val fur=when(id){9,10,14->col("956645");7,13,18,19->col("dfceb1");ROSE->col("f4c0bd");AZURE->col("a8d0c6");else->col("c18a56")}
            val wash=second?:when(id){ROSE->col("e18ca6");AZURE->col("29888b");else->tip}
            val length=root*(.33f+wet*.119f)
            c.save();c.clipPath(shape)
            shade(0f,0f,root,0f,fur,fur,col("f8e6ca"),fur,col("795137"));c.drawPaint(p)
            shade(0f,-r*.42f,length,r*.36f,tip,wash,wash,(wash and 0xffffff) or 0xb0000000.toInt(),wash and 0xffffff)
            c.drawPaint(p)
            repeat(30){
                val t=rand.nextFloat()*2-1
                solid(if(it%3==0)0x19ffefcf else 0x171a0e09,1.7f+rand.nextFloat()*3)
                c.drawPath(hair(t,rand.nextFloat()*3f-1.5f),p)
            }
            repeat((r*5).toInt()){
                val t=rand.nextFloat()*2-1
                solid(if(it%3==0)0x42ffefd2 else 0x42180e08,.28f+rand.nextFloat()*.79f)
                c.drawPath(hair(t,rand.nextFloat()*3-1.5f),p)
            }
            shade(0f,-r,0f,r,0xad1c100a.toInt(),0x22ffffff,0x39fff7e6,0x00ffffff,0x3414100d,0x68180e0b,0xac140e0b.toInt())
            c.drawPaint(p)
            shade(root-24f,0f,root,0f,0,0x1a2a1708,0xa0110b08.toInt());c.drawPaint(p)
            c.restore()
            if(id==10 || id==13)repeat(39){
                solid(if(it%3==0)fur else tip,rand.nextFloat()*.9f+.4f)
                c.drawPath(hair(rand.nextFloat()*2-1,rand.nextFloat()*8-4),p)
            }
            if(id==13){
                band(root-34f,36f,b+1,*steel)
                for(i in 0..2)band(root-31f+i*4,2f,b+1,*gold)
            }
        }
    }
    band(root-1,79f,b+1,col("110e0e"),col("645344"),col("312827"),col("120d0d"),col("282322"))
    for((x,w) in listOf(0f to 5f,9f to 1.8f,60f to 2f,66f to 12f,89f to 2f,95f to 1f)){
        band(root+x,w,b+1,*gold)
    }
    c.save()
    c.translate(root+35f,0f)
    val z=min(13f,b*.58f)
    val petals=4+id%4
    repeat(petals){
        solid(col("deb06f"),1.25f)
        c.drawPath(Path().apply{moveTo(0f,0f);quadTo(-z*.79f,-z*.76f,0f,-z);quadTo(z*.79f,-z*.76f,0f,0f)},p)
        c.rotate(360f/petals)
    }
    solid(col("fbe2a7"));c.drawCircle(0f,0f,2.7f,p);c.restore()
    return img
}
