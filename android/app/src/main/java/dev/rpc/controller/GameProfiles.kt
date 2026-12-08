package dev.rpc.controller

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import androidx.lifecycle.*
import kotlinx.coroutines.*
import org.json.JSONObject
import java.util.UUID
import kotlin.math.*

@Composable fun ProfilesPanel(remote:Remote){
 val hub=LocalProfileHub.current?:return;val revision=hub.revision;val context=LocalContext.current;val scope=rememberCoroutineScope()
 var profiles by remember(revision){mutableStateOf(savedProfiles(remote))};var message by remember{mutableStateOf("")};var exported by remember{mutableStateOf<GameProfile?>(null)};var removing by remember{mutableStateOf<GameProfile?>(null)}
 fun edit(profile:GameProfile){hub.session=ProfileSession(profile,true)}
 val import=rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()){uri->if(uri!=null)scope.launch{runCatching{withContext(Dispatchers.IO){val input=context.contentResolver.openInputStream(uri)?:error("Не удалось открыть профиль");val bytes=input.use{readRpcBytes(it,256_000)};require(bytes.size<256_000){"Файл профиля слишком большой"};val profile=GameProfile.read(JSONObject(String(bytes))).copy(id=UUID.randomUUID().toString());saveProfile(remote,profile)};hub.revision++}.onFailure{message=it.message.orEmpty()}}}
 val export=rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")){uri->val profile=exported;if(uri!=null&&profile!=null)scope.launch(Dispatchers.IO){runCatching{context.contentResolver.openOutputStream(uri)?.use{it.write(profile.json().toString(2).toByteArray())}}}}
 LazyColumn(Modifier.fillMaxSize(),contentPadding=PaddingValues(20.dp,8.dp,20.dp,110.dp),verticalArrangement=Arrangement.spacedBy(14.dp)){
  item{FeatureHeading("Игровые профили");Spacer(Modifier.height(12.dp));Text("Играйте поверх стрима или используйте телефон как отдельный контроллер.",style=MaterialTheme.typography.bodyMedium,color=MaterialTheme.colorScheme.onSurfaceVariant)}
  item{Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){FeatureButton(onClick={edit(GameProfile())}){FeatureIcon(Icons.Outlined.Add,null);Spacer(Modifier.width(6.dp));Text("Создать")};FeatureButton(primary=false,onClick={import.launch(arrayOf("application/json","text/*","application/octet-stream"))}){Text("Импорт")}}}
  if(message.isNotBlank())item{RpcNotice(message,{message=""})}
  if(profiles.isNotEmpty())item{Text("Мои раскладки",style=MaterialTheme.typography.titleMedium)}
  items(profiles,key={it.id}){profile->FeatureCard(Modifier.fillMaxWidth()){
   Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){Column(Modifier.weight(1f)){Text(profile.name,style=MaterialTheme.typography.titleLarge);Text("${profile.controls.size} элементов · ${if(profile.stream)"со стримом"else"без стрима"}",style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)};FeatureIconButton(onClick={edit(profile)}){FeatureIcon(Icons.Outlined.Edit,"Редактировать ${profile.name}")}}
   Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(6.dp)){FeatureButton(onClick={hub.session=ProfileSession(profile,false)},enabled=remote.state.collectAsState().value.connected){Text("Играть")};TextButton(onClick={exported=profile;export.launch(profile.name.replace(Regex("[^\\p{L}\\p{N} _-]"),"_")+".rpc.json")}){Text("Экспорт")};Spacer(Modifier.weight(1f));FeatureIconButton(onClick={removing=profile}){FeatureIcon(Icons.Outlined.DeleteOutline,"Удалить ${profile.name}")}}
  }}
  item{Text("Готовые основы",style=MaterialTheme.typography.titleMedium)}
  items(gamePresets(),key={it.id}){preset->FeatureCard(Modifier.fillMaxWidth()){
   Text(preset.name,style=MaterialTheme.typography.titleLarge);Text(when(preset.id){"preset-fps"->"Стик WASD, обзор мышью, стрельба и прыжок";"preset-racing"->"Наклоны телефона, газ, тормоз и ручник";else->"Тачпад, кнопки мыши и громкость"},color=MaterialTheme.colorScheme.onSurfaceVariant)
   Row{FeatureButton(onClick={hub.session=ProfileSession(preset,false)},enabled=remote.state.collectAsState().value.connected){Text("Играть")};TextButton(onClick={edit(preset.copy(id=UUID.randomUUID().toString()))}){Text("Настроить под себя")}}
  }}
 }
 removing?.let{profile->RpcAlert(title="Удалить раскладку?",message=profile.name,confirmLabel="Удалить",onDismiss={removing=null},destructive=true,onConfirm={scope.launch(Dispatchers.IO){remote.writeVault("profiles-v1.json",org.json.JSONArray(savedProfiles(remote).filter{it.id!=profile.id}.map{it.json()}).toString());withContext(Dispatchers.Main){removing=null;hub.revision++}}})}

}

@OptIn(ExperimentalMaterial3Api::class)
@Composable internal fun ProfileSessionOverlay(remote:Remote,hub:ProfileHub){
 val session=hub.session?:return;val context=LocalContext.current;val scope=rememberCoroutineScope();val state by remote.state.collectAsState();val activity=context as android.app.Activity
 var profile by remember(session.profile.id,session.editing){mutableStateOf(session.profile)};var saved by remember(session){mutableStateOf(session.profile)};var foreground by remember{mutableStateOf(true)};var editor by remember(session){mutableStateOf(session.editing)};var selected by remember{mutableStateOf<GameControl?>(null)};var add by remember{mutableStateOf(false)};var settings by remember{mutableStateOf(false)};var discard by remember{mutableStateOf(false)};var message by remember{mutableStateOf("")};var calibration by remember{mutableIntStateOf(0)}
 val engine=remember(session){ProfileInput{binding,down->if(binding.mouse)remote.send("button","button" to binding.code,"down" to down)else remote.send("key","vk" to binding.code,"down" to down)}}
 val motions=remember{mutableMapOf<String,Offset>()};val lifecycle=androidx.lifecycle.compose.LocalLifecycleOwner.current.lifecycle
 fun release(){engine.release();motions.clear();remote.release()}
 fun close(){release();hub.session=null}
 fun back(){if(profile!=saved)discard=true else close()}
 BackHandler{back()};KeyboardOrientation(true);StreamImmersive(true)
 DisposableEffect(session){val previous=remote.viewing;remote.viewing=profile.stream;onDispose{engine.release();motions.clear();remote.release();remote.viewing=previous}}
 LaunchedEffect(profile.stream){remote.viewing=profile.stream}
 DisposableEffect(lifecycle,editor){val observer=LifecycleEventObserver{_,event->if(event==Lifecycle.Event.ON_STOP){foreground=false;release()}else if(event==Lifecycle.Event.ON_START){foreground=true}};lifecycle.addObserver(observer);onDispose{lifecycle.removeObserver(observer);release()}}
 val releaseGeneration by remote.releaseGeneration.collectAsState()
 LaunchedEffect(state.connected,editor){release();if(!state.connected&&!editor)message="Соединение потеряно. Управление отпущено."}
 LaunchedEffect(releaseGeneration){engine.release();motions.clear()}
 LaunchedEffect(engine){while(isActive){if(!editor&&state.connected&&foreground){val delta=motions.values.fold(Offset.Zero){a,b->a+b};if(delta.getDistance()>.05f)remote.send("move","x" to (delta.x*16*remote.sensitivity.value).roundToInt(),"y" to (delta.y*16*remote.sensitivity.value).roundToInt())};delay(16)}}
 val source=com.kyant.backdrop.backdrops.rememberLayerBackdrop()
 CompositionLocalProvider(LocalBackdrop provides source,LocalGlassRenderCache provides null){
 Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).pointerInput(Unit){detectTapGestures(onTap={})}){
  Box(Modifier.fillMaxSize().rpcBackdropSource()){if(profile.stream&&state.bitmap!=null)StreamViewport(remote,state,false,0,Modifier.fillMaxSize())else if(LocalRpcLook.current.glassy)GlassWallpaper(remote,Modifier.fillMaxSize())}
  Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.displayCutout)){
   Row(Modifier.fillMaxWidth().height(44.dp).background(if(editor)MaterialTheme.colorScheme.surface.copy(alpha=.9f)else Color.Transparent).padding(horizontal=8.dp),verticalAlignment=Alignment.CenterVertically){
    FeatureIconButton(onClick={back()}){FeatureIcon(Icons.Outlined.Close,"Закрыть раскладку")};Text(profile.name,Modifier.weight(1f),maxLines=1,overflow=TextOverflow.Ellipsis,style=MaterialTheme.typography.titleMedium)
    if(editor){FeatureIconButton(onClick={add=true},enabled=profile.controls.size<40){FeatureIcon(Icons.Outlined.Add,"Добавить элемент")};FeatureIconButton(onClick={settings=true}){FeatureIcon(Icons.Outlined.Settings,"Настройки раскладки")};TextButton(onClick={scope.launch{try{val target=if(profile.id.startsWith("preset-"))profile.copy(id=UUID.randomUUID().toString())else profile;withContext(Dispatchers.IO){saveProfile(remote,target)};profile=target;hub.revision++;saved=target;message="Раскладка сохранена"}catch(e:Exception){message=e.message.orEmpty()}}}){Text("Сохранить")};TextButton(onClick={release();editor=false}){Text("Проверить")}}
    else{FeatureIconButton(onClick={calibration++}){FeatureIcon(Icons.Outlined.ScreenRotation,"Откалибровать наклон")};FeatureIconButton(onClick={release();editor=true}){FeatureIcon(Icons.Outlined.Edit,"Редактор")};FeatureIconButton(onClick={release()}){FeatureIcon(Icons.Outlined.BackHand,"Отпустить управление")}}
   }
   if(message.isNotBlank())RpcNotice(message,{message=""},Modifier.padding(horizontal=12.dp,vertical=6.dp))
   BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()){
    val density=LocalDensity.current;val width=with(density){maxWidth.toPx()};val height=with(density){maxHeight.toPx()}
    if(editor&&profile.controls.isEmpty())Text("Добавьте элементы кнопкой +, затем разместите их на экране.",Modifier.align(Alignment.Center).background(MaterialTheme.colorScheme.surface.copy(alpha=.8f),RoundedCornerShape(12.dp)).padding(16.dp))
    profile.controls.forEach{control->key(control.id){val current by rememberUpdatedState(control)
     var modifier=Modifier.offset{IntOffset((width*control.x).roundToInt(),(height*control.y).roundToInt())}.width(maxWidth*control.w).height(maxHeight*control.h)
     if(editor)modifier=modifier.border(1.dp,MaterialTheme.colorScheme.primary,RoundedCornerShape(16.dp)).pointerInput(control.id,width,height){detectDragGestures(onDrag={change,delta->change.consume();val c=current;profile=profile.copy(controls=profile.controls.map{if(it.id==c.id)c.copy(x=(c.x+delta.x/width).coerceIn(0f,1f-c.w),y=(c.y+delta.y/height).coerceIn(0f,1f-c.h))else it})})}.clickable{selected=current}
     ProfileControl(remote,current,modifier,editor||!state.connected||!foreground,engine,motions,calibration)
    }}
   }
  }
 }
 }
 if(add)RpcSheet("Добавить элемент",{add=false}){
  listOf("button" to "Кнопка","stick" to "Джойстик","slider" to "Слайдер","toggle" to "Переключатель","touchpad" to "Тачпад","tilt" to "Наклоны телефона").forEach{(type,label)->
   val choose={val c=GameControl(type=type,label=label,w=if(type in listOf("stick","touchpad")) .22f else .12f,h=if(type in listOf("stick","touchpad")) .45f else .2f,action=when(type){"stick"->"wasd";"slider"->"volume";"touchpad"->"mouse";"tilt"->"ad";else->"SPACE"});profile=profile.copy(controls=profile.controls+c);selected=c;add=false}
   if(LocalRpcLook.current.glassy)GRow(label,onClick=choose)else ListItem(headlineContent={Text(label)},modifier=Modifier.clickable(onClick=choose))
  }
 }
 selected?.let{c->ControlEditor(c,{selected=null},{next->profile=profile.copy(controls=profile.controls.map{if(it.id==c.id)next else it});selected=null},{profile=profile.copy(controls=profile.controls.filter{it.id!=c.id});selected=null})}
 if(settings)RpcSheet("Настройки раскладки",{settings=false}){
  FeatureField(profile.name,{profile=profile.copy(name=it.take(64))},Modifier.fillMaxWidth(),label={Text("Название")})
  Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){Text("Экран компьютера",Modifier.weight(1f));FeatureSwitch(profile.stream,{profile=profile.copy(stream=it)})}
  Text("Действия клавиш можно переназначить в самой игре.",style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
 }

 if(discard)RpcAlert(title="Выйти из редактора?",message="Несохранённые изменения будут потеряны.",confirmLabel="Выйти",cancelLabel="Остаться",onDismiss={discard=false},onConfirm={discard=false;close()})
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable private fun ControlEditor(control:GameControl,onClose:()->Unit,onSave:(GameControl)->Unit,onDelete:()->Unit){
 var c by remember(control){mutableStateOf(control)};var error by remember{mutableStateOf("")}
 RpcSheet("Настройка элемента",onClose){
  FeatureField(c.label,{c=c.copy(label=it.take(64))},Modifier.fillMaxWidth(),label={Text("Подпись")},singleLine=true)
  when(c.type){
   "button","toggle"->{FeatureField(c.action,{c=c.copy(action=it)},Modifier.fillMaxWidth(),label={Text("Клавиша или сочетание")},supportingText={Text("Например: Space, Ctrl+S, F1. Мышь: LMB, RMB, MMB.")},singleLine=true)}
   "stick"->{Text("Действие стика");FeatureOptions(listOf("wasd" to "WASD","arrows" to "Стрелки","mouse" to "Мышь"),c.action){c=c.copy(action=it)}}
   "tilt"->{Text("Наклон влево / вправо");FeatureOptions(listOf("ad" to "A / D","arrows" to "← / →","mouse" to "Мышь"),c.action){c=c.copy(action=it)}}
   "slider"->{Text("Действие слайдера");FeatureOptions(listOf("volume" to "Звук","wheel" to "Колесо","key" to "Клавиша"),if(c.action.startsWith("key:"))"key"else c.action){c=c.copy(action=if(it=="key")"key:W"else it)};if(c.action.startsWith("key:"))FeatureField(c.action.removePrefix("key:"),{c=c.copy(action="key:$it")},Modifier.fillMaxWidth(),label={Text("Зажать при значении выше 10 %")})}
   "touchpad"->Text("Перемещение мыши; касание — левая кнопка")
  }
  Text("Ширина: ${(c.w*100).roundToInt()} %");FeatureSlider(c.w,{c=c.copy(w=it,x=c.x.coerceAtMost(1f-it))},valueRange=.06f.. .9f)
  Text("Высота: ${(c.h*100).roundToInt()} %");FeatureSlider(c.h,{c=c.copy(h=it,y=c.y.coerceAtMost(1f-it))},valueRange=.1f.. .95f)
  Text("Непрозрачность");FeatureSlider(c.opacity,{c=c.copy(opacity=it)},valueRange=.1f..1f)
  if(error.isNotEmpty())RpcNotice(error,{error=""})
  Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween){TextButton(onClick=onDelete){Text("Удалить")};FeatureButton(onClick={runCatching{if(c.type in listOf("button","toggle")||c.type=="slider"&&c.action.startsWith("key:"))require(profileKeys(c.action.removePrefix("key:")).isNotEmpty()){ "Укажите клавишу" };onSave(c)}.onFailure{error=it.message.orEmpty()}}){Text("Готово")}}
 }
}

@Composable private fun ProfileControl(remote:Remote,c:GameControl,modifier:Modifier,disabled:Boolean,engine:ProfileInput,motions:MutableMap<String,Offset>,calibration:Int){
 var pressed by remember{mutableStateOf(false)};var position by remember{mutableStateOf(Offset.Zero)};var value by remember(c.action){mutableFloatStateOf(if(c.action.startsWith("key:"))0f else 50f)};var changed by remember{mutableStateOf(false)};var sensorError by remember{mutableStateOf(false)}
 val scope=rememberCoroutineScope();val context=LocalContext.current;val colors=MaterialTheme.colorScheme
 DisposableEffect(c.id){onDispose{engine.set(c.id,emptySet());motions.remove(c.id)}}
 val generation by remote.releaseGeneration.collectAsState()
 DisposableEffect(disabled,calibration,generation){pressed=false;position=Offset.Zero;onDispose{engine.set(c.id,emptySet());motions.remove(c.id)}}
 DisposableEffect(c.type,c.action,disabled,calibration){
  var sensor:SensorManager?=null;var listener:SensorEventListener?=null
  if(c.type=="tilt"&&!disabled){sensor=context.getSystemService(Context.SENSOR_SERVICE) as SensorManager;val gravity=sensor.getDefaultSensor(Sensor.TYPE_GRAVITY);sensorError=gravity==null;var baseline:Float?=null
   listener=object:SensorEventListener{override fun onAccuracyChanged(s:Sensor?,a:Int){};override fun onSensorChanged(event:SensorEvent){val rotation=(context as android.app.Activity).display?.rotation?:0;val axis=if(rotation==1)event.values[1] else if(rotation==3)-event.values[1]else event.values[0];if(baseline==null)baseline=axis;val delta=((axis-baseline!!)/4.5f).coerceIn(-1f,1f);position=Offset(delta,0f);if(c.action=="mouse")motions[c.id]=Offset(delta,0f)else engine.set(c.id,if(abs(delta)<.2f)emptySet()else setOf(ProfileBinding(if(delta<0)if(c.action=="arrows")37 else 65 else if(c.action=="arrows")39 else 68)))}}
   if(gravity!=null)sensor.registerListener(listener,gravity,SensorManager.SENSOR_DELAY_GAME)
  }
  onDispose{if(listener!=null)sensor?.unregisterListener(listener);engine.set(c.id,emptySet());motions.remove(c.id)}
 }
 LaunchedEffect(c.id,c.action,disabled){if(c.type=="slider"&&c.action=="volume"&&!disabled){runCatching{remote.request("system_volume")}.onSuccess{if(!changed)value=it.optDouble("volume",50.0).toFloat()}}}
 LaunchedEffect(value){if(c.type=="slider"&&c.action=="volume"&&changed&&!disabled){delay(80);runCatching{remote.request("system_volume","volume" to value.toInt())}}}
 val shape=if(c.type=="stick")CircleShape else RoundedCornerShape(18.dp)
 var input=modifier
 if(!disabled)input=when(c.type){
  "button"->input.pointerInput(c.action){detectTapGestures(onPress={pressed=true;engine.set(c.id,profileKeys(c.action));try{tryAwaitRelease()}finally{engine.set(c.id,emptySet());pressed=false}})}
  "toggle"->input
  "stick"->input.pointerInput(c.action){detectDragGestures(onDragStart={p->pressed=true;val half=Offset(size.width/2f,size.height/2f);val delta=(p-half)/(min(size.width,size.height)/2f);position=delta;if(c.action=="mouse")motions[c.id]=delta else engine.set(c.id,stickKeys(c.action,delta.x,delta.y))},onDrag={change,_->change.consume();val half=Offset(size.width/2f,size.height/2f);val delta=(change.position-half)/(min(size.width,size.height)/2f);val bounded=if(delta.getDistance()>1f)delta/delta.getDistance()else delta;position=bounded;if(c.action=="mouse")motions[c.id]=bounded else engine.set(c.id,stickKeys(c.action,bounded.x,bounded.y))},onDragEnd={pressed=false;position=Offset.Zero;engine.set(c.id,emptySet());motions.remove(c.id)},onDragCancel={pressed=false;position=Offset.Zero;engine.set(c.id,emptySet());motions.remove(c.id)})}
  "touchpad"->input.pointerInput(c.id){detectTapGestures(onTap={remote.click()})}.pointerInput(c.id){detectDragGestures{change,delta->change.consume();remote.send("move","x" to (delta.x*remote.sensitivity.value).roundToInt(),"y" to (delta.y*remote.sensitivity.value).roundToInt())}}
  else->input
 }else input
 Box(input,contentAlignment=Alignment.Center){
  val update:(Float)->Unit={next->val previous=value;value=next;changed=true;if(c.action=="wheel")remote.send("scroll","delta" to ((next-previous)*24).roundToInt());if(c.action.startsWith("key:"))engine.set(c.id,if(next>10f)runCatching{profileKeys(c.action.removePrefix("key:"))}.getOrDefault(emptySet())else emptySet())}
  val toggle:(Boolean)->Unit={next->pressed=next;engine.set(c.id,if(next)profileKeys(c.action)else emptySet())}
  if(LocalRpcLook.current.glassy)GlassyControllerFace(c,pressed,position,sensorError,disabled,value,update,{if(c.action=="wheel")value=50f},toggle)
  else MaterialControllerFace(c,pressed,position,sensorError,disabled,value,update,{if(c.action=="wheel")value=50f},toggle)
 }
}

@Composable internal fun ProfilePicker(remote:Remote,onClose:()->Unit){
 val hub=LocalProfileHub.current?:return
 RpcSheet("Выбрать раскладку",onClose){
  (savedProfiles(remote)+gamePresets()).forEach{profile->val select={onClose();hub.session=ProfileSession(profile,false)}
   if(LocalRpcLook.current.glassy){GRow(profile.name,icon=Icons.Outlined.SportsEsports,onClick=select);GSeparator()}
   else ListItem(headlineContent={Text(profile.name)},supportingContent={Text(if(profile.stream)"С экраном ПК"else"Отдельный контроллер")},leadingContent={Icon(Icons.Outlined.SportsEsports,null)},modifier=Modifier.clickable(onClick=select))
  }
 }
}
