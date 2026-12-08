package dev.rpc.controller

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Base64
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.sp
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.lifecycle.*
import kotlinx.coroutines.*
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID


@Composable internal fun FeatureHeading(title:String){if(LocalRpcLook.current.glassy)GText(title,size=34,weight=FontWeight.Bold,maxLines=2)else Text(title,style=MaterialTheme.typography.headlineMedium)}
@Composable internal fun FeatureIcon(imageVector:ImageVector,contentDescription:String?,modifier:Modifier=Modifier,tint:Color=LocalContentColor.current){if(LocalRpcLook.current.glassy)GSymbol(imageVector,contentDescription,modifier,tint=tint)else Icon(imageVector,contentDescription,modifier,tint=tint)}
@Composable internal fun FeatureButton(onClick:()->Unit,modifier:Modifier=Modifier,enabled:Boolean=true,primary:Boolean=true,content:@Composable RowScope.()->Unit){
 if(!LocalRpcLook.current.glassy){if(primary)Button(onClick,modifier,enabled=enabled,content=content)else FilledTonalButton(onClick,modifier,enabled=enabled,content=content);return}
 val colors=MaterialTheme.colorScheme;val shape=RoundedCornerShape(24.dp)
 Box(modifier.heightIn(min=44.dp).rpcChrome(shape).background(if(primary)colors.primary.copy(alpha=if(enabled).72f else .18f)else Color.Transparent,shape).clip(shape).clickable(enabled=enabled,onClick=onClick).padding(horizontal=18.dp,vertical=11.dp),contentAlignment=Alignment.Center){CompositionLocalProvider(LocalContentColor provides (if(enabled){if(primary)colors.onPrimary else colors.onSurface}else colors.onSurfaceVariant),LocalTextStyle provides MaterialTheme.typography.labelLarge.copy(fontFamily=GlassFont,fontSize=16.sp)){Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(5.dp),content=content)}}
}
@Composable internal fun FeatureTextEditor(value:String,onChange:(String)->Unit,hint:String,modifier:Modifier=Modifier){
 if(!LocalRpcLook.current.glassy){OutlinedTextField(value,onChange,modifier,label={Text(hint)},minLines=3,maxLines=7);return}
 Box(modifier.background(MaterialTheme.colorScheme.onSurface.copy(alpha=.055f),RoundedCornerShape(14.dp)).border(.5.dp,MaterialTheme.colorScheme.onSurface.copy(alpha=.15f),RoundedCornerShape(14.dp)).padding(14.dp)){
 BasicTextField(value,onChange,Modifier.fillMaxWidth().heightIn(min=96.dp,max=220.dp),textStyle=TextStyle(fontFamily=GlassFont,fontSize=17.sp,color=MaterialTheme.colorScheme.onSurface),cursorBrush=SolidColor(MaterialTheme.colorScheme.primary),decorationBox={field->if(value.isEmpty())GText(hint,secondary=true,maxLines=2);field()})
 }
}
internal fun featureError(error:Throwable):String=when(error){is kotlinx.coroutines.TimeoutCancellationException->"Компьютер не ответил. Обновите RPC на ПК и повторите попытку.";else->error.message?.takeUnless{it.contains("Timed out waiting")||it=="No connection"}?:"Не удалось связаться с компьютером. Проверьте подключение."}

@Composable internal fun FeatureCard(modifier:Modifier=Modifier,content:@Composable ColumnScope.()->Unit){
 val glass=LocalRpcLook.current.glassy;val shape=RoundedCornerShape(if(glass)24.dp else 16.dp)
 Surface(modifier.then(if(glass)Modifier.rpcChrome(shape)else Modifier),shape=shape,color=if(glass)Color.Transparent else MaterialTheme.colorScheme.surfaceContainerLow){Column(Modifier.padding(16.dp),verticalArrangement=Arrangement.spacedBy(10.dp),content=content)}
}
@OptIn(ExperimentalMaterial3Api::class)
@Composable fun ClipboardPanel(remote:Remote){
 val context=LocalContext.current;val clipboard=remember{context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager};val scope=rememberCoroutineScope()
 var local by remember{mutableStateOf(runCatching{val a=JSONArray(remote.readVault("clipboard-v1.json")?:"[]");(0 until a.length()).map{a.getJSONObject(it)}}.getOrDefault(emptyList()))}
 var pc by remember{mutableStateOf(listOf<JSONObject>())};var tab by remember{mutableIntStateOf(0)};var query by remember{mutableStateOf("")};var text by remember{mutableStateOf("")};var busy by remember{mutableStateOf(false)};var message by remember{mutableStateOf("")};var enabled by remember{mutableStateOf(true)};var selected by remember{mutableStateOf<JSONObject?>(null)};var composer by remember{mutableStateOf(false)};var previews by remember{mutableStateOf<Job?>(null)}
 fun persist(entries:List<JSONObject>){local=entries;remote.writeVaultLater("clipboard-v1.json",JSONArray(entries).toString())}
 fun keep(entry:JSONObject){val copy=JSONObject(entry.toString());val kind=copy.optString("kind");val identity=if(kind=="text")copy.optString("text")else copy.optString("image");if(identity.isEmpty())return;val old=local.firstOrNull{it.optString("kind")==kind&&(if(kind=="text")it.optString("text")else it.optString("image"))==identity};copy.put("id",old?.optString("id")?:UUID.randomUUID().toString()).put("time",System.currentTimeMillis()).put("pinned",old?.optBoolean("pinned")?:false)
  val next=listOf(copy)+local.filter{it.optString("id")!=copy.optString("id")};val pinned=next.filter{it.optBoolean("pinned")};val recent=next.filterNot{it.optBoolean("pinned")};var bytes=0;persist((pinned+recent).filter{bytes+=it.toString().length;bytes<=24_000_000}.take(100))
 }
 suspend fun refresh(){busy=true;try{val result=remote.request("clipboard_history");enabled=result.optBoolean("enabled");val list=result.getJSONArray("entries");pc=(0 until list.length()).map{list.getJSONObject(it)};previews?.cancel();val images=pc.filter{it.optString("kind")=="image"}.map{it.getString("id")};previews=scope.launch{for(id in images){ensureActive();runCatching{remote.request("clipboard_preview","id" to id)}.onSuccess{preview->pc=pc.map{if(it.optString("id")==id)JSONObject(it.toString()).put("thumbnail",preview.optString("image"))else it}}}};message=result.optString("warning").takeUnless{it=="null"}.orEmpty()}catch(e:Exception){message=featureError(e)}finally{busy=false}}
 fun task(block:suspend()->Unit){scope.launch{busy=true;try{block()}catch(e:CancellationException){throw e}catch(e:Exception){message=featureError(e)}finally{busy=false}}}
 fun fromPhone(){val clip=clipboard.primaryClip?:return;val item=clip.getItemAt(0);val uri=item.uri
  if(uri!=null&&context.contentResolver.getType(uri)?.startsWith("image/")==true){task{val bytes=withContext(Dispatchers.IO){context.contentResolver.openInputStream(uri)?.use{readRpcBytes(it,16_000_000)}}?:error("Не удалось открыть изображение");require(bytes.size<=16_000_000){"Изображение больше 16 МБ"};val dimensions=BitmapFactory.Options().apply{inJustDecodeBounds=true};BitmapFactory.decodeByteArray(bytes,0,bytes.size,dimensions);val options=BitmapFactory.Options().apply{var sample=1;while(maxOf(dimensions.outWidth,dimensions.outHeight)/sample>4096)sample*=2;inSampleSize=sample};val original=BitmapFactory.decodeByteArray(bytes,0,bytes.size,options)?:error("Не удалось открыть изображение");val ratio=minOf(1f,4096f/maxOf(original.width,original.height));val bitmap=android.graphics.Bitmap.createScaledBitmap(original,(original.width*ratio).toInt().coerceAtLeast(1),(original.height*ratio).toInt().coerceAtLeast(1),true);val out=java.io.ByteArrayOutputStream();bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG,100,out);val data=out.toByteArray();require(data.size<=8_000_000){"Изображение слишком большое. Отправьте его через «Файлы»."};keep(JSONObject().put("kind","image").put("image",Base64.encodeToString(data,Base64.NO_WRAP)));message="Добавлено в историю RPC"}}
  else item.coerceToText(context)?.toString()?.takeIf{it.isNotEmpty()}?.let{keep(JSONObject().put("kind","text").put("text",it.take(100_000)))}
 }
 LaunchedEffect(Unit){refresh()}
 val lifecycle=androidx.lifecycle.compose.LocalLifecycleOwner.current.lifecycle
 DisposableEffect(lifecycle){val listener=ClipboardManager.OnPrimaryClipChangedListener{fromPhone()};val observer=LifecycleEventObserver{_,event->if(event==Lifecycle.Event.ON_RESUME)fromPhone()};clipboard.addPrimaryClipChangedListener(listener);lifecycle.addObserver(observer);onDispose{clipboard.removePrimaryClipChangedListener(listener);lifecycle.removeObserver(observer)}}
 val addImage=rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()){uri->if(uri!=null){clipboard.setPrimaryClip(ClipData.newUri(context.contentResolver,"RPC",uri));fromPhone()}}
 LazyColumn(Modifier.fillMaxSize(),contentPadding=PaddingValues(20.dp,8.dp,20.dp,110.dp),verticalArrangement=Arrangement.spacedBy(12.dp)){
  item{FeatureHeading("Буфер обмена");Spacer(Modifier.height(12.dp));if(LocalRpcLook.current.glassy)GSegment(listOf("На компьютере","История RPC"),tab){tab=it}else SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()){listOf("На компьютере","История RPC").forEachIndexed{i,name->SegmentedButton(selected=tab==i,onClick={tab=i},shape=SegmentedButtonDefaults.itemShape(i,2)){Text(name)}}}}
  item{if(LocalRpcLook.current.glassy)GSearch(query,{query=it},"Поиск в истории")else OutlinedTextField(query,{query=it},Modifier.fillMaxWidth(),placeholder={Text("Найти в истории")},leadingIcon={FeatureIcon(Icons.Outlined.Search,null)},singleLine=true)}
  item{Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(6.dp)){
   FeatureButton(onClick={message="";composer=true},modifier=Modifier.weight(1f)){Text("Отправить")}
   if(LocalRpcLook.current.glassy){GIconButton(Icons.Outlined.ContentPaste,"Добавить из буфера телефона",{fromPhone();tab=1});GIconButton(Icons.Outlined.Image,"Добавить изображение",{addImage.launch(arrayOf("image/*"))});GIconButton(Icons.Outlined.Refresh,"Обновить",{task{refresh()}},enabled=!busy)}else{
    FeatureIconButton(onClick={fromPhone();tab=1}){FeatureIcon(Icons.Outlined.ContentPaste,"Добавить из буфера телефона")};FeatureIconButton(onClick={addImage.launch(arrayOf("image/*"))}){FeatureIcon(Icons.Outlined.Image,"Добавить изображение")};FeatureIconButton(onClick={task{refresh()}},enabled=!busy){FeatureIcon(Icons.Outlined.Refresh,"Обновить")}
   }
  }}
  if(tab==0&&!enabled)item{FeatureCard{Text("История Windows выключена",style=MaterialTheme.typography.titleSmall);Text("Включите её на компьютере, чтобы видеть предыдущие записи.",style=MaterialTheme.typography.bodyMedium);TextButton(onClick={task{remote.request("clipboard_settings")}}){Text("Открыть настройку на ПК")}}}
  if(busy)item{LinearProgressIndicator(Modifier.fillMaxWidth())}
  if(message.isNotBlank())item{RpcNotice(message,{message=""})}
  val entries=(if(tab==0)pc else local.sortedByDescending{it.optBoolean("pinned")}).filter{query.isBlank()||it.optString("text").contains(query,true)||it.optString("kind")=="image"&&"изображение".contains(query,true)}
  if(entries.isEmpty()&&!busy)item{FeatureCard(Modifier.fillMaxWidth()){FeatureIcon(Icons.Outlined.ContentPaste,null,Modifier.size(32.dp));Text(if(query.isBlank())"Здесь пока пусто"else"Ничего не найдено",style=MaterialTheme.typography.titleMedium);Text(if(tab==0)"Скопируйте что-нибудь на компьютере и обновите список."else"Добавьте текст или изображение из буфера телефона.",style=MaterialTheme.typography.bodyMedium,color=MaterialTheme.colorScheme.onSurfaceVariant)}}
  items(entries,key={it.optString("id")}){entry->FeatureCard(Modifier.fillMaxWidth()){
   if(entry.optString("kind")=="image"){val image by produceState<android.graphics.Bitmap?>(null,entry.optString("thumbnail"),entry.optString("image")){value=withContext(Dispatchers.Default){runCatching{val bytes=Base64.decode(entry.optString("thumbnail").ifBlank{entry.optString("image")},Base64.DEFAULT);val bounds=BitmapFactory.Options().apply{inJustDecodeBounds=true};BitmapFactory.decodeByteArray(bytes,0,bytes.size,bounds);val options=BitmapFactory.Options().apply{var sample=1;while(maxOf(bounds.outWidth,bounds.outHeight)/sample>640)sample*=2;inSampleSize=sample};BitmapFactory.decodeByteArray(bytes,0,bytes.size,options)}.getOrNull()}};if(image!=null)Image(image!!.asImageBitmap(),"Изображение в буфере",Modifier.fillMaxWidth().heightIn(max=180.dp))else Row{FeatureIcon(Icons.Outlined.Image,null);Spacer(Modifier.width(8.dp));Text("Изображение")}}
   else Text(entry.optString("text").ifBlank{"Другой формат"},maxLines=5,overflow=TextOverflow.Ellipsis)
   Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
    TextButton(onClick={task{val full=if(tab==0)remote.request("clipboard_read","id" to entry.getString("id"))else entry;selected=full}}){Text("Открыть")}
    TextButton(onClick={task{val full=if(tab==0)remote.request("clipboard_read","id" to entry.getString("id"))else entry;keep(full);if(full.optString("kind")=="image"){val bytes=Base64.decode(full.getString("image"),Base64.DEFAULT);val directory=File(context.cacheDir,"preview").apply{mkdirs()};val file=File(directory,"clipboard-${UUID.randomUUID()}.png");withContext(Dispatchers.IO){file.writeBytes(bytes)};val uri=FileProvider.getUriForFile(context,"dev.rpc.controller.files",file);clipboard.setPrimaryClip(ClipData.newUri(context.contentResolver,"RPC",uri))}else clipboard.setPrimaryClip(ClipData.newPlainText("RPC",full.getString("text")));message="Скопировано на телефоне"}}){Text("На телефон")}
    if(tab==1){TextButton(onClick={task{if(entry.optString("kind")=="image")remote.request("clipboard_write","image" to entry.getString("image"))else remote.request("clipboard_write","text" to entry.getString("text"));message="Скопировано на компьютере"}}){Text("На ПК")};Spacer(Modifier.weight(1f));FeatureIconButton(onClick={persist(local.map{if(it.optString("id")==entry.optString("id"))JSONObject(it.toString()).put("pinned",!entry.optBoolean("pinned"))else it})}){FeatureIcon(if(entry.optBoolean("pinned"))Icons.Outlined.Bookmark else Icons.Outlined.BookmarkBorder,"Закрепить")};FeatureIconButton(onClick={persist(local.filter{it.optString("id")!=entry.optString("id")})}){FeatureIcon(Icons.Outlined.DeleteOutline,"Удалить из истории RPC")}}
   }
  }}
  if(tab==1)item{Text("История RPC сохраняет скопированные здесь и переданные элементы. История вашей клавиатуры хранится отдельно.",style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)}
 }
 if(composer)RpcAlert(title="Текст на компьютер",confirmLabel="Отправить",onDismiss={composer=false},onConfirm={val value=text;task{remote.request("clipboard_write","text" to value);keep(JSONObject().put("kind","text").put("text",value));text="";composer=false;refresh();message="Скопировано на компьютере"}},enabled=text.isNotBlank()&&!busy,inputValue=text,onValueChange={text=it},placeholder="Введите или вставьте текст",multiline=true,error=message)
 selected?.let{entry->RpcSheet(if(entry.optString("kind")=="image")"Изображение"else"Текст",{selected=null}){SelectionContainerCompat(entry)}}
}
@Composable private fun SelectionContainerCompat(entry:JSONObject){androidx.compose.foundation.text.selection.SelectionContainer{if(entry.optString("kind")=="image"){val bytes=Base64.decode(entry.optString("image"),Base64.DEFAULT);val image=remember(entry){BitmapFactory.decodeByteArray(bytes,0,bytes.size)};image?.let{Image(it.asImageBitmap(),"Изображение",Modifier.fillMaxWidth())}}else Text(entry.optString("text"))}}

internal fun readRpcBytes(input:java.io.InputStream,limit:Int):ByteArray{val output=java.io.ByteArrayOutputStream();val buffer=ByteArray(65536);while(true){val count=input.read(buffer);if(count<0)break;require(output.size()+count<=limit){"Файл слишком большой"};output.write(buffer,0,count)};return output.toByteArray()}
