package studio.mojing.ink

import kotlin.math.*
val scenes=listOf("四笔同轨","毛边纸","生宣","洒金红宣","半熟宣","疾书","顿笔","飞白","枯笔","浓墨","湿墨干燥")
fun scene(i:Int):Work {
    val page=Page("验收 · "+scenes[i],h=1600,paper=when(i){in 1..4->i-1;10->2;else->1})
    val strokes=List(4){j->
        val pen=if(i==0)j else if(j==3)3 else 2
        val cfg=Settings(pen,scratch=if(i in 7..8).96f else .33f)
        val s=Stroke(cfg,palette[0],when(i){7->.49f;8->.24f;else->1f},if(i in 7..8).09f else .44f,page.paper,id=477L+j)
        val duration=when(i){5,7->175;6->2100;else->710}
        for(k in 0..115){
            val t=k/115f
            val x=175+1210*t+sin(t*2*PI.toFloat())*40
            val y=209+j*380f+80*cos(t*PI.toFloat()*2)+47*sin(t*PI.toFloat()*4)
            val p=.018f+.95f*sin(PI.toFloat()*t).coerceAtLeast(0f).pow(.72f)
            s.path.add(StrokeSampler.measure(Sample(x,y,(duration*t).toLong(),p,.3f,.37f,end=k==115),s.path.lastOrNull()))
        }
        s
    }
    return Work(System.currentTimeMillis(),page,strokes)
}
