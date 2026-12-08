package dev.rpc.controller
import android.view.MotionEvent
import androidx.compose.foundation.Image
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.pointerInteropFilter
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import org.json.JSONArray
import org.json.JSONObject

@OptIn(ExperimentalMaterial3Api::class,ExperimentalComposeUiApi::class)
@Composable fun ColumnScope.ScreenControl(remote:Remote,s:RemoteState,showDock:Boolean,onSelect:(Int)->Unit,onDock:()->Unit,onKeyboard:()->Unit){
 val mode by remote.screenMode.collectAsState();val monitors by remote.monitors.collectAsState();val stream by remote.stream.collectAsState()
 var profilePicker by remember{mutableStateOf(false)}
 if(profilePicker)ProfilePicker(remote){profilePicker=false}
 var zoomMenu by remember{mutableStateOf(false)};var chooseMonitor by remember{mutableStateOf(false)};var buttons by remember{mutableStateOf(false)};var toolbar by remember{mutableStateOf(true)};var zoomMode by remember{mutableStateOf(false)};var zoomReset by remember{mutableIntStateOf(0)};var typing by remember{mutableStateOf(false)}
    var size by remember{mutableStateOf(IntSize.Zero)}
 val contactIds=remember(mode){mutableMapOf<Int,Int>()}
 DisposableEffect(mode,stream.optInt("monitor")){onDispose{contactIds.clear();remote.send("touch","contacts" to JSONArray())}}
 Box(Modifier.weight(1f).fillMaxWidth().onSizeChanged{size=it}){
  val bitmap=s.bitmap
  if(!s.screen)Text("Доступ к экрану выключен на ПК",Modifier.align(Alignment.Center))
  else if(bitmap==null)CircularProgressIndicator(Modifier.align(Alignment.Center))
  else StreamViewport(remote,s,zoomMode,zoomReset,Modifier.fillMaxSize())
  if(toolbar)Surface(Modifier.align(Alignment.TopCenter).statusBarsPadding().padding(top=8.dp).then(if(LocalRpcLook.current.glassy)Modifier.rpcChrome(RoundedCornerShape(28.dp),clear=true)else Modifier),shape=RoundedCornerShape(28.dp),color=if(LocalRpcLook.current.glassy)androidx.compose.ui.graphics.Color.Transparent else MaterialTheme.colorScheme.surfaceContainerHigh){Row(Modifier.padding(horizontal=4.dp),verticalAlignment=Alignment.CenterVertically){
   IconButton(onClick=onDock){Icon(Icons.Outlined.Apps,"Разделы")}
   Box{IconButton(onClick={zoomMenu=true}){Icon(Icons.Outlined.Search,"Масштаб")};RpcDropdownMenu(zoomMenu,{zoomMenu=false}){DropdownMenuItem(text={Text("Игровые профили")},onClick={zoomMenu=false;profilePicker=true});DropdownMenuItem(text={Text(if(zoomMode)"Управлять ПК"else"Масштаб и перемещение")},onClick={zoomMode=!zoomMode;remote.release();zoomMenu=false});DropdownMenuItem(text={Text("Масштаб 1:1")},onClick={zoomReset++;zoomMenu=false})}}
   TextButton(onClick={remote.release();remote.setMode(if(mode=="touch")"mouse" else "touch")}){Icon(if(mode=="touch")Icons.Outlined.TouchApp else Icons.Outlined.Mouse,null);Spacer(Modifier.width(6.dp));Text(if(mode=="touch")"Сенсор" else "Мышь")}
   Box{IconButton(onClick={chooseMonitor=true}){Icon(Icons.Outlined.DesktopWindows,"Выбрать экран")};RpcDropdownMenu(chooseMonitor,{chooseMonitor=false}){monitors.forEachIndexed{i,name->DropdownMenuItem(text={Text(name,maxLines=2)},leadingIcon={Icon(Icons.Outlined.DesktopWindows,null)},trailingIcon={if(stream.optInt("monitor")==i)Icon(Icons.Outlined.Check,null)},onClick={remote.release();remote.configure("monitor",i);chooseMonitor=false})}}}
   IconButton(onClick={typing=!typing;buttons=false}){Icon(Icons.Outlined.Keyboard,"Клавиатура")}
   IconButton(onClick={buttons=!buttons}){Icon(Icons.Outlined.MoreHoriz,"Кнопки мыши")}
   IconButton(onClick={toolbar=false;buttons=false}){Icon(Icons.Outlined.ExpandLess,"Скрыть панель")}
  }}else FilledTonalIconButton(onClick={toolbar=true},Modifier.align(Alignment.TopEnd).statusBarsPadding().padding(8.dp)){Icon(Icons.Outlined.ExpandMore,"Показать управление")}
  if(showDock)Box(Modifier.align(Alignment.BottomCenter)){RpcDock(1,onSelect)}
  if(typing)Box(Modifier.align(Alignment.BottomCenter)){StreamKeyboard(remote,{typing=false},{typing=false;onKeyboard()})}
  if(buttons&&!showDock)Box(Modifier.align(Alignment.BottomCenter).padding(12.dp)){MouseButtons(remote)}
 }
}
