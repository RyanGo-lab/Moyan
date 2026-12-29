package studio.mojing.ink

import android.graphics.*

internal val sealForms=listOf(0,ROUND,DOUBLE,ROUND or DOUBLE,CUT)
internal val sealNames=listOf("青玉","凝脂","紫檀","玄石","田黄")

// A single small raster per visible choice, shared with the moving die.
internal fun sealModel(index:Int):Bitmap{
    val bitmap=Bitmap.createBitmap(180,216,Bitmap.Config.ARGB_8888)
    val c=Canvas(bitmap)
    val p=Paint(Paint.ANTI_ALIAS_FLAG)
    val round=index==1 || index==3
    val colors=when(index){
        0->intArrayOf(0x1b4542,0x8dbdae,0xc2d9be,0x689d89,0x416e5c,0x173834,0x719584)
        1->intArrayOf(0x938571,0xe7dfc9,0xfffae6,0xe9e2ce,0xcfbe9f,0x988873,0xe4dac0)
        2->intArrayOf(0x260e0d,0x73382c,0xb16b4c,0x723027,0x54211c,0x220f0e,0x693428)
        3->intArrayOf(0x09141a,0x3f4d53,0x7b8886,0x364549,0x1c252b,0x080f12,0x425052)
        else->intArrayOf(0x72300d,0xe89c35,0xffdd8d,0xe6a746,0xc67925,0x7e3a14,0xe19b43)
    }.map{it or Color.BLACK}.toIntArray()
    val brass=intArrayOf(0xff563619.toInt(),0xffdeab5d.toInt(),0xfffff7ce.toInt(),0xffb58245.toInt(),0xff734415.toInt(),0xffffd98c.toInt())
    fun finish(x:Float,w:Float,metal:Boolean=false){
        p.shader=LinearGradient(x,0f,x+w,0f,if(metal)brass else colors,null,Shader.TileMode.CLAMP)
        p.style=Paint.Style.FILL;p.alpha=255
    }
    fun solid(color:Int,width:Float=0f){
        p.shader=null;p.color=color;p.strokeWidth=width;p.style=if(width>0)Paint.Style.STROKE else Paint.Style.FILL
    }
    fun block(y:Float,h:Float,w:Float,brassBand:Boolean=false):Path{
        val x=90f-w
        val d=if(round)15f else 7f
        val shape=Path().apply{
            if(round){
                moveTo(x,y);quadTo(90f,y+d,180-x,y);lineTo(180-x,y+h)
                cubicTo(180-x,y+h+d, x,y+h+d,x,y+h);close()
            }else{
                val cut=if(index==4)21f else 5f
                moveTo(x,y);lineTo(x+cut,y+3);lineTo(125f,y+d);lineTo(180-x,y)
                lineTo(180-x,y+h);lineTo(125f,y+h+d);lineTo(x+cut,y+h+3);lineTo(x,y+h);close()
            }
        }
        finish(x,2*w,brassBand);c.drawPath(shape,p)
        if(!round){
            solid(0x50120a04);c.drawPath(Path().apply{
                moveTo(125f,y+d);lineTo(180-x,y);lineTo(180-x,y+h);lineTo(125f,y+h+d);close()
            },p)
            solid(0x78fff6d8,1.5f);c.drawLine(124f,y+d,124f,y+h+d,p)
        }
        return shape
    }
    val rand=java.util.Random(612L+index)
    val top=when(index){0->44f;1->76f;2->94f;3->54f;else->89f}
    solid(0x70000000);c.drawOval(18f,187f,168f,207f,p)
    solid(0xff922d1f.toInt());c.drawRoundRect(27f,180f,153f,198f,6f,6f,p)
    block(169f,19f,66f)
    block(166f,4f,66f,true)
    val body=block(top,166f-top,65f)
    c.save();c.clipPath(body)
    repeat(if(index==2)130 else 62){
        val x=rand.nextFloat()*170f
        val y=rand.nextFloat()*195f
        val a=if(index==2)4f else 52f
        solid(if(it%2==0)0x14fffbe1 else 0x11291909,rand.nextFloat()*3f+.4f)
        c.drawPath(Path().apply{
            moveTo(x-a,y-96);cubicTo(x+a,y-41,x-a,y+27,x+a*.8f,y+130)
        },p)
    }
    p.style=Paint.Style.FILL
    p.shader=LinearGradient(0f,top,0f,170f,intArrayOf(0x60fff7d8,0,0x0c211a14,0x45080302),null,Shader.TileMode.CLAMP)
    c.drawRect(0f,top,180f,180f,p);c.restore()
    finish(22f,145f)
    val lid=Path().apply{
        if(round)addOval(25f,top-11,155f,top+11,Path.Direction.CW)
        else{
            moveTo(25f,top);lineTo(54f,top-11);lineTo(142f,top-7);lineTo(155f,top)
            lineTo(125f,top+7);lineTo(if(index==4)46f else 30f,top+3);close()
        }
    }
    c.drawPath(lid,p);solid(0x96fff9da.toInt(),1.5f);c.drawPath(lid,p)
    if(index in 1..2 || index==4){
        solid(0x55070302);c.drawOval(45f,top-9,138f,top+5,p)
        finish(51f,78f,true);c.drawOval(51f,top-14,129f,top+1,p)
        if(index==2){
            finish(54f,72f)
            c.drawPath(Path().apply{
                moveTo(53f,top-9);cubicTo(106f,46f,14f,16f,90f,12f)
                cubicTo(166f,16f,74f,46f,127f,top-9);quadTo(90f,top+1,53f,top-9)
            },p)
            finish(50f,80f,true);c.drawOval(50f,12f,130f,25f,p)
        }else{
            p.shader=RadialGradient(75f,top-52,62f,intArrayOf(colors[2],colors[1],colors[4],colors[5],colors[6]),null,Shader.TileMode.CLAMP)
            c.drawOval(54f,top-72,126f,top-5,p)
            solid(0x9cfffce8.toInt());c.drawOval(71f,top-61,81f,top-56,p)
        }
    }else block(top+13,2.2f,65f,true)
    block(157f,1.5f,65f,true)
    val x=if(round)90f else 78f
    val y=(top+170f)/2
    solid(0x76342313,2.6f);c.drawCircle(x,y,18f,p)
    solid(0xffffdb90.toInt(),1.3f);c.drawCircle(x,y-1,18f,p)
    c.save();c.translate(x,y-1)
    repeat(4+index){
        c.drawPath(Path().apply{moveTo(0f,0f);quadTo(-10f,-10f,0f,-15f);quadTo(10f,-10f,0f,0f)},p)
        c.rotate(360f/(4+index))
    }
    c.restore()
    return bitmap
}
