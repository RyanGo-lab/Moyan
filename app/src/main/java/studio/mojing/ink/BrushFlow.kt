package studio.mojing.ink

import kotlin.math.*

// Engines 0..6 are the original, replayable strokes. The three new engines
// store the page scale on DOWN, independent of zoom, view size and frame rate.
const val CHARGED=7
const val FLEX=8
const val CHARGED_FITTED=9
fun Page.inkCell(width:Float):Float{
    val short=min(w,h).toFloat()
    return when{
        text.isNotBlank() || grid!=0 -> size
        else -> (width*10f).coerceIn(short*.07f,short*.38f)
    }.coerceIn(1f,short)
}

// A charge is liquid in the tuft. Dilution is a separate pigment fraction.
// Both the live instrument and the renderer integrate the same sample pairs.
fun Settings.drawCost(paper:Int,a:Sample?,b:Sample):Float{
    val pressure=if(b.end && a!=null)a.pressure else b.pressure
    val p=(if(pressure<0f).55f else pressure).coerceIn(0f,1f)
    val modern=flowRevision>=2
    val force=if(modern).932f+.10f*p else .75f+.45f*p
    // Older saved strokes deserialize with revision zero. Keep their deposition exact.
    val rate=when(flowRevision){0->1f;1->.66f;else->.53f}
    if(a==null)return .0027f*force*rate
    val length=hypot(b.x-a.x,b.y-a.y)
    val dt=(b.ms-a.ms).coerceIn(0,160).toFloat()
    val unit=cell.coerceAtLeast(1f)
    val area=sqrt((size/(unit*.08f)).coerceIn(.4f,2.6f))
    // Larger tufts also carry more liquid, offsetting much of the extra transfer.
    val use=(length/unit)*.062f*(if(modern).958f+.042f*area else .84f+.16f*area)
    // Tiny uptake when stationary, with bounded dwell per sample.
    val wick=dt*.000003f*(.5f+p)
    val draw=if(modern).99f+.025f*stock[paper].absorb else .92f+.10f*stock[paper].absorb
    return (use+wick)*force*draw*rate
}

fun chargeOpacity(ink:Float,wash:Float,revision:Int=1):Float{
    if(revision>=2){
        // Full capillary supply for roughly four standard characters. Keep
        // the next three legible before the last thin film disappears.
        val supply=when{
            ink>=.515f -> .985f
            ink>=.18f -> mix(.40f,.985f,(ink-.18f)/.335f)
            ink>=.10f -> mix(.16f,.40f,(ink-.10f)/.08f)
            else -> .16f*(ink/.10f).coerceIn(0f,1f)
        }
        return supply*(1f-.38f*wash)
    }
    if(revision>0){
        val supply=when{
            ink>=.40f -> .985f
            ink>=.25f -> mix(.68f,.985f,(ink-.25f)/.15f)
            ink>=.10f -> mix(.23f,.68f,(ink-.10f)/.15f)
            else -> .23f*(ink/.10f).coerceIn(0f,1f)
        }
        return supply*(1f-.38f*wash)
    }
    // Breakpoints represent capillary supply, declining transfer and a dry tip.
    val amount=when{
        ink>=.56f->.985f
        ink>=.32f->mix(.71f,.985f,(ink-.32f)/.24f)
        ink>=.10f->mix(.34f,.71f,(ink-.10f)/.22f)
        else->.34f*(ink/.10f).coerceIn(0f,1f)
    }
    return amount*(1f-.38f*wash)
}

// A tuft at light contact still has a finite footprint. Widths are fractions
// of the paper diameter, independent of the stylus pressure sensor's raw range.
fun Settings.contactFloor()=when(pen){0->.30f;1->.34f;2->.38f;else->.42f}

fun Settings.tipWidth(p:Float):Float{
    if(gamma==0f)return 1f
    // Java deserialization of an archival Settings leaves absent fields at 0.
    val mid=if(pivot>0f)pivot.coerceIn(.25f,.82f) else .60f
    val peak=if(bloom>0f)bloom else 2.65f
    val v=p.coerceIn(0f,1f)
    if(flowRevision>=2){
        val low=contactFloor()
        val shape=(gamma*.85f).coerceIn(.55f,1.25f)
        if(v<=mid)return mix(low,.66f,(v/mid).pow(shape))
        val t=(v-mid)/(1f-mid)
        // Preserve the calibrated middle and light footprint. Widen the
        // useful part of the downstroke, easing out near full compression.
        if(flowRevision>=3)return .66f*(1f+(peak-1f)*t*(.56f+t*(1.74f-1.30f*t)))
        // Progressive belly loading without a sudden jump at normal pressure.
        return .66f*(1f+(peak-1f)*t*(.24f+.76f*t))
    }
    val exponent=if(flowRevision>0 && pen in 2..3)
        (gamma*if(pen==3).57f else .85f).coerceIn(.4f,1.6f)
    else (gamma+.35f).coerceIn(.65f,2.2f)
    // Calibrated normal contact, with room above it to lay the belly flat.
    return if(v<=mid) .021f+.639f*(v/mid).pow(exponent)
    else .66f*(1+(peak-1)*((v-mid)/(1-mid)).pow(1.22f))
}

fun Settings.flexible(profile:Response,axis:Boolean,matched:Boolean,range:Float):Settings{
    val mid=profile.middle*(if(axis && !profile.off)1f else .93f)
    val pivot=mid.coerceIn(.01f,1f).pow(1/profile.sensitivity)
    return copy(engine=FLEX,flowRevision=3,pivot=pivot,bloom=range.coerceIn(2.35f,3.6f),
        size=if(matched && gamma!=0f)size/.66f else size)
}

