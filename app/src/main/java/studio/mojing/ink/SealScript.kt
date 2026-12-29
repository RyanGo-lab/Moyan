package studio.mojing.ink

import android.graphics.*

internal const val XIAO=1 shl 27
internal const val SQUARE_SCRIPT=2 shl 27
private const val EBAS="ebas927.ttf"
private const val LX="LXGWSeal-Regular.ttf"

internal fun ArtAssets.sealGlyph(text:String,flags:Int):Pair<String,String>?{
    val ch=text.singleOrNull()?:return null
    if(flags and CARVING==CARVING && has(LX,ch))return LX to text
    if(has(EBAS,ch))return EBAS to text
    sealAliases[ch]?.let{return EBAS to it.toString()}
    if(has(LX,ch))return LX to text
    return null
}

// Fit the inked contour, not the font metrics. Each face has different side bearings.
internal fun ArtAssets.carve(c:Canvas,text:String,flags:Int,x:Float,y:Float,count:Int,base:Paint):Boolean{
    val (source,glyph)=sealGlyph(text,flags)?:return false
    val p=Paint(base).apply{typeface=font(source);textSize=144f;textAlign=Paint.Align.LEFT}
    val path=Path()
    p.getTextPath(glyph,0,glyph.length,0f,0f,path)
    val bounds=RectF()
    path.computeBounds(bounds,true)
    if(bounds.isEmpty)return false
    val kind=flags and CARVING
    val side=if(count==1)94f else 46f
    val width=when{
        kind==SQUARE_SCRIPT->if(count==2)79f else side
        kind==XIAO->if(count==2)56f else side*.83f
        else->if(count==2)59f else side*.96f
    }
    val height=if(kind==SQUARE_SCRIPT)side else side*.98f
    c.save()
    c.translate(x,y);c.scale(width/bounds.width(),height/bounds.height());c.translate(-bounds.centerX(),-bounds.centerY())
    p.style=Paint.Style.FILL_AND_STROKE
    p.strokeJoin=Paint.Join.ROUND
    p.strokeWidth=bounds.height()*when(kind){SQUARE_SCRIPT->.021f;XIAO->.004f;else->.009f}
    c.drawPath(path,p)
    c.restore()
    return true
}
