package studio.mojing.ink

import android.os.Bundle
import android.net.Uri
import android.graphics.Typeface
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.lifecycleScope
import androidx.window.layout.FoldingFeature
import androidx.window.layout.WindowInfoTracker
import kotlinx.coroutines.*
import java.io.File

class MainActivity:ComponentActivity() {
    private val touchRouter=TouchRouter()
    private var splitBeforeFold:Boolean?=null
    override fun dispatchKeyEvent(event:android.view.KeyEvent):Boolean{
        if(::d.isInitialized && d.ready && d.panel.isEmpty() && d.sideEnabled &&
            event.keyCode==android.view.KeyEvent.KEYCODE_STYLUS_BUTTON_PRIMARY){
            if(event.repeatCount==0)d.view.sideChange(event.action==android.view.KeyEvent.ACTION_DOWN,event.deviceId,true)
            return true
        }
        return super.dispatchKeyEvent(event)
    }
    override fun dispatchTouchEvent(ev:android.view.MotionEvent):Boolean {
        if(::d.isInitialized && d.rail.route(ev,d))return true
        val desk=::d.isInitialized && d.ready && d.panel=="" && !d.replay && d.devices.calibration<0
        return touchRouter.route(ev,resources.displayMetrics.density,if(desk)d.view.eraserHit else null,
            desk && d.eraser){super.dispatchTouchEvent(it)}
    }
    lateinit var d:Studio
    lateinit var export:ExportEngine
    private var importingFont=false
    private val pick=registerForActivityResult(ActivityResultContracts.OpenDocument()){uri:Uri?->
        if(uri!=null)lifecycleScope.launch{
            val font=importingFont
            val file=File(filesDir,"asset"+System.nanoTime()+if(font)".ttf" else ".img")
            val good=withContext(Dispatchers.IO){
                runCatching{
                    contentResolver.openInputStream(uri)!!.use{src->file.outputStream().use{src.copyTo(it)}}
                    if(font)Typeface.Builder(file).build()!=null else d.art.photo(file.path)!=null
                }.getOrDefault(false)
            }
            if(good) {
                if(d.clean)d.toggleGuide()
                if(font){
                    d.prefs.edit().putString("ownFont",file.path).apply()
                    d.ownTypeface=file.path
                    if(d.panel!="寻字")d.edit(d.page.copy(font=file.path))
                }
                else {d.writeNow();d.edit(d.page.copy(image=file.path,text="",grid=0,effect=d.page.effect and (16 or SIGN_MASK),ox=0f,oy=0f,scale=1f,imageVisible=true,fixed=true))}
            }else{file.delete();d.message("无法读取所选文件")}
        }
    }
    fun pick(font:Boolean){
        importingFont=font
        pick.launch(if(font)arrayOf("*/*") else arrayOf("image/*"))
    }
    private var opening=false
    fun open(id:Long){
        if(opening)return
        if(id==d.id && !d.protectedWork(id)){d.rememberAlbum();d.railOffset=androidx.compose.ui.geometry.Offset.Zero;d.panel="";return}
        val visit=d.navigation.path.lastOrNull()
        val focus=d.album.focus?.id
        opening=true
        lifecycleScope.launch{
            try{
                val w=withContext(Dispatchers.IO){d.store.existingWork(id)}
                if(visit!=d.navigation.path.lastOrNull() || d.album.focus?.id!=focus)return@launch
                if(w!=null)d.load(w) else d.message("暂时无法读取这件作品")
            }catch(_:java.io.IOException){d.message("暂时无法读取这件作品")}
            finally{opening=false}
        }
    }
    // Keep Back available. Hiding navigation together with status can cause
    // the system to reveal both bars before the app receives a back event.
    @Suppress("DEPRECATION")
    fun applyStatusPreference(){
        if(!::d.isInitialized || isDestroyed || isFinishing)return
        val visible=d.showStatus
        val fullscreen=android.view.WindowManager.LayoutParams.FLAG_FULLSCREEN
        if((window.attributes.flags and fullscreen!=0)==visible){
            window.setFlags(if(visible)0 else fullscreen,fullscreen)
        }
        if(android.os.Build.VERSION.SDK_INT>=30){
            window.decorView.windowInsetsController?.let{controller->
                controller.systemBarsBehavior=android.view.WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                val status=android.view.WindowInsets.Type.statusBars()
                if(visible)controller.show(status) else controller.hide(status)
            }
        }else{
            val controller=WindowCompat.getInsetsController(window,window.decorView)
            controller.systemBarsBehavior=WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            val status=WindowInsetsCompat.Type.statusBars()
            if(visible)controller.show(status) else controller.hide(status)
        }
    }
    override fun onWindowFocusChanged(hasFocus:Boolean){
        super.onWindowFocusChanged(hasFocus)
        if(!hasFocus && ::d.isInitialized && d.ready)d.view.clearSide()
        if(hasFocus)applyStatusPreference()
    }
    override fun onCreate(state:Bundle?){
        super.onCreate(state)
        WindowCompat.setDecorFitsSystemWindows(window,false)
        d=Studio(this,state?.getLong("featureSeed")?:kotlin.random.Random.nextLong())
        applyStatusPreference()
        d.view=InkView(this,d)
        export=ExportEngine(d)
        setContent{Workspace(d)}
        val content=findViewById<android.view.View>(android.R.id.content)
        var keyboard=false
        var statusVisible=false
        androidx.core.view.ViewCompat.setOnApplyWindowInsetsListener(content){v,insets->
            val ime=insets.isVisible(WindowInsetsCompat.Type.ime())
            val status=insets.isVisible(WindowInsetsCompat.Type.statusBars())
            // Restore only after a real system change. Never toggle bars on a page pop.
            if(!ime && status!=d.showStatus && (keyboard || status!=statusVisible))
                v.post{applyStatusPreference()}
            statusVisible=status
            keyboard=ime
            androidx.core.view.ViewCompat.onApplyWindowInsets(v,insets)
        }
        lifecycleScope.launch{
            val w=withContext(Dispatchers.IO){d.store.current()?.let{d.store.open(it)}}
            if(w==null){
                val cfg=resources.configuration
                val ratio=((cfg.screenHeightDp-50f)/cfg.screenWidthDp-.267f).coerceIn(.72f,1.96f)
                val h=(1600*ratio).toInt()
                d.create(firstPage(h,cfg.screenWidthDp<540),curated=true)
            }
            else d.load(w)
            d.features=withContext(Dispatchers.IO){d.shelf.featured()}
        }
        lifecycleScope.launch{
            WindowInfoTracker.getOrCreate(this@MainActivity).windowLayoutInfo(this@MainActivity).collect{l->
                val f=l.displayFeatures.filterIsInstance<FoldingFeature>().firstOrNull()
                d.hinge=f?.bounds
                d.separating=f?.isSeparating==true
                d.across=f?.orientation==FoldingFeature.Orientation.HORIZONTAL
                if(f?.state==FoldingFeature.State.HALF_OPENED){
                    if(splitBeforeFold==null){splitBeforeFold=d.split;d.split=true}
                }else{
                    splitBeforeFold?.let{if(d.split)d.split=it}
                    splitBeforeFold=null
                }
            }
        }
    }
    override fun onSaveInstanceState(outState:Bundle){
        outState.putLong("featureSeed",d.featureVisit.seed)
        super.onSaveInstanceState(outState)
    }
    override fun onPause(){d.sound.stir(0f);d.view.finish();d.eraser=false;d.flush();d.persist();d.view.onPause();super.onPause()}
    override fun onResume(){super.onResume();applyStatusPreference();d.view.onResume();d.restoreFilm()}
    override fun onStop(){
        super.onStop()
        if(::d.isInitialized){
            d.album.images.evictAll()
            dropBookPreviews()
            d.art.dropPhoto()
        }
    }
    override fun onDestroy(){export.close();d.sound.stop();d.store.close();super.onDestroy()}
}
