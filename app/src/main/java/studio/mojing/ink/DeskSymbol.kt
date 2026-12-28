package studio.mojing.ink

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*

// 64-unit illustrations, shared pigments and line weights across the two tool pages.
@Composable fun DeskSymbol(kind:String,modifier:Modifier){
    Canvas(modifier){
        val ink=Color(0xff39342e);val wood=Color(0xffbd7840);val red=Color(0xffb23b2b)
        val blue=Color(0xff457580);val jade=Color(0xff679082);val cream=Color(0xfffff8df)
        val ochre=Color(0xffc89b52);val light=Color(0xffd8e2db)
        withTransform({scale(size.width/64f,size.height/64f,Offset.Zero)}){
            fun stroke(c:Color,w:Float,vararg xy:Int){
                val p=Path().apply{moveTo(xy[0].toFloat(),xy[1].toFloat())
                    for(i in 2 until xy.size step 2)lineTo(xy[i].toFloat(),xy[i+1].toFloat())}
                drawPath(p,c,style=Stroke(w,cap=StrokeCap.Round,join=StrokeJoin.Round))
            }
            fun dot(x:Int,y:Int,r:Float,c:Color)=drawCircle(c,r,Offset(x.toFloat(),y.toFloat()))
            fun box(x:Int,y:Int,w:Int,h:Int,c:Color,r:Float=1.5f){
                drawRoundRect(c,Offset(x.toFloat(),y.toFloat()),Size(w.toFloat(),h.toFloat()),CornerRadius(r))
            }
            fun leaf(c:Color,x:Float,y:Float,dx:Float,dy:Float,w:Float){
                val p=Path().apply{
                    moveTo(x,y)
                    cubicTo(x+w,y+w,x+dx+w,y+dy+w,x+dx,y+dy)
                    cubicTo(x+dx-w,y+dy-w,x-w,y-w,x,y)
                };drawPath(p,c)
            }
            fun paper(x:Int,y:Int,c:Color=cream){
                box(x,y,33,42,Color(0xff927858));box(x+1,y+1,31,40,c)
                box(x+23,y+31,6,7,red);box(x+25,y+32,1,4,cream)
            }
            fun brush(){
                stroke(ink,7f,54,9,29,34);stroke(wood,5f,54,9,31,32)
                stroke(ochre,1.6f,54,8,32,30)
                stroke(ink,8f,32,31,28,35);stroke(ochre,1.2f,28,30,33,35)
                drawPath(Path().apply{moveTo(24f,32f);quadraticBezierTo(14f,35f,14f,44f)
                    quadraticBezierTo(14f,49f,8f,54f);quadraticBezierTo(30f,50f,31f,38f);close()},ink)
                leaf(wood,17f,44f,10f,-10f,2f)
            }
            when(kind){
                "笔法"->{
                    drawPath(Path().apply{moveTo(7f,55f);cubicTo(29f,46f,41f,43f,55f,46f)
                        quadraticBezierTo(62f,51f,56f,54f);quadraticBezierTo(37f,50f,7f,55f)},red)
                    brush()
                }
                "纸笺"->{
                    rotate(-14f,Offset(31f,31f)){paper(12,10,Color(0xffdcb872))}
                    rotate(8f,Offset(31f,31f)){paper(19,10);stroke(ochre,1f,24,16,46,16,46,48,24,48,24,16)}
                }
                "颜料"->{
                    for(j in 0..5){
                        val a=j*Math.PI/3;val x=(32+18*kotlin.math.cos(a)).toInt();val y=(32+18*kotlin.math.sin(a)).toInt()
                        dot(x,y,11f,Color(0xffac9980));dot(x,y,10f,cream)
                        dot(x,y,7.5f,listOf(red,ochre,jade,blue,ink,Color(0xff995668))[j])
                        dot(x-2,y-2,2.3f,cream.copy(.34f))
                    };dot(32,32,11f,cream);dot(32,32,7f,light)
                }
                "水墨"->{
                    for((x,y) in listOf(23 to 23,41 to 41)){
                        dot(x,y,17f,blue);dot(x,y-1,16f,cream);dot(x,y-1,13f,if(x==23)ink else light)
                        dot(x-4,y-6,3.5f,Color.White.copy(.34f))
                    }
                    leaf(blue,32f,50f,13f,-15f,4f);dot(45,35,3f,jade)
                }
                "橡皮"->{
                    stroke(ink,2f,10,53,26,53);stroke(ink,2f,40,53,53,53)
                    rotate(-42f,Offset(32f,31f)){
                        box(9,19,46,25,ink,5f);box(10,20,44,23,cream,4f)
                        box(23,20,31,23,red,3f);box(25,20,2,23,ochre)
                        box(23,37,31,6,Color(0xff863428))
                    }
                }
                "调锋","题名"->{
                    if(kind=="题名")paper(8,12) else{
                        stroke(blue,2f,9,17,28,17);dot(16,17,4f,red)
                        stroke(blue,2f,34,48,54,48);dot(46,48,4f,ochre)
                    };brush()
                }
                "校准"->{
                    for(j in 0..2){
                        val x=8+j*17;val y=46-j*5
                        stroke(ochre,1f,x,53,x+10,53)
                        leaf(listOf(blue,jade,red)[j],x.toFloat(),y.toFloat(),12f,-20f-j*5f,2f+j*2f)
                    }
                }
                "临摹"->{
                    box(6,11,52,42,wood);box(8,13,48,38,cream);dot(43,24,6f,red)
                    for(i in 0..2)drawPath(Path().apply{moveTo(9f,48f)
                        quadraticBezierTo(24f+i*8,6f+i*10,36f+i*8,48f)},jade.copy(.65f))
                    stroke(blue,1.5f,11,48,53,48)
                }
                "墨层"->for(j in 2 downTo 0){
                    drawPath(Path().apply{val h=10f*j;moveTo(5f,21f+h);lineTo(32f,8f+h);lineTo(59f,21f+h);lineTo(32f,34f+h);close()},listOf(ochre,jade,blue)[j])
                }
                "对照"->for(x in listOf(7,34)){
                    box(x,11,23,42,if(x==7)blue else wood);box(x+1,12,21,40,cream)
                    leaf(if(x==7)ink else red,x+4f,41f,13f,-19f,4f)
                }
                "复位","移动"->{
                    drawCircle(blue,18f,Offset(32f,32f),style=Stroke(2.2f))
                    for(j in 0..3)rotate(j*90f,Offset(32f,32f)){
                        stroke(ink,2.6f,32,6,32,21)
                        if(kind=="移动")stroke(ink,2.6f,26,12,32,6,38,12)
                    };dot(32,32,6f,red)
                }
                "锁纸"->{
                    drawCircle(ink,12f,Offset(32f,23f),style=Stroke(5f))
                    box(13,24,38,30,wood,5f);box(15,26,34,25,ochre,4f)
                    dot(32,36,4.5f,red);stroke(red,4f,32,37,32,44)
                }
                "重做","再练一张"->{
                    if(kind=="再练一张")paper(14,10)
                    drawArc(blue,45f,259f,false,Offset(13f,15f),Size(36f,36f),style=Stroke(4f,cap=StrokeCap.Round))
                    stroke(red,4f,29,23,44,18,40,6)
                }
                "清屏选项"->{
                    stroke(wood,5f,51,9,29,31)
                    drawPath(Path().apply{moveTo(24f,27f);lineTo(38f,39f);lineTo(23f,56f);quadraticBezierTo(8f,47f,6f,40f);close()},ochre)
                    stroke(red,4f,21,30,34,42);stroke(ink,1f,14,46,20,39);stroke(ink,1f,19,50,27,42)
                }
            }
        }
    }
}
