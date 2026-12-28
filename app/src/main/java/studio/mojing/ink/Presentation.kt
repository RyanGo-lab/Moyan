package studio.mojing.ink

import kotlin.math.*

// Presentation is derived from the saved history. No edit command or rubber
// is ever a timed event, and original sample times still drive the brush.
data class GlyphBox(val x:Float,val y:Float,val w:Float,val h:Float)

class Presentation(work:Work,private val boxes:List<GlyphBox> = emptyList()) {
    class Mark(val stroke:Stroke,val order:Int,val cuts:MutableList<Stroke> = ArrayList()){
        private val reach=stroke.cfg.size*(if(stroke.cfg.engine==FLEX)max(1.6f,stroke.cfg.bloom*.7f) else .6f)
        private val x0=stroke.path.minOf{it.x}-reach
        private val y0=stroke.path.minOf{it.y}-reach
        private val x1=stroke.path.maxOf{it.x}+reach
        private val y1=stroke.path.maxOf{it.y}+reach
        fun intersects(other:Mark)=x0<=other.x1 && x1>=other.x0 && y0<=other.y1 && y1>=other.y0
        fun on(layer:Int,opacity:Float=1f)=Mark(stroke.copy(layer=layer),order,ArrayList(cuts)).also{it.weight=weight*opacity}
        var weight=1f
        // Only skip a stroke when the swept eraser covers its entire envelope.
        fun gone():Boolean{
            if(cuts.isEmpty())return false
            val pad=stroke.cfg.size*if(stroke.cfg.engine==FLEX)max(1.6f,stroke.cfg.bloom*.7f) else .54f
            fun covered(x:Float,y:Float,margin:Float):Boolean{
                for(c in cuts){
                    val r=c.cfg.size*.497f-margin
                    if(r<=0f)continue
                    var prev=c.path.first()
                    for(p in c.path){
                        val dx=p.x-prev.x;val dy=p.y-prev.y
                        val u=(((x-prev.x)*dx+(y-prev.y)*dy)/max(.00001f,dx*dx+dy*dy)).coerceIn(0f,1f)
                        val a=x-prev.x-u*dx;val b=y-prev.y-u*dy
                        if(a*a+b*b<=r*r)return true
                        prev=p
                    }
                }
                return false
            }
            var prev=stroke.path.first()
            for(p in stroke.path){
                val length=hypot(p.x-prev.x,p.y-prev.y)
                val n=ceil(length/max(1f,pad*.5f)).toInt().coerceIn(1,512)
                for(j in 1..n)if(!covered(mix(prev.x,p.x,j.toFloat()/n),mix(prev.y,p.y,j.toFloat()/n),pad+length/n))return false
                prev=p
            }
            return true
        }
    }
    class Step(val mark:Mark,val start:Long,cell:Float,shown:BooleanArray?=null){
        private val path=mark.stroke.path
        private val times=IntArray(path.size)
        val length:Int
        init{
            // Re-time visible travel. Drop idle samples and masked runs while
            // feeding the unmodified samples to the physical brush in order.
            val travel=FloatArray(path.size)
            var distance=0f
            val first=shown?.indexOfFirst{it}?:0
            var last=first
            var angle=0f
            for(i in max(1,first+1) until path.size){
                travel[i]=distance
                if(shown!=null && !shown[i])continue
                val a=path[i-1];val b=path[i]
                val d=hypot(b.x-a.x,b.y-a.y)
                if(d<.001f)continue
                val heading=atan2(b.y-a.y,b.x-a.x)
                val turn=if(distance>0f)1f-cos(heading-angle) else 0f
                distance+=d*(1f+turn*.23f)
                travel[i]=distance
                angle=heading
                last=i
            }
            val span=(132f+590f*distance/cell).roundToInt().coerceIn(132,980)
            for(i in 1 until path.size){
                val u=(travel[i]/max(distance,.001f)).coerceIn(0f,1f)
                times[i]=(span*(u+.033f*sin(2f*PI.toFloat()*u))).roundToInt()
            }
            length=if(first<0)0 else if(last==first)132 else span
        }
        fun upper(t:Long):Int{
            var a=0;var b=times.size
            while(a<b){
                val i=(a+b) ushr 1
                if(start+times[i]<=t)a=i+1 else b=i
            }
            return a
        }
    }
    // Same origin and pitch as ArtAssets.guide. Group corrected strokes with
    // their character, preserving pen order inside a cell and freehand paintings.
    private fun cellOf(p:Page,m:Mark):Long {
        if(p.text.isBlank() && p.grid !in 1..3 && boxes.isEmpty())return 0
        val dx=p.size*(if(p.vertical)p.leading else p.tracking)
        val dy=p.size*(if(p.vertical)p.tracking else p.leading)
        val nx=max(1,(p.w/dx).toInt());val ny=max(1,(p.h/dy).toInt())
        val left=(p.w-nx*dx)*.5f;val top=(p.h-ny*dy)*.5f
        val path=m.stroke.path
        // Arclength-weighted centre ignores stationary pressure samples.
        var x=0f;var y=0f;var length=0f;var last=path.first()
        for(q in path){
            val span=hypot(q.x-last.x,q.y-last.y)
            x+=span*(last.x+q.x)*.5f;y+=span*(last.y+q.y)*.5f
            length+=span;last=q
        }
        if(boxes.isNotEmpty()){
            val cx=if(length>0)x/length else last.x
            val cy=if(length>0)y/length else last.y
            var best=1.5f
            var key=-1L
            for((i,b) in boxes.withIndex()){
                val dist=abs(cx-b.x)/b.w+abs(cy-b.y)/b.h
                if(dist<best){best=dist;key=i.toLong()}
            }
            return key
        }
        val col=(((if(length>0)x/length else last.x)-left)/dx).toInt().coerceIn(0,nx-1)
        val row=(((if(length>0)y/length else last.y)-top)/dy).toInt().coerceIn(0,ny-1)
        return if(p.vertical)(nx-1-col).toLong()*ny+row else row.toLong()*nx+col
    }
    // On unruled manuscripts, infer only fully separated lines and characters.
    // Never split a stroke, or impose text order on an unrecognised drawing.
    private fun separated(p:Page,marks:List<Mark>,anchors:List<Mark>):List<Pair<Long,Mark>>{
        fun bands(items:List<Mark>,horizontal:Boolean):List<List<Mark>>{
            val groups=mutableListOf<MutableList<Mark>>()
            var end=Float.NEGATIVE_INFINITY
            val space=min(p.w,p.h)*.034f
            val intervals=items.map{m->
                var lo=Float.POSITIVE_INFINITY;var hi=Float.NEGATIVE_INFINITY
                for(q in m.stroke.path){
                    val a=if(horizontal)q.x else q.y
                    lo=min(lo,a);hi=max(hi,a)
                }
                val pad=m.stroke.cfg.size*.33f
                Triple(lo-pad,hi+pad,m)
            }.sortedBy{it.first}
            for((lo,hi,m) in intervals){
                if(lo>end+space)groups.add(mutableListOf())
                groups.last().add(m);end=max(end,hi)
            }
            return groups
        }
        val edited=anchors.filter{it.cuts.isNotEmpty()}
        val order=marks.associateWith{m->
            edited.firstOrNull{a->a.order<m.order && a.intersects(m)}?.order?:m.order
        }
        fun layout(vertical:Boolean,reverse:Boolean):List<List<Mark>>{
            val lines=bands(marks,vertical).let{if(vertical && reverse)it.reversed() else it}
            return lines.flatMap{line->bands(line,!vertical).let{if(!vertical && reverse)it.reversed() else it}}
        }
        // Choose a reading route from first visits. Late corrections cannot
        // change the direction of a line already written.
        val groups=listOf(layout(p.vertical,p.vertical),layout(!p.vertical,!p.vertical),
            layout(false,true),layout(true,false)).filter{it.size>=3 && it.count{g->g.size>=2}>=2}
            .minByOrNull{route->route.map{g->g.minOf{order.getValue(it)}}.zipWithNext().count{it.first>it.second}}
            ?:return marks.map{0L to it}
        if(groups.size<3 || groups.count{it.size>=2}<2)return marks.map{0L to it}
        return groups.flatMapIndexed{i,g->g.sortedBy{it.order}.map{i.toLong() to it}}
    }
    private fun reading(p:Page,tagged:List<Pair<Long,Mark>>,anchors:List<Mark>):List<Pair<Long,Mark>>{
        if(p.text.isBlank() && p.grid !in 1..3)return tagged
        val cols=max(1,(p.w/(p.size*if(p.vertical)p.leading else p.tracking)).toInt())
        val rows=max(1,(p.h/(p.size*if(p.vertical)p.tracking else p.leading)).toInt())
        fun x(key:Long)=if(p.vertical)cols-1-key/rows else key%cols
        fun y(key:Long)=if(p.vertical)key%rows else key/cols
        val visits=anchors.map{cellOf(p,it)}.distinct()
        var down=0;var right=0;var left=0;var columns=0
        for((a,b) in visits.zipWithNext()){
            val dx=x(b)-x(a);val dy=y(b)-y(a)
            when{
                dx==0L && dy>0->down++
                dy==0L && dx>0->right++
                dy==0L && dx<0->left++
                dy<0 && dx!=0L->columns+=dx.sign
            }
        }
        // An explicit template wins when evidence is sparse or ambiguous.
        val horizontal=max(left,right)
        return when{
            horizontal>=(if(p.text.isBlank())2 else 3) && horizontal>down*2 && left!=right ->
                tagged.sortedBy{(key,_)->y(key)*cols+if(left>right)cols-1-x(key) else x(key)}
            down>=(if(p.text.isBlank())2 else 3) && down>horizontal*2 ->
                tagged.sortedBy{(key,_)->(if(columns>0)x(key) else cols-1-x(key))*rows+y(key)}
            else->tagged.sortedBy{it.first}
        }
    }
    val steps:List<Step>
    val duration:Long
    init{
        val page=work.page
        val layers=Array(2){ArrayList<Mark>()}
        for((index,s) in work.lines.withIndex())when(s.layer){
            REMOVE_STROKE->for(i in 0..1)if(s.tone and (1 shl i)!=0)layers[i].removeAll{it.stroke.id==s.path.first().ms}
            CLEAR_LAYER->for(i in 0..1)if(s.tone and (1 shl i)!=0)layers[i].clear()
            COPY_LAYER->{
                val dest=1-s.tone
                layers[dest].clear()
                for(m in layers[s.tone])layers[dest].add(m.on(dest))
            }
            MERGE->{
                val merged=ArrayList<Mark>()
                for(i in (if(s.tone==0)0..1 else 1 downTo 0)){
                    val weight=if(i==0)s.ink else s.water
                    if(weight>0f)for(m in layers[i])merged.add(m.on(0,weight))
                }
                layers[0]=merged;layers[1].clear()
            }
            0,1->if(s.path.isNotEmpty()){
                val mark=Mark(s,index)
                val layer=layers[s.layer]
                if(s.erase){for(m in layer)if(m.intersects(mark))m.cuts.add(s)}
                else if(s.infinite || s.ink>0f || s.cfg.pen>=4)layer.add(mark)
            }
        }
        val anchors=layers.flatMapIndexed{i,marks->if(page.layers.enabled && page.layers.alpha(i)<=0f)emptyList() else marks}
            .sortedBy{it.order}
        val visible=anchors.filterNot{it.gone()}
        val coverage=ReplayCoverage()

        var t=0L
        val cell=if(page.text.isNotBlank() || page.grid!=0)page.size else min(page.w,page.h)*.25f
        var lastCell=-1L
        val tagged=visible.map{cellOf(page,it) to it}
        val ordered=when{
            boxes.isNotEmpty()->{
                // Plates may only annotate a subset. Preserve unlabelled slots.
                val known=tagged.filter{it.first>=0}.sortedBy{it.first}.iterator()
                tagged.map{if(it.first<0)it else known.next()}
            }
            page.text.isBlank() && page.grid !in 1..3 && page.image.isEmpty() &&
                work.lines.any{it.erase || it.layer==REMOVE_STROKE}->separated(page,visible,anchors)
            else->reading(page,tagged,anchors)
        }
        steps=ordered.map{(key,mark)->
            val shown=coverage.timed(mark)
            val active=shown==null || shown.any{it}
            if(active && lastCell>=0)t+=if(lastCell!=key)164 else 62
            if(active)lastCell=key
            val step=Step(mark,t,max(1f,cell),shown)
            t+=step.length
            step
        }
        duration=max(1L,t+72)
    }
    fun range(from:Long,to:Long,draw:(Mark,List<Sample>)->Unit){
        var a=0;var b=steps.size
        while(a<b){
            val i=(a+b) ushr 1
            if(steps[i].start+steps[i].length<=from)a=i+1 else b=i
        }
        for(i in a until steps.size){
            val step=steps[i]
            if(step.start>to)break
            val lo=step.upper(from);val hi=step.upper(to)
            if(lo<hi)draw(step.mark,step.mark.stroke.path.subList(lo,hi))
        }
    }
}
