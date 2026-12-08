package dev.rpc.controller

import android.graphics.BitmapFactory
import android.provider.OpenableColumns
import android.util.Base64
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.*
import org.json.JSONObject

@Composable fun GlassServices(remote:Remote,page:String,onPage:(String)->Unit){
    if(page=="Буфер обмена"){ClipboardPanel(remote);return}
    if(page=="Игровые профили"){ProfilesPanel(remote);return}
    val context=LocalContext.current;val scope=rememberCoroutineScope();val report=LocalGError.current;val prompt=LocalGPrompt.current
    var path by rememberSaveable{mutableStateOf("")};val history=remember{mutableStateListOf<String>()};val forward=remember{mutableStateListOf<String>()}
    var query by rememberSaveable(page){mutableStateOf("")};var foreground by rememberSaveable{mutableStateOf(true)}
    var entries by remember{mutableStateOf(listOf<JSONObject>())};var busy by remember{mutableStateOf(false)};var load by remember{mutableIntStateOf(0)}
    var selected by remember{mutableStateOf<JSONObject?>(null)};var viewing by remember{mutableStateOf<JSONObject?>(null)};var menuKey by remember{mutableStateOf("")}
    var cameras by remember{mutableStateOf(listOf<String>())};var camera by rememberSaveable{mutableStateOf("")};var live by remember{mutableStateOf(false)};var image by remember{mutableStateOf<android.graphics.Bitmap?>(null)}
    var uploadPath by remember{mutableStateOf("")};var transfer by remember{mutableStateOf("")};var progress by remember{mutableFloatStateOf(0f)}
    var actions by remember{mutableStateOf(false)};var sizeSort by rememberSaveable{mutableStateOf(false)}
    val active by PhoneCast.active.collectAsState();val audio by remote.castSound.collectAsState();val castError by PhoneCast.error.collectAsState()
    fun go(next:String){if(next.trimEnd('\\')!=path.trimEnd('\\')){history.add(path);forward.clear();path=next;query=""}}
    fun back(){if(history.isNotEmpty()){forward.add(path);path=history.removeAt(history.lastIndex);query=""}}
    BackHandler(page=="Файлы"&&history.isNotEmpty()&&viewing==null){back()}
    suspend fun refresh(){val target=page;val location=path;val generation=++load;busy=true
        try{when(target){
            "Файлы"->{val list=remote.request("file_list","path" to location).getJSONArray("entries");val all=mutableListOf<JSONObject>();if(location.isEmpty()){val quick=remote.request("file_shortcuts").getJSONArray("entries");for(i in 0 until quick.length())all.add(quick.getJSONObject(i))};for(i in 0 until list.length())all.add(list.getJSONObject(i));if(load==generation&&page==target&&path==location)entries=all}
            "Процессы"->{val list=remote.request("process_list").getJSONArray("processes");if(load==generation&&page==target)entries=(0 until list.length()).map{list.getJSONObject(it)}}
            "Камера"->{val list=remote.request("camera_list").getJSONArray("cameras");if(load==generation&&page==target){cameras=(0 until list.length()).map{list.getString(it)};if(camera !in cameras){camera=cameras.firstOrNull().orEmpty();live=false;image=null}}}
        }}catch(e:CancellationException){throw e}catch(e:Exception){report(e.message?:"Не удалось обновить")}finally{if(load==generation)busy=false}
    }
    fun action(block:suspend()->Unit){scope.launch{try{block()}catch(e:CancellationException){throw e}catch(e:Exception){report(e.message?:"Не удалось выполнить действие")}finally{transfer=""}}}
    val save=rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")){uri->val file=selected;if(uri!=null&&file!=null)action{transfer="Скачивание ${file.optString("name")}";progress=0f;withContext(Dispatchers.IO){val output=context.contentResolver.openOutputStream(uri)?:throw IllegalStateException("Не удалось открыть файл");output.use{var offset=0L;do{val data=remote.request("file_read","path" to file.getString("path"),"offset" to offset,"length" to 262144);val bytes=Base64.decode(data.getString("data"),Base64.DEFAULT);it.write(bytes);offset+=bytes.size;progress=if(data.getLong("size")>0)(offset.toDouble()/data.getLong("size")).toFloat()else 1f}while(bytes.isNotEmpty()&&offset<data.getLong("size"))}}}}
    val upload=rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()){uri->if(uri!=null){val directory=uploadPath;action{transfer="Загрузка на компьютер";progress=0f;withContext(Dispatchers.IO){var name="upload.bin";var size=0L;context.contentResolver.query(uri,null,null,null,null)?.use{if(it.moveToFirst()){name=it.getString(it.getColumnIndexOrThrow(OpenableColumns.DISPLAY_NAME));val col=it.getColumnIndex(OpenableColumns.SIZE);if(col>=0&&!it.isNull(col))size=it.getLong(col)}};require(!name.contains('/')&&!name.contains('\\'));val destination=directory.trimEnd('\\')+"\\"+name;val input=context.contentResolver.openInputStream(uri)?:throw IllegalStateException("Не удалось открыть файл");input.use{var offset=0L;val block=ByteArray(65536);var n=it.read(block);if(n<0)remote.request("file_write","path" to destination,"offset" to 0,"data" to "");while(n>=0){remote.request("file_write","path" to destination,"offset" to offset,"data" to Base64.encodeToString(block.copyOf(n),Base64.NO_WRAP));offset+=n;progress=if(size>0)(offset.toDouble()/size).toFloat()else 0f;n=it.read(block)}}};if(page=="Файлы"&&path==directory)refresh()}}}
    LaunchedEffect(page,path){entries=emptyList();query="";menuKey="";refresh()}
    LaunchedEffect(page,camera,live){if(page=="Камера"&&camera.isNotEmpty()&&live){try{while(isActive){val frame=remote.request("camera_frame","name" to camera);if(!frame.isNull("image")){val bytes=Base64.decode(frame.getString("image"),Base64.DEFAULT);image=BitmapFactory.decodeByteArray(bytes,0,bytes.size)};delay(16)}}catch(e:CancellationException){throw e}catch(e:Exception){live=false;report(e.message?:"Камера недоступна")}}}
    DisposableEffect(page,camera,live){onDispose{remote.send("camera_stop")}}
    val lifecycle=androidx.lifecycle.compose.LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle){val observer=androidx.lifecycle.LifecycleEventObserver{_,e->if(e==androidx.lifecycle.Lifecycle.Event.ON_STOP){live=false;remote.send("camera_stop")}};lifecycle.addObserver(observer);onDispose{lifecycle.removeObserver(observer)}}
    if(page.isEmpty())GPage("Сервисы"){
        item{GGroup("КОМПЬЮТЕР"){GRow("Файлы",subtitle="Диски и быстрый доступ",icon=Icons.Outlined.Folder,onClick={onPage("Файлы")});GSeparator(50.dp);GRow("Процессы",subtitle="Приложения и фоновые задачи",icon=Icons.Outlined.Apps,onClick={onPage("Процессы")});GSeparator(50.dp);GRow("Камера",subtitle="Видеопоток веб-камеры",icon=Icons.Outlined.Videocam,onClick={onPage("Камера")})}}
        item{GGroup("УПРАВЛЕНИЕ"){GRow("Игровые профили",subtitle="Готовые раскладки и редактор",icon=Icons.Outlined.SportsEsports,onClick={onPage("Игровые профили")});GSeparator(50.dp);GRow("Буфер обмена",subtitle="История, текст и изображения",icon=Icons.Outlined.ContentPaste,onClick={onPage("Буфер обмена")})}}
        item{GGroup("ТРАНСЛЯЦИЯ"){GRow("Экран телефона",subtitle=if(active)"Сейчас на компьютере"else"Показать на компьютере",icon=Icons.Outlined.ScreenShare,onClick={onPage("Трансляция")})}}
    }else GPage(if(page=="Файлы"&&path.isNotEmpty())path.trimEnd('\\').substringAfterLast('\\')else page){
        if(page!="Трансляция")item{
            Row(Modifier.fillMaxWidth().padding(bottom=8.dp),verticalAlignment=Alignment.CenterVertically){
                if(page=="Файлы"){
                    GIconButton(Icons.Outlined.ChevronLeft,"Назад",{back()},chrome=false,enabled=history.isNotEmpty())
                    GIconButton(Icons.Outlined.ChevronRight,"Вперёд",{if(forward.isNotEmpty()){history.add(path);path=forward.removeAt(forward.lastIndex)}},chrome=false,enabled=forward.isNotEmpty())
                    GIconButton(Icons.Outlined.Home,"Диски и папки",{go("")},chrome=false)
                }
                Spacer(Modifier.weight(1f));GIconButton(Icons.Outlined.Refresh,"Обновить",{action{refresh()}},chrome=false,enabled=!busy)
                if(page=="Файлы")Box{GIconButton(Icons.Outlined.MoreHoriz,"Действия с файлами",{actions=true},chrome=false);RpcGlassMenu(actions,{actions=false}){
                    if(path.isNotEmpty()){GMenuItem("Загрузить файл",Icons.Outlined.UploadFile){actions=false;uploadPath=path;upload.launch(arrayOf("*/*"))};GMenuItem("Новая папка",Icons.Outlined.CreateNewFolder){actions=false;val location=path;prompt(GPrompt("Новая папка",action="Создать",input=""){name->action{remote.request("file_mkdir","path" to location,"name" to name);refresh()}})}}
                    GMenuItem(if(sizeSort)"По имени"else"Сначала крупные",Icons.Outlined.Sort){sizeSort=!sizeSort;actions=false}
                }}
            }
            if(page=="Файлы"||page=="Процессы")GSearch(query,{query=it},if(page=="Файлы")"Поиск в папке"else"Имя, окно или PID")
            if(page=="Процессы")GSegment(listOf("Приложения","Фоновые"),if(foreground)0 else 1){foreground=it==0}
            if(busy)GText("Обновление…",Modifier.padding(vertical=10.dp),size=13,secondary=true)
        }
        if(transfer.isNotEmpty())item{GGroup{GRow(transfer,value="${(progress*100).toInt()} %")}}
        when(page){
            "Файлы"->{
                val shown=entries.filter{it.optString("name").contains(query,true)}.let{if(sizeSort)it.sortedWith(compareBy<JSONObject>{!it.optBoolean("directory")}.thenByDescending{it.optLong("size")})else it}
                if(shown.isEmpty()&&!busy)item{GText(if(query.isEmpty())"Папка пуста"else"Ничего не найдено",Modifier.padding(vertical=32.dp),secondary=true)}
                items(shown,key={it.optString("path")}){file->val id=file.getString("path");val directory=file.optBoolean("directory")
                    Box(Modifier.rpcChrome(RoundedCornerShape(0.dp))){
                        GRow(file.optString("name"),subtitle=if(directory){if(id.endsWith(":\\"))"Локальный диск"else"Папка"}else android.text.format.Formatter.formatShortFileSize(context,file.optLong("size")),icon=if(directory)Icons.Outlined.Folder else Icons.Outlined.Description,onClick={if(directory)go(id)else viewing=file},trailing={GIconButton(Icons.Outlined.MoreHoriz,"Действия: ${file.optString("name")}",{menuKey=id},chrome=false)})
                        RpcGlassMenu(menuKey==id,{menuKey=""}){
                            GMenuItem("Открыть",Icons.Outlined.OpenInNew){menuKey="";if(directory)go(id)else viewing=file}
                            if(!directory)GMenuItem("Скачать",Icons.Outlined.Download){menuKey="";selected=file;save.launch(file.getString("name"))}
                            if(path.isNotEmpty())GMenuItem("Переименовать",Icons.Outlined.Edit){menuKey="";prompt(GPrompt("Переименовать",action="Сохранить",input=file.optString("name")){name->action{remote.request("file_rename","path" to id,"name" to name);refresh()}})}
                        }
                    };GSeparator(50.dp)
                }
            }
            "Процессы"->{
                val shown=entries.filter{it.optString("MainWindowTitle").isNotEmpty()==foreground&&(query.isEmpty()||it.optString("ProcessName").contains(query,true)||it.optString("MainWindowTitle").contains(query,true)||it.optInt("Id").toString().contains(query))}.sortedByDescending{it.optLong("WorkingSet64")}
                if(shown.isEmpty()&&!busy)item{GText("Процессы не найдены",Modifier.padding(vertical=32.dp),secondary=true)}
                items(shown,key={it.optInt("Id")}){p->val id=p.optInt("Id").toString()
                    Box(Modifier.rpcChrome(RoundedCornerShape(0.dp))){
                        GRow(p.optString("MainWindowTitle").ifEmpty{p.optString("ProcessName")},subtitle="${p.optString("ProcessName")} · ${android.text.format.Formatter.formatShortFileSize(context,p.optLong("WorkingSet64"))} · $id",onClick={menuKey=id},trailing={GSymbol(Icons.Outlined.MoreHoriz,null,Modifier.size(21.dp))})
                        RpcGlassMenu(menuKey==id,{menuKey=""}){if(p.optString("MainWindowTitle").isNotEmpty())GMenuItem("Открыть окно",Icons.Outlined.OpenInNew){menuKey="";action{remote.request("process_activate","pid" to p.getInt("Id"))}};GMenuItem("Завершить процесс",Icons.Outlined.Close,destructive=true){menuKey="";prompt(GPrompt("Завершить ${p.optString("ProcessName")} ?","Несохранённые данные могут быть потеряны.","Завершить",true){action{remote.request("process_stop","pid" to p.getInt("Id"));refresh()}})}}
                    };GSeparator()
                }
            }
            "Камера"->{
                item{GGroup{GChoice("Камера",camera.ifEmpty{"Не найдена"},cameras.map{it to it},camera,{camera=it;image=null;live=true})}}
                item{Box(Modifier.fillMaxWidth().padding(vertical=20.dp).aspectRatio(4f/3f).clip(RoundedCornerShape(24.dp)).rpcChrome(RoundedCornerShape(24.dp)),contentAlignment=Alignment.Center){if(image!=null)Image(image!!.asImageBitmap(),"Веб-камера",Modifier.fillMaxSize(),contentScale=ContentScale.Fit)else GSymbol(Icons.Outlined.Videocam,null,Modifier.size(44.dp),tint=MaterialTheme.colorScheme.onSurfaceVariant)}}
                item{GButton(if(live)"Приостановить"else"Включить камеру",{live=!live},Modifier.fillMaxWidth(),enabled=camera.isNotEmpty())}
            }
            "Трансляция"->{
                item{Column(Modifier.fillMaxWidth().padding(vertical=40.dp),horizontalAlignment=Alignment.CenterHorizontally){GSymbol(Icons.Outlined.ScreenShare,null,Modifier.size(64.dp),tint=MaterialTheme.colorScheme.primary);Spacer(Modifier.height(24.dp));GText(if(active)"Трансляция включена"else"Телефон на компьютере",size=22,weight=FontWeight.SemiBold);GText("Показать экран в отдельном окне RPC",Modifier.padding(top=8.dp),size=15,secondary=true,maxLines=2)}}
                item{GGroup(footer=if(active)"Звук можно изменить перед следующей трансляцией."else null){GRow("Передавать звук",trailing={GSwitch(audio,remote::setCastSound,enabled=!active)})}}
                item{Spacer(Modifier.height(20.dp));GButton(if(active)"Остановить трансляцию"else"Начать трансляцию",{if(active)PhoneCast.stop(context)else(context as? MainActivity)?.startPhoneCast()},Modifier.fillMaxWidth(),destructive=active)}
                if(castError.isNotEmpty())item{GText(castError,Modifier.padding(top=12.dp),size=13,secondary=true,maxLines=4)}
            }
        }
    }
    viewing?.let{FileViewer(remote,it){viewing=null}}
}
