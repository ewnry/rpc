package dev.rpc.controller

import android.app.*
import android.content.*
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.*
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.*
import androidx.core.app.NotificationCompat
import kotlinx.coroutines.flow.MutableStateFlow
import java.io.ByteArrayOutputStream

object PhoneCast {
 @Volatile var captureAudio=true
 val active=MutableStateFlow(false)
 val error=MutableStateFlow("")
 @Volatile var remote:Remote?=null
 fun stop(context:Context){context.stopService(Intent(context,PhoneCastService::class.java))}
}
class PhoneCastService:Service(){
 private var projection:MediaProjection?=null
 private var display:VirtualDisplay?=null
 private var reader:ImageReader?=null
 private val thread=HandlerThread("RPC phone screen")
 private lateinit var handler:Handler
 private var last=0L
 @Volatile private var recording=false
 private var recorder:AudioRecord?=null
 private var audioThread:Thread?=null
 override fun onBind(intent:Intent?)=null
 override fun onCreate(){super.onCreate();thread.start();handler=Handler(thread.looper)}
 override fun onStartCommand(intent:Intent?,flags:Int,startId:Int):Int {
  if(intent?.action=="stop"){stopSelf();return START_NOT_STICKY}
  if(projection!=null)return START_NOT_STICKY
  val data=intent?.getParcelableExtra("data",Intent::class.java);if(data==null){stopSelf();return START_NOT_STICKY}
  val manager=getSystemService(NotificationManager::class.java)
  manager.createNotificationChannel(NotificationChannel("rpc_cast","Трансляция экрана",NotificationManager.IMPORTANCE_LOW))
  val stop=PendingIntent.getService(this,1,Intent(this,PhoneCastService::class.java).setAction("stop"),PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
  val notification=NotificationCompat.Builder(this,"rpc_cast").setSmallIcon(dev.rpc.controller.R.drawable.ic_rpc).setContentTitle("Экран передаётся в RPC").setContentText("Трансляция на подключённый компьютер").setOngoing(true).addAction(0,"Остановить",stop).build()
  startForeground(41,notification,ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION)
  try{
   projection=getSystemService(MediaProjectionManager::class.java).getMediaProjection(Activity.RESULT_OK,data)
   projection!!.registerCallback(object:MediaProjection.Callback(){override fun onStop(){stopSelf()};override fun onCapturedContentResize(width:Int,height:Int){if(display!=null)resize(width,height)}},handler)
   val bounds=getSystemService(android.view.WindowManager::class.java).maximumWindowMetrics.bounds
   prepare(bounds.width(),bounds.height())
   display=projection!!.createVirtualDisplay("RPC phone screen",reader!!.width,reader!!.height,resources.displayMetrics.densityDpi,DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,reader!!.surface,null,handler)
   PhoneCast.active.value=true;PhoneCast.error.value="";PhoneCast.remote?.send("mirror_start");if(PhoneCast.captureAudio)startAudio();handler.postDelayed(object:Runnable{override fun run(){if(PhoneCast.remote?.state?.value?.connected!=true)stopSelf()else handler.postDelayed(this,1000)}},1000)
  }catch(e:Exception){PhoneCast.error.value=e.message?:"Не удалось включить трансляцию";stopSelf()}
  return START_NOT_STICKY
 }
 @android.annotation.SuppressLint("MissingPermission")
 private fun startAudio(){
  try{
   val config=AudioPlaybackCaptureConfiguration.Builder(projection!!).addMatchingUsage(AudioAttributes.USAGE_MEDIA).addMatchingUsage(AudioAttributes.USAGE_GAME).addMatchingUsage(AudioAttributes.USAGE_UNKNOWN).excludeUid(android.os.Process.myUid()).build()
   val format=AudioFormat.Builder().setEncoding(AudioFormat.ENCODING_PCM_16BIT).setSampleRate(48000).setChannelMask(AudioFormat.CHANNEL_IN_STEREO).build()
   recorder=AudioRecord.Builder().setAudioFormat(format).setBufferSizeInBytes(maxOf(AudioRecord.getMinBufferSize(48000,AudioFormat.CHANNEL_IN_STEREO,AudioFormat.ENCODING_PCM_16BIT),15360)).setAudioPlaybackCaptureConfig(config).build()
   check(recorder!!.state==AudioRecord.STATE_INITIALIZED){"Не удалось начать передачу звука"};recorder!!.startRecording();recording=true
   val source=recorder!!
   audioThread=Thread({val block=ByteArray(3840);try{while(recording){val n=source.read(block,0,block.size,AudioRecord.READ_BLOCKING);if(n>0&&recording)PhoneCast.remote?.offerPhoneAudio(block.copyOf(n-n%4))else if(n<0&&recording)throw IllegalStateException("Запись звука остановлена ($n)")}}catch(e:Exception){if(recording){PhoneCast.error.value=e.message?:"Звук недоступен";recording=false}}},"RPC phone audio").apply{start()}
  }catch(e:Exception){PhoneCast.error.value="Трансляция без звука: ${e.message}";recorder?.release();recorder=null}
 }
 private fun prepare(width:Int,height:Int){
  val w=minOf(width,720);val h=(height.toLong()*w/width).toInt().coerceAtLeast(1)
  reader=ImageReader.newInstance(w,h,PixelFormat.RGBA_8888,2).also{source->source.setOnImageAvailableListener({r->
   val image=runCatching{r.acquireLatestImage()}.getOrNull()?:return@setOnImageAvailableListener
   image.use{if(SystemClock.elapsedRealtime()-last<80)return@use;val remote=PhoneCast.remote;if(remote==null||!remote.state.value.connected){stopSelf();return@use};last=SystemClock.elapsedRealtime()
    runCatching{val plane=it.planes[0];val stride=plane.rowStride/plane.pixelStride;val padded=Bitmap.createBitmap(stride,it.height,Bitmap.Config.ARGB_8888);padded.copyPixelsFromBuffer(plane.buffer);val cropped=Bitmap.createBitmap(padded,0,0,it.width,it.height);val bytes=ByteArrayOutputStream();cropped.compress(Bitmap.CompressFormat.JPEG,65,bytes);remote.offerPhoneFrame(bytes.toByteArray());if(cropped!==padded)cropped.recycle();padded.recycle()}
   }
  },handler)}
 }
 private fun resize(width:Int,height:Int){if(width<=0||height<=0)return;val targetWidth=minOf(width,720);val targetHeight=(height.toLong()*targetWidth/width).toInt().coerceAtLeast(1);if(reader?.width==targetWidth&&reader?.height==targetHeight)return;val old=reader;prepare(width,height);display?.surface=reader!!.surface;display?.resize(reader!!.width,reader!!.height,resources.displayMetrics.densityDpi);old?.close()}
 override fun onDestroy(){recording=false;runCatching{recorder?.stop()};audioThread?.join(500);recorder?.release();recorder=null;PhoneCast.active.value=false;PhoneCast.remote?.clearPhoneFrames();PhoneCast.remote?.send("mirror_stop");display?.release();display=null;reader?.close();reader=null;projection?.stop();projection=null;thread.quitSafely();stopForeground(STOP_FOREGROUND_REMOVE);super.onDestroy()}
}
