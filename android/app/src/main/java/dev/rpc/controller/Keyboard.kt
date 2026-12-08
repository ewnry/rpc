package dev.rpc.controller
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.*
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.*

private data class Key(val vk:Int,val text:String,val units:Float=1f)
@Composable fun Keyboard(remote:Remote,s:RemoteState){
 val touchpad by remote.keyboardTouchpad.collectAsState()
 var pressed by remember{mutableStateOf(setOf<Int>())};val generation by remote.releaseGeneration.collectAsState();LaunchedEffect(generation){pressed=emptySet()}
 var navigation by remember{mutableStateOf(false)}
 val config=LocalConfiguration.current
 val landscape=config.orientation==android.content.res.Configuration.ORIENTATION_LANDSCAPE
 val rows=listOf(
  listOf(Key(27,"Esc"))+ (112..123).map{Key(it,"F${it-111}")},
  listOf(Key(192,"`"))+(49..57).map{Key(it,(it-48).toString())}+listOf(Key(48,"0"),Key(189,"−"),Key(187,"="),Key(8,"Backspace",2f)),
  listOf(Key(9,"Tab",1.5f))+"QWERTYUIOP".map{Key(it.code,it.toString())}+listOf(Key(219,"["),Key(221,"]"),Key(220,"\\",1.5f)),
  listOf(Key(20,"Caps",1.75f))+"ASDFGHJKL".map{Key(it.code,it.toString())}+listOf(Key(186,";"),Key(222,"'"),Key(13,"Enter",2.25f)),
  listOf(Key(160,"Shift",2.25f))+"ZXCVBNM".map{Key(it.code,it.toString())}+listOf(Key(188,","),Key(190,"."),Key(191,"/"),Key(161,"Shift",2.75f)),
  listOf(Key(162,"Ctrl",1.25f),Key(91,"Win",1.25f),Key(164,"Alt",1.25f),Key(32,"",6.25f),Key(165,"Alt",1.25f),Key(92,"Win",1.25f),Key(93,"Menu",1.25f),Key(163,"Ctrl",1.25f))
 )
 BoxWithConstraints(Modifier.fillMaxWidth().then(if(landscape)Modifier.fillMaxHeight()else Modifier).then(if(LocalRpcLook.current.glassy)Modifier.rpcChrome(RoundedCornerShape(18.dp)).padding(8.dp)else Modifier)){
  val keyboardWidth=if(landscape)maxWidth else maxOf(maxWidth,850.dp)
  val height=if(landscape)((maxHeight-25.dp)/6f).coerceAtLeast(28.dp) else 52.dp
  Row(Modifier.horizontalScroll(rememberScrollState()).width(keyboardWidth),horizontalArrangement=Arrangement.spacedBy(10.dp)){
  Column(Modifier.width(keyboardWidth*0.8f),verticalArrangement=Arrangement.spacedBy(5.dp)){
   rows.forEachIndexed{rowIndex,row->Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(5.dp)){
    row.forEach{key->
     val label=if(key.vk in 48..90||key.vk in 186..222)s.keyboard.optJSONObject("labels")?.optString(key.vk.toString(),key.text)?:key.text else key.text
     Surface(shape=RoundedCornerShape(8.dp),color=if(key.vk in pressed)MaterialTheme.colorScheme.primary else if(LocalRpcLook.current.glassy)MaterialTheme.colorScheme.onSurface.copy(alpha=.065f) else MaterialTheme.colorScheme.surfaceContainerHighest,contentColor=if(key.vk in pressed)MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,modifier=Modifier.weight(key.units).height(height).physicalKey(remote,key.vk){down->pressed=if(down)pressed+key.vk else pressed-key.vk}){
      Box(Modifier.padding(horizontal=2.dp),contentAlignment=Alignment.Center){if(LocalRpcLook.current.glassy)GText(label,size=14,color=if(key.vk in pressed)MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface)else Text(label,style=MaterialTheme.typography.labelLarge,maxLines=1)}
     }
    }
   }}
  }
  if(touchpad)KeyboardTouchpad(remote,Modifier.width(keyboardWidth*0.2f-10.dp).height(height*6+25.dp))else Column(Modifier.width(keyboardWidth*0.2f-10.dp),verticalArrangement=Arrangement.spacedBy(5.dp)){
   val nav=listOf(listOf(Key(44,"PrtSc"),Key(145,"Scroll"),Key(19,"Pause")),listOf(Key(45,"Ins"),Key(36,"Home"),Key(33,"PgUp")),listOf(Key(46,"Del"),Key(35,"End"),Key(34,"PgDn")),emptyList(),listOf(Key(0,""),Key(38,"↑"),Key(0,"")),listOf(Key(37,"←"),Key(40,"↓"),Key(39,"→")))
   nav.forEach{row->Row(Modifier.fillMaxWidth().height(height),horizontalArrangement=Arrangement.spacedBy(5.dp)){if(row.isEmpty())Spacer(Modifier.fillMaxWidth())else row.forEach{key->if(key.vk==0)Spacer(Modifier.weight(1f))else Surface(shape=RoundedCornerShape(8.dp),color=if(key.vk in pressed)MaterialTheme.colorScheme.primary else if(LocalRpcLook.current.glassy)MaterialTheme.colorScheme.onSurface.copy(alpha=.065f)else MaterialTheme.colorScheme.surfaceContainerHighest,contentColor=if(key.vk in pressed)MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,modifier=Modifier.weight(1f).fillMaxHeight().physicalKey(remote,key.vk){down->pressed=if(down)pressed+key.vk else pressed-key.vk}){Box(contentAlignment=Alignment.Center){Text(key.text,style=MaterialTheme.typography.labelSmall,maxLines=1)}}}}}
  }
  }
 }
}

/** Pending presses do not consume movement, so horizontalScroll can claim a swipe. */
private fun Modifier.physicalKey(remote:Remote,vk:Int,pressed:(Boolean)->Unit):Modifier=
 semantics(mergeDescendants=true){role=Role.Button;onClick{remote.tapKey(vk);true}}.pointerInput(vk){
 awaitEachGesture {
  val first=awaitFirstDown(requireUnconsumed=false);val id=first.id
  var cancelled=false;var lifted=false;var held=false
  pressed(true)
  try{
   val ended=withTimeoutOrNull(350L){
    while(true){
     val event=awaitPointerEvent();val own=event.changes.find{it.id==id}
     if(own==null||own.isConsumed){cancelled=true;break}
     if((own.position-first.position).getDistance()>viewConfiguration.touchSlop){cancelled=true;break}
     if(!own.pressed){own.consume();lifted=true;break}
    };true
   }
   if(ended==null&&!cancelled){
    held=true;remote.send("key","vk" to vk,"down" to true)
    while(true){val event=awaitPointerEvent();val own=event.changes.find{it.id==id}?:break;if(own.isConsumed)break;own.consume();if(!own.pressed)break}
   }else if(lifted&&!cancelled)remote.tapKey(vk)
  }finally{if(held)remote.send("key","vk" to vk,"down" to false);pressed(false)}
 }
}
