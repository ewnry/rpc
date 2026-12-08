package dev.rpc.controller
import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable fun ColumnScope.ComputerPicker(remote:Remote,onScan:()->Unit,onManual:()->Unit,onSelected:()->Unit){
 val computers by remote.computers.collectAsState();val state by remote.state.collectAsState()
 if(!LocalRpcLook.current.glassy)Text("Мои компьютеры",style=MaterialTheme.typography.headlineMedium)
 if(state.busy)LinearProgressIndicator(Modifier.fillMaxWidth())
 LazyColumn(Modifier.weight(1f),contentPadding=PaddingValues(bottom=if(LocalRpcLook.current.glassy)16.dp else 0.dp),verticalArrangement=Arrangement.spacedBy(16.dp)){
  items(computers,key={it.getString("pin")}){pc->
   val pin=pc.getString("pin");val preview by produceState<android.graphics.Bitmap?>(null,pin){value=withContext(Dispatchers.IO){BitmapFactory.decodeFile(remote.previewPath(pin).absolutePath)}}
   val current=state.connected&&state.host==pc.optString("host")
   Card(onClick={if(!current)remote.chooseComputer(pin);onSelected()},shape=RoundedCornerShape(24.dp),modifier=Modifier.fillMaxWidth()){
    Box(Modifier.fillMaxWidth().aspectRatio(16f/9f),contentAlignment=Alignment.Center){preview?.let{Image(it.asImageBitmap(),"Последний просмотр",Modifier.fillMaxSize(),contentScale=ContentScale.Crop)}?:Icon(Icons.Outlined.Computer,null,Modifier.size(56.dp),tint=MaterialTheme.colorScheme.onSurfaceVariant)}
    Row(Modifier.padding(20.dp),verticalAlignment=Alignment.CenterVertically){Column(Modifier.weight(1f)){Text(pc.optString("name",pc.optString("host")),style=MaterialTheme.typography.titleMedium);Text(if(current)"Подключён"else if(preview!=null)"Последний просмотр"else "Сохранённый компьютер",style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)};Icon(Icons.Outlined.ChevronRight,"Открыть")}
   }
   if(!current&&pc.optJSONObject("wake")!=null&&pc.optJSONObject("wake")?.optString("support")!="unsupported")OutlinedButton(onClick={remote.wakeComputer(pc)},modifier=Modifier.fillMaxWidth()){Icon(Icons.Outlined.PowerSettingsNew,null);Spacer(Modifier.width(8.dp));Text("Разбудить")}
  }
  if(computers.isEmpty())item{Column(Modifier.fillMaxWidth().padding(vertical=48.dp),horizontalAlignment=Alignment.CenterHorizontally){Icon(Icons.Outlined.Devices,null,Modifier.size(64.dp),tint=MaterialTheme.colorScheme.primary);Spacer(Modifier.height(20.dp));Text("Добавьте свой компьютер",style=MaterialTheme.typography.titleLarge);Text("Откройте RPC на ПК и отсканируйте код.",Modifier.padding(top=10.dp),color=MaterialTheme.colorScheme.onSurfaceVariant)}}
 }
 if(!state.connected&&state.message!="Подключите свой компьютер")Text(state.message,style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
 Button(onClick=onScan,Modifier.fillMaxWidth().heightIn(min=52.dp)){Icon(Icons.Outlined.Add,null);Spacer(Modifier.width(8.dp));Text("Добавить компьютер")}
 TextButton(onClick=onManual,Modifier.align(Alignment.CenterHorizontally)){Text("Ввести код")}
}
