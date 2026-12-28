package studio.mojing.ink

import kotlin.math.*

// Negative layer IDs are timeline commands. Keep v1 object stream descriptors unchanged.
const val CLEAR_LAYER=-1
const val REMOVE_STROKE=-2
const val MERGE=-3
const val COPY_LAYER=-4
fun command(kind:Int,mask:Int=3,id:Long=0L)=Stroke(Settings(),mask,1f,0f,0,layer=kind,
    path=arrayListOf(Sample(0f,0f,if(kind==REMOVE_STROKE)id else android.os.SystemClock.uptimeMillis(),end=true)))
fun List<Stroke>.visibleInk():List<Stroke>{
    if(none{it.layer<0})return this
    if(any{it.layer==MERGE || it.layer==COPY_LAYER})return this
    val ids=hashSetOf<Long>()
    var clear=0
    val result=ArrayList<Stroke>()
    for(s in asReversed())when(s.layer){
        CLEAR_LAYER->clear=clear or s.tone
        REMOVE_STROKE->ids.add(s.path[0].ms)
        else->if(clear and (1 shl s.layer)==0 && s.id !in ids)result.add(s)
    }
    result.reverse()
    return result
}
object HitTest {
    private fun point(a:Sample,b:Sample,p:Sample):Float{
        val dx=b.x-a.x;val dy=b.y-a.y
        val u=(((p.x-a.x)*dx+(p.y-a.y)*dy)/max(.00001f,dx*dx+dy*dy)).coerceIn(0f,1f)
        return hypot(a.x+u*dx-p.x,a.y+u*dy-p.y)
    }
    fun touches(s:Stroke,from:Sample,to:Sample,r:Float):Boolean {
        var a=s.path.firstOrNull()?:return false
        val size=s.cfg.size
        for(b in s.path){
            if(min(a.x,b.x)-size<max(from.x,to.x)+r && max(a.x,b.x)+size>min(from.x,to.x)-r &&
                min(a.y,b.y)-size<max(from.y,to.y)+r && max(a.y,b.y)+size>min(from.y,to.y)-r){
                val width=r+size*.5f*(if(b.pressure<0).6f else b.pressure.pow(s.cfg.gamma).coerceAtLeast(.07f))
                fun cross(x:Sample,y:Sample,z:Sample)=(y.x-x.x)*(z.y-x.y)-(y.y-x.y)*(z.x-x.x)
                if(cross(a,b,from)*cross(a,b,to)<0 && cross(from,to,a)*cross(from,to,b)<0 ||
                    min(min(point(a,b,from),point(a,b,to)),min(point(from,to,a),point(from,to,b)))<=width)return true
            }
            a=b
        }
        return false
    }
}

// Swept round eraser with end caps. Destination alpha is removed on the chosen ink target only.
class EraserMesh {
    private var prev:Sample?=null
    fun feed(p:Sample,r:Float,m:Mesh){
        val a=prev?:p
        val angle=atan2(p.y-a.y,p.x-a.x)
        val x=-sin(angle)*r
        val y=cos(angle)*r
        fun emit(x:Float,y:Float)=m.vertex(x,y,0f,1f,-1f)
        if(prev!=null){
            emit(a.x+x,a.y+y);emit(a.x-x,a.y-y);emit(p.x+x,p.y+y)
            emit(p.x+x,p.y+y);emit(a.x-x,a.y-y);emit(p.x-x,p.y-y)
        }
        for(i in 0..31){
            val t=i*.19634954f
            emit(p.x,p.y);emit(p.x+cos(t)*r,p.y+sin(t)*r)
            emit(p.x+cos(t+.19634954f)*r,p.y+sin(t+.19634954f)*r)
        }
        prev=p
    }
}

fun List<Stroke>.currentMarks():List<Stroke>{
    val strokes=ArrayList<Stroke>()
    for(s in this)when(s.layer){
        REMOVE_STROKE->strokes.removeAll{it.id==s.path.first().ms && (1 shl it.layer) and s.tone!=0}
        CLEAR_LAYER->strokes.removeAll{(1 shl it.layer) and s.tone!=0}
        MERGE->for(i in strokes.indices)strokes[i]=strokes[i].copy(layer=0)
        COPY_LAYER->{
            strokes.removeAll{it.layer!=s.tone}
            strokes.addAll(strokes.map{it.copy(layer=1-s.tone)})
        }
        else->if(s.layer>=0 && !s.erase)strokes.add(s)
    }
    return strokes.distinctBy{it.layer to it.id}
}

// Walk backwards through a layer snapshot. A copied layer shares its source until
// an entire stroke is removed on only one side. Preserve the other side exactly.
const val SAVE_LAYER=-5
const val RESTORE_LAYER=-6
fun List<Stroke>.resolveCuts():List<Stroke>{
    fun visit(end:Int,left:Set<Long>,right:Set<Long>):List<Stroke>{
        val cuts=arrayOf(left.toMutableSet(),right.toMutableSet())
        val tail=ArrayList<Stroke>()
        for(i in end-1 downTo 0){
            val s=this[i]
            when(s.layer){
                REMOVE_STROKE->for(k in 0..1)if(s.tone and (1 shl k)!=0)cuts[k].add(s.path[0].ms)
                CLEAR_LAYER->{
                    for(k in 0..1)if(s.tone and (1 shl k)!=0)cuts[k].clear()
                    tail.add(s)
                }
                MERGE->{cuts[1]=cuts[0].toMutableSet();tail.add(s)}
                COPY_LAYER->{
                    val src=s.tone
                    val dst=1-src
                    if(cuts[src]!=cuts[dst]){
                        val original=visit(i,cuts[src],cuts[src])
                        val duplicate=visit(i,cuts[dst],cuts[dst])
                        if(original==duplicate)return original+s+tail.asReversed()
                        return original+s.copy(layer=SAVE_LAYER)+duplicate+s+s.copy(layer=RESTORE_LAYER)+tail.asReversed()
                    }
                    tail.add(s)
                }
                else->if(s.id !in cuts[s.layer])tail.add(s)
            }
        }
        tail.reverse()
        return tail
    }
    return visit(size,emptySet(),emptySet())
}

// Group removals from one sweep in the command's otherwise unused tool field.
// Legacy untagged removals stay individually addressable. No stream migration.
fun cutCommand(mask:Int,target:Long,group:Long)=command(REMOVE_STROKE,mask,target).also{
    it.path[0]=it.path[0].copy(tool=group.hashCode() or 1)
}
data class RubEdit(val range:IntRange,val later:Int,val location:String)
fun List<Stroke>.rubEdits(page:Page):List<RubEdit>{
    val result=ArrayList<RubEdit>()
    var later=0
    var i=lastIndex
    val targets by lazy{associateBy{it.id}}
    while(i>=0){
        val s=this[i]
        if(!s.erase && s.layer!=REMOVE_STROKE){
            if(s.layer>=0)later++
            i--;continue
        }
        val end=i
        val point=if(s.erase){
            if(i>0 && this[i-1].erase && this[i-1].layer!=s.layer && this[i-1].path==s.path)i--
            s.path.firstOrNull()
        }else{
            val group=s.path.firstOrNull()?.tool?:0
            while(group!=0 && i>0 && this[i-1].layer==REMOVE_STROKE && this[i-1].path.firstOrNull()?.tool==group)i--
            targets[s.path.firstOrNull()?.ms]?.path?.firstOrNull()
        }
        val where=if(point==null)"整笔" else {
            val col=(point.x*3/page.w).toInt().coerceIn(0,2)
            val row=(point.y*3/page.h).toInt().coerceIn(0,2)
            listOf("左上","上方","右上","左侧","中部","右侧","左下","下方","右下")[3*row+col]
        }
        result.add(RubEdit(i..end,later,where))
        i--
    }
    return result
}
fun Studio.recoverRub(edit:RubEdit){
    val lines=history.lines
    if(edit !in lines.rubEdits(page))return
    history.change(lines.filterIndexed{i,_->i !in edit.range})
    cleared=0;eraser=false
    changed();writeNow()
    message("已恢复擦除，保留之后的 ${edit.later} 笔")
}
