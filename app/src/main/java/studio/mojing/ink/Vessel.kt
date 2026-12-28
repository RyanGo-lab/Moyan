package studio.mojing.ink

import android.content.Context
import android.content.SharedPreferences
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.runtime.*
import kotlin.math.*

internal data class RoundPair(val name:String,val ink:String,val water:String,val pitch:Float,val decay:Float)
internal val pairs=listOf(
    RoundPair("素雪","白瓷","白瓷",1.18f,.83f),
    RoundPair("建盏天青","兔毫建盏","天青汝瓷",.79f,.42f),
    RoundPair("松烟","乌金釉","乌金釉",.86f,.49f),
    RoundPair("竹影","梅子青瓷","粉青瓷",.97f,.62f),
    RoundPair("暖砂","粗陶","细陶",.68f,.14f),
    RoundPair("暮蓝","霁蓝窑变","月白窑变",1.06f,.71f)
)
internal data class Clay(val stock:Int){
    val pair get()=pairs[stock/2]
    val title get()=if(stock%2==0)pair.ink else pair.water
}
internal class Cabinet(private val prefs:SharedPreferences){
    var selected by mutableIntStateOf(prefs.getInt("roundPair",2).takeIf{it in pairs.indices}?:2)
        private set
    val desk get()=sets[selected]
    fun pair(i:Int){
        if(i==selected || i !in pairs.indices)return
        selected=i
        prefs.edit().putInt("roundPair",i).apply()
    }
    companion object{
        private val sets=List(pairs.size){listOf(Clay(it*2),Clay(it*2+1))}
    }
}

internal data class VesselSkin(val clay:Clay,val image:Bitmap)
internal object Potter{
    // Two source materials, both centred on the same circular liquid field.
    private val source by lazy { android.util.LruCache<Int,IntArray>(2) }
    private fun tile(ctx:Context,iron:Boolean):IntArray=synchronized(source){
        val key=if(iron)0 else 1
        source.get(key)?:run{
            val b=ctx.assets.open("celadon.webp").use{BitmapFactory.decodeStream(it)!!}
            val raw=IntArray(160000)
            b.getPixels(raw,0,400,key*400,0,400,400)
            b.recycle();source.put(key,raw);raw
        }
    }
    private fun channel(x:Float)=x.roundToInt().coerceIn(0,255)
    fun render(ctx:Context,c:Clay,n:Int=384):Bitmap{
        val kind=c.stock/2
        val water=c.stock%2==1
        val iron=kind==1 && !water
        val samples=tile(ctx,iron)
        val result=IntArray(n*n)
        val scaleX=if(iron)186f else 182f
        val scaleY=if(iron)189f else 186f
        for(j in 0 until n)for(i in 0 until n){
            val x=(i+.5f)*2.32f/n-1.16f
            val y=(j+.5f)*2.32f/n-1.16f
            val r=sqrt(x*x+y*y)
            if(r>1f)continue
            val sx=(200+x*scaleX).toInt()
            val sy=(199.5f+y*scaleY).toInt()
            val pixel=samples[sy*400+sx]
            var red=(pixel shr 16 and 255).toFloat()
            var green=(pixel shr 8 and 255).toFloat()
            var blue=(pixel and 255).toFloat()
            val l=.27f*red+.55f*green+.18f*blue
            val depth=l-163f
            val rim=(1f-abs(r-.976f)*155f).coerceAtLeast(0f)
            val glow=max(0f,l-208f)
            when(kind){
                0->{
                    val base=211f+.83f*depth-14f*(x+y)+rim*21
                    red=base+6;green=base+3;blue=base-5
                }
                2->{
                    val base=43f+.39f*depth+glow*1.51f+rim*47f
                    red=base+3;green=base+4;blue=base+6
                }
                3->{
                    val base=depth*.87f+glow*.95f
                    red=base+(if(water)136 else 71);green=base+(if(water)171 else 119)
                    blue=base+(if(water)155 else 101)
                    if(r>.97f){red+=24;green+=9}
                }
                4->{
                    var hash=(i*73856093) xor (j*19349663)
                    hash=(hash xor (hash ushr 13))*1274126177
                    val fleck=(hash ushr 24)/255f
                    val base=depth*.65f+(if(water)171 else 138)+(fleck-.5f)*22-
                        (if(fleck<.026f)53 else 0)+sin(199*r)*3.4f
                    red=base+20;green=base-10;blue=base-39
                }
                5->{
                    val wave=sin(6*x+sin(7*y)+2*r)+.35f*cos(18*x-8*y)
                    val pool=depth*.78f+glow*1.45f+wave*13f
                    red=pool+(if(water)122 else 33);green=pool+(if(water)158 else 68)
                    blue=pool+(if(water)183 else 105)
                    if(r>.961f){red=l*1.14f;green=l*.92f;blue=l*.61f}
                }
            }
            val a=channel((1-r)*n*110f)
            result[j*n+i]=(a shl 24) or (channel(red) shl 16) or (channel(green) shl 8) or channel(blue)
        }
        return Bitmap.createBitmap(result,n,n,Bitmap.Config.ARGB_8888)
    }
}
