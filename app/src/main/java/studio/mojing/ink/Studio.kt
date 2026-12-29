package studio.mojing.ink

import android.content.Context
import android.graphics.PointF
import android.opengl.GLSurfaceView
import android.os.*
import android.view.*
import android.view.MotionEvent.*
import android.widget.Toast
import androidx.compose.runtime.*
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.*

class Studio(val host:MainActivity,launchSeed:Long=kotlin.random.Random.nextLong()) {
    val art=ArtAssets(host)
    val prefs=host.getSharedPreferences("desk",Context.MODE_PRIVATE)
    private var originals by mutableStateOf(prefs.getStringSet("lockedOriginals",emptySet()).orEmpty().toSet())
    init{
        if(!prefs.getBoolean("sealedFavorites",false)){
            val change=prefs.edit()
            for((key,value) in prefs.all){
                if(!key.startsWith("work.") || value!=true)continue
                val id=key.removePrefix("work.").toLongOrNull()?:continue
                if(id.toString() !in originals){
                    originals=originals+id.toString()
                    change.putBoolean("autoSeal.$id",true)
                }
            }
            change.putBoolean("sealedFavorites",true).putStringSet("lockedOriginals",originals).apply()
        }
    }
    // Retain the old per-work flag so earlier saved favourites become finished works.
    fun completed(key:Long)=prefs.getBoolean("work.$key",false)
    fun completed(key:Long,on:Boolean){
        if(completed(key)==on)return
        val auto="autoSeal.$key"
        val seal=on && !protectedWork(key)
        if(seal)protect(key,true)
        if(!on && prefs.getBoolean(auto,false))protect(key,false)
        prefs.edit().putBoolean("work.$key",on).putBoolean(auto,seal).apply()
        album.revision++
    }
    fun protectedWork(key:Long)=key.toString() in originals
    val store=DocumentEngine(File(host.filesDir,"works"),::message).also{it.isProtected=::protectedWork}
    private var originalPage:Page?=null
    private var lastIssued=prefs.getLong("lastWorkId",0)
    fun newWorkId(after:Long=id):Long{
        lastIssued=maxOf(System.currentTimeMillis(),lastIssued+1,maxOf(after,id)+1)
        prefs.edit().putLong("lastWorkId",lastIssued).apply()
        return lastIssued
    }
    fun protect(key:Long,on:Boolean){
        if(protectedWork(key)==on)return
        if(key==id){
            view.finish()
            if(on){
                if(!history.lines.hasWriting())return
                flush()
                originalPage=page
                history.load(history.lines)
            }else{
                main.removeCallbacks(saveLater)
                originalPage?.let{page=it;stage.refresh(work,false)}
                originalPage=null
            }
        }
        originals=if(on)originals+key.toString() else originals-key.toString()
        prefs.edit().putStringSet("lockedOriginals",originals).remove("autoSeal.$key").apply()
    }
    private fun branchOriginal(){
        if(!protectedWork(id))return
        val prior=id
        main.removeCallbacks(saveLater)
        id=newWorkId()
        originalPage=null
        page=page.copy(name=page.name.removeSuffix(" · 续写")+" · 续写")
        prefs.edit().putBoolean("template.$id",template).apply()
        session?.let{track(it)}
        if(activeChar.isNotEmpty()){
            prefs.edit().putString("queue.$id",prefs.getString("queue.$prior",null))
                .putString("char.$id",activeChar).putLong("latest.$activeChar",id)
                .putLong("compare.$id",prior).apply()
        }
        message("已另存续写，原作仍锁定")
    }
    val history=HistoryManager()
    val shelf=Shelf(host.applicationContext)
    var session by mutableStateOf<Session?>(null)
    var activeChar by mutableStateOf("")
    val bookScroll=androidx.compose.foundation.lazy.staggeredgrid.LazyStaggeredGridState()
    var bookStyle by mutableStateOf("全书体")
    var bookTag=listOf<String>()
    var lookup by mutableStateOf("")
    var category by mutableStateOf("全部")
    var query by mutableStateOf("")
    var selectedEntry by mutableStateOf<Entry?>(null)
    val devices=DevicePolicy(prefs)
    val rubber=EraseOptions(prefs)
    var clean by mutableStateOf(false)
    var sideUndo by mutableStateOf(prefs.getBoolean("sideUndo",false))
    var sideEnabled by mutableStateOf(prefs.getBoolean("sideEraser",true))
    var rubbing by mutableStateOf(false)
    var cleared by mutableLongStateOf(0)
    var fade by mutableIntStateOf(0)
    
    fun toggleGuide(){
        fade=0;clean=!clean
        stage.clean=clean
        view.requestRender()
    }
    fun clear(mask:Int=3){
        writeNow()
        if(mask==0){message("没有可清除的墨层");return}
        view.finish()
        if(history.lines.currentMarks().none{!it.erase && mask and (1 shl it.layer)!=0})return
        val cmd=command(CLEAR_LAYER,mask)
        commit(cmd)
        stage.post{it.draw(cmd,cmd.path,false)}
        eraser=false;move=false
        cleared=cmd.id
    }
    fun undo(){val before=history.lines;cleared=0;history.back();if(history.lines!==before)changed()}
    fun redo(){val before=history.lines;cleared=0;history.forward();if(history.lines!==before)changed()}
    val clock=EraseClock()
    val rail=RailInput()
    var railOffset by mutableStateOf(androidx.compose.ui.geometry.Offset.Zero)
    var railDragging by mutableStateOf(false)
    val options=DeskOptions(prefs)
    internal val cabinet=Cabinet(prefs)
    var custom by mutableIntStateOf(prefs.getInt("penRecipe",-1).takeIf{it in 7 until ROSE && (it<PRO_START || prefs.getBoolean("advanced",false))}?:-1)
    val activePen get()=if(matched==null && custom>=7)custom else config.pen
    val matcher=BrushMatcher(art)
    var pageFit:PageFit?=null
    var template by mutableStateOf(false)
    var autoPen by mutableStateOf(prefs.getBoolean("matchTemplates",true))
    var matched by mutableStateOf<BrushMatch?>(null)
    fun keepBrush(){
        matched?.let{
            if(setup==it.setup)return
            custom=-1;matched=null
        }
        prefs.edit().putInt("penRecipe",custom).putString(if(custom>=7)"recipe.$custom" else "style.$mode.${config.pen}",setup.encode())
            .putInt("lastNib",config.pen).putInt("writingMode",mode).apply()
    }
    private val writingSet=listOf(4,5,6)
    val deskPens get()=if(activePen in 4..6)writingSet else options.slots
    fun restoreSoft(){
        val pen=prefs.getInt("lastBrush",0).coerceIn(0,3)
        val wanted=prefs.getInt("beforeHardMode",0)
        quick(pen)
        if(matched==null && mode!=wanted)selectMode(wanted,pen)
    }
    val sound=Foley(host).apply{vesselVolume=prefs.getFloat("vesselGain",.82f)}
    var vesselGain by mutableFloatStateOf(sound.vesselVolume)
        private set
    fun adjustVessels(v:Float){
        vesselGain=v;sound.vesselVolume=v
        prefs.edit().putFloat("vesselGain",v).apply()
    }
    lateinit var view:InkView
    val stage=Stage(art,{ms->if(::view.isInitialized)view.settleAfter(ms)}){if(::view.isInitialized)view.requestRender()}
    var page by mutableStateOf(Page())
    var id by mutableLongStateOf(System.currentTimeMillis())
    val album=AlbumMemory(prefs)
    internal val signatures by lazy{SignatureBook(prefs)}
    val navigation=DeskNavigation()
    val fromGallery get()=navigation.source.any{it.name=="字帖"}
    var salonTab by mutableStateOf("习字")
    var ownTypeface by mutableStateOf(prefs.getString("ownFont",null))
    val basics=BeginnerState()
    var features by mutableStateOf<List<Entry>>(emptyList())
    val featureVisit=FeatureVisit(launchSeed)
    val featuredScroll get()=featureVisit.scroll
    var exitHintAt by mutableLongStateOf(0L)
    var corner by mutableStateOf(true)
    var cornerIntro by mutableStateOf(false)
    var showStatus by mutableStateOf(prefs.getBoolean("showStatus",false))
        private set
    fun chooseStatus(visible:Boolean){
        if(showStatus==visible)return
        showStatus=visible
        prefs.edit().putBoolean("showStatus",visible).apply()
        host.applyStatusPreference()
    }
    var lockPulse by mutableIntStateOf(0)
    fun rememberSource(){
        if(panel.isEmpty() || panel=="进度")return
        if(panel=="卷册"){rememberAlbum();return}
        if(panel.startsWith("确认"))navigation.back()
        if(panel.isNotEmpty()){
            album.origin=null
            navigation.retainSource()
        }
    }
    fun rememberAlbum(){
        if(panel!="卷册")return
        album.save()
        album.origin=navigation.path.dropLast(1).map{it.name}
        album.focus=null
        navigation.retainSource()
    }
    fun returnToAlbum(){
        album.focus=null
        if(album.origin!=null){
            album.origin=null
            navigation.restoreSource()
        }
    }
    fun returnFromDesk():Boolean{
        if(navigation.restoreTools())return true
        if(album.origin!=null){returnToAlbum();return true}
        return navigation.restoreSource()
    }
    fun writeNow(){
        if(panel.isNotEmpty())navigation.retainTools()
        panel=""
    }
    var panel:String
        get()=navigation.current
        set(value){
            if(value==panel)return
            if(value.isNotEmpty() && ready){view.finish();eraser=false}
            exitHintAt=0
            if(panel=="卷册" && value=="")album.focus=null
            navigation.open(value)
        }
    fun backPanel(){
        if(panel=="卷册" && album.selecting){
            if(!album.busy){
                if(album.askDelete)album.askDelete=false else album.exitSelection()
            }
            return
        }
        if(panel=="卷册" && album.confirm!=0L){album.confirm=0;return}
        if(panel=="卷册" && album.focus!=null){album.focus=null;return}
        navigation.back()
    }
    fun toggleLock(){
        locked=!locked
        lockPulse++
        if(locked)move=false
        cue(3)
    }
    var mode by mutableIntStateOf(if(prefs.getInt("writingMode",0)==1 && prefs.getInt("lastNib",0)<4)1 else 0)
    val real get()=mode==1
    var responsive by mutableStateOf(prefs.getBoolean("responsiveTip",false))
        private set
    fun chooseTip(on:Boolean){
        responsive=on
        prefs.edit().putBoolean("responsiveTip",on).apply()
    }
    // Only pigment trapped in the roots can be remobilised after a dry stroke.
    // Repeated move events in the water bowl must never create another charge.
    private var trapped=true
    private var dilution by mutableFloatStateOf(0f)
    var wash:Float
        get()=dilution
        set(value){dilution=value;if(value==0f)trapped=true}
    var setup by mutableStateOf(PenSetup.load(prefs,prefs.getInt("lastNib",0),mode,custom))
    var config:Settings
        get()=setup.brush
        set(value){setup=setup.copy(brush=value);keepBrush()}
    var ink by mutableFloatStateOf(config.load)
    var water by mutableFloatStateOf(config.water)
    var advanced by mutableStateOf(prefs.getBoolean("advanced",false))
    var inkFinish by mutableIntStateOf(if(advanced)prefs.getInt("washPalette",legacyDye(prefs.getInt("penRecipe",-1))).validDye() else 0)
    var tint by mutableIntStateOf(prefs.getInt("inkColor",palette[0]).let { if(it==0xffe9ae21.toInt() || it==0xffebbe46.toInt()) palette[5] else it })
    var pigment by mutableIntStateOf(tint)
    val strokeFinish get()=if(advanced)inkFinish.validDye() else 0
    val strokeTone get()=dyes.getOrNull(strokeFinish-6)?.tone?:tint
    val materialName get()=dyes.getOrNull(strokeFinish-6)?.title?:"纯色"
    val highlighted get()=dyes.getOrNull(strokeFinish-6)?.light
    val tipTone get()=pigment(strokeTone,0xffdee5dc.toInt(),wash*.47f)
    val tipLight get()=highlighted?.let{pigment(it,0xffedf1e3.toInt(),wash*.45f)}
    init{stage.color=strokeTone;stage.second=highlighted}
    var leftHand by mutableStateOf(prefs.getBoolean("left",false))
    private var fullDesk by mutableStateOf(false)
    var immersive:Boolean
        get()=fullDesk
        set(value){
            if(value && !fullDesk){corner=true;cornerIntro=true}
            if(!value)cornerIntro=false
            fullDesk=value
        }
    var auto by mutableStateOf(prefs.getBoolean("hideTools",false))
    var locked by mutableStateOf(false)
    var split by mutableStateOf(false)
    var sync by mutableStateOf(true)
    var hinge by mutableStateOf<android.graphics.Rect?>(null)
    var across by mutableStateOf(false)
    var separating by mutableStateOf(false)
    var preview by mutableStateOf(false)
    var eraser:Boolean
        get()=clock.enabled
        set(v){if(v)armErase() else clock.stop()}
    var move by mutableStateOf(false)
    var offsetX by mutableFloatStateOf(prefs.getFloat("x",0f))
    var offsetY by mutableFloatStateOf(prefs.getFloat("y",0f))
    var dock by mutableFloatStateOf(prefs.getFloat("dock",0f))
    var friction by mutableStateOf(prefs.getBoolean("paperFriction",true))
        private set
    var frictionLevel by mutableFloatStateOf(prefs.getFloat("paperVolume",.54f))
        private set
    fun setFrictionSound(on:Boolean){
        friction=on
        if(!on)sound.lift()
        prefs.edit().putBoolean("paperFriction",on).apply()
    }
    fun setFrictionVolume(value:Float){
        frictionLevel=value.coerceIn(.05f,1f)
        prefs.edit().putFloat("paperVolume",frictionLevel).apply()
    }
    var audio by mutableStateOf(prefs.getBoolean("audio",true))
    var haptic by mutableStateOf(prefs.getBoolean("haptic",true))
    var hover by mutableStateOf<PointF?>(null)
    var stats by mutableStateOf(false)
    var status by mutableStateOf("")
    var task by mutableStateOf("")
    var ready by mutableStateOf(false)
    var replay by mutableStateOf(false)
    var progress by mutableFloatStateOf(0f)
    var rate by mutableFloatStateOf(prefs.getFloat("playRate",1f).coerceIn(.5f,2f))
    var playing by mutableStateOf(false)
    private val main=Handler(Looper.getMainLooper())
    private val saveLater=Runnable{store.save(work)}
    fun flush(){
        main.removeCallbacks(saveLater)
        if(ready)store.save(work)
    }
    var lastTool="—"
    var measure="—"
    var hz=0f
    val density get()=host.resources.displayMetrics.density
    val work get()=Work(id,page,history.lines)
    fun message(s:String){host.runOnUiThread{Toast.makeText(host,s,Toast.LENGTH_LONG).show()}}
    fun persist(){
        album.save();options.save()
        prefs.edit().putBoolean("hideTools",auto).apply()
        keepBrush();devices.save();rubber.save()
        prefs.edit().remove("real").putBoolean("left",leftHand).putBoolean("pen",options.input==1)
            .putBoolean("audio",audio).putBoolean("haptic",haptic).putFloat("x",offsetX)
            .putFloat("y",offsetY).putFloat("dock",dock).apply()
    }
    fun discardActive(key:Long){
        if(key!=id)return
        main.removeCallbacks(saveLater)
        releaseMatch();pageFit=null
        railOffset=androidx.compose.ui.geometry.Offset.Zero
        id=newWorkId();page=Page();template=false;session=null;activeChar=""
        history.load(emptyList())
        clean=false;stage.clean=false;cleared=0;eraser=false;move=false
        reset();stage.refresh(work)
    }
    fun load(w:Work,curated:Boolean=false) {
        view.finish()
        rememberSource()
        flush()
        releaseMatch();pageFit=null
        clean=false;stage.clean=false;cleared=0;eraser=false;move=false;fade=0
        railOffset=androidx.compose.ui.geometry.Offset.Zero
        panel="";id=w.id;page=w.page;history.load(w.lines)
        originalPage=if(protectedWork(id))page else null
        session=Session.decode(prefs.getString("session.$id",null))
        activeChar=prefs.getString("char.$id","")?:""
        ready=true
        presentation=null;replay=false;playing=false
        template=curated || prefs.getBoolean("template.$id",(session?.key?:0)>0L ||
            (page.name=="兰亭集序 · 节临" && page.text.isNotEmpty() && firstPage(page.h,false).text.startsWith(page.text)) ||
            page.image.startsWith("piece|") || page.image.startsWith("study:") || page.image in listOf("bamboo","cao","lanting") ||
            page.image.startsWith("plate") || wall.any{col->col.any{it.name==page.name && it.copy==page.text && it.copy.isNotEmpty()}})
        if(curated)prefs.edit().putBoolean("template.$id",true).apply()
        reset();fitCurrent()
        stage.refresh(w);store.save(w)
    }
    fun create(p:Page,curated:Boolean=false){
        load(Work(newWorkId(),p,emptyList()),curated)
        cue(4)
    }
    fun edit(p:Page){
        val previous=page
        if(clean && (p.text!=page.text || p.grid!=page.grid || p.image!=page.image || p.imageVisible!=page.imageVisible))toggleGuide()
        val count=p.text.practiceText().glyphCount()
        page=if(p.effect and TRAINING!=0 && p.text!=previous.text)p.copy(effect=p.effect and TRAINING.inv())
        else if(p.effect and TRAINING!=0 || p.copy(paper=page.paper)==page || p.effect and 32==0 || count<2)p else {
            val cx=if(p.vertical)p.leading else p.tracking
            val cy=if(p.vertical)p.tracking else p.leading
            val fits=(1..count).maxOf{cols->min(p.w/(cols*cx),p.h/(ceil(count.toFloat()/cols)*cy))}
            p.copy(size=min(p.size,fits*.9999f))
        }
        if(page.image!=previous.image || page.text!=previous.text){
            releaseMatch();pageFit=null
            template=false;if(!protectedWork(id))prefs.edit().putBoolean("template.$id",false).apply()
        }else if(page.font!=previous.font || page.size!=previous.size || page.scale!=previous.scale){
            val selected=matched!=null
            releaseMatch();pageFit=null
            if(selected)fitCurrent() else if(template && autoPen)matcher.measure(page)?.let{pageFit=PageFit(matchPen(it),matcher.spread,mode)}
        }
        stage.refresh(work,false)
        main.removeCallbacks(saveLater);main.postDelayed(saveLater,220)
    }
    fun changed(){
        branchOriginal()
        stage.refresh(work);store.save(work)
    }
    fun reset(){
        stage.cam=Camera();stage.other=Camera();stage.refocus();view.requestRender()
    }
    fun cue(i:Int){
        if(audio)sound.effect(i)
        if(haptic)view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
    }
    fun choose(i:Int){
        if(i in 4..6 && config.pen<4)prefs.edit().putInt("beforeHardMode",mode).putInt("lastBrush",config.pen).apply()
        if(matched!=null && config.pen==i){eraser=false;move=false;cue(3);return}
        val restore=pageFit?.takeIf{autoPen && template && it.setup.brush.pen==i}
        releaseMatch();keepBrush()
        if(restore!=null)mode=restore.mode
        else if(config.pen in 4..6 && i<4)mode=prefs.getInt("beforeHardMode",0)
        if(i<4)prefs.edit().putInt("lastBrush",i).apply() else mode=0
        custom=-1;setup=PenSetup.load(prefs,i,mode);keepBrush();wash=0f
        water=config.water;ink=config.load;eraser=false;move=false
        if(restore!=null)fitCurrent()
        cue(3)
    }
    fun color(c:Int,quiet:Boolean=false){
        val reset=!quiet || inkFinish!=0
        inkFinish=0
        prefs.edit().remove("washPalette").putInt("inkColor",c).apply()
        stage.color=c;stage.second=null;pigment=c;tint=c
        wash=0f;water=config.water;ink=config.load;stage.level=1f
        if(reset)stage.post{stage.tubs[0].reset()} else view.requestRender()
        if(!quiet)cue(3)
    }
    fun dip(i:Int,x:Float,y:Float,dx:Float,dy:Float,dt:Float,force:Float=.58f){
        val load=ink
        val tipColor=highlighted?.let{
            val blend=.45f+.28f*sin(4f*x+2.8f*y+dx-dy)
            studio.mojing.ink.pigment(strokeTone,it,blend)
        }?:strokeTone
        val width=config.size
        val pool=hypot(x,y)<.675f
        val strength=(dt/230f+hypot(dx,dy)*.58f).coerceIn(.018f,.85f)
        val amount=if(i==1 && pool)(ink-config.load*.47f).coerceAtLeast(0f)*max(.5f,strength)*.84f else 0f
        if(!pool){
            val lost=(hypot(dx,dy)*.071f+dt*.00023f)*load
            ink=max(0f,ink-lost)
        }else if(i==0 && stage.level>0f){
            wash=0f
            val extra=(config.load-ink).coerceAtLeast(0f)
            ink=config.load;tint=pigment;water=config.water
            stage.level=max(0f,stage.level-extra*.045f)
        }else if(i==1){
            stage.dirty=studio.mojing.ink.pigment(stage.dirty,tipColor,amount.coerceIn(0f,1f))
            if(real && config.pen<4){
                val reserve=min(.175f,config.load*.175f)
                if(trapped && ink<reserve){
                    ink=reserve
                    trapped=false
                }
                // Water increases wetness and lowers density, never tops up free pigment.
                wash=max(if(ink<=reserve).94f else .78f,mix(wash,1f,strength))
                water=max(.86f,mix(water,1f,strength))
            }else{
                if(config.pen<4)wash=max(.74f,mix(wash,1f,strength))
                ink-=amount;water=max(.82f,mix(water,1f,strength))
            }
        }
        stage.post{stage.tubs[i].touch(x,y,dx,dy,amount,load,force,width,dt,tipColor)}
    }
    fun guideMode()=!clean && page.imageVisible && page.image.isNotBlank() && !page.fixed
    fun commit(s:Stroke){
        cleared=0
        history.change(history.lines+s)
        branchOriginal()
        stage.work=work
        store.save(work,s)
    }
    private var presentation:Presentation?=null
    val replayDuration get()=presentation?.duration?:1L
    private var beforeReplay=Camera()
    private var replayPage=Page()
    private var savedClean=false
    var albumReplay by mutableStateOf(false)
        private set
    fun startReplay(record:Long?=null){
        if(replay || task.isNotEmpty())return
        val snapshot=work
        val origin=navigation.path.lastOrNull()
        host.lifecycleScope.launch{
            task="正在整理笔迹"
            val source:Work
            val plan:Presentation
            try{
                source=if(record==null)snapshot else withContext(Dispatchers.IO){
                    store.existingWork(record)?.takeIf{it.id==record}
                }?:run{message("原作读取失败");return@launch}
                plan=withContext(Dispatchers.Default){Presentation(source,shelf.readingBoxes(source.page))}
            }finally{task=""}
            if(navigation.path.lastOrNull()!==origin || (record!=null && album.focus?.id!=record) ||
                (record==null && (id!=snapshot.id || history.lines!==snapshot.lines || page!=snapshot.page)))return@launch
            if(plan.steps.isEmpty()){message("没有可回放的笔迹");return@launch}
            presentation=plan;albumReplay=record!=null
            savedClean=clean;beforeReplay=stage.cam
            stage.cam=Camera();hover=null
            replayPage=source.page
            if(albumReplay){clean=true;stage.clean=true}
            replay=true;playing=true;seek(0f)
        }
    }
    private var previous=0L
    fun seek(t:Float){
        progress=t.coerceIn(0f,1f)
        val plan=presentation?:return
        val total=plan.duration
        val end=(total*progress).toLong()
        val from=if(end<previous || t<=0f) -1 else previous
        previous=end
        stage.post{g->
            if(from<0){g.invalidateOverview();g.paper(replayPage,true)}
            plan.range(from,end){mark,samples->g.present(mark,samples)}
        }
    }
    fun restoreFilm(){if(replay){previous=-1;seek(progress)}}
    fun exitReplay(){
        if(!replay)return
        prefs.edit().putFloat("playRate",rate).apply()
        stage.cam=beforeReplay;presentation=null;replay=false;playing=false;previous=0
        clean=savedClean;stage.clean=clean;albumReplay=false
        stage.refresh(work);stage.refocus()
    }
}

class InkView(ctx:Context,val d:Studio):GLSurfaceView(ctx) {
    var writing by mutableStateOf(false)
        private set
    private var active:Stroke?=null
    private val queued=java.util.concurrent.atomic.AtomicBoolean(false)
    private val settleFrame=Runnable{queued.set(false);if(isAttachedToWindow)requestRender()}
    fun settleAfter(ms:Long){
        if(queued.compareAndSet(false,true) && !postDelayed(settleFrame,ms))queued.set(false)
    }
    override fun onPause(){
        super.onPause()
        removeCallbacks(settleFrame);queued.set(false)
    }
    private val pending=ArrayList<Sample>()
    private var gestureTime=0L
    private var moved=false
    val waitingForPinch get()=pending.isNotEmpty()
    val eraserHit=android.graphics.RectF()
    private var pointer=-1
    private var pen=false
    private var near=-2000L
    private val waterTouch=WaterTouch()
    private fun bowlSound(i:Int,cue:Int)=if(cue==8)20+d.cabinet.desk[i].stock else cue
    private var lastInkHit=-1000L
    private var bath=-1
    private var bx=0f
    private var by=0f
    private var lastMs=0L
    private var oldX=0f
    private var oldY=0f
    private var span=0f
    private var angle=0f
    private var moving=false
    private var other=false
    private var count=0
    private var since=0L
    private var lastPressure=.5f
    private val guard=RackGuard()
    private var rackPointer=-1
    private var rackTool=TOOL_TYPE_UNKNOWN
    private fun canHoldRack()=travel<14f && (rackTool==TOOL_TYPE_STYLUS || rackTool==TOOL_TYPE_MOUSE ||
        (rackTool==TOOL_TYPE_FINGER && d.devices.rack!=1 && major<24f))
    private val openRack=Runnable{
        if(rackPointer!=-1 && canHoldRack() && d.panel=="" && !d.immersive){
            rackPointer=-1;guard.reset();performClick()
        }
    }
    private var rx=0f
    private var ry=0f
    private var rt=0L
    private var travel=0f
    private var major=0f
    private var usingSide=false
    private var fingerErase=false
    private val adaptive=AdaptiveInput()
    var penSeen by mutableStateOf(false)
        private set
    fun rememberNib(){penSeen=true}
    fun resetInput(){penSeen=false;near=-10000L}
    private var resting=false
    private var rubAnchor:Sample?=null
    private var expiredRub=false
    private fun blocksFinger()=d.options.input==1 ||
        (d.options.input==0 && penSeen && d.devices.mode!=4)
    fun takeRail(){
        if(!pen && (pointer!=-1 || moving || rackPointer!=-1))finish(true)
    }
    fun expireRub(){
        if(active?.erase==true && !usingSide && !fingerErase){
            expiredRub=true
            d.rubbing=false
            d.hover=null
        }
    }
    private var eraseMask=0
    private var activeWhole=false
    private var strokeCamera=Camera()
    private var strokeArea=Area(0,0,1,1)
    private val removed=HashSet<Long>()
    private var beforeErase=emptyList<Stroke>()
    private var candidates=emptyList<Stroke>()
    private var trial=false
    private fun isOnRack(x:Float,y:Float,l:Layout)=l.bowls.isNotEmpty() &&
        y>=l.sheet.y+l.sheet.h && (if(d.leftHand)x<=width*.245f else x>=width*.755f)
    private var sideHeld=false
    private var sideKey=false
    private var sideMotion=false
    private val sideMask=BUTTON_STYLUS_PRIMARY or BUTTON_SECONDARY
    private fun pressed(e:MotionEvent)=e.buttonState and sideMask!=0
    fun clearSide(){
        sideHeld=false;sideKey=false;sideMotion=false
        if(active==null)d.rubbing=false
    }
    fun sideChange(down:Boolean,device:Int,key:Boolean){
        if(!d.sideEnabled)return
        if(key)sideKey=down else sideMotion=down
        if(!down){
            if(!sideKey && !sideMotion)sideHeld=false
            return
        }
        if(sideHeld || !d.ready || d.panel.isNotEmpty() || d.replay || d.task.isNotEmpty() || d.devices.calibration>=0)return
        sideHeld=true
        penSeen=true
        if(d.sideUndo){
            finish();d.clock.stop();d.undo();d.cue(3)
        }else if(d.clock.state!=ToolState.ERASER_ACTIVE)d.tapRubber()
    }
    override fun onGenericMotionEvent(e:MotionEvent):Boolean{
        if(d.sideEnabled && stylus(e,0) && e.actionButton and sideMask!=0 &&
            (e.actionMasked==ACTION_BUTTON_PRESS || e.actionMasked==ACTION_BUTTON_RELEASE)){
            sideChange(e.actionMasked==ACTION_BUTTON_PRESS,e.deviceId,false)
            return true
        }
        return super.onGenericMotionEvent(e)
    }
    private fun startLine(e:MotionEvent,i:Int,l:Layout):Boolean {
        val dev=d.devices
        trial=dev.calibration>=0
        usingSide=false
        rubAnchor=null;expiredRub=false;resting=false
        val now=SystemClock.uptimeMillis()
        d.clock.expire(now,d.clock.revision)
        // Bind the tool once per contact. A nib returning during grace is still rubber.
        if(!pen && blocksFinger())return false
        usingSide=!trial && e.getToolType(i)==TOOL_TYPE_ERASER
        if(usingSide){d.clock.stop()}
        fingerErase=!trial && !d.eraser && e.getToolType(i)==TOOL_TYPE_FINGER && d.options.input==2
        val erase=!trial && (d.eraser || fingerErase || usingSide)
        if(!erase && d.clock.expiredContact(e.eventTime))return false
        val c=d.config
        strokeCamera=d.stage.cam;strokeArea=l.sheet
        val z=strokeCamera.scale(d.page,strokeArea)
        eraseMask=d.page.layers.editMask(erase && d.rubber.all)
        if(eraseMask==0 && !trial){d.message("当前墨层已锁定或隐藏");return false}
        val profile=dev.profile
        adaptive.begin(dev.key,e.getToolType(i)==TOOL_TYPE_FINGER,e.getTouchMajor(i)/d.density,e.getTouchMinor(i)/d.density,
            z/d.density,profile,!trial && !erase && dev.mode==0 && (d.matched!=null || d.options.input==0))
        val cfg=when{
            erase->c.copy(size=d.rubber.size(z,d.density,dev.mode==5))
            d.matched!=null && !trial->d.setup.fittedStroke(profile,dev.hasAxis,dev.mode==5,d.page.paper,d.water)
            else->(if(trial)d.setup else d.pageBrush()).document(z,d.density,profile,d.mode,dev.mode==5)
        }
        d.rubbing=erase
        activeWhole=erase && d.rubber.whole
        beforeErase=d.history.lines
        removed.clear()
        candidates=if(activeWhole)beforeErase.currentMarks().filter{!it.erase && eraseMask and (1 shl it.layer)!=0} else emptyList()
        val style=if(d.advanced && !erase && !trial)cfg.copy(finish=d.strokeFinish) else if(cfg.flatness!=0f)cfg.copy(flatness=0f) else cfg
        val soft=!trial && !erase && cfg.pen<4
        val finite=d.real && soft
        if(finite && d.ink<=0f)return false
        val base=when{
            soft && d.responsive->{
                val matched=d.matched
                val width=matched?.setup?.brush?.size?:style.size
                style.copy(size=width).flexible(profile,dev.hasAxis,matched!=null,matched?.spread?:2.65f)
            }
            finite->style.copy(engine=if(d.matched==null)CHARGED else CHARGED_FITTED,flowRevision=2)
            soft && d.water>.7f->style.copy(engine=if(style.engine==3)6 else 4)
            else->style
        }
        val loaded=if(soft && base.engine>=CHARGED)base.copy(cell=d.page.inkCell(base.size),wash=if(finite)max(d.wash,((d.config.water-.57f)/.43f).coerceIn(0f,1f)) else 0f) else base
        val brush=if(soft && !d.responsive)loaded.copy(gamma=0f,flatness=0f) else loaded
        d.stage.inContact=!trial
        writing=!erase && !trial
        active=Stroke(if(soft && d.wash>0f)brush.copy(rinse=d.wash) else brush,d.strokeTone,if(trial)1f else d.ink,d.water,d.page.paper,erase,!finite,
            layer=if(erase)Integer.numberOfTrailingZeros(eraseMask) else d.page.layers.active)
        return true
    }
    private fun complete(cancel:Boolean){
        val s=active?:return
        if(d.friction)d.sound.lift()
        d.stage.inContact=false
        active=null;writing=false;pending.clear()
        if(cancel || s.path.isEmpty() || trial){
            if(!trial && s.path.isNotEmpty()){d.ink=s.ink;d.water=s.water;d.stage.refresh(d.work)}
            if(cancel && trial)d.stage.refresh(d.work)
        }else if(s.erase){
            val next=when{
                activeWhole->beforeErase+removed.map{cutCommand(eraseMask,it,s.id)}
                eraseMask==3->beforeErase+s+s.copy(id=System.nanoTime(),layer=1)
                else->beforeErase+s
            }
            if(next.size!=beforeErase.size){
                d.history.change(next);d.cleared=0;d.changed()
            }

        }else{
            adaptive.accept()
            d.commit(s)
        }
        if(s.erase && !fingerErase && !usingSide && !expiredRub){
            d.clock.up(SystemClock.uptimeMillis())
        }
        d.rubbing=false;beforeErase=emptyList();candidates=emptyList()
    }
    
    private val hold=object:Runnable{
        override fun run(){
            if(bath==1 && pointer!=-1 && d.audio && waterTouch.dipCue()==12)d.sound.effect(12)
            if(bath==0 && pointer!=-1 && hypot(bx,by) in .68f..1.05f){
                val now=SystemClock.uptimeMillis()
                if(now-lastMs>28){d.dip(bath,bx,by,0f,0f,(now-lastMs).toFloat());lastMs=now}
                postDelayed(this,35)
            }
        }
    }
    init {
        setEGLContextClientVersion(3)
        setEGLConfigChooser(8,8,8,8,0,0)
        preserveEGLContextOnPause=false
        setRenderer(d.stage)
        renderMode=RENDERMODE_WHEN_DIRTY
        isFocusable=true
    }
    private fun stylus(e:MotionEvent,i:Int)=e.getToolType(i)==TOOL_TYPE_STYLUS || e.getToolType(i)==TOOL_TYPE_ERASER
    override fun onHoverEvent(e:MotionEvent):Boolean{
        if(stylus(e,0)){
            penSeen=true
            if(!pen && active?.erase==false && d.options.input!=2)finish(true)
            near=SystemClock.uptimeMillis()
            if(e.actionMasked==ACTION_HOVER_EXIT)sideMotion=false
            else if(d.sideEnabled && (sideMotion!=pressed(e) || sideHeld && !pressed(e)))sideChange(pressed(e),e.deviceId,false)
            if(active==null)d.rubbing=e.getToolType(0)==TOOL_TYPE_ERASER && e.actionMasked!=ACTION_HOVER_EXIT
            d.hover=if(e.actionMasked==ACTION_HOVER_EXIT)null else PointF(e.x+d.offsetX*d.density,e.y+d.offsetY*d.density)
            return true
        }
        return super.onHoverEvent(e)
    }
    private fun add(s:Stroke,points:List<Sample>){
        val start=s.path.lastOrNull()
        for(p in points){
            val prev=s.path.lastOrNull()
            if(!s.infinite && !s.erase && s.cfg.pen<4){
                val charge=max(0f,d.ink-s.cfg.drawCost(s.paper,prev,p))
                d.ink=charge
                d.water=s.water*charge/max(.00001f,s.ink)
            }
            s.path.add(p)
        }
        if(s.erase && activeWhole){
            var from=start?:points.first()
            val old=removed.size
            for(to in points){
                for(line in candidates)if(line.id !in removed && HitTest.touches(line,from,to,s.cfg.size*.5f))removed.add(line.id)
                from=to
            }
            if(removed.size!=old)d.stage.refresh(d.work.copy(lines=beforeErase+removed.map{command(REMOVE_STROKE,eraseMask,it)}))
        }else {
            val both=s.erase && eraseMask==3
            d.stage.post{it.draw(s,points,true,both=both)}
        }
    }
    private fun sample(e:MotionEvent,i:Int,end:Boolean,l:Layout){
        val s=active?:return
        if(resting)return
        val timedRub=s.erase && !usingSide && !fingerErase
        if(timedRub && (expiredRub || !d.clock.down(SystemClock.uptimeMillis(),false))){expireRub();return}
        val batch=ArrayList<Sample>(e.historySize+1)
        val device=e.device
        val dev=d.devices
        val pressure=dev.hasAxis
        val tilt=pen && device?.getMotionRange(AXIS_TILT)!=null
        val direction=pen && device?.getMotionRange(AXIS_ORIENTATION)!=null
        for(j in 0..e.historySize){
            val cur=j==e.historySize
            fun axis(a:Int)=if(cur)e.getAxisValue(a,i) else e.getHistoricalAxisValue(a,i,j)
            val t=if(cur)e.eventTime else e.getHistoricalEventTime(j)
            val x=axis(AXIS_X)+(if(pen)d.offsetX*d.density else 0f)
            val y=axis(AXIS_Y)+(if(pen)d.offsetY*d.density else 0f)
            val pt=strokeCamera.map(x,y,d.page,strokeArea)
            val p=if(pressure)axis(AXIS_PRESSURE).takeIf{it.isFinite()}?:-1f else -1f
            val q=Sample(pt.first,pt.second,t,p,if(tilt)axis(AXIS_TILT) else 0f,
                if(direction)axis(AXIS_ORIENTATION)-d.stage.cam.rotation else 0f,tool=e.getToolType(i),end=end&&cur)
            val prev=batch.lastOrNull()?:pending.lastOrNull()?:s.path.lastOrNull()
            if(!q.x.isFinite() || !q.y.isFinite() || (prev!=null && t<prev.ms))continue
            if(prev!=null && !q.end && hypot(q.x-prev.x,q.y-prev.y)<.001f &&
                (s.cfg.engine!=FLEX || t==prev.ms))continue
            val measured=StrokeSampler.measure(q,prev)
            val dt=if(prev==null)8f else (t-prev.ms).coerceIn(1,50).toFloat()
            val mapped=adaptive.map(dev,p,measured.speed,q.end,dt,s.cfg.engine==FLEX)
            val b=measured.copy(pressure=mapped)
            if(!q.end)dev.capture(p)
            if(cur){
                dev.raw=p;dev.normalized=mapped
                if(pressure && dev.norm.fallback)dev.grade="B · 压力降级"
                else if(pressure && tilt && e.historySize>0)dev.grade="A · 笔压与倾角"
                if(s.erase)d.hover=PointF(x,y)
            }
            batch.add(b);count++
            if(t-since>450){
                d.hz=count*1000f/(t-since);count=0;since=t
            }
            if(cur){
                lastPressure=if(p<0).5f else p
                if(d.stats)d.measure="倍率 %.1f  归一 %.3f 映射 %.3f ".format(strokeCamera.factor,dev.norm.normalized,mapped)+"压力 "+(if(pressure)"%.3f".format(p) else "—")+"  倾角 "+(if(tilt)"%.2f".format(b.tilt) else "—")+"  方位 "+if(direction)"%.2f".format(b.azimuth) else "—"
                if((d.audio || d.friction) && !end && (!s.erase && pen || s.path.isNotEmpty())){
                    if(d.friction)d.sound.stroke(b.speed,b.pressure,s.cfg.pen,stock[s.paper].grain,s.erase,d.water,d.frictionLevel)
                    else d.sound.rub(b.speed,lastPressure,s.cfg.pen,stock[s.paper].grain,s.erase)
                }
            }
        }
        if(batch.isNotEmpty() && !s.erase && d.preview && pen && !end && s.path.isNotEmpty()){
            val p=StrokePredictor.preview(s.path.last(),batch.last())
            val cam=d.stage.cam
            val z=cam.scale(d.page,l.sheet)
            val dx=(p.x-d.page.w*.5f)*z
            val dy=(p.y-d.page.h*.5f)*z
            d.hover=PointF(l.sheet.x+l.sheet.w*.5f+cam.dx+dx*cos(cam.rotation)-dy*sin(cam.rotation),
                l.sheet.y+l.sheet.h*.5f+cam.dy+dy*cos(cam.rotation)+dx*sin(cam.rotation))
        }
        if(s.erase){
            val scale=strokeCamera.scale(d.page,strokeArea)/d.density
            val threshold=if(pen)2.5f else 7f
            // Use displacement, not accumulated jitter. Never flush a resting
            // contact to the eraser on UP, even for whole-stroke removal.
            for(p in batch){
                val anchor=rubAnchor
                if(anchor==null){rubAnchor=p;continue}
                val distance=hypot(p.x-anchor.x,p.y-anchor.y)*scale
                if(!pen && s.path.isEmpty() && distance<3.5f && p.ms-anchor.ms>320L){
                    resting=true;d.rubbing=false;d.hover=null;return
                }
                if(distance<threshold)continue
                if(timedRub && !d.clock.drag(SystemClock.uptimeMillis())){expireRub();return}
                add(s,if(s.path.isEmpty())listOf(anchor,p) else listOf(p))
                rubAnchor=p
            }
            return
        }
        if(!pen && e.getToolType(i)==TOOL_TYPE_FINGER && s.path.isEmpty() && !trial){
            pending.addAll(batch)
            if(pending.isEmpty())return
            val start=pending.first()
            val last=pending.last()
            val travel=hypot(last.x-start.x,last.y-start.y)*strokeCamera.scale(d.page,l.sheet)/d.density
            // Do not submit ink, erase passes or audio until the first contact is intentional.
            // A stationary first finger may wait indefinitely for the second one.
            if(travel<3.5f && last.ms-start.ms>320L){resting=true;pending.clear();return}
            if(travel<3.5f || !end && last.ms-start.ms<if(travel>=16f)54L else 82L){
                // Release without a directional stroke is not a dot. Bound the
                // suspended pointer even if a palm rests here for many minutes.
                if(pending.size>96)pending.subList(1,pending.size-1).clear()
                return
            }
            add(s,pending.toList());pending.clear()
        }else if(batch.isNotEmpty())add(s,batch)
    }
    fun finish(cancel:Boolean=false){
        if(bath>=0)d.sound.stir(0f)
        removeCallbacks(hold);removeCallbacks(openRack)
        complete(cancel);rackPointer=-1;d.rubbing=false
        if(moving && moved && !d.guideMode() && (!other || d.sync))d.stage.refocus()
        moved=false;pending.clear()
        pointer=-1;pen=false;active=null;bath=-1;moving=false;d.hover=null
    }
    private fun gesture(e:MotionEvent,start:Boolean,l:Layout){
        val two=e.pointerCount>1
        val x=if(two)(e.x+e.getX(1))/2 else e.x
        val y=if(two)(e.y+e.getY(1))/2 else e.y
        val r=if(two)hypot(e.x-e.getX(1),e.y-e.getY(1)) else 0f
        val a=if(two)atan2(e.y-e.getY(1),e.x-e.getX(1)) else 0f
        if(d.locked)return
        var nextSpan=r
        var nextAngle=a
        if(start){
            other=l.left?.contains(x,y)==true
            moved=false
        }else{
            val frame=(e.eventTime-gestureTime).coerceIn(1L,48L).toFloat()
            val change=pinchDelta(span,r,angle,a,frame,d.density)
            val factor=change.first
            val da=change.second
            if(two && min(span,r)>24f*d.density){
                nextSpan=span*factor;nextAngle=angle+da
            }
            if(!moved){
                moved=true
                if(!d.guideMode() && (!other || d.sync)){d.stage.beginMotion()}
            }
            val area=if(other)l.left?:l.sheet else l.sheet
            val cam=if(other)d.stage.other else d.stage.cam
            if(d.guideMode()){
                val z=cam.scale(d.page,area)
                d.edit(d.page.copy(ox=d.page.ox+(x-oldX)/z,oy=d.page.oy+(y-oldY)/z,scale=(d.page.scale*factor).coerceIn(.1f,12f)))
            }else{
                val zoom=(cam.factor*factor).coerceIn(.3f,20f)
                val dx=oldX-area.x-area.w*.5f-cam.dx
                val dy=oldY-area.y-area.h*.5f-cam.dy
                val next=Camera(x-area.x-area.w*.5f-(dx*cos(da)-dy*sin(da))*zoom/cam.factor,
                    y-area.y-area.h*.5f-(dy*cos(da)+dx*sin(da))*zoom/cam.factor,zoom,cam.rotation+da)
                if(!other || d.sync)d.stage.cam=next
                if(other || d.sync)d.stage.other=next
                requestRender()
            }
        }
        oldX=x;oldY=y;span=nextSpan;angle=nextAngle;gestureTime=e.eventTime
    }
    override fun performClick():Boolean{
        super.performClick()
        d.cue(3);d.panel="笔架"
        return true
    }
    override fun onTouchEvent(e:MotionEvent):Boolean {
        if(!d.ready || d.replay || d.task!="")return true
        val l=d.stage.layout?:return true
        val ai=e.actionIndex
        val action=e.actionMasked
        if(action==ACTION_CANCEL){guard.reset();finish(true);return true}
        if(d.sideEnabled && e.getToolType(ai)==TOOL_TYPE_STYLUS){
            if(pressed(e) && !sideMotion)sideChange(true,e.deviceId,false)
            if(!pressed(e) && !sideKey && sideHeld)sideChange(false,e.deviceId,false)
            if(sideHeld && (d.sideUndo || !d.eraser && active==null))return true
        }
        if(action==ACTION_DOWN && (pointer!=-1 || moving))finish(true)
        if(!pen && (0 until e.pointerCount).any{e.broad(it,d.density)} && !stylus(e,ai)){
            guard.reset();finish(true);return true
        }
        if(rackPointer!=-1){
            if(action==ACTION_POINTER_DOWN && stylus(e,ai)){removeCallbacks(openRack);rackPointer=-1;guard.reset()}
            else{
                val i=e.findPointerIndex(rackPointer)
                if(i<0 || e.pointerCount>1){removeCallbacks(openRack);rackPointer=-1;guard.reset();return true}
                travel=max(travel,hypot(e.getX(i)-rx,e.getY(i)-ry)/d.density)
                major=max(major,e.getTouchMajor(i)/d.density)
                if(action==ACTION_UP){
                    removeCallbacks(openRack)
                    if(Build.VERSION.SDK_INT>=33 && e.flags and FLAG_CANCELED!=0){guard.reset();rackPointer=-1;return true}
                    rackPointer=-1
                    if(e.eventTime-rt>=440 && canHoldRack()){guard.reset();performClick();return true}
                    if(e.eventTime-rt<440 && guard.accept(e.getToolType(i),e.eventTime,e.eventTime-rt,rx/d.density,ry/d.density,travel,major,near,d.devices.rack)){
                        val bottom=l.sheet.y+l.sheet.h
                        val rack=d.deskPens
                        val slot=(((ry-bottom)/(height-bottom).coerceAtLeast(1)-.056f)*rack.size/.888f).toInt().coerceIn(rack.indices)
                        val pick=rack[slot]
                        if(d.activePen==pick && d.matched==null){d.eraser=false;d.move=false;d.cue(3)}else d.quick(pick)
                    }
                }
                return true
            }
        }
        if(action==ACTION_DOWN || action==ACTION_POINTER_DOWN){
            if(pen)return true
            val isPen=stylus(e,ai)
            val tool=e.getToolType(ai)
            if(action==ACTION_DOWN && isOnRack(e.getX(ai),e.getY(ai),l)){
                rackPointer=e.getPointerId(ai);rx=e.x;ry=e.y;rt=e.eventTime;travel=0f;major=e.getTouchMajor(ai)/d.density
                rackTool=tool;removeCallbacks(openRack);postDelayed(openRack,440)
                return true
            }
            guard.reset()
            if(!isPen && e.pointerCount>=2 && !pen){
                if(e.pointerCount>2)return true
                finish(true);moving=true;gesture(e,true,l);return true
            }
            if(isPen){finish(true);penSeen=true;near=e.eventTime;d.hover=null}
            else if(e.getTouchMajor(ai)>34*d.density || (tool!=TOOL_TYPE_FINGER && tool!=TOOL_TYPE_MOUSE && !d.devices.forcedTouch()))return true
            val x=e.getX(ai)
            val y=e.getY(ai)
            val b=l.bowls.indexOfFirst{it.contains(x,y)}
            if(b<0 && !isPen && blocksFinger() && !d.move && !d.guideMode())return true
            if(b<0 && (!isPen && !d.eraser && (d.move || d.guideMode()) || l.left?.contains(x,y)==true)){
                moving=true;gesture(e,true,l);return true
            }
            if(b<0 && !l.sheet.contains(x,y))return true
            pointer=e.getPointerId(ai);pen=isPen;bath=b
            d.devices.select(e,ai)
            d.lastTool=when(e.getToolType(ai)){TOOL_TYPE_STYLUS->"Stylus";TOOL_TYPE_ERASER->"Eraser";else->"Finger"}
            if(b>=0) {
                val a=l.bowls[b]
                bx=(x-a.x)/a.w*2.32f-1.16f;by=(y-a.y)/a.h*2.32f-1.16f
                if(hypot(bx,by)>1.01f){finish(true);return true}
                lastMs=e.eventTime
                d.dip(b,bx,by,0f,0f,55f,if(pen)e.getPressure(ai) else .57f)
                val radius=hypot(bx,by)
                if(b==0 && radius>=.675f)lastInkHit=lastMs
                if(radius<1.01f)d.cue(bowlSound(b,if(b==1)waterTouch.begin(radius,lastMs) else if(radius>=.675f)8 else 1))
                postDelayed(hold,if(b==1)165L else 35L)
            }else{
                val at=d.stage.cam.map(x,y,d.page,l.sheet)
                if(at.first !in 0f..d.page.w.toFloat() || at.second !in 0f..d.page.h.toFloat()){finish();return true}
                if(!startLine(e,ai,l)){finish();return true}
                requestUnbufferedDispatch(e)
                sample(e,ai,false,l)
            }
        }else if(moving) {
            if(action==ACTION_MOVE && e.pointerCount<=2)gesture(e,false,l)
            if(action==ACTION_POINTER_UP && ai<2 || action==ACTION_UP)finish()
        }else{
            val i=e.findPointerIndex(pointer)
            if(i<0)return true
            val end=action==ACTION_UP || action==ACTION_POINTER_UP && ai==i
            if(!end && action!=ACTION_MOVE)return true
            if(bath>=0) {
                val a=l.bowls.getOrNull(bath)?:return true
                val x=(e.getX(i)-a.x)/a.w*2.32f-1.16f
                val y=(e.getY(i)-a.y)/a.h*2.32f-1.16f
                if(d.audio && !end){
                    val radius=hypot(x,y)
                    val cue=if(bath==1)waterTouch.move(radius,x-bx,y-by,(e.eventTime-lastMs).toFloat(),e.eventTime)
                    else if(radius>=.692f && hypot(bx,by)<.692f && e.eventTime-lastInkHit>200){lastInkHit=e.eventTime;8}else 0
                    if(cue!=0)d.sound.effect(bowlSound(bath,cue))
                    if(bath==1)d.sound.stir(waterTouch.level)
                }
                if(hypot(x,y)<1.08f && (bath==0 || hypot(x-bx,y-by)>.0025f))d.dip(bath,x,y,x-bx,y-by,(e.eventTime-lastMs).toFloat(),if(pen)e.getPressure(i) else .58f)
                bx=x;by=y;lastMs=e.eventTime
            }else{
                sample(e,i,end,l)
            }
            if(end){
                if(pen)near=e.eventTime
                finish(Build.VERSION.SDK_INT>=33 && e.flags and FLAG_CANCELED!=0)
                if(d.auto && d.devices.calibration<0 && !d.immersive)d.immersive=true
            }
        }
        return true
    }
}
