package studio.mojing.ink

import androidx.compose.runtime.*

// A destination is a visit, not a category or an edit. Keep the same identity
// through an editor round trip so Compose restores its lists and scroll offsets.
class Visit(val name:String,val id:Long){
    private val fields=mutableMapOf<String,Any>()
    @Suppress("UNCHECKED_CAST")
    fun <T:Any> keep(key:String,create:()->T):T=fields.getOrPut(key,create) as T
}
class DeskNavigation{
    private var next=0L
    var path by mutableStateOf<List<Visit>>(emptyList())
        private set
    var source by mutableStateOf<List<Visit>>(emptyList())
        private set
    private var tools by mutableStateOf<List<Visit>>(emptyList())
    var pickingFont by mutableStateOf(false)
    val current get()=path.lastOrNull()?.name.orEmpty()
    val live get()=(path+tools+source).map{it.id}.toSet()
    fun open(name:String){
        if(name==current)return
        pickingFont=false
        path=if(name.isEmpty())emptyList() else path+Visit(name,++next)
    }
    fun back(){if(pickingFont){pickingFont=false;return};if(path.isNotEmpty())path=path.dropLast(1)}
    fun retainSource(){source=path;tools=emptyList()}
    fun retainTools(){tools=path}
    fun restoreTools():Boolean{
        if(tools.isEmpty())return false
        path=tools;tools=emptyList();return true
    }
    fun restoreSource():Boolean{
        if(source.isEmpty())return false
        path=source;source=emptyList();tools=emptyList();return true
    }
}

@Composable fun Studio.NavigationHost(){
    val holder=androidx.compose.runtime.saveable.rememberSaveableStateHolder()
    val active=navigation.path.lastOrNull()
    val tracked=remember{mutableSetOf<Long>()}
    val live=navigation.live
    SideEffect{
        (tracked-live).forEach{holder.removeState(it)}
        tracked.clear();tracked.addAll(live)
    }
    if(active!=null && active.name!="纸笺" && active.name!="随身笔墨" && active.name!="碟边换洗"){
        key(active.id){holder.SaveableStateProvider(active.id){Panels(this@NavigationHost)}}
    }
}
