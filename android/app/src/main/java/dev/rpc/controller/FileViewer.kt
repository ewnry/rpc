package dev.rpc.controller
import androidx.compose.material.icons.outlined.Close
import android.content.Intent
import android.util.Base64
import android.widget.VideoView
import android.widget.MediaController
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.FileProvider
import kotlinx.coroutines.*
import org.json.JSONObject
import java.net.ServerSocket
import java.net.InetAddress
import java.util.UUID
import java.io.File

private class RemoteMedia(val remote:Remote,val path:String,val size:Long,val mime:String):AutoCloseable{
 val socket=ServerSocket(0,8,InetAddress.getByName("127.0.0.1"));val token=UUID.randomUUID().toString();val url="http://127.0.0.1:${socket.localPort}/$token"
 val clients=java.util.concurrent.ConcurrentHashMap.newKeySet<java.net.Socket>()
 init{Thread{while(!socket.isClosed){val client=try{socket.accept()}catch(e:Exception){break};clients.add(client);Thread{try{client.use{s->val reader=s.getInputStream().bufferedReader();val first=reader.readLine()?:return@use;if(first.split(' ').getOrNull(1)!="/$token")return@use;var range:String?=null;while(true){val line=reader.readLine()?:break;if(line.isEmpty())break;if(line.startsWith("Range:",true))range=line.substringAfter(':').trim()};val start=range?.substringAfter("bytes=")?.substringBefore('-')?.toLongOrNull()?:0;val end=range?.substringAfter('-')?.toLongOrNull()?.coerceAtMost(size-1)?:size-1;val out=s.getOutputStream();if(start<0||start>=size){out.write("HTTP/1.1 416 Range Not Satisfiable\r\nConnection: close\r\n\r\n".toByteArray());return@use};val headers="HTTP/1.1 ${if(range!=null)"206 Partial Content"else"200 OK"}\r\nContent-Type: $mime\r\nAccept-Ranges: bytes\r\nContent-Length: ${end-start+1}\r\n${if(range!=null)"Content-Range: bytes $start-$end/$size\r\n"else""}Connection: close\r\n\r\n";out.write(headers.toByteArray());if(first.startsWith("HEAD"))return@use;var offset=start;while(offset<=end&&!socket.isClosed){val data=runBlocking{remote.request("file_read","path" to path,"offset" to offset,"length" to minOf(262144,end-offset+1))};val bytes=Base64.decode(data.getString("data"),Base64.DEFAULT);if(bytes.isEmpty())break;out.write(bytes);out.flush();offset+=bytes.size}}}catch(_:Exception){}finally{clients.remove(client)}}.apply{isDaemon=true;start()}}}.apply{isDaemon=true;start()}}
 override fun close(){socket.close();clients.forEach{runCatching{it.close()}}}
}
@Composable fun FileViewer(remote:Remote,file:JSONObject,onClose:()->Unit){
 val context=LocalContext.current;val name=file.getString("name");val extension=name.substringAfterLast('.',"").lowercase();val mime=android.webkit.MimeTypeMap.getSingleton().getMimeTypeFromExtension(extension)?:"application/octet-stream"
 var error by remember{mutableStateOf("")};var text by remember{mutableStateOf<String?>(null)};var ready by remember{mutableStateOf(false)};var media by remember{mutableStateOf<RemoteMedia?>(null)}
 LaunchedEffect(file){try{if(extension in listOf("exe","dll","bat","cmd","ps1","msi","apk","com")){error="Этот тип файла нельзя открыть на телефоне";return@LaunchedEffect};if(mime.startsWith("video/")||mime.startsWith("audio/")){media=RemoteMedia(remote,file.getString("path"),file.getLong("size"),mime);ready=true}else{require(file.getLong("size")<=64*1024*1024){"Файл слишком большой для предпросмотра"};val cached=withContext(Dispatchers.IO){val folder=File(context.cacheDir,"preview").apply{mkdirs()};val destination=File(folder,name.replace('/','_').replace('\\','_'));destination.outputStream().use{out->var offset=0L;while(offset<file.getLong("size")){val data=remote.request("file_read","path" to file.getString("path"),"offset" to offset);val bytes=Base64.decode(data.getString("data"),Base64.DEFAULT);if(bytes.isEmpty())break;out.write(bytes);offset+=bytes.size}};destination};if(mime.startsWith("text/")||extension in listOf("json","log","md","xml","csv","lua","kt","rs")){require(cached.length()<4*1024*1024){"Текст больше 4 МБ"};text=withContext(Dispatchers.IO){val bytes=cached.readBytes();if(bytes.size>=2&&bytes[0]==0xff.toByte()&&bytes[1]==0xfe.toByte())String(bytes,2,bytes.size-2,Charsets.UTF_16LE)else try{Charsets.UTF_8.newDecoder().onMalformedInput(java.nio.charset.CodingErrorAction.REPORT).decode(java.nio.ByteBuffer.wrap(bytes)).toString()}catch(_:Exception){String(bytes,java.nio.charset.Charset.forName("windows-1251"))}};ready=true}else{val uri=FileProvider.getUriForFile(context,context.packageName+".files",cached);context.startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(uri,mime).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION));onClose()}}}catch(e:Exception){error=e.message?:"Не удалось открыть файл"}}
 DisposableEffect(Unit){onDispose{media?.close()}}
 Dialog(onDismissRequest=onClose,properties=DialogProperties(usePlatformDefaultWidth=false)){Surface(Modifier.fillMaxSize()){Column{Row(verticalAlignment=androidx.compose.ui.Alignment.CenterVertically){if(LocalRpcLook.current.glassy){GIconButton(androidx.compose.material.icons.Icons.Outlined.Close,"Закрыть",onClose,chrome=false);GText(name,Modifier.weight(1f),size=17,weight=androidx.compose.ui.text.font.FontWeight.SemiBold)}else{TextButton(onClick=onClose){Text("Закрыть")};Text(name,Modifier.weight(1f),maxLines=1)}};if(error.isNotEmpty())RpcNotice(error,onClose,Modifier.padding(16.dp))else if(!ready)LinearProgressIndicator(Modifier.fillMaxWidth())else if(media!=null)AndroidView(factory={ctx->VideoView(ctx).apply{setMediaController(MediaController(ctx).also{it.setAnchorView(this)});setVideoPath(media!!.url);setOnPreparedListener{start()};setOnErrorListener{_,_,_->error="Формат видео не поддерживается";true}}},modifier=Modifier.fillMaxSize(),onRelease={it.stopPlayback()})else SelectionContainer{Text(text?:"",Modifier.verticalScroll(rememberScrollState()))}}}}
}
