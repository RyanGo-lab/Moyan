package studio.mojing.ink

import kotlin.math.*

// An authored pressure exercise, invoked only by the diagnostic panel.
fun yong():Work{
    val marks=listOf(
        listOf(658,122,12,768,145,58,861,205,91,867,268,71,786,257,3),
        listOf(422,454,4,503,476,40,704,414,45,803,359,77,881,410,91,819,492,72,814,802,39,839,1152,66,811,1350,100,728,1433,67,521,1222,3),
        listOf(133,718,6,207,747,63,463,692,43,581,649,80,629,699,64,535,822,53,457,969,79,314,1123,48,83,1255,2),
        listOf(1220,358,9,1287,438,94,1242,503,72,1084,643,58,875,775,5),
        listOf(827,588,4,945,795,34,1121,1006,52,1298,1115,85,1398,1166,97,1524,1173,4))
    val strokes=marks.mapIndexed{index,values->
        val triples=values.chunked(3)
        val s=Stroke(Settings(2,size=148f),palette[0],1f,.48f,2,infinite=true,id=948L+index)
        var ms=0L
        for(i in 0 until triples.lastIndex){
            val a=triples[i];val b=triples[i+1]
            val steps=max(5,hypot((b[0]-a[0]).toFloat(),(b[1]-a[1]).toFloat()).toInt()/9)
            for(j in 0 until steps) {
                val t=j.toFloat()/steps
                fun value(k:Int)=mix(a[k].toFloat(),b[k].toFloat(),t)
                val q=Sample(value(0),value(1),ms,value(2)/100f,.26f,-.42f)
                s.path.add(StrokeSampler.measure(q,s.path.lastOrNull()))
                ms+=if(q.pressure>.74f)12 else 6
            }
        }
        val end=triples.last()
        s.path.add(StrokeSampler.measure(Sample(end[0].toFloat(),end[1].toFloat(),ms,0f,end=true),s.path.last()))
        s
    }
    return Work(System.currentTimeMillis(),Page("验收 · 永字八法",h=1600,paper=2),strokes)
}
