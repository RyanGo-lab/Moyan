package studio.mojing.ink

import kotlin.math.*

// Learn only from accepted writing. The stored pen size and the device's
// calibrated pressure curve are immutable for a contact.
internal class AdaptiveInput {
    private val normals=mutableMapOf<String,Float>()
    private val contacts=mutableMapOf<String,Float>()
    private val pressures=FloatArray(96)
    private var count=0
    private var key=""
    private var finger=false
    private var width=0f
    private var enabled=false
    private var profile=Response()
    private var baseNormal=0f
    private var speedScale=1f
    private var touchScale=1f
    fun begin(device:String,isFinger:Boolean,major:Float,minor:Float,dpPerUnit:Float,base:Response,auto:Boolean){
        key=device;finger=isFinger;count=0;baseNormal=base.normal
        enabled=auto && !base.off && !base.constant && base.calibrated==0L
        profile=base
        if(!enabled)return
        width=if(major in 2f..34f && minor in 1f..34f)sqrt(major*minor) else 0f
        val contact=if(width==0f)contacts[key]?:9f else mix(contacts[key]?:width,width,.3f)
        // Large contacts get a little more damping, never a wider nominal nib.
        speedScale=(dpPerUnit*4f).coerceIn(.32f,2.8f)
        touchScale=(9f/contact).coerceIn(.74f,1.24f)
        if(finger)profile=base.copy(smooth=(base.smooth+(contact-9f).coerceIn(0f,12f)*.009f).coerceAtMost(.8f))
        else normals[key]?.let{profile=base.copy(normal=it.coerceIn(base.light+.001f,max(base.light+.001f,base.heavy-.001f)))}
    }
    fun map(dev:DevicePolicy,p:Float,speed:Float,end:Boolean,dt:Float,flex:Boolean):Float{
        if(enabled && !finger && !end && dev.hasAxis && p>0f && speed>.01f && count<pressures.size)
            pressures[count++]=((p-profile.minRaw)/max(.00001f,profile.maxRaw-profile.minRaw)).coerceIn(0f,1f)
        val travel=if(enabled && !dev.hasAxis)speed*speedScale*(if(finger)touchScale else 1f) else speed
        return dev.norm.map(p,travel,if(enabled)profile else dev.profile,end,!dev.hasAxis,dt,flex)
    }
    fun accept(){
        if(!enabled)return
        if(finger && width>0f)contacts[key]=mix(contacts[key]?:width,width,.25f)
        if(count<7 || finger)return
        pressures.sort(0,count)
        if(pressures[count-1]-pressures[0]<.015f)return
        val normal=baseNormal
        val first=key !in normals
        val median=pressures[count/2]
        if(!first && median !in normal*.52f..normal*1.55f)return
        val previous=normals[key]?:normal
        // A single heavy dot should not redefine the next downstroke.
        normals[key]=mix(previous,median,if(first).28f else .075f).coerceIn(normal*.82f,normal*1.20f)
    }
}

internal val handChoices=listOf(
    "自动识别" to "可用手指写。识别到手写笔后，本次只用笔写。",
    "只用笔写" to "手指不落墨，点擦后可擦，双指可移纸。",
    "笔写指擦" to "用笔写字，单指直接擦除。",
    "手指书写" to "用过笔也能用手指写，双指缩放。"
)
