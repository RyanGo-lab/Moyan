package studio.mojing.ink

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.util.LruCache
import kotlin.math.*

// Nominal width is measured in document units, never in screen pixels.
class BrushMatcher(private val art:ArtAssets){
    private val photos by lazy {
        art.ctx.assets.open("plate-widths.txt").bufferedReader().useLines{lines->
            lines.associate{it.substringBefore(' ') to it.substringAfter(' ').toFloat()}
        }
    }
    private val widths=LruCache<String,Pair<Float,Float>>(400)
    var spread=2.65f
        private set
    private val tile by lazy{Bitmap.createBitmap(192,192,Bitmap.Config.ARGB_8888)}
    private val pixels=IntArray(192*192)
    private fun glyph(font:String,ch:Char):Pair<Float,Float>{
        val face=art.faceFor(font,ch.code)
        val key=face+":"+ch
        widths.get(key)?.let{return it}
        val paint=Paint(Paint.ANTI_ALIAS_FLAG).apply{
            textSize=160f;typeface=art.font(face);textAlign=Paint.Align.CENTER
        }
        tile.eraseColor(0)
        Canvas(tile).drawText(ch.toString(),96f,96f-(paint.ascent()+paint.descent())/2,paint)
        tile.getPixels(pixels,0,192,0,0,192,192)
        val runs=IntArray(50)
        var total=0
        // Both scan directions, ignoring long tangential runs through connected strokes.
        for(axis in 0..1)for(i in 0..191){
            var n=0
            for(j in 0..192){
                if(j<192 && pixels[if(axis==0)i*192+j else j*192+i] ushr 24>=128)n++
                else{
                    if(n in 2..runs.lastIndex){runs[n]++;total++}
                    n=0
                }
            }
        }
        var rank=(total*.42f).roundToInt()
        var result=.055f
        if(total>=16)for(i in 2..runs.lastIndex){
            rank-=runs[i]
            if(rank<=0){result=(i/160f).coerceIn(.014f,.158f);break}
        }
        var wide=result
        rank=(total*.88f).roundToInt()
        if(total>=16)for(i in 2..runs.lastIndex){
            rank-=runs[i]
            if(rank<=0){wide=i/160f;break}
        }
        return (result to wide).also{widths.put(key,it)}
    }
    fun measure(p:Page):Float?{
        spread=2.65f
        val file=p.image
        if(file.isNotEmpty()){
            val ratio=when{
                file=="bamboo"->.006f
                file.startsWith("study:")->when(file.substringAfter(':').toIntOrNull()){
                    in 0..6->.0058f
                    in 17..20->.002f
                    else->.0035f
                }
                else->null
            }
            val width=art.strokeWidth(file)?:ratio?.times(min(p.w,p.h))?:photos[file]?.times(max(p.w,p.h))?:return null
            return width*p.scale
        }
        val letters=p.text.han()
        if(letters.isEmpty())return null
        val n=min(letters.length,9)
        val ratios=List(n){i->glyph(p.font,letters[i*letters.length/n])}
        val width=ratios.map{it.first}.sorted()[n/2]
        spread=(ratios.maxOf{it.second}/width*1.12f).coerceIn(2.4f,3.6f)
        // The centre of a downstroke is wider than the short diagonal runs
        // along its edge. Keep headroom for the belly on large exemplar glyphs.
        val body=ratios.map{it.second}.sorted()[n/2]
        return p.size*.89f*mix(width,min(body,width*1.65f),if(letters.length<=4).43f else .25f)
    }
}
data class PageFit(val setup:PenSetup,val spread:Float,val mode:Int)
data class BrushMatch(val setup:PenSetup,val manual:PenSetup,val ink:Float,val water:Float,val wash:Float,val spread:Float)

fun matchPen(width:Float):PenSetup{
    val pen=when{width<=20f->0;width<=48f->1;width<=96f->2;else->3}
    val base=PenSetup.preset(pen,2)
    return base.copy(brush=base.brush.copy(size=width.coerceIn(.1f,320f)),screen=false)
}

// Inverse of Contact.target for the fine brush at the user's calibrated normal pressure.
// Device selection occurs on DOWN so a finger and a stylus may alternate within a page.
fun PenSetup.fittedStroke(profile:Response,pressureAxis:Boolean,child:Boolean,paper:Int,water:Float):Settings{
    val base=document(1f,1f,profile,2,child)
    val contact=if(base.gamma==0f)1f else{
        val mid=profile.middle*(if(pressureAxis && !profile.off)1f else .90f)
        val normalized=mid.coerceIn(.001f,1f).pow(1/profile.sensitivity)
        (.76f+.24f*normalized.pow(base.gamma))*(1+base.bleed*stock[paper].absorb*water*.009f)
    }
    return base.copy(size=brush.size/contact)
}
fun Studio.releaseMatch(){
    val previous=matched?:return
    matched=null
    setup=previous.manual;wash=previous.wash
    ink=previous.ink;water=previous.water
}
fun Studio.fitCurrent(){
    if(!autoPen || matched!=null || !template)return
    val fit=pageFit?:run{
        val width=matcher.measure(page)?:return
        PageFit(matchPen(width),matcher.spread,mode)
    }
    pageFit=fit.copy(mode=mode)
    keepBrush()
    val pick=fit.setup
    matched=BrushMatch(pick,setup,ink,water,wash,fit.spread)
    setup=pick;wash=0f
    ink=config.load;water=config.water
}
fun Studio.autoSelect(on:Boolean){
    autoPen=on
    prefs.edit().putBoolean("matchTemplates",on).apply()
    if(on)fitCurrent() else {releaseMatch();pageFit=null}
    cue(3)
}
