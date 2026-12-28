package studio.mojing.ink

import android.content.ContentValues
import android.graphics.Bitmap
import android.media.*
import android.opengl.*
import android.opengl.EGL14.*
import android.provider.MediaStore
import android.view.Surface
import java.io.File
import java.nio.ByteBuffer
import java.util.concurrent.Executors
import kotlin.math.*

object ReplayEngine {
    // Existing v1 samples carry uptime in milliseconds. Keep pauses up to 30 s.
    private fun gap(a:Stroke,b:Stroke?):Long{
        if(b==null || a.layer<0 || b.layer<0)return 180L
        val dt=(b.path.firstOrNull()?.ms?:0L)-(a.path.lastOrNull()?.ms?:0L)
        return if(dt<0)180 else dt.coerceAtMost(30000)
    }
    fun duration(lines:List<Stroke>):Long {
        var ms=0L
        for((i,s) in lines.withIndex())if(s.path.isNotEmpty())ms+=max(1L,s.path.last().ms-s.path.first().ms)+gap(s,lines.getOrNull(i+1))
        return max(ms,1)
    }
    fun range(lines:List<Stroke>,from:Long,to:Long,draw:(Stroke,List<Sample>)->Unit) {
        var start=0L
        for((idx,s) in lines.withIndex()) {
            if(start>to)break
            if(s.path.isEmpty())continue
            val first=s.path.first().ms
            val end=start+max(1L,s.path.last().ms-first)
            if(end>from){
                fun upper(ms:Long):Int {
                    var a=0
                    var b=s.path.size
                    while(a<b){
                        val m=(a+b) ushr 1
                        if(s.path[m].ms-first+start<=ms)a=m+1 else b=m
                    }
                    return a
                }
                val a=upper(from)
                val b=upper(to)
                if(a<b)draw(s,s.path.subList(a,b))
            }
            start=end+gap(s,lines.getOrNull(idx+1))
        }
    }
}

internal class Offscreen(w:Int,h:Int,target:Surface?):AutoCloseable {
    private val display=eglGetDisplay(EGL_DEFAULT_DISPLAY)
    private val context:EGLContext
    private val surface:EGLSurface
    init {
        check(eglInitialize(display,null,0,null,0))
        val configs=arrayOfNulls<EGLConfig>(1)
        val attrs=mutableListOf(EGL_RENDERABLE_TYPE,64,EGL_SURFACE_TYPE,if(target==null) EGL_PBUFFER_BIT else EGL_WINDOW_BIT,
            EGL_RED_SIZE,8,EGL_GREEN_SIZE,8,EGL_BLUE_SIZE,8,EGL_ALPHA_SIZE,8)
        if(target!=null)attrs.addAll(listOf(0x3142,1))
        attrs.add(EGL_NONE)
        check(eglChooseConfig(display,attrs.toIntArray(),0,configs,0,1,IntArray(1),0))
        val cfg=checkNotNull(configs[0])
        context=eglCreateContext(display,cfg,EGL_NO_CONTEXT,intArrayOf(EGL_CONTEXT_CLIENT_VERSION,3,EGL_NONE),0)
        surface=if(target==null)eglCreatePbufferSurface(display,cfg,intArrayOf(EGL_WIDTH,w,EGL_HEIGHT,h,EGL_NONE),0)
            else eglCreateWindowSurface(display,cfg,target,intArrayOf(EGL_NONE),0)
        check(eglMakeCurrent(display,surface,surface,context))
    }
    fun present(ns:Long){
        EGLExt.eglPresentationTimeANDROID(display,surface,ns)
        check(eglSwapBuffers(display,surface))
    }
    override fun close(){
        eglMakeCurrent(display,EGL_NO_SURFACE,EGL_NO_SURFACE,EGL_NO_CONTEXT)
        eglDestroySurface(display,surface);eglDestroyContext(display,context);eglReleaseThread();eglTerminate(display)
    }
}
// Release the offscreen framebuffer before allocating an optional presentation mat.
internal fun renderPixels(d:Studio,work:Work,side:Int,mode:Int,fillSheet:Boolean=false,requireContent:Boolean=false,cancel:()->Boolean):Bitmap{
    val p=work.page
    val scale=side.toFloat()/max(p.w,p.h)
    val w=(p.w*scale/2).roundToInt()*2
    val h=(p.h*scale/2).roundToInt()*2
    return Offscreen(w,h,null).use{
        val g=CanvasRenderer(d.art,side)
        g.paper(p,true)
        g.rebuild(work.lines)
        val area=Area(0,0,w,h)
        val cover=if(fillSheet)max(w.toFloat()/p.w,h.toFloat()/p.h)/Camera().scale(p,area) else 1f
        g.begin();g.display(area,h,Camera(factor=cover),if(mode==2)0 else mode)
        val band=64
        val buf=ByteBuffer.allocateDirect(w*band*4)
        val b=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888)
        val row=ByteArray(w*4)
        val col=IntArray(w)
        var visible=false
        for(i in 0 until h) {
            if(i%band==0){
                check(!cancel())
                buf.clear()
                GLES30.glReadPixels(0,i,w,min(band,h-i),GLES30.GL_RGBA,GLES30.GL_UNSIGNED_BYTE,buf)
                check(GLES30.glGetError()==GLES30.GL_NO_ERROR){"图形内存不足"}
            }
            buf.position(i%band*row.size);buf.get(row)
            for(x in 0 until w) {
                val j=4*x
                val a=row[j+3].toInt() and 255
                if(a!=0)visible=true
                fun component(k:Int)=min(255,(row[j+k].toInt() and 255)*255/max(1,a))
                col[x]=(a shl 24) or (component(0) shl 16) or (component(1) shl 8) or component(2)
            }
            b.setPixels(col,0,w,0,h-1-i,w,1)
        }
        check(visible || mode==3 && !requireContent){"未能读取纸面"}
        b
    }
}

class ExportEngine(val d:Studio) {
    private val worker=Executors.newSingleThreadExecutor()
    @Volatile var cancel=false
    fun save(mode:Int,video:Boolean=false,side:Int=3840,fps:Int=30,guide:Boolean=true,layer:Int=-1,mount:MountStyle?=null,albumWork:Work?=null,send:SendTo?=null) {
        if(d.task!="")return
        if(albumWork==null)d.writeNow()
        d.task=if(send==null)"正在研墨" else "正在装裱";cancel=false
        val work=when{
            mount!=null->mount.source(albumWork?:d.work)
            mode==3 && layer in 0..1->d.work.copy(page=d.page.copy(layers=d.page.layers.copy(hidden=1 shl (1-layer),first=1f,second=1f)))
            mode==1->d.work.copy(page=d.page.copy(seal="",signature=""),lines=emptyList())
            !guide || mode==2->d.work.copy(page=d.page.clean())
            else->d.work
        }
        val orderPage=d.page
        val playRate=d.rate.coerceIn(.5f,2f)
        worker.execute {
            val file=File(d.host.cacheDir,"ink-"+work.id+if(video)".mp4" else ".png")
            try{
                val p=work.page
                val scale=side.toFloat()/max(p.w,p.h)
                val w=if(video)side else (p.w*scale/2).roundToInt()*2
                val h=if(video)side*9/16 else (p.h*scale/2).roundToInt()*2
                if(video)movie(work,file,w,h,fps,playRate,orderPage) else {
                    val ink=renderPixels(d,work,side,if(mount!=null)3 else mode){cancel}
                    val result=if(mount==null)ink else {
                        try{
                            val sheet=mount.paper(d,work,side){cancel}?:Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888)
                            mount.paint(android.graphics.Canvas(sheet),d.art,ink,w.toFloat(),h.toFloat(),stockId=mount.stockId(work),prefilled=true)
                            sheet
                        }finally{ink.recycle()}
                    }
                    try{file.outputStream().use{stream->check(result.compress(Bitmap.CompressFormat.PNG,100,stream))}}
                    finally{result.recycle()}
                }
                check(!cancel)
                if(send!=null){
                    val folder=File(d.host.cacheDir,"shared-works").apply{mkdirs()}
                    val cutoff=System.currentTimeMillis()-86400000L
                    folder.listFiles().orEmpty().filter{it.isFile && it.lastModified()<cutoff}.forEach{it.delete()}
                    val share=File.createTempFile("Ink-",".png",folder)
                    try{file.copyTo(share,overwrite=true);check(!cancel)}
                    catch(t:Throwable){share.delete();throw t}
                    d.host.runOnUiThread{if(!cancel)d.sendImage(share,send)}
                    return@execute
                }
                val resolver=d.host.contentResolver
                val values=ContentValues().apply {
                    put(MediaStore.MediaColumns.DISPLAY_NAME,"墨砚_"+System.currentTimeMillis()+if(video)".mp4" else ".png")
                    put(MediaStore.MediaColumns.MIME_TYPE,if(video)"video/mp4" else "image/png")
                    put(MediaStore.MediaColumns.RELATIVE_PATH,if(video)"Movies/Ink" else "Pictures/Ink")
                    put(MediaStore.MediaColumns.IS_PENDING,1)
                }
                val uri=checkNotNull(resolver.insert(if(video)MediaStore.Video.Media.EXTERNAL_CONTENT_URI else MediaStore.Images.Media.EXTERNAL_CONTENT_URI,values))
                try{
                    checkNotNull(resolver.openOutputStream(uri)).use{out->file.inputStream().use{src->
                        val buffer=ByteArray(65536)
                        while(true){
                            check(!cancel)
                            val count=src.read(buffer)
                            if(count<0)break
                            out.write(buffer,0,count)
                        }
                    }}
                    values.clear();values.put(MediaStore.MediaColumns.IS_PENDING,0)
                    resolver.update(uri,values,null,null)
                }catch(e:Exception){resolver.delete(uri,null,null);throw e}
                d.message("已存入相册 · $w × $h")
            }catch(e:Throwable){
                d.message(if(cancel)"导出已取消" else "导出失败，可尝试较小尺寸 · "+(e.message?:e.javaClass.simpleName))
            }finally{file.delete();d.host.runOnUiThread{d.task=""}}
        }
    }
    private fun movie(w:Work,file:File,width:Int,height:Int,fps:Int,rate:Float,orderPage:Page) {
        val plan=Presentation(w.copy(page=orderPage),d.shelf.readingBoxes(orderPage))
        check(plan.steps.isNotEmpty()){"没有可回放的笔迹"}
        val selected=videoEncoder(width,fps)
        if(selected==null){
            val choices=listOf(3840,1920,1280).filter{videoEncoder(it,30)!=null}.joinToString{ "${it*9/16}p" }
            error(if(choices.isEmpty())"设备未提供可用的 AVC 编码器" else "当前组合不支持，可选 $choices · 30 fps")
        }
        val format=MediaFormat.createVideoFormat("video/avc",width,height).apply {
            setInteger(MediaFormat.KEY_COLOR_FORMAT,MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface)
            setInteger(MediaFormat.KEY_BIT_RATE,if(width+height>4000)32000000 else 10000000)
            setInteger(MediaFormat.KEY_FRAME_RATE,fps)
            setInteger(MediaFormat.KEY_I_FRAME_INTERVAL,1)
        }
        val codec=MediaCodec.createByCodecName(selected)
        val mux=try{MediaMuxer(file.absolutePath,MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)}catch(t:Throwable){codec.release();throw t}
        var track=-1
        var surface:Surface?=null
        val info=MediaCodec.BufferInfo()
        val portrait=w.page.h>w.page.w
        val frame=Area(0,0,width,height)
        val camera=if(portrait){
            mux.setOrientationHint(90)
            val z=min(width.toFloat()/w.page.h,height.toFloat()/w.page.w)
            Camera(factor=z/Camera().scale(w.page,frame),rotation=(-PI/2).toFloat())
        }else Camera()
        fun drain(eos:Boolean) {
            var idle=0
            while(!cancel){
                val i=codec.dequeueOutputBuffer(info,if(eos)10000 else 0)
                if(i==MediaCodec.INFO_TRY_AGAIN_LATER){
                    if(!eos)return
                    check(++idle<500)
                }else if(i==MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    track=mux.addTrack(codec.outputFormat);mux.start()
                }else if(i>=0){
                    val b=checkNotNull(codec.getOutputBuffer(i))
                    if(info.size>0 && info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG==0)mux.writeSampleData(track,b,info)
                    codec.releaseOutputBuffer(i,false)
                    if(info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM!=0)return
                }
            }
        }
        try{
            codec.configure(format,null,null,MediaCodec.CONFIGURE_FLAG_ENCODE)
            surface=codec.createInputSurface()
            codec.start()
            Offscreen(width,height,surface).use{egl->
                val g=CanvasRenderer(d.art,max(width,height))
                g.paper(w.page,true)
                val total=((plan.duration/rate+1500)*fps/1000).toLong()
                var prev=-1L
                for(i in 0..total){
                    check(!cancel);drain(false)
                    val t=(i*1000.0*rate/fps).toLong()
                    val time=12f+t*.001f
                    plan.range(prev,t){mark,samples->g.present(mark,samples,time)}
                    prev=t;g.begin();g.display(frame,height,camera,0,time)
                    egl.present(i*1000000000/fps)
                    if(i%8L==0L)d.host.runOnUiThread{d.task="录制回放  ${100*i/total}%"}
                }
                codec.signalEndOfInputStream();drain(true)
            }
            mux.stop()
        }finally{surface?.release();codec.release();mux.release()}
    }
    fun close(){cancel=true;worker.shutdown()}
}

fun videoEncoder(side:Int,fps:Int):String?=runCatching{
    MediaCodecList(MediaCodecList.REGULAR_CODECS).codecInfos
        .filter{it.isEncoder && it.supportedTypes.any{t->t.equals("video/avc",true)}}
        .sortedByDescending{it.isHardwareAccelerated}.firstOrNull{info->
            runCatching{
                val cap=info.getCapabilitiesForType("video/avc")
                MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface in cap.colorFormats &&
                    cap.videoCapabilities.areSizeAndRateSupported(side,side*9/16,fps.toDouble())
            }.getOrDefault(false)
        }?.name
}.getOrNull()
