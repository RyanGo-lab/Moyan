package studio.mojing.ink

import android.graphics.*
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.Dp
import kotlin.math.*

@Composable internal fun HardNib(kind:Int,w:Dp,tone:Int,light:Int?){
    val art=remember(kind,tone,light){hardTool(kind,tone,light).asImageBitmap()}
    Image(art,null,Modifier.size(w,w*.233f),contentScale=ContentScale.FillBounds)
}

internal fun hardTool(kind:Int,tone:Int,light:Int?):Bitmap{
    val image=Bitmap.createBitmap(900,210,Bitmap.Config.ARGB_8888)
    val c=Canvas(image)
    c.translate(0f,105f)
    val p=Paint(Paint.ANTI_ALIAS_FLAG)
    fun hex(value:String)=Color.parseColor("#"+value)
    fun solid(value:Int,w:Float=0f){
        p.shader=null;p.color=value;p.strokeWidth=w
        p.style=if(w==0f)Paint.Style.FILL else Paint.Style.STROKE
    }
    val gold="442819 ae6e33 fff3c1 e5b874 fff0b5 9f6027 543119 87552c d1a769"
    val steel="37322f a19e93 fefef4 c9c9c2 85827d 3c3937 787b78 e0dcd1 574d42"
    val jade="09171a 244749 668178 31534c 172d2b 132527 071516 0a1a1b 263d3c 0d1819"
    val lacquer="260e0c 62261c b17757 803b28 67291c 461810 230f0d 33100d 7f3527 321710"
    fun gloss(r:Float,palette:String){
        solid(Color.WHITE)
        p.shader=LinearGradient(0f,-r,0f,r,palette.split(" ").map{hex(it)}.toIntArray(),null,Shader.TileMode.CLAMP)
    }
    fun band(x:Float,end:Float,r:Float,palette:String){
        gloss(r,palette);c.drawRect(x,-r,end,r,p)
    }
    fun rule(x:Float,r:Float){band(x,x+2f,r,steel);band(x+2f,x+7f,r,gold)}
    fun contour(shape:Path,r:Float,palette:String){
        gloss(r,palette);c.drawPath(shape,p)
        solid(0x76ffe5b3,1.3f);c.drawPath(shape,p)
    }
    if(kind==6){
        val wood=Path().apply{moveTo(18f,-6f);lineTo(242f,-43f);lineTo(242f,43f);lineTo(18f,6f);close()}
        contour(wood,43f,"975633 f2c497 fbd9ac d7a068 c58247 92502b 67351d")
        c.save();c.clipPath(wood)
        val rng=java.util.Random(6)
        repeat(76){
            solid(if(it%3==0)0x33fff0ba else 0x2990421c,.5f+rng.nextFloat())
            val y=rng.nextFloat()*90-45
            c.drawLine(10f,y*.69f,254f,y,p)
        };c.restore()
        contour(Path().apply{moveTo(0f,-2f);lineTo(36f,-9f);lineTo(36f,9f);lineTo(0f,2f);close()},9f,steel)
        for((i,shade) in listOf("66715e 99a185 687d69","28392f 314a3a 2c4437","15261c 091b17 263f34").withIndex()){
            val y=floatArrayOf(-43f,-20f,20f,43f)
            val a=y[i];val b=y[i+1]
            val x=if(i==1)173f else 205f
            val face=Path().apply{
                moveTo(241f,a);lineTo(901f,a);lineTo(901f,b);lineTo(241f,b)
                quadTo(x-28,b-(b-a)*.5f,241f,a);close()
            }
            solid(Color.WHITE);p.shader=LinearGradient(0f,a,0f,b,shade.split(" ").map{hex(it)}.toIntArray(),null,Shader.TileMode.CLAMP)
            c.drawPath(face,p)
            solid(0x71ffe7be,1.4f);c.drawPath(face,p)
        }
        rule(756f,43f);rule(770f,43f)
    }else{
        if(kind==4){
            val nib=Path().apply{
                moveTo(4f,0f)
                for(i in listOf(-1,1)){
                    if(i==1){lineTo(267f,34f);lineTo(231f,38f)}
                    if(i==-1){cubicTo(58f,-12f,97f,-55f,148f,-59f);quadTo(188f,-39f,231f,-38f);lineTo(267f,-34f)}
                    else{quadTo(188f,39f,148f,59f);cubicTo(97f,55f,58f,12f,4f,0f)}
                };close()
            }
            contour(nib,59f,gold)
            contour(Path().apply{
                moveTo(50f,0f);quadTo(142f,-64f,241f,-19f);lineTo(241f,19f)
                quadTo(142f,64f,50f,0f);close()
            },36f,steel)
            solid(hex("412914"),3f);c.drawLine(2f,0f,126f,0f,p)
            solid(hex("281b18"));c.drawCircle(126f,0f,8f,p)
            solid(hex("f0d69e"),2f);c.drawCircle(126f,0f,9f,p)
            for(i in 0..2){
                solid(hex("885119"),2.4f)
                c.drawPath(Path().apply{moveTo(171f+13*i,-24f);quadTo(117f+13*i,0f,171f+13*i,24f)},p)
            }
            gloss(5f,steel);c.drawCircle(6f,0f,5.6f,p)
        }else{
            contour(Path().apply{
                moveTo(44f,-8f);lineTo(201f,-39f);lineTo(261f,-42f)
                lineTo(261f,42f);lineTo(201f,39f);lineTo(44f,8f);close()
            },42f,steel)
            band(8f,51f,7f,steel);band(40f,62f,11f,steel)
            gloss(5f,gold);c.drawCircle(6f,0f,5f,p)
            for(i in 0..3)band(178f+i*10,182f+i*10,36f+i,steel)
        }
        val paint=if(kind==4)jade else lacquer
        contour(Path().apply{
            moveTo(240f,-46f);quadTo(300f,-36f,481f,-54f);lineTo(481f,54f)
            quadTo(300f,36f,240f,46f);close()
        },54f,paint)
        band(234f,248f,47f,gold);rule(253f,46f)
        band(485f,900f,56f,paint);band(468f,497f,57f,gold)
        rule(503f,56f);rule(526f,56f)
        solid(Color.WHITE)
        p.shader=LinearGradient(0f,-49f,0f,50f,intArrayOf(light?:tone,tone,hex("101811")),null,Shader.TileMode.CLAMP)
        c.drawRect(510f,-55f,526f,55f,p)
        solid(0x76ffeac4,1.7f);c.drawLine(249f,-31f,886f,-31f,p)
    }
    // Incised mountain ridges and a rising moon across the central facet.
    solid(hex("dfbb7d"),2.1f)
    c.drawCircle(655f,-9f,6f,p)
    for(j in 0..1)c.drawPath(Path().apply{
        moveTo(574f+j*14,12f);lineTo(609f+j*19,-4f);lineTo(628f+j*11,4f)
        lineTo(674f+j*5,-15f+j*9);lineTo(711f+j*11,10f)
    },p)
    return image
}
