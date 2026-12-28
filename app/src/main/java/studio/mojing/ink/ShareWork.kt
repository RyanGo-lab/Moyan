package studio.mojing.ink

import android.content.ClipData
import android.content.Intent
import android.net.Uri
import androidx.core.content.FileProvider
import androidx.compose.runtime.*
import androidx.compose.foundation.layout.*
import androidx.compose.ui.*
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.*
import org.json.JSONObject
import java.io.File

enum class SendTo { WECHAT, SYSTEM }

internal fun imageSend(uri:Uri,wechat:Boolean)=Intent(Intent.ACTION_SEND).apply{
    type="image/png"
    putExtra(Intent.EXTRA_STREAM,uri)
    clipData=ClipData.newRawUri("墨砚作品",uri)
    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    if(wechat)setPackage("com.tencent.mm")
}

internal fun Studio.sendImage(file:File,to:SendTo){
    if(host.isFinishing || host.isDestroyed)return
    runCatching{
        val uri=FileProvider.getUriForFile(host,host.packageName+".sharedworks",file)
        if(to==SendTo.WECHAT){
            try{
                host.startActivity(imageSend(uri,true))
                return
            }catch(_:android.content.ActivityNotFoundException){
                message("未找到可用的微信，已打开系统分享")
            }catch(_:SecurityException){message("微信未接受图片，已打开系统分享")}
        }
        host.startActivity(Intent.createChooser(imageSend(uri,false),"分享作品"))
    }.onFailure{message("无法打开分享，请先保存成品")}
}

internal fun Studio.mountFor(key:Long):MountStyle?=runCatching{
    val v=JSONObject(prefs.getString("mount.$key",null)?:return null)
    MountStyle(v.getInt("kind").coerceIn(0,mounts.lastIndex),v.getString("name"),v.getString("seal"),v.getInt("flags"))
}.getOrNull()
internal fun Studio.saveMount(key:Long,style:MountStyle){
    signatures.keep(Imprint(style.name,style.seal,style.flags))
    val data=JSONObject().put("name",style.name).put("seal",style.seal)
        .put("flags",style.flags).put("kind",style.kind)
    prefs.edit().putString("mount.$key",data.toString()).apply()
}
@Composable fun AlbumMount(d:Studio){
    val record=d.album.focus?:return
    var work by remember(record.id){mutableStateOf<Work?>(null)}
    var failed by remember(record.id){mutableStateOf(false)}
    LaunchedEffect(record.id){
        work=if(record.id==d.id && !d.protectedWork(record.id))d.work else withContext(Dispatchers.IO){
            runCatching{d.store.existingWork(record.id)}.getOrNull()?.takeIf{it.id==record.id}
        }
        failed=work==null
    }
    val w=work
    if(w!=null)MountPanel(d,w)
    else Box(Modifier.fillMaxSize(),contentAlignment=Alignment.Center){
        Label(if(failed)"原作读取失败，请返回重试" else "正在取卷",17,linen)
    }
}
