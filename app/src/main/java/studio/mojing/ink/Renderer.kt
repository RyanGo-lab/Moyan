package studio.mojing.ink

import android.app.ActivityManager
import android.graphics.BitmapFactory
import android.opengl.GLES30.*
import android.opengl.GLUtils
import android.opengl.GLSurfaceView
import android.os.SystemClock
import java.nio.ByteBuffer
import java.util.concurrent.ConcurrentLinkedQueue
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import kotlin.math.*

data class Area(val x:Int,val y:Int,val w:Int,val h:Int) {
    fun contains(px:Float,py:Float)=px>=x && py>=y && px<x+w && py<y+h
}
data class Camera(val dx:Float=0f,val dy:Float=0f,val factor:Float=1f,val rotation:Float=0f){
    fun scale(p:Page,a:Area)=min(a.w.toFloat()/p.w,a.h.toFloat()/p.h)*factor
    fun map(x:Float,y:Float,p:Page,a:Area):Pair<Float,Float>{
        val vx=x-a.x-a.w*.5f-dx
        val vy=y-a.y-a.h*.5f-dy
        val z=scale(p,a)
        return (p.w*.5f+(vx*cos(rotation)+vy*sin(rotation))/z) to
               (p.h*.5f+(vy*cos(rotation)-vx*sin(rotation))/z)
    }
}
data class Layout(val sheet:Area,val left:Area?,val bowls:List<Area>)
class Program(private val assets:ArtAssets,vert:String,frag:String) {
    private fun shader(type:Int,file:String):Int {
        val s=glCreateShader(type)
        glShaderSource(s,assets.ctx.assets.open(file).bufferedReader().use{it.readText()})
        glCompileShader(s)
        val ok=IntArray(1);glGetShaderiv(s,GL_COMPILE_STATUS,ok,0)
        check(ok[0]==1){file+" "+glGetShaderInfoLog(s)}
        return s
    }
    private val id=glCreateProgram()
    private val uniforms=HashMap<String,Int>()
    init {
        val v=shader(GL_VERTEX_SHADER,vert)
        val f=shader(GL_FRAGMENT_SHADER,frag)
        glAttachShader(id,v);glAttachShader(id,f);glLinkProgram(id)
        glDeleteShader(v);glDeleteShader(f)
        val ok=IntArray(1);glGetProgramiv(id,GL_LINK_STATUS,ok,0)
        check(ok[0]==1){glGetProgramInfoLog(id)}
    }
    fun use()=glUseProgram(id)
    fun loc(s:String)=uniforms.getOrPut(s){glGetUniformLocation(id,s)}
    fun f(s:String,x:Float)=glUniform1f(loc(s),x)
    fun i(s:String,x:Int)=glUniform1i(loc(s),x)
    fun pair(s:String,x:Float,y:Float)=glUniform2f(loc(s),x,y)
    fun color(s:String,x:Int)=glUniform3f(loc(s),(x shr 16 and 255)/255f,(x shr 8 and 255)/255f,(x and 255)/255f)
    fun texture(s:String,unit:Int,id:Int){
        glActiveTexture(GL_TEXTURE0+unit);glBindTexture(GL_TEXTURE_2D,id);i(s,unit)
    }
}
class CanvasRenderer(private val assets:ArtAssets,val limit:Int) {
    private val line=Program(assets,"brush.vert","brush.frag")
    private val sheet=Program(assets,"quad.vert","sheet.frag")
    private val bowl=Program(assets,"quad.vert","bowl.frag")
    private val join=Program(assets,"quad.vert","join.frag")
    private val tex=IntArray(16)
    private val vesselKeys=arrayOfNulls<Clay>(2)
    private val fields=HashMap<Int,LiquidSimulation>()
    private val updates=HashMap<Int,Int>()
    private val fb=IntArray(2)
    private val vbo=IntArray(1)
    // Count each pixel only once per liquid stroke, including across MOVE
    // batches. A turn must not build up a dark triangle as its edges overlap.
    private val stencil=IntArray(1)
    private var stencilW=0
    private var stencilH=0
    private var stampId=0
    private var painted:Stroke?=null
    private fun beginCoverage(stroke:Stroke):Boolean{
        if(stencil[0]==0)glGenRenderbuffers(1,stencil,0)
        if(stencil[0]==0)return false
        if(stencilW!=width || stencilH!=height){
            glBindRenderbuffer(GL_RENDERBUFFER,stencil[0])
            glRenderbufferStorage(GL_RENDERBUFFER,GL_STENCIL_INDEX8,width,height)
            glBindRenderbuffer(GL_RENDERBUFFER,0)
            stampId=0;painted=null;stencilW=width;stencilH=height
        }
        glFramebufferRenderbuffer(GL_FRAMEBUFFER,GL_STENCIL_ATTACHMENT,GL_RENDERBUFFER,stencil[0])
        if(stampId==0 && glCheckFramebufferStatus(GL_FRAMEBUFFER)!=GL_FRAMEBUFFER_COMPLETE){
            glFramebufferRenderbuffer(GL_FRAMEBUFFER,GL_STENCIL_ATTACHMENT,GL_RENDERBUFFER,0)
            return false
        }
        glEnable(GL_STENCIL_TEST)
        glStencilMask(255)
        if(painted!==stroke){
            if(stampId==0 || stampId==127){
                glClearStencil(0);glClear(GL_STENCIL_BUFFER_BIT);stampId=0
            }
            stampId++;painted=stroke
        }
        glStencilFunc(GL_NOTEQUAL,stampId,127)
        glStencilOp(GL_KEEP,GL_KEEP,GL_REPLACE)
        return true
    }
    private val mesh=Mesh()
    private var width=0
    private var height=0
    private var p=Page()
    private var brush:BristleSimulator?=null
    private var eraser=EraserMesh()
    private val rendered=ArrayList<Stroke>()
    private var detail=1f
    private var originX=0f
    private var originY=0f
    // Cache an overview for the area outside the focused tile while pinching.
    // GL blits stay on the GPU. No bitmap readback, pressure resampling or replay on MOVE.
    private var overview=false
    private fun releaseImage(unit:Int){
        glBindTexture(GL_TEXTURE_2D,tex[unit])
        glTexImage2D(GL_TEXTURE_2D,0,GL_RGBA8,1,1,0,GL_RGBA,GL_UNSIGNED_BYTE,null)
    }
    fun invalidateOverview(){
        if(overview){releaseImage(12);releaseImage(13)}
        overview=false
    }
    private fun captureOverview(full:Boolean){
        if(width==0 || height==0)return
        val ratio=min(1f,1280f/max(width,height))
        val w=max(1,(width*ratio).roundToInt())
        val h=max(1,(height*ratio).roundToInt())
        for(i in 0..if(p.layers.enabled)1 else 0){
            val texId=tex[12+i]
            if(full){
                glBindTexture(GL_TEXTURE_2D,texId)
                glTexImage2D(GL_TEXTURE_2D,0,GL_RGBA8,w,h,0,GL_RGBA,GL_UNSIGNED_BYTE,null)
            }
            attach(i*8)
            glBindFramebuffer(GL_DRAW_FRAMEBUFFER,fb[1])
            glFramebufferTexture2D(GL_DRAW_FRAMEBUFFER,GL_COLOR_ATTACHMENT0,GL_TEXTURE_2D,texId,0)
            glBlitFramebuffer(0,0,width,height,(originX*w).roundToInt(),(originY*h).roundToInt(),
                ((originX+1/detail)*w).roundToInt(),((originY+1/detail)*h).roundToInt(),GL_COLOR_BUFFER_BIT,GL_LINEAR)
        }
        glBindFramebuffer(GL_FRAMEBUFFER,0)
        overview=true
    }
    fun beginMotion(area:Area,w:Work){
        if(detail<=1f)return
        if(overview)captureOverview(false) else refocus(Camera(),area,w)
    }
    // Retile the same FBO at the end of a zoom. Keep enough margin for a rotated sheet.
    fun refocus(cam:Camera,area:Area,w:Work){
        val scale=cam.scale(w.page,area)
        val co=abs(cos(cam.rotation));val si=abs(sin(cam.rotation))
        val factor=min(w.page.w*scale/(area.w*co+area.h*si),w.page.h*scale/(area.h*co+area.w*si))
            .times(.94f).coerceIn(1f,20f)
        val center=cam.map(area.x+area.w*.5f,area.y+area.h*.5f,w.page,area)
        val x=(center.first/w.page.w-.5f/factor).coerceIn(0f,1f-1f/factor)
        val y=(center.second/w.page.h-.5f/factor).coerceIn(0f,1f-1f/factor)
        if(detail==factor && x==originX && y==originY)return
        if(detail==1f && factor>1f && w.page==p)captureOverview(true)
        if(factor==1f)invalidateOverview()
        detail=factor;originX=x;originY=y
        paper(w.page,true);rebuild(w.lines)
    }
    private var clean=false
    fun setClean(enabled:Boolean){
        if(enabled==clean)return
        clean=enabled
        if(width>0)uploadGuide()
    }
    private fun uploadGuide(){
        val page=if(clean)p.clean() else p
        // A blank sheet needs a transparent texel, not a full-size ARGB guide.
        val empty=page.grid==0 && page.text.isEmpty() && (!page.imageVisible || page.image.isBlank()) &&
            page.signature.isEmpty() && page.seal.isEmpty() && page.effect and SIGN_NEW==0
        val b=if(empty)android.graphics.Bitmap.createBitmap(1,1,android.graphics.Bitmap.Config.ARGB_8888)
            else assets.guide(page,width,height)
        glBindTexture(GL_TEXTURE_2D,tex[5])
        GLUtils.texImage2D(GL_TEXTURE_2D,0,b,0);b.recycle()
    }
    private val tiles=FloatArray(16*16)
    fun activeTiles():Int{
        val t=now()
        return tiles.count{it>t}
    }
    var wetUntil=0f
    private val epoch=SystemClock.elapsedRealtime()
    fun now()=(SystemClock.elapsedRealtime()-epoch)*.001f+12f
    init {
        glGenTextures(tex.size,tex,0);glGenFramebuffers(2,fb,0);glGenBuffers(1,vbo,0)
        for(i in tex.indices) {
            glBindTexture(GL_TEXTURE_2D,tex[i])
            glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_MIN_FILTER,GL_LINEAR)
            glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_MAG_FILTER,GL_LINEAR)
            val wrap=if(i==2||i==4)GL_REPEAT else GL_CLAMP_TO_EDGE
            glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_WRAP_S,wrap)
            glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_WRAP_T,wrap)
            if(i in 2..4) {
                if(i==3)continue
                val name=if(i==2)"pulp" else "leaf"
                val b=assets.ctx.assets.open("$name.png").use{BitmapFactory.decodeStream(it)}
                GLUtils.texImage2D(GL_TEXTURE_2D,0,b,0);b.recycle()
            }
        }
    }
    private fun attach(i:Int) {
        glBindFramebuffer(GL_FRAMEBUFFER,fb[0])
        glFramebufferTexture2D(GL_FRAMEBUFFER,GL_COLOR_ATTACHMENT0,GL_TEXTURE_2D,tex[i],0)
        glViewport(0,0,width,height)
    }
    private var paperAt=0L
    private var oldPaper=0
    fun turning()=paperAt!=0L && System.nanoTime()-paperAt<265000000L
    fun paper(page:Page,rebuild:Boolean) {
        if(rebuild)paperAt=0L
        if(!rebuild && width>0 && page.paper!=p.paper){oldPaper=p.paper;paperAt=System.nanoTime()}
        val guide=page.copy(layers=p.layers,paper=p.paper)!=p || width==0
        val newLayer=page.layers.enabled && !p.layers.enabled
        if(page.layers.enabled!=p.layers.enabled || p.w!=page.w || p.h!=page.h)invalidateOverview()
        if(p.layers.enabled && !page.layers.enabled){releaseImage(8);releaseImage(9)}
        p=page
        val ratio=limit.toFloat()/max(p.w,p.h)
        val w=(p.w*ratio).roundToInt()
        val h=(p.h*ratio).roundToInt()
        val resized=width!=w || height!=h
        width=w;height=h
        for(i in intArrayOf(0,1,8,9)) {
            if(if(i<2)resized else p.layers.enabled && (newLayer || resized)){ 
                glBindTexture(GL_TEXTURE_2D,tex[i])
                glTexImage2D(GL_TEXTURE_2D,0,GL_RGBA8,w,h,0,GL_RGBA,GL_UNSIGNED_BYTE,null)
            }
        }
        if(rebuild || newLayer) {
            if(rebuild){rendered.clear();brush=null;painted=null;wetUntil=0f;tiles.fill(0f)}
            glClearColor(0f,0f,0f,0f)
            for(i in intArrayOf(0,1,8,9)){
                if(if(i<2)!rebuild else !p.layers.enabled)continue
                attach(i);check(glCheckFramebufferStatus(GL_FRAMEBUFFER)==GL_FRAMEBUFFER_COMPLETE);glClear(GL_COLOR_BUFFER_BIT)}
        }
        if(guide)uploadGuide()
    }
    private val saved=ArrayDeque<Int>()
    fun rebuild(lines:List<Stroke>){
        val timeline=lines.visibleInk()
        val plan=if(timeline.any{it.layer==REMOVE_STROKE})timeline.resolveCuts() else timeline
        for(s in plan)draw(s,s.path,false)
        if(plan!==timeline){rendered.clear();rendered.addAll(timeline)}
    }
    // Stamp each later erasure into the stencil before this stroke becomes
    // visible. Never replay a rubber pass onto the already presented artwork.
    fun present(mark:Presentation.Mark,points:List<Sample>,time:Float=now()){
        val stroke=mark.stroke
        if(mark.cuts.isNotEmpty() && brush?.stroke!==stroke){
            val n=rendered.size
            glColorMask(false,false,false,false)
            try{
                for(cut in mark.cuts)draw(cut,cut.path,false,time,maskFor=stroke)
            }finally{
                glColorMask(true,true,true,true)
                rendered.subList(n,rendered.size).clear()
                brush=null
            }
        }
        draw(stroke,points,true,time,clipped=mark.cuts.isNotEmpty(),weight=mark.weight)
    }
    fun draw(s:Stroke,samples:List<Sample>,fresh:Boolean,stamp:Float=now(),both:Boolean=false,
             maskFor:Stroke?=null,clipped:Boolean=false,weight:Float=1f) {
        if(s.layer<0){
            if(s.layer==SAVE_LAYER || s.layer==RESTORE_LAYER){
                val at=8*s.tone
                brush=null
                if(s.layer==SAVE_LAYER){
                    val freshId=IntArray(1)
                    glGenTextures(1,freshId,0)
                    saved.addLast(tex[at]);tex[at]=freshId[0]
                    glBindTexture(GL_TEXTURE_2D,tex[at])
                    glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_MIN_FILTER,GL_LINEAR)
                    glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_MAG_FILTER,GL_LINEAR)
                    glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_WRAP_S,GL_CLAMP_TO_EDGE)
                    glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_WRAP_T,GL_CLAMP_TO_EDGE)
                    glTexImage2D(GL_TEXTURE_2D,0,GL_RGBA8,width,height,0,GL_RGBA,GL_UNSIGNED_BYTE,null)
                    paper(p,true)
                }else{
                    glDeleteTextures(1,tex,at)
                    tex[at]=saved.removeLast()
                    attach(at+1);glClearColor(0f,0f,0f,0f);glClear(GL_COLOR_BUFFER_BIT)
                }
                return
            }
            if(s.layer==MERGE || s.layer==COPY_LAYER){
                if(!p.layers.enabled)return
                brush=null
                if(s.layer==COPY_LAYER){
                    val from=s.tone*8
                    for(j in 0..1){
                        attach(from+j)
                        glBindTexture(GL_TEXTURE_2D,tex[8-from+j])
                        glCopyTexSubImage2D(GL_TEXTURE_2D,0,0,0,0,0,width,height)
                    }
                }else{
                    glBindTexture(GL_TEXTURE_2D,tex[10])
                    glTexImage2D(GL_TEXTURE_2D,0,GL_RGBA8,width,height,0,GL_RGBA,GL_UNSIGNED_BYTE,null)
                    attach(10);join.use()
                    join.texture("lowerInk",0,tex[0]);join.texture("upperInk",1,tex[8])
                    join.pair("weights",s.ink,s.water);join.i("flipped",s.tone)
                    glDisable(GL_BLEND);glDrawArrays(GL_TRIANGLES,0,3)
                    val swap=tex[0];tex[0]=tex[10];tex[10]=swap
                    glClearColor(0f,0f,0f,0f)
                    for(i in intArrayOf(1,8,9)){attach(i);glClear(GL_COLOR_BUFFER_BIT)}
                    glBindTexture(GL_TEXTURE_2D,tex[10])
                    glTexImage2D(GL_TEXTURE_2D,0,GL_RGBA8,1,1,0,GL_RGBA,GL_UNSIGNED_BYTE,null)
                }
                rendered.add(s)
                return
            }
            val keep=(rendered+s).visibleInk()
            if(s.layer==CLEAR_LAYER){
                glClearColor(0f,0f,0f,0f)
                for(i in 0..(if(p.layers.enabled)1 else 0))if(s.tone and (1 shl i)!=0){
                    val k=i*8
                    attach(k);glClear(GL_COLOR_BUFFER_BIT)
                    attach(k+1);glClear(GL_COLOR_BUFFER_BIT)
                }
                brush=null;rendered.clear();rendered.addAll(keep)
            }else{
                paper(p,true)
                rebuild(keep)
            }
            return
        }
        if(brush?.stroke!==s){
            brush=BristleSimulator(s,p.w.toFloat()/width/detail);eraser=EraserMesh()
            rendered.add(s)
        }
        val sim=brush!!
        fun flush(){
            val data=mesh.buffer
            val count=data.position()/5
            if(count==0)return
            if(weight!=1f)for(i in 0 until count)data.put(5*i+3,data[5*i+3]*weight)
            data.flip()
            line.use()
            line.i("finishKind",if(s.erase)0 else if(s.cfg.finish==0 && (s.tone==palette[5] || s.tone==0xffebbe46.toInt())) 12 else s.cfg.finish)
            line.i("singleCoat",if(!s.erase && s.cfg.engine>=CHARGED && !s.infinite)1 else 0)
            if(s.cfg.finish>=6)line.f("nibWidth",s.cfg.size)
            line.i("modern",if(!s.erase && s.cfg.engine==FLEX && s.cfg.flowRevision>=2)3 else if(s.cfg.engine>=CHARGED && !s.infinite)2 else if(s.cfg.engine>0)1 else 0)
            line.pair("origin",originX,originY);line.f("detail",detail-1f)
            line.pair("doc",p.w.toFloat(),p.h.toFloat())
            line.texture("pulp",0,tex[2])
            line.f("rinse",if(s.erase)0f else s.cfg.rinse)
            val diluted=if(s.cfg.rinse>0f)0f else if(s.cfg.engine>=CHARGED && !s.infinite)s.cfg.wash*.25f else if(s.cfg.pen<4)(s.water-.53f).coerceAtLeast(0f)*.61f else 0f
            line.color("tone",if(diluted>0)pigment(s.tone,0xffd1cabc.toInt(),diluted) else s.tone)
            val time=if(fresh)(stamp*2).toInt().coerceIn(1,65535) else 0
            val wet=if(s.cfg.pen<4 && !s.erase && fresh)stock[s.paper].dry*(.63f+sim.water*.64f) else 0f
            if(wet>0f)wetUntil=max(wetUntil,stamp+wet)
            glUniform4f(line.loc("meta"),(time/256)/255f,(time%256)/255f,wet/10f,if(wet>0).58f+.4f*sim.water else 0f)
            glBindBuffer(GL_ARRAY_BUFFER,vbo[0])
            glBufferData(GL_ARRAY_BUFFER,count*20,data,GL_STREAM_DRAW)
            glEnableVertexAttribArray(0);glEnableVertexAttribArray(1)
            glVertexAttribPointer(0,2,GL_FLOAT,false,20,0)
            glVertexAttribPointer(1,3,GL_FLOAT,false,20,8)
            for(index in 0..(if(both && p.layers.enabled)1 else 0)){
            val layer=if((s.layer==1 || index==1) && p.layers.enabled)8 else 0
            attach(layer);line.i("pass",0)
            glEnable(GL_BLEND)
            glBlendFunc(if(s.erase)GL_ZERO else GL_ONE,GL_ONE_MINUS_SRC_ALPHA)
            val once=s.cfg.engine>=CHARGED && !s.infinite
            val masked=(maskFor!=null || clipped || once) && beginCoverage(maskFor?:s)
            // High bit distinguishes the correction mask from wet coverage.
            if(masked && maskFor!=null)glStencilFunc(GL_ALWAYS,128+stampId,255)
            if(masked && clipped && !once)glStencilOp(GL_KEEP,GL_KEEP,GL_KEEP)
            glDrawArrays(GL_TRIANGLES,0,count)
            glDisable(GL_BLEND)
            if(maskFor==null){
                attach(layer+1);line.i("pass",1)
                if(masked){
                    glStencilOp(GL_KEEP,GL_KEEP,GL_KEEP)
                    glStencilFunc(GL_NOTEQUAL,128+stampId,255)
                }
                glDrawArrays(GL_TRIANGLES,0,count)
            }
            if(masked){
                glDisable(GL_STENCIL_TEST)
                glFramebufferRenderbuffer(GL_FRAMEBUFFER,GL_STENCIL_ATTACHMENT,GL_RENDERBUFFER,0)
            }
            }
            glDisableVertexAttribArray(0);glDisableVertexAttribArray(1)
            glBindBuffer(GL_ARRAY_BUFFER,0)
            mesh.clear()
        }
        for(sample in samples){
            if(s.erase)eraser.feed(sample,s.cfg.size*.5f,mesh) else sim.feed(sample,mesh)
            if(fresh && s.cfg.pen<4 && !s.erase){
                val radius=s.cfg.size*if(s.cfg.engine==FLEX)1.65f else 1f
                val x1=max(0,((sample.x-radius)*16/p.w).toInt())
                val x2=min(15,((sample.x+radius)*16/p.w).toInt())
                val y1=max(0,((sample.y-radius)*16/p.h).toInt())
                val y2=min(15,((sample.y+radius)*16/p.h).toInt())
                val expire=stamp+stock[s.paper].dry*(.63f+sim.water*.64f)
                for(y in y1..y2)for(x in x1..x2)tiles[y*16+x]=max(tiles[y*16+x],expire)
            }
            if(mesh.buffer.position()>120000)flush()
        }
        flush()
    }
    fun begin(){glBindFramebuffer(GL_FRAMEBUFFER,0);glClearColor(.071f,.071f,.082f,1f);glClear(GL_COLOR_BUFFER_BIT)}
    fun display(a:Area,screenH:Int,cam:Camera,mode:Int=0,sec:Float=now(),guideAlpha:Float=1f) {
        if(width==0 || a.w<1 || a.h<1)return
        glViewport(a.x,screenH-a.y-a.h,a.w,a.h)
        sheet.use()
        sheet.texture("ink",0,tex[0]);sheet.texture("wet",1,tex[1]);sheet.texture("pulp",2,tex[2])
        sheet.texture("leaf",4,tex[4]);sheet.texture("guide",5,tex[5])
        val layers=p.layers
        sheet.texture("upperInk",6,tex[if(layers.enabled)8 else 0])
        sheet.texture("upperWet",7,tex[if(layers.enabled)9 else 1])
        sheet.pair("opacity",layers.alpha(0),if(layers.enabled)layers.alpha(1) else 0f)
        sheet.texture("overviewInk",8,tex[if(overview)12 else 0]);sheet.texture("overviewUpper",9,tex[if(overview && layers.enabled)13 else 0])
        sheet.i("overviewReady",if(overview && detail>1f)1 else 0)
        sheet.i("reverseStack",if(layers.flipped)1 else 0)
        sheet.f("turnPage",if(turning())((System.nanoTime()-paperAt)/265000000f).coerceIn(.001f,1f) else 1f)
        sheet.i("oldKind",oldPaper);sheet.f("oldGrain",stock[oldPaper].grain)
        sheet.i("fan",if(p.effect and 16!=0)1 else 0);sheet.i("kind",p.paper);sheet.i("mode",mode)
        sheet.pair("origin",originX,originY);sheet.f("detail",detail-1f)
        sheet.pair("doc",p.w.toFloat(),p.h.toFloat())
        sheet.pair("pan",cam.dx,cam.dy)
        sheet.pair("viewSize",a.w.toFloat(),a.h.toFloat())
        sheet.f("fadeOut",1f-guideAlpha)
        sheet.f("zoom",cam.scale(p,a));sheet.f("angle",cam.rotation)
        sheet.f("clockSec",sec);sheet.f("grain",stock[p.paper].grain)
        glDrawArrays(GL_TRIANGLES,0,3)
    }
    internal fun porcelain(sim:LiquidSimulation,a:Area,screenH:Int,tone:Int,level:Float,second:Int?=null,skin:VesselSkin?=null) {
        glViewport(a.x,screenH-a.y-a.h,a.w,a.h)
        bowl.use()
        bowl.i("vessel",if(skin==null)0 else skin.clay.stock+2)
        if(skin!=null){
            val at=if(sim.wash)1 else 0
            bowl.texture("ceramic",2,tex[14+at])
            if(vesselKeys[at]!=skin.clay){
                GLUtils.texImage2D(GL_TEXTURE_2D,0,skin.image,0)
                glGenerateMipmap(GL_TEXTURE_2D)
                glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_MIN_FILTER,GL_LINEAR_MIPMAP_LINEAR)
                vesselKeys[at]=skin.clay
            }
        }else bowl.i("ceramic",0)
        bowl.texture("field",0,tex[if(sim.wash)7 else 6])
        val key=if(sim.wash)7 else 6
        bowl.texture("dyeColor",1,tex[if(sim.wash)11 else 6])
        glActiveTexture(GL_TEXTURE0)
        if(fields[key]!==sim || updates[key]!=sim.revision){
            sim.pixels.rewind()
            if(fields[key]?.n!=sim.n)glTexImage2D(GL_TEXTURE_2D,0,GL_RGBA8,sim.n,sim.n,0,GL_RGBA,GL_UNSIGNED_BYTE,sim.pixels)
            else glTexSubImage2D(GL_TEXTURE_2D,0,0,0,sim.n,sim.n,GL_RGBA,GL_UNSIGNED_BYTE,sim.pixels)
            if(sim.wash){
                glActiveTexture(GL_TEXTURE1)
                sim.colorPixels.rewind()
                if(fields[key]?.n!=sim.n)glTexImage2D(GL_TEXTURE_2D,0,GL_RGBA8,sim.n,sim.n,0,GL_RGBA,GL_UNSIGNED_BYTE,sim.colorPixels)
                else glTexSubImage2D(GL_TEXTURE_2D,0,0,0,sim.n,sim.n,GL_RGBA,GL_UNSIGNED_BYTE,sim.colorPixels)
            }
            fields[key]=sim;updates[key]=sim.revision
        }
        bowl.color("accent",second?:tone);bowl.f("splitLoad",if(second==null)0f else 1f)
        bowl.color("pigment",tone);bowl.f("wash",if(sim.wash)1f else 0f);bowl.f("level",level)
        glEnable(GL_BLEND);glBlendFunc(GL_ONE,GL_ONE_MINUS_SRC_ALPHA)
        glDrawArrays(GL_TRIANGLES,0,3);glDisable(GL_BLEND)
    }
    fun stats()=brush?.let{"速度 %.2f  目标 %.2f  实宽 %.2f\n铺毫 %.2f  偏锋 %.2f  方向 %.2f  中心偏移 0".format(it.speed,it.goal,it.diameter,it.spread,it.skew,it.angle)}?:"未落笔"
}

internal fun deskResolution(shortSide:Int,longSide:Int,lowRam:Boolean,memoryClass:Int):Int=when{
    lowRam || memoryClass<=192 -> 1792
    shortSide>=2000 || (shortSide>=1600 && longSide>=2500) -> 2560
    shortSide>=1400 -> 2304
    else -> 2048
}
class Stage(val assets:ArtAssets,private val settle:(Long)->Unit,val tick:()->Unit):GLSurfaceView.Renderer {
    private lateinit var gpu:CanvasRenderer
    @Volatile var clean=false
    @Volatile var guideFade=1f
    private var height=1
    private val jobs=ConcurrentLinkedQueue<(CanvasRenderer)->Unit>()
    @Volatile internal var wares:List<VesselSkin> = emptyList()
    @Volatile var inContact=false
    val tubs=listOf(LiquidSimulation(false),LiquidSimulation(true))
    @Volatile var work=Work(0,Page(),emptyList())
    @Volatile var layout:Layout?=null
    @Volatile var cam=Camera()
    @Volatile var other=Camera()
    @Volatile var color=palette[0]
    @Volatile var second:Int?=null
    @Volatile var dirty=palette[0]
    @Volatile var level=1f
    @Volatile var fps=0f
    @Volatile var cost=0f
    @Volatile var info=""
    @Volatile var backend=""
    private var since=0L
    private var frames=0
    private var stepAt=0L
    fun post(job:(CanvasRenderer)->Unit){jobs.add(job);tick()}
    fun beginMotion(){
        val area=layout?.sheet?:return
        val w=work
        post{it.beginMotion(area,w)}
    }
    fun refocus(camera:Camera=cam){
        val area=layout?.sheet?:return
        val w=work
        post{it.refocus(camera,area,w)}
    }
    fun refresh(w:Work,rebuild:Boolean=true) {
        work=w
        post {g->
            if(rebuild)g.invalidateOverview()
            if(rebuild || work.page==w.page)g.paper(w.page,rebuild)
            if(rebuild)g.rebuild(w.lines)
        }
    }
    override fun onSurfaceCreated(gl:GL10?,config:EGLConfig?) {
        backend=glGetString(GL_RENDERER)+" · "+glGetString(GL_VERSION)
        val w=work
        val device=assets.ctx.getSystemService(ActivityManager::class.java)
        val maxTexture=IntArray(1)
        glGetIntegerv(GL_MAX_TEXTURE_SIZE,maxTexture,0)
        val panel=assets.ctx.resources.displayMetrics
        val quality=deskResolution(min(panel.widthPixels,panel.heightPixels),max(panel.widthPixels,panel.heightPixels),
            device.isLowRamDevice,device.memoryClass)
        gpu=CanvasRenderer(assets,min(quality,maxTexture[0]))
        gpu.setClean(clean);gpu.paper(w.page,true)
        gpu.rebuild(w.lines)
        layout?.let{gpu.refocus(cam,it.sheet,w)}
    }
    override fun onSurfaceChanged(gl:GL10?,w:Int,h:Int){height=h}
    override fun onDrawFrame(gl:GL10?) {
        val start=System.nanoTime()
        while(true){val task=jobs.poll()?:break;task(gpu)}
        val l=layout?:return
        gpu.setClean(clean)
        gpu.begin()
        gpu.display(l.sheet,height,cam,if(l.left==null || clean)0 else 2,guideAlpha=guideFade)
        l.left?.let{gpu.display(it,height,other,1,guideAlpha=guideFade)}
        val cadence=if(inContact)33333333L else 16666666L
        val n=((start-stepAt)/cadence).coerceIn(0,if(inContact)1 else 3).toInt()
        if(n>0)stepAt=if(start-stepAt>60000000L)start else stepAt+n*cadence
        val pair=wares
        l.bowls.forEachIndexed{i,b->
            repeat(n){tubs[i].step()}
            gpu.porcelain(tubs[i],b,height,if(i==0)color else dirty,if(i==0)level else 1f,if(i==0)second else null,pair.getOrNull(i))
        }
        val wet=gpu.wetUntil>gpu.now()
        // Pointer samples and navigation request their own immediate frames.
        // Only autonomous water and drying tails use the low frequency timer.
        when{
            gpu.turning()->tick()
            l.bowls.isNotEmpty() && tubs.any{it.remaining>0}->settle(16L)
            wet->settle(40L)
        }
        frames++
        if(start-since>500000000L){
            fps=frames*1e9f/(start-since)
            since=start;frames=0
            info=gpu.stats()+"  湿区估计 "+gpu.activeTiles()+"/256"
        }
        cost=(System.nanoTime()-start)*1e-6f
    }
}
