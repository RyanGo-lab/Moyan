package studio.mojing.ink

import android.graphics.*
import kotlin.math.*

// Draw the entire composition in one coordinate system, including all branch tips.
fun inkBamboo(side:Int):Bitmap{
    val image=Bitmap.createBitmap(side,side,Bitmap.Config.ARGB_8888)
    val canvas=Canvas(image)
    canvas.scale(side/1000f,side/1000f)
    val paint=Paint(Paint.ANTI_ALIAS_FLAG)
    val random=java.util.Random(914)
    fun ink(a:Int)=Color.argb(a,22,31,28)
    fun leaf(x:Float,y:Float,dx:Float,dy:Float,w:Float,bend:Float,alpha:Int){
        val z=hypot(dx,dy)
        val nx=-dy/z;val ny=dx/z
        fun u(t:Float,f:Float)=x+t*dx+nx*f
        fun v(t:Float,f:Float)=y+t*dy+ny*f
        val path=Path().apply{
            moveTo(x,y)
            cubicTo(u(.15f,bend-w),v(.15f,bend-w),u(.5f,bend-w*.64f),v(.5f,bend-w*.64f),x+dx,y+dy)
            cubicTo(u(.54f,bend+w*.52f),v(.54f,bend+w*.52f),u(.23f,bend+w),v(.23f,bend+w),x,y)
        }
        paint.style=Paint.Style.FILL
        paint.shader=LinearGradient(x,y,x+dx,y+dy,intArrayOf(ink(alpha*3/4),ink(alpha),ink(alpha/2)),floatArrayOf(0f,.34f,1f),Shader.TileMode.CLAMP)
        canvas.drawPath(path,paint)
        paint.shader=null
    }
    fun twig(x:Float,y:Float,dx:Float,dy:Float,alpha:Int){
        val sign=sign(dx)
        fun at(t:Float)=Pair(x+t*dx,y+t*dy-28*t*(1-t))
        var last=at(0f)
        for(i in 1..20){
            val next=at(i*.05f)
            paint.strokeWidth=5.1f-i*.196f;paint.color=ink(alpha)
            canvas.drawLine(last.first,last.second,next.first,next.second,paint)
            last=next
        }
        for((i,t) in listOf(.31f,.56f,.76f,.98f).withIndex()){
            val (px,py)=at(t)
            val size=(.84f+random.nextFloat()*.35f)*(abs(dx)/200).coerceIn(.62f,1f)
            val angle=(22+random.nextInt(28))*size
            val shade=alpha-12*random.nextInt(4)
            leaf(px,py,sign*angle,(78+random.nextInt(82))*size,17*size,-18*sign,shade)
            if(i!=1)leaf(px,py,sign*(77+random.nextInt(36))*size,(34+random.nextInt(48))*size,14*size,-14*sign,shade-17)
            if(i==1 || i==3)leaf(px,py,sign*(65+random.nextInt(30))*size,-(21+random.nextInt(32))*size,12*size,-14*sign,shade-42)
        }
    }
    fun stalk(x:Float,dx:Float,ys:List<Float>,width:Float,alpha:Int){
        for(i in 1..ys.lastIndex){
            val y=ys[i-1];val end=ys[i]
            val a=x+dx*y;val b=x+dx*end;val w=width*(1-.11f*i)
            paint.shader=LinearGradient(a-w,y,a+w,y+2*dx*w,intArrayOf(ink(alpha),ink(alpha*2/3),ink(alpha/3),ink(alpha*3/4)),null,Shader.TileMode.CLAMP)
            canvas.drawPath(Path().apply{
                moveTo(a-w,y);quadTo((a+b)/2-w*.65f,(y+end)/2,b-w*.83f,end)
                lineTo(b+w*.83f,end);quadTo((a+b)/2+w*.72f,(y+end)/2,a+w,y);close()
            },paint)
            paint.shader=null
            canvas.drawPath(Path().apply{
                moveTo(b-w*1.34f,end-4);quadTo(b,end+1,b+w*1.4f,end-4)
                quadTo(b,end+10,b-w*1.34f,end-4)
            },paint.apply{color=ink(alpha)})
        }
    }
    stalk(723f,-.112f,listOf(950f,736f,565f,405f,293f),9f,94)
    twig(660f,565f,154f,-74f,113)
    twig(678f,405f,-121f,-76f,106)
    leaf(690f,293f,80f,-105f,13f,-15f,98)
    leaf(690f,293f,-13f,-122f,10f,8f,103)
    stalk(360f,.155f,listOf(962f,749f,551f,385f,238f,120f),17f,229)
    twig(476f,749f,190f,-69f,190)
    twig(445f,551f,-233f,-64f,217)
    twig(442f,547f,-127f,-132f,178)
    twig(419f,385f,210f,-93f,211)
    twig(397f,238f,-190f,-80f,201)
    twig(397f,238f,167f,-105f,195)
    leaf(379f,120f,-77f,-60f,13f,3f,176)
    leaf(379f,120f,34f,-87f,11f,-9f,198)
    return image
}
