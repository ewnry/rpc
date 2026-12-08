package dev.rpc.controller
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Base64
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.*
import org.json.JSONObject

@OptIn(ExperimentalMaterial3Api::class)
@Composable fun Tools(remote:Remote){
    val context=LocalContext.current
    val scope=rememberCoroutineScope()
    var section by rememberSaveable{mutableStateOf("Файлы")}
    var path by rememberSaveable{mutableStateOf("")}
    val history=remember{mutableStateListOf<String>()}
    val forward=remember{mutableStateListOf<String>()}
    var query by rememberSaveable(section){mutableStateOf("")}
    var sort by rememberSaveable(section){mutableStateOf(if(section=="Процессы")"memory" else "name")}
    var more by remember{mutableStateOf(false)}
    var fileActions by remember{mutableStateOf<JSONObject?>(null)}
    var processActions by remember{mutableStateOf<JSONObject?>(null)}
    var edit by remember{mutableStateOf("")}
    var editName by remember{mutableStateOf("")}
    var editTarget by remember{mutableStateOf<JSONObject?>(null)}
    var cameraMenu by remember{mutableStateOf(false)}
    var transferLabel by remember{mutableStateOf("")}
    var transferProgress by remember{mutableFloatStateOf(0f)}
    var uploadPath by remember{mutableStateOf("")}
    var viewing by remember{mutableStateOf<JSONObject?>(null)}
    var foreground by remember{mutableStateOf(true)}
    fun navigate(next:String){if(path.trimEnd('\\')!=next.trimEnd('\\')){history.add(path);forward.clear();path=next;query=""}}
    fun goBack(){if(history.isNotEmpty()){forward.add(path);path=history.removeAt(history.lastIndex);query=""}}
    fun goForward(){if(forward.isNotEmpty()){history.add(path);path=forward.removeAt(forward.lastIndex);query=""}}
    androidx.activity.compose.BackHandler(section=="Файлы"&&history.isNotEmpty()&&viewing==null){goBack()}
    var parent by remember{mutableStateOf("")}
    var entries by remember{mutableStateOf(listOf<JSONObject>())}
    var error by remember{mutableStateOf("")}
    var busy by remember{mutableStateOf(false)}
    var selected by remember{mutableStateOf<JSONObject?>(null)}
    var stop by remember{mutableStateOf<Int?>(null)}
    var cameras by remember{mutableStateOf(listOf<String>())}
    var live by remember{mutableStateOf(true)}
    var camera by remember{mutableStateOf("")}
    var image by remember{mutableStateOf<android.graphics.Bitmap?>(null)}
    fun launch(block:suspend ()->Unit){scope.launch{busy=true;error="";try{block()}catch(e:CancellationException){throw e}catch(e:Exception){error=e.message?:"Ошибка"}finally{busy=false;transferLabel=""}}}
    suspend fun refresh(){
        val target=section;val requestedPath=path
        when(target){
            "Файлы"->{val v=remote.request("file_list","path" to requestedPath);val a=if(requestedPath.isEmpty()){val shortcuts=remote.request("file_shortcuts").getJSONArray("entries");val all=v.getJSONArray("entries");for(i in 0 until all.length())shortcuts.put(all.getJSONObject(i));shortcuts}else v.getJSONArray("entries");if(section==target&&path==requestedPath){entries=(0 until a.length()).map{a.getJSONObject(it)};parent=v.optString("parent")}}
            "Процессы"->{val a=remote.request("process_list").getJSONArray("processes");if(section==target)entries=(0 until a.length()).map{a.getJSONObject(it)}}
            "Камера"->{val a=remote.request("camera_list").getJSONArray("cameras");if(section==target){cameras=(0 until a.length()).map{a.getString(it)};if(camera !in cameras){camera=cameras.firstOrNull().orEmpty();image=null;live=false}}}
        }
    }
    val save=rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")){uri->val file=selected;if(uri!=null&&file!=null)launch{transferLabel="Скачивание: ${file.optString("name")}";transferProgress=0f;withContext(Dispatchers.IO){context.contentResolver.openOutputStream(uri)?.use{output->var offset=0L;do{val data=remote.request("file_read","path" to file.getString("path"),"offset" to offset,"length" to 262144);val bytes=Base64.decode(data.getString("data"),Base64.DEFAULT);output.write(bytes);offset+=bytes.size;transferProgress=if(data.getLong("size")>0)(offset.toDouble()/data.getLong("size")).toFloat()else 1f}while(bytes.isNotEmpty()&&offset<data.getLong("size"))}}}}
    val upload=rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()){uri->if(uri!=null)launch{transferLabel="Загрузка на компьютер";transferProgress=0f;val destinationPath=uploadPath;withContext(Dispatchers.IO){var name="upload.bin";var total=0L;context.contentResolver.query(uri,null,null,null,null)?.use{if(it.moveToFirst()){name=it.getString(it.getColumnIndexOrThrow(OpenableColumns.DISPLAY_NAME));val sizeColumn=it.getColumnIndex(OpenableColumns.SIZE);if(sizeColumn>=0&&!it.isNull(sizeColumn))total=it.getLong(sizeColumn)}};require(!name.contains('/')&&!name.contains('\\'));val destination=destinationPath.trimEnd('\\')+"\\"+name;context.contentResolver.openInputStream(uri)?.use{input->var offset=0L;val bytes=ByteArray(65536);var count=input.read(bytes);if(count<0)remote.request("file_write","path" to destination,"offset" to 0,"data" to "");while(count>=0){remote.request("file_write","path" to destination,"offset" to offset,"data" to Base64.encodeToString(bytes.copyOf(count),Base64.NO_WRAP));offset+=count;transferProgress=if(total>0)(offset.toDouble()/total).toFloat()else 0f;count=input.read(bytes)}}};refresh()}}
    val lifecycle=androidx.lifecycle.compose.LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle){val observer=androidx.lifecycle.LifecycleEventObserver{_,event->if(event==androidx.lifecycle.Lifecycle.Event.ON_STOP){live=false;remote.send("camera_stop")}};lifecycle.addObserver(observer);onDispose{lifecycle.removeObserver(observer)}}
    DisposableEffect(section){onDispose{remote.send("camera_stop")}}
    LaunchedEffect(live,camera,section){if(!live)remote.send("camera_stop");if(live&&camera.isNotEmpty()&&section=="Камера"){try{while(isActive){val v=remote.request("camera_frame","name" to camera);if(!v.isNull("image")){val bytes=Base64.decode(v.getString("image"),Base64.DEFAULT);image=BitmapFactory.decodeByteArray(bytes,0,bytes.size)};delay(16)}}catch(e:Exception){if(isActive){error=e.message?:"Ошибка камеры";live=false}}}}
    LaunchedEffect(section,path){entries=emptyList();query="";busy=true;error="";try{refresh()}catch(e:CancellationException){throw e}catch(e:Exception){error=e.message?:"Ошибка"}finally{busy=false}}
    Column(Modifier.fillMaxSize(),verticalArrangement=Arrangement.spacedBy(4.dp)){
        val sections=listOf("Файлы","Процессы","Камера","Трансляция","Профили","Буфер")
        val symbols=listOf(Icons.Outlined.Folder,Icons.Outlined.Apps,Icons.Outlined.Videocam,Icons.Outlined.ScreenShare,Icons.Outlined.SportsEsports,Icons.Outlined.ContentPaste)
        TabRow(selectedTabIndex=sections.indexOf(section),containerColor=MaterialTheme.colorScheme.surface){sections.forEachIndexed{i,name->
            TooltipBox(positionProvider=TooltipDefaults.rememberPlainTooltipPositionProvider(),tooltip={PlainTooltip{Text(name)}},state=rememberTooltipState()){
                Tab(selected=section==name,onClick={section=name;entries=emptyList();error=""},modifier=Modifier.height(52.dp),icon={Icon(symbols[i],name)})
            }
        }}
        if(section=="Буфер"){ClipboardPanel(remote);return@Column}
        if(section=="Профили"){ProfilesPanel(remote);return@Column}
        Row(Modifier.fillMaxWidth().heightIn(min=48.dp),verticalAlignment=Alignment.CenterVertically){
            Text(section,Modifier.weight(1f),style=MaterialTheme.typography.titleLarge,maxLines=1)
            if(section!="Трансляция")IconButton(onClick={launch{refresh()}},enabled=!busy){Icon(Icons.Outlined.Refresh,"Обновить")}
            if(section=="Файлы"&&path.isNotEmpty())IconButton(onClick={uploadPath=path;upload.launch(arrayOf("*/*"))},enabled=!busy){Icon(Icons.Outlined.UploadFile,"Загрузить файл")}
            if(section=="Файлы"||section=="Процессы")Box{
                IconButton(onClick={more=true}){Icon(Icons.Outlined.MoreVert,"Параметры раздела")}
                RpcDropdownMenu(more,{more=false}){
                    if(section=="Файлы"&&path.isNotEmpty())DropdownMenuItem(text={Text("Новая папка")},leadingIcon={Icon(Icons.Outlined.CreateNewFolder,null)},onClick={more=false;edit="create";editName=""})
                    DropdownMenuItem(text={Text(if(sort=="name")"✓ По имени"else"По имени")},onClick={sort="name";more=false})
                    DropdownMenuItem(text={Text(if(section=="Процессы"){if(sort=="memory")"✓ По памяти"else"По памяти"}else{if(sort=="size")"✓ Сначала крупные"else"Сначала крупные"})},onClick={sort=if(section=="Процессы")"memory"else"size";more=false})
                    if(section=="Файлы")DropdownMenuItem(text={Text(if(sort=="type")"✓ По типу"else"По типу")},onClick={sort="type";more=false})
                }
            }
        }
        if(transferLabel.isNotEmpty()){Text(transferLabel,style=MaterialTheme.typography.labelMedium,maxLines=1,overflow=TextOverflow.Ellipsis);LinearProgressIndicator(progress={transferProgress},modifier=Modifier.fillMaxWidth())}else if(busy)LinearProgressIndicator(Modifier.fillMaxWidth())
        if(error.isNotEmpty())RpcNotice(error,{error=""})
        if(section=="Файлы"||section=="Процессы")OutlinedTextField(query,{query=it},Modifier.fillMaxWidth(),singleLine=true,placeholder={Text(if(section=="Файлы")"Найти в этой папке"else"Имя, окно или PID")},leadingIcon={Icon(Icons.Outlined.Search,null)},trailingIcon={if(query.isNotEmpty())IconButton(onClick={query=""}){Icon(Icons.Outlined.Close,"Очистить поиск")}},shape=androidx.compose.foundation.shape.RoundedCornerShape(16.dp))
        when(section){
            "Файлы"->{
                Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
                    IconButton(onClick={goBack()},enabled=history.isNotEmpty()&&!busy){Icon(Icons.Outlined.ArrowBack,"Назад")}
                    IconButton(onClick={goForward()},enabled=forward.isNotEmpty()&&!busy){Icon(Icons.Outlined.ArrowForward,"Вперёд")}
                    Row(Modifier.weight(1f).horizontalScroll(rememberScrollState()),verticalAlignment=Alignment.CenterVertically){
                        IconButton(onClick={navigate("")}){Icon(Icons.Outlined.Home,"Диски и папки")}
                        val parts=path.trimEnd('\\').split('\\').filter{it.isNotEmpty()}
                        parts.forEachIndexed{i,part->Icon(Icons.Outlined.ChevronRight,null,Modifier.size(16.dp),tint=MaterialTheme.colorScheme.onSurfaceVariant);TextButton(onClick={navigate(parts.take(i+1).joinToString("\\")+"\\")}){Text(part,maxLines=1)}}
                    }
                }
                val shown=entries.filter{it.has("name")&&it.optString("name").contains(query,true)}.sortedWith(compareBy<JSONObject>{!it.optBoolean("directory")}.thenComparator{a,b->val order=when(sort){"size"->b.optLong("size").compareTo(a.optLong("size"));"type"->a.optString("name").substringAfterLast('.',"").compareTo(b.optString("name").substringAfterLast('.',""),true);else->0};if(order!=0)order else a.optString("name").compareTo(b.optString("name"),true)})
                if(shown.isEmpty()&&!busy)ToolEmpty(if(query.isEmpty())"Папка пуста"else"Ничего не найдено",Modifier.weight(1f))
                else LazyColumn(Modifier.weight(1f),contentPadding=PaddingValues(bottom=if(LocalRpcLook.current.glassy)100.dp else 0.dp)){items(shown,key={it.optString("path")}){file->ListItem(headlineContent={Text(file.optString("name"),maxLines=1,overflow=TextOverflow.Ellipsis)},supportingContent={Text(if(file.optBoolean("directory"))"Папка"else android.text.format.Formatter.formatShortFileSize(context,file.optLong("size")))},leadingContent={Icon(if(file.optBoolean("directory"))Icons.Outlined.Folder else Icons.Outlined.Description,null,tint=MaterialTheme.colorScheme.onSurfaceVariant)},trailingContent={IconButton(onClick={fileActions=file}){Icon(Icons.Outlined.MoreVert,"Действия: ${file.optString("name")}")}},modifier=Modifier.clickable(enabled=!busy){if(file.optBoolean("directory"))navigate(file.getString("path"))else viewing=file})}}
            }
            "Процессы"->{
                Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){FilterChip(foreground,{foreground=true},label={Text("Приложения")});FilterChip(!foreground,{foreground=false},label={Text("Фоновые")})}
                val shown=entries.filter{it.has("ProcessName")&&it.optString("MainWindowTitle").isNotEmpty()==foreground&&(query.isEmpty()||it.optString("ProcessName").contains(query,true)||it.optString("MainWindowTitle").contains(query,true)||it.optInt("Id").toString().contains(query))}.let{if(sort=="memory")it.sortedByDescending{p->p.optLong("WorkingSet64")}else it.sortedBy{p->p.optString("ProcessName").lowercase(java.util.Locale.ROOT)}}
                if(shown.isEmpty()&&!busy)ToolEmpty("Процессы не найдены",Modifier.weight(1f))
                else LazyColumn(Modifier.weight(1f),contentPadding=PaddingValues(bottom=if(LocalRpcLook.current.glassy)100.dp else 0.dp)){items(shown,key={it.optInt("Id")}){process->ListItem(headlineContent={Text(process.optString("MainWindowTitle").ifEmpty{process.optString("ProcessName")},maxLines=1,overflow=TextOverflow.Ellipsis)},supportingContent={Text("${process.optString("ProcessName")} · ${android.text.format.Formatter.formatShortFileSize(context,process.optLong("WorkingSet64"))} · ${process.optInt("Id")}",maxLines=1,overflow=TextOverflow.Ellipsis)},trailingContent={IconButton(onClick={processActions=process}){Icon(Icons.Outlined.MoreVert,"Действия процесса")}},modifier=Modifier.clickable{processActions=process})}}
            }
            "Камера"->{
                Box{OutlinedButton(onClick={cameraMenu=true},Modifier.fillMaxWidth(),enabled=cameras.isNotEmpty()){Icon(Icons.Outlined.Videocam,null);Spacer(Modifier.width(8.dp));Text(camera.ifEmpty{"Выбрать камеру"},Modifier.weight(1f),maxLines=1,overflow=TextOverflow.Ellipsis);Icon(Icons.Outlined.ExpandMore,null)};RpcDropdownMenu(cameraMenu,{cameraMenu=false}){cameras.forEach{name->DropdownMenuItem(text={Text(name,maxLines=2)},onClick={camera=name;image=null;cameraMenu=false;live=true})}}}
                Box(Modifier.weight(1f).fillMaxWidth(),contentAlignment=Alignment.Center){if(image!=null)Image(image!!.asImageBitmap(),"Камера компьютера",Modifier.fillMaxSize(),contentScale=androidx.compose.ui.layout.ContentScale.Fit)else ToolEmpty(if(cameras.isEmpty())"Веб-камеры не найдены"else if(live)"Подключение к камере…"else"Камера выключена",Modifier.fillMaxSize())}
                FilledTonalButton(onClick={live=!live},Modifier.fillMaxWidth(),enabled=camera.isNotEmpty()){Icon(if(live)Icons.Outlined.Pause else Icons.Outlined.PlayArrow,null);Spacer(Modifier.width(8.dp));Text(if(live)"Приостановить"else"Включить камеру")}
            }
            "Трансляция"->{val active by PhoneCast.active.collectAsState();val failure by PhoneCast.error.collectAsState();val sound by remote.castSound.collectAsState()
                Column(Modifier.weight(1f).fillMaxWidth(),verticalArrangement=Arrangement.Center,horizontalAlignment=Alignment.CenterHorizontally){Icon(Icons.Outlined.ScreenShare,null,Modifier.size(56.dp),tint=MaterialTheme.colorScheme.onSurfaceVariant);Spacer(Modifier.height(20.dp));Text(if(active)"Телефон на экране ПК"else"Покажите экран телефона",style=MaterialTheme.typography.headlineSmall);Spacer(Modifier.height(8.dp));Text(if(active)"Трансляция включена"else"В отдельном окне на компьютере",color=MaterialTheme.colorScheme.onSurfaceVariant)}
                ListItem(headlineContent={Text("Передавать звук")},supportingContent={if(active)Text("Настройка для следующей трансляции")},trailingContent={RpcSwitch(sound,remote::setCastSound,enabled=!active)})
                Button(onClick={if(active)PhoneCast.stop(context)else(context as? MainActivity)?.startPhoneCast()},Modifier.fillMaxWidth()){Icon(if(active)Icons.Outlined.Stop else Icons.Outlined.ScreenShare,null);Spacer(Modifier.width(8.dp));Text(if(active)"Остановить трансляцию"else"Начать трансляцию")}
                if(failure.isNotEmpty())Text(failure,color=MaterialTheme.colorScheme.error)
            }
        }
    }
    fileActions?.let{file->ModalBottomSheet(onDismissRequest={fileActions=null}){Column(Modifier.padding(bottom=24.dp)){Text(file.optString("name"),Modifier.padding(horizontal=24.dp,vertical=12.dp),style=MaterialTheme.typography.titleLarge,maxLines=2,overflow=TextOverflow.Ellipsis);ListItem(headlineContent={Text("Открыть")},leadingContent={Icon(Icons.Outlined.OpenInNew,null)},modifier=Modifier.clickable{fileActions=null;if(file.optBoolean("directory"))navigate(file.getString("path"))else viewing=file});if(!file.optBoolean("directory"))ListItem(headlineContent={Text("Скачать")},leadingContent={Icon(Icons.Outlined.Download,null)},modifier=Modifier.clickable(enabled=!busy){fileActions=null;selected=file;save.launch(file.getString("name"))});if(path.isNotEmpty())ListItem(headlineContent={Text("Переименовать")},leadingContent={Icon(Icons.Outlined.Edit,null)},modifier=Modifier.clickable{fileActions=null;editTarget=file;editName=file.optString("name");edit="rename"})}}}
    processActions?.let{process->ModalBottomSheet(onDismissRequest={processActions=null}){Column(Modifier.padding(bottom=24.dp)){Text(process.optString("ProcessName"),Modifier.padding(horizontal=24.dp,vertical=12.dp),style=MaterialTheme.typography.titleLarge);if(process.optString("MainWindowTitle").isNotEmpty())ListItem(headlineContent={Text("Открыть окно на ПК")},leadingContent={Icon(Icons.Outlined.OpenInNew,null)},modifier=Modifier.clickable{processActions=null;launch{remote.request("process_activate","pid" to process.getInt("Id"))}});ListItem(headlineContent={Text("Завершить процесс",color=MaterialTheme.colorScheme.error)},leadingContent={Icon(Icons.Outlined.Close,null)},modifier=Modifier.clickable{processActions=null;stop=process.getInt("Id")})}}}
    if(edit.isNotEmpty())AlertDialog(onDismissRequest={if(!busy)edit=""},title={Text(if(edit=="create")"Новая папка"else"Переименовать")},text={OutlinedTextField(editName,{editName=it},singleLine=true,label={Text("Имя")},enabled=!busy)},confirmButton={TextButton(enabled=editName.isNotBlank()&&!busy,onClick={val kind=edit;val target=editTarget;val name=editName;launch{remote.request(if(kind=="create")"file_mkdir"else"file_rename","path" to (if(kind=="create")path else target!!.getString("path")),"name" to name);edit="";refresh()}}){Text("Сохранить")}},dismissButton={TextButton(onClick={edit=""},enabled=!busy){Text("Отмена")}})
    viewing?.let{FileViewer(remote,it){viewing=null}}
    stop?.let{pid->AlertDialog(onDismissRequest={stop=null},title={Text("Завершить процесс $pid?")},text={Text("Несохранённые данные этого приложения могут быть потеряны.")},confirmButton={TextButton(onClick={stop=null;launch{remote.request("process_stop","pid" to pid);refresh()}}){Text("Завершить")}},dismissButton={TextButton(onClick={stop=null}){Text("Отмена")}})}
}

@Composable private fun ToolEmpty(text:String,modifier:Modifier=Modifier){Box(modifier.fillMaxWidth(),contentAlignment=Alignment.Center){Text(text,color=MaterialTheme.colorScheme.onSurfaceVariant,style=MaterialTheme.typography.bodyLarge)}}
