package dev.rpc.controller

import android.view.MotionEvent
import androidx.compose.foundation.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInteropFilter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntSize
import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.*

/** View zoom is explicit, so two-finger Windows touch gestures remain available. */
@OptIn(ExperimentalComposeUiApi::class)
@Composable fun StreamViewport(remote:Remote,state:RemoteState,zoomMode:Boolean,reset:Int,modifier:Modifier=Modifier){
 val cursor=remote.cursor.collectAsState();val sprite=remote.cursorSprite.collectAsState();val cursorSize=remote.cursorSize.collectAsState();val bitmap=state.bitmap?:return;val mode by remote.screenMode.collectAsState();val stream by remote.stream.collectAsState()
 var viewport by remember{mutableStateOf(IntSize.Zero)};var zoom by remember{mutableFloatStateOf(1f)};var panX by remember{mutableFloatStateOf(0f)};var panY by remember{mutableFloatStateOf(0f)}
 val contacts=remember{mutableMapOf<Int,Int>()};var oldX by remember{mutableFloatStateOf(0f)};var oldY by remember{mutableFloatStateOf(0f)};var oldDistance by remember{mutableFloatStateOf(0f)};var moved by remember{mutableStateOf(false)}
 LaunchedEffect(reset,stream.optInt("monitor")){zoom=1f;panX=0f;panY=0f}
 DisposableEffect(zoomMode,mode,stream.optInt("monitor")){onDispose{contacts.clear();remote.send("touch","contacts" to JSONArray())}}
 Box(modifier.clipToBounds().onSizeChanged{viewport=it}.pointerInteropFilter{event->
  if(viewport.width==0||viewport.height==0)return@pointerInteropFilter true
  val fit=min(viewport.width.toFloat()/bitmap.width,viewport.height.toFloat()/bitmap.height)
  val w=bitmap.width*fit;val h=bitmap.height*fit
  fun center():Pair<Float,Float>{var x=0f;var y=0f;for(i in 0 until event.pointerCount){x+=event.getX(i);y+=event.getY(i)};return x/event.pointerCount to y/event.pointerCount}
  if(zoomMode){
   val(x,y)=center();val distance=if(event.pointerCount>=2)hypot(event.getX(1)-event.getX(0),event.getY(1)-event.getY(0))else 0f
   if(event.actionMasked==MotionEvent.ACTION_MOVE){
    val next=if(distance>0&&oldDistance>0)(zoom*distance/oldDistance).coerceIn(1f,5f)else zoom
    val factor=next/zoom
    panX=(panX*factor+(x-viewport.width/2f)*(1f-factor)+x-oldX).coerceIn(-max(0f,(w*next-viewport.width)/2),max(0f,(w*next-viewport.width)/2))
    panY=(panY*factor+(y-viewport.height/2f)*(1f-factor)+y-oldY).coerceIn(-max(0f,(h*next-viewport.height)/2),max(0f,(h*next-viewport.height)/2));zoom=next
   }
   if(event.actionMasked==MotionEvent.ACTION_POINTER_UP&&event.pointerCount==2){val remaining=1-event.actionIndex;oldX=event.getX(remaining);oldY=event.getY(remaining);oldDistance=0f}else{oldX=x;oldY=y;oldDistance=distance}
  }else if(mode=="touch"){
   fun point(i:Int)=Pair((event.getX(i)-viewport.width/2f-panX)/(w*zoom)+.5f,(event.getY(i)-viewport.height/2f-panY)/(h*zoom)+.5f)
   if(event.actionMasked==MotionEvent.ACTION_DOWN)contacts.clear()
   if(event.actionMasked==MotionEvent.ACTION_DOWN||event.actionMasked==MotionEvent.ACTION_POINTER_DOWN){val i=event.actionIndex;val(x,y)=point(i);if(x in 0f..1f&&y in 0f..1f)(1..10).firstOrNull{it !in contacts.values}?.let{contacts[event.getPointerId(i)]=it}}
   if(event.actionMasked==MotionEvent.ACTION_POINTER_UP)contacts.remove(event.getPointerId(event.actionIndex))
   if(event.actionMasked==MotionEvent.ACTION_UP||event.actionMasked==MotionEvent.ACTION_CANCEL)contacts.clear()
   val packet=JSONArray();for(i in 0 until event.pointerCount){val id=contacts[event.getPointerId(i)]?:continue;val(x,y)=point(i);packet.put(JSONObject().put("id",id).put("x",x.coerceIn(0f,1f)).put("y",y.coerceIn(0f,1f)))};remote.send("touch","contacts" to packet)
  }else{
   val x=event.x;val y=event.y
   when(event.actionMasked){MotionEvent.ACTION_DOWN->{oldX=x;oldY=y;moved=false};MotionEvent.ACTION_MOVE->{val dx=x-oldX;val dy=y-oldY;if(abs(dx)+abs(dy)>1f)moved=true;remote.send("move","x" to (dx*remote.sensitivity.value).toInt(),"y" to (dy*remote.sensitivity.value).toInt());oldX=x;oldY=y};MotionEvent.ACTION_UP->if(!moved)remote.click()}
  };true
 }){
  Image(bitmap.asImageBitmap(),"Экран компьютера",Modifier.fillMaxSize().graphicsLayer{scaleX=zoom;scaleY=zoom;translationX=panX;translationY=panY},contentScale=ContentScale.Fit)
  if(mode=="mouse")Canvas(Modifier.fillMaxSize()){
   val point=cursor.value
   if(point.visible&&point.monitor==stream.optInt("monitor")&&point.x.isFinite()&&point.y.isFinite()){
    val fit=min(size.width/bitmap.width,size.height/bitmap.height)
    val x=size.width/2f+(point.x-.5f)*bitmap.width*fit*zoom+panX
    val y=size.height/2f+(point.y-.5f)*bitmap.height*fit*zoom+panY
    if(x in 0f..size.width&&y in 0f..size.height)drawRemoteCursor(sprite.value,androidx.compose.ui.geometry.Offset(x,y),cursorSize.value.dp.toPx())
   }
  }
 }
}
