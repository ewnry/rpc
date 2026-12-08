package dev.rpc.controller



import android.app.Application

import android.graphics.Bitmap

import android.graphics.BitmapFactory

import android.os.Build

import android.security.keystore.KeyGenParameterSpec

import android.security.keystore.KeyProperties

import android.util.Base64

import androidx.lifecycle.AndroidViewModel

import kotlinx.coroutines.*

import kotlinx.coroutines.flow.MutableStateFlow

import org.json.JSONObject

import java.io.DataInputStream

import java.io.DataOutputStream

import java.net.InetAddress

import java.net.InetSocketAddress

import java.net.Socket

import java.security.KeyStore

import java.security.MessageDigest

import java.security.cert.X509Certificate

import java.util.UUID

import java.util.concurrent.LinkedBlockingQueue

import javax.crypto.Cipher

import javax.crypto.KeyGenerator

import javax.crypto.SecretKey

import javax.crypto.spec.GCMParameterSpec

import javax.net.ssl.*



data class RemoteState(val connected:Boolean=false,val busy:Boolean=false,val message:String="Подключите свой компьютер",val host:String="",val bitmap:Bitmap?=null,val keyboard:JSONObject=JSONObject(),val mouse:Boolean=true,val keys:Boolean=true,val screen:Boolean=true)

data class StreamCursor(val x:Float=0f,val y:Float=0f,val visible:Boolean=false,val monitor:Int=0)

class Remote(app:Application):AndroidViewModel(app) {

    private val vaultLock=Any()
    private val vaultRevisions=java.util.concurrent.ConcurrentHashMap<String,java.util.concurrent.atomic.AtomicLong>()
    fun writeVaultLater(name:String,value:String){val revision=vaultRevisions.computeIfAbsent(name){java.util.concurrent.atomic.AtomicLong()};val expected=revision.incrementAndGet();scope.launch{synchronized(vaultLock){if(revision.get()==expected)writeVault(name,value)}}}
    fun readVault(name:String):String?=synchronized(vaultLock){runCatching{val bytes=java.io.File(getApplication<Application>().filesDir,name).readBytes();val c=Cipher.getInstance("AES/GCM/NoPadding");c.init(Cipher.DECRYPT_MODE,key(),GCMParameterSpec(128,bytes.copyOfRange(0,12)));String(c.doFinal(bytes.copyOfRange(12,bytes.size)))}.getOrNull()}
    fun writeVault(name:String,value:String)=synchronized(vaultLock){val c=Cipher.getInstance("AES/GCM/NoPadding");c.init(Cipher.ENCRYPT_MODE,key());val file=android.util.AtomicFile(java.io.File(getApplication<Application>().filesDir,name));val out=file.startWrite();try{out.write(c.iv+c.doFinal(value.toByteArray()));file.finishWrite(out)}catch(e:Exception){file.failWrite(out);throw e}}
    fun rememberWake(info:JSONObject){activeConfig?.let{it.put("wake",info);save(it)}}
    fun wakeComputer(pc:JSONObject){scope.launch{runCatching{val info=pc.optJSONObject("wake")?:error("Сначала настройте пробуждение, пока ПК включён");val mac=info.getString("mac").replace(":","").replace("-","");require(mac.matches(Regex("[0-9a-fA-F]{12}")));val address=java.net.InetAddress.getByName(info.getString("ip")).address;val prefix=info.optInt("prefix",24).coerceIn(1,30);require(address.size==4);var number=0L;address.forEach{number=(number shl 8)or(it.toLong()and 255)};val mask=(0xffffffffL shl (32-prefix))and 0xffffffffL;val broadcast=(number and mask)or(mask xor 0xffffffffL);val destination=java.net.InetAddress.getByAddress(ByteArray(4){(broadcast shr ((3-it)*8)).toByte()});val bytes=ByteArray(102){if(it<6)0xff.toByte()else mac.substring(((it-6)%6)*2,((it-6)%6)*2+2).toInt(16).toByte()};java.net.DatagramSocket().use{it.broadcast=true;repeat(3){_->it.send(java.net.DatagramPacket(bytes,bytes.size,destination,9))}};state.value=state.value.copy(message="Команда пробуждения отправлена. Ожидаем компьютер…");delay(2000);chooseComputer(pc.getString("pin"))}.onFailure{state.value=state.value.copy(message=it.message?:"Не удалось отправить команду пробуждения")}}}
    fun previewPath(pin:String)=java.io.File(getApplication<Application>().filesDir,"previews/$pin.jpg")
    val audioError=MutableStateFlow("")
    val pcSound=MutableStateFlow(true)
    val castSound=MutableStateFlow(true)
    private var hostAdmin=false
    val needsElevation=MutableStateFlow(false)
    fun accessError(message:String):String{if(!hostAdmin&&(message.contains("os error 5")||message.contains("Access is denied",true)||message.contains("отказано в доступе",true)||message.contains("Windows отклонила ввод")))needsElevation.value=true;return message}
    val keyboardTouchpad=MutableStateFlow(false)
    val releaseGeneration=MutableStateFlow(0)
    val cursorSprite=MutableStateFlow<CursorSprite?>(null)
    val cursorSize=MutableStateFlow(32f)
    val cursor=MutableStateFlow(StreamCursor())
    val measuredFps=MutableStateFlow(0)
    val liquidStyle=MutableStateFlow("blur")
    val liquidBlur=MutableStateFlow(20f)
    val liquidTint=MutableStateFlow(.32f)
    val liquidRefraction=MutableStateFlow(16f)
    val accent=MutableStateFlow("system")
    val wallpaper=MutableStateFlow("none")
    val wallpaperBlur=MutableStateFlow(8f)
    val wallpaperDim=MutableStateFlow(.15f)
    val design=MutableStateFlow("material")
    val reduceTransparency=MutableStateFlow(false)
    val reduceMotion=MutableStateFlow(false)
    val theme=MutableStateFlow("system")
    val keepAwake=MutableStateFlow(true)
    val stream=MutableStateFlow(JSONObject().put("fps",12).put("quality",65).put("monitor",0))
    val computers=MutableStateFlow(listOf<JSONObject>())
    val autoConnect=MutableStateFlow(true)
    val sensitivity=MutableStateFlow(1f)
    val screenMode=MutableStateFlow("touch")
    val monitors=MutableStateFlow(listOf<String>())
    val state=MutableStateFlow(RemoteState())

    @Volatile var viewing=false
        set(value){if(field&&!value)send("screen_stop");field=value}

    @Volatile private var socket:SSLSocket?=null

    private val sessionGeneration=java.util.concurrent.atomic.AtomicLong(0)
    private val socketLock=Any()
    private fun closeSocketAsync(value:SSLSocket?){if(value!=null)java.util.concurrent.ForkJoinPool.commonPool().execute{runCatching{value.close()}}}
    private var activeConfig:JSONObject?=null
    private var retry:Job?=null
    private var job:Job?=null

    private val scope=CoroutineScope(SupervisorJob()+Dispatchers.IO)

    private val phoneAudio=java.util.concurrent.ArrayBlockingQueue<ByteArray>(10)
    fun offerPhoneAudio(bytes:ByteArray){if(state.value.connected&&!phoneAudio.offer(bytes)){phoneAudio.poll();phoneAudio.offer(bytes)}}
    private val phoneFrame=java.util.concurrent.atomic.AtomicReference<ByteArray?>(null)
    fun offerPhoneFrame(bytes:ByteArray){if(state.value.connected)phoneFrame.set(bytes)}
    fun clearPhoneFrames(){phoneFrame.set(null);phoneAudio.clear()}
    private val requests=java.util.concurrent.ConcurrentHashMap<String,CompletableDeferred<JSONObject>>()
    suspend fun request(op:String,vararg args:Pair<String,Any>):JSONObject {check(state.value.connected){"No connection"};val id=UUID.randomUUID().toString();val result=CompletableDeferred<JSONObject>();requests[id]=result;send(op,"request" to id,*args);try{return withTimeout(30000){result.await()}}finally{requests.remove(id)}}
    private val queue=LinkedBlockingQueue<JSONObject>(256)

    private val prefs=app.getSharedPreferences("rpc",0)

    private val id=prefs.getString("id",null)?:UUID.randomUUID().toString().also{prefs.edit().putString("id",it).apply()}

    private fun key():SecretKey { val ks=KeyStore.getInstance("AndroidKeyStore").apply{load(null)};return (ks.getKey("rpc",null) as? SecretKey)?:KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES,"AndroidKeyStore").apply{init(KeyGenParameterSpec.Builder("rpc",KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT).setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build())}.generateKey() }

    private fun save(config:JSONObject){val cipher=Cipher.getInstance("AES/GCM/NoPadding");cipher.init(Cipher.ENCRYPT_MODE,key());prefs.edit().putString("connection",Base64.encodeToString(cipher.iv+cipher.doFinal(config.toString().toByteArray()),Base64.NO_WRAP)).apply();val list=computers.value.toMutableList();list.removeAll{it.optString("pin")==config.optString("pin")};list.add(config);computers.value=list;val archive=org.json.JSONArray();list.forEach{archive.put(it)};val vault=Cipher.getInstance("AES/GCM/NoPadding");vault.init(Cipher.ENCRYPT_MODE,key());prefs.edit().putString("computers",Base64.encodeToString(vault.iv+vault.doFinal(archive.toString().toByteArray()),Base64.NO_WRAP)).apply()}

    private fun load():JSONObject?=runCatching{val bytes=Base64.decode(prefs.getString("connection",null)?:return null,Base64.NO_WRAP);val c=Cipher.getInstance("AES/GCM/NoPadding");c.init(Cipher.DECRYPT_MODE,key(),GCMParameterSpec(128,bytes.copyOfRange(0,12)));JSONObject(String(c.doFinal(bytes.copyOfRange(12,bytes.size))))}.getOrNull()

    init {keyboardTouchpad.value=prefs.getBoolean("keyboardTouchpad",false);cursorSize.value=prefs.getFloat("cursorSize",32f).coerceIn(16f,96f);liquidStyle.value=prefs.getString("liquidStyle","blur")?:"blur";liquidBlur.value=prefs.getFloat("liquidBlur",20f);liquidTint.value=prefs.getFloat("liquidTint",.32f);liquidRefraction.value=prefs.getFloat("liquidRefraction",16f);accent.value=prefs.getString("accent","system")?:"system";wallpaper.value=prefs.getString("wallpaper","none")?:"none";wallpaperBlur.value=prefs.getFloat("wallpaperBlur",8f);wallpaperDim.value=prefs.getFloat("wallpaperDim",.15f);design.value=prefs.getString("design","material")?:"material";reduceTransparency.value=prefs.getBoolean("reduceTransparency",false);reduceMotion.value=prefs.getBoolean("reduceMotion",false);pcSound.value=prefs.getBoolean("pcSound",true);castSound.value=prefs.getBoolean("castSound",true);theme.value=prefs.getString("theme","system")?:"system";keepAwake.value=prefs.getBoolean("awake",true);autoConnect.value=prefs.getBoolean("auto",true);sensitivity.value=prefs.getFloat("sensitivity",1f);screenMode.value=prefs.getString("mode","touch")?:"touch";runCatching{val bytes=Base64.decode(prefs.getString("computers","")!!,Base64.NO_WRAP);val c=Cipher.getInstance("AES/GCM/NoPadding");c.init(Cipher.DECRYPT_MODE,key(),GCMParameterSpec(128,bytes.copyOfRange(0,12)));val a=org.json.JSONArray(String(c.doFinal(bytes.copyOfRange(12,bytes.size))));computers.value=(0 until a.length()).map{a.getJSONObject(it)}};if(autoConnect.value)reconnect()}
    fun setPcSound(value:Boolean){pcSound.value=value;audioError.value="";prefs.edit().putBoolean("pcSound",value).apply()}
    fun setCastSound(value:Boolean){castSound.value=value;prefs.edit().putBoolean("castSound",value).apply()}
    fun setLiquidPreset(value:String){val preset=when(value){"clear"->Triple(3f,.14f,22f);"frosted"->Triple(30f,.58f,4f);else->Triple(20f,.32f,16f)};liquidStyle.value=value;liquidBlur.value=preset.first;liquidTint.value=preset.second;liquidRefraction.value=preset.third;prefs.edit().putString("liquidStyle",value).putFloat("liquidBlur",preset.first).putFloat("liquidTint",preset.second).putFloat("liquidRefraction",preset.third).apply()}
    fun setLiquidBlur(value:Float,persist:Boolean=true){liquidBlur.value=value.coerceIn(0f,40f);if(persist)prefs.edit().putFloat("liquidBlur",liquidBlur.value).apply()}
    fun setLiquidTint(value:Float,persist:Boolean=true){liquidTint.value=value.coerceIn(.08f,.8f);if(persist)prefs.edit().putFloat("liquidTint",liquidTint.value).apply()}
    fun setLiquidRefraction(value:Float,persist:Boolean=true){liquidRefraction.value=value.coerceIn(0f,30f);if(persist)prefs.edit().putFloat("liquidRefraction",liquidRefraction.value).apply()}
    fun setAccent(value:String){if(value!="system"&&!value.matches(Regex("#[0-9a-fA-F]{6}")))return;accent.value=value;prefs.edit().putString("accent",value).apply()}
    fun setWallpaper(value:String){wallpaper.value=value;prefs.edit().putString("wallpaper",value).apply()}
    fun setWallpaperBlur(value:Float,persist:Boolean=true){wallpaperBlur.value=value.coerceIn(0f,30f);if(persist)prefs.edit().putFloat("wallpaperBlur",wallpaperBlur.value).apply()}
    fun setWallpaperDim(value:Float,persist:Boolean=true){wallpaperDim.value=value.coerceIn(0f,.65f);if(persist)prefs.edit().putFloat("wallpaperDim",wallpaperDim.value).apply()}
    fun setDesign(value:String){if(value !in listOf("material","glassy"))return;design.value=value;prefs.edit().putString("design",value).apply()}
    fun setReduceTransparency(value:Boolean){reduceTransparency.value=value;prefs.edit().putBoolean("reduceTransparency",value).apply()}
    fun setReduceMotion(value:Boolean){reduceMotion.value=value;prefs.edit().putBoolean("reduceMotion",value).apply()}
    fun setTheme(value:String){theme.value=value;prefs.edit().putString("theme",value).apply()}
    fun setAwake(value:Boolean){keepAwake.value=value;prefs.edit().putBoolean("awake",value).apply()}
    fun setAuto(value:Boolean){if(!value)retry?.cancel();autoConnect.value=value;prefs.edit().putBoolean("auto",value).apply()}
    fun setCursorSize(value:Float,persist:Boolean=true){if(!value.isFinite())return;cursorSize.value=value.coerceIn(16f,96f);if(persist)prefs.edit().putFloat("cursorSize",cursorSize.value).apply()}
    fun setKeyboardTouchpad(value:Boolean){release();keyboardTouchpad.value=value;prefs.edit().putBoolean("keyboardTouchpad",value).apply()}
    fun setSensitivity(value:Float){sensitivity.value=value;prefs.edit().putFloat("sensitivity",value).apply()}
    fun setMode(value:String){screenMode.value=value;prefs.edit().putString("mode",value).apply()}
    fun chooseComputer(pin:String){computers.value.find{it.optString("pin")==pin}?.let{connect(it)}}
    fun configure(key:String,value:Int){send("stream_settings",key to value)}
    fun reconnect(){val config=load();if(config==null){state.value=RemoteState(message="Сначала выполните сопряжение с ПК");return};connect(config)}

    fun pair(uri:String){try{require(uri.trim().startsWith("rpc://"));val data=Base64.decode(uri.trim().removePrefix("rpc://"),Base64.URL_SAFE or Base64.NO_PADDING or Base64.NO_WRAP);connect(JSONObject(String(data)))}catch(e:Exception){state.value=RemoteState(message="Неверный код сопряжения")}}

    fun forget(){val pin=activeConfig?.optString("pin")?:load()?.optString("pin");disconnect();computers.value=computers.value.filter{it.optString("pin")!=pin};val archive=org.json.JSONArray();computers.value.forEach{archive.put(it)};val vault=Cipher.getInstance("AES/GCM/NoPadding");vault.init(Cipher.ENCRYPT_MODE,key());prefs.edit().remove("connection").putString("computers",Base64.encodeToString(vault.iv+vault.doFinal(archive.toString().toByteArray()),Base64.NO_WRAP)).apply();state.value=RemoteState(message="Компьютер удалён. Отзовите устройство и в RPC на ПК.")}

    fun disconnect(){cursorSprite.value=null;cursor.value=StreamCursor();sessionGeneration.incrementAndGet();PhoneCast.stop(getApplication());clearPhoneFrames();retry?.cancel();job?.cancel();val previous=synchronized(socketLock){socket.also{socket=null}};closeSocketAsync(previous);requests.values.forEach{it.completeExceptionally(java.io.IOException("Соединение закрыто"))};requests.clear();queue.clear();state.value=state.value.copy(connected=false,busy=false,bitmap=null,message="Отключено")}

    fun send(op:String,vararg args:Pair<String,Any>){if(!state.value.connected)return;val packet=JSONObject().put("op",op);args.forEach{packet.put(it.first,it.second)};if(!queue.offer(packet)){closeSocketAsync(socket)}}

    fun click(right:Boolean=false){send("button","right" to right,"down" to true);send("button","right" to right,"down" to false)}

    fun tapKey(vk:Int){send("key","vk" to vk,"down" to true);send("key","vk" to vk,"down" to false)}

    fun release(){releaseGeneration.value++;send("release")}

    private fun connect(config:JSONObject){disconnect();val generation=sessionGeneration.get();job=scope.launch{var ownSocket:SSLSocket?=null;var stage="TCP";try{state.value=RemoteState(busy=true,message="Подключение…",host=config.getString("host"));val address=InetAddress.getByName(config.getString("host"));require(address.isSiteLocalAddress && !address.isLoopbackAddress){"Нужен локальный IP компьютера"};val pin=config.getString("pin");val trust=object:X509TrustManager{override fun getAcceptedIssuers()=emptyArray<X509Certificate>();override fun checkClientTrusted(c:Array<X509Certificate>,a:String){};override fun checkServerTrusted(c:Array<X509Certificate>,a:String){require(c.isNotEmpty());val actual=Base64.encodeToString(MessageDigest.getInstance("SHA-256").digest(c[0].encoded),Base64.URL_SAFE or Base64.NO_PADDING or Base64.NO_WRAP);if(!MessageDigest.isEqual(actual.toByteArray(),pin.toByteArray()))throw java.security.cert.CertificateException("Сертификат ПК изменился. Выполните сопряжение заново.")}}

        val context=SSLContext.getInstance("TLS").apply{init(null,arrayOf(trust),null)};val tcp=Socket();tcp.connect(InetSocketAddress(address,config.getInt("port")),4000);val ssl=context.socketFactory.createSocket(tcp,config.getString("host"),config.getInt("port"),true) as SSLSocket;ownSocket=ssl;ensureActive();synchronized(socketLock){if(sessionGeneration.get()!=generation)throw CancellationException("Connection replaced");socket=ssl};ssl.soTimeout=35000;ssl.tcpNoDelay=true;stage="TLS";ssl.startHandshake();stage="сопряжение";ensureActive();val input=DataInputStream(ssl.inputStream);val output=DataOutputStream(ssl.outputStream)

        fun write(v:JSONObject){val bytes=v.toString().toByteArray();output.writeInt(bytes.size);output.write(bytes);output.flush()}

        fun read():Pair<Int,ByteArray>{val length=input.readInt();require(length in 1..16_777_216){"Неверный пакет"};val type=input.readUnsignedByte();return type to ByteArray(length-1).also{input.readFully(it)}}

        write(JSONObject().put("op","auth").put("id",id).put("name",Build.MODEL).put("token",config.getString("token")));val initial=read();val ready=JSONObject(String(initial.second));require(ready.optString("op")=="ready"){"Доступ отозван или код истёк. Сопрягите устройства заново."};if(!ready.isNull("token"))config.put("token",ready.getString("token"));ensureActive();if(sessionGeneration.get()!=generation)throw CancellationException("Connection replaced");cursorSprite.value=null;cursor.value=StreamCursor();activeConfig=config;hostAdmin=ready.optBoolean("admin");ready.optJSONObject("wake")?.let{config.put("wake",it)};config.put("name",ready.optString("name",config.getString("host")));save(config);stream.value=JSONObject().put("fps",ready.optInt("fps",12)).put("quality",ready.optInt("quality",65)).put("monitor",ready.optInt("monitor",0));state.value=RemoteState(connected=true,message="Подключено",host=config.getString("host"),keyboard=ready.getJSONObject("keyboard"),mouse=ready.optBoolean("mouse"),keys=ready.optBoolean("keys"),screen=ready.optBoolean("screen"));val fps=ready.optInt("fps",12).coerceIn(1,20);config.optJSONObject("stream")?.let{saved->send("stream_settings","fps" to saved.optInt("fps",12),"quality" to saved.optInt("quality",65),"monitor" to saved.optInt("monitor",0))};val displays=ready.optJSONArray("monitors");monitors.value=(0 until (displays?.length()?:0)).map{displays!!.getString(it)}

        val audioPending=java.util.concurrent.atomic.AtomicBoolean(false);val speaker=PcAudio{audioError.value=it;pcSound.value=false};var previewTime=0L;var frames=0;var countStart=System.currentTimeMillis();val inFlight=java.util.concurrent.atomic.AtomicInteger(0);coroutineScope{val writer=launch(Dispatchers.IO){var last=0L;var lastAudio=0L;var soundWasOn=false;while(isActive){val packet=queue.poll(2,java.util.concurrent.TimeUnit.MILLISECONDS);if(packet!=null)write(packet);phoneFrame.getAndSet(null)?.let{bytes->write(JSONObject().put("op","mirror_frame").put("image",Base64.encodeToString(bytes,Base64.NO_WRAP)))};repeat(3){phoneAudio.poll()?.let{pcm->write(JSONObject().put("op","mirror_audio").put("pcm",Base64.encodeToString(pcm,Base64.NO_WRAP)))}};val now=System.currentTimeMillis();val soundOn=viewing&&pcSound.value&&!PhoneCast.active.value;if(soundWasOn&&!soundOn){write(JSONObject().put("op","audio_stop"));speaker.clear()};soundWasOn=soundOn;if(soundOn&&now-lastAudio>=20&&audioPending.compareAndSet(false,true)){write(JSONObject().put("op","audio_pull"));lastAudio=now};val interval=if(viewing)1000L/stream.value.optInt("fps",12).coerceIn(1,120) else 1000L;if(now-last>=interval){if(!viewing||(inFlight.get()<2&&inFlight.incrementAndGet()<=2))write(JSONObject().put("op",if(viewing)"frame" else "ping"));last=now}}};try{while(isActive){val(type,data)=read();if(type==2){audioPending.set(false);if(viewing&&pcSound.value&&!PhoneCast.active.value)speaker.offer(data)}else if(type==1){inFlight.updateAndGet{(it-1).coerceAtLeast(0)};frames++;val now=System.currentTimeMillis();if(now-countStart>=1000){measuredFps.value=(frames*1000L/(now-countStart)).toInt();frames=0;countStart=now};val bitmap=BitmapFactory.decodeByteArray(data,0,data.size);if(bitmap!=null&&now-previewTime>5000){runCatching{val file=previewPath(config.getString("pin"));file.parentFile?.mkdirs();val small=Bitmap.createScaledBitmap(bitmap,360,(bitmap.height*360/bitmap.width).coerceAtLeast(1),true);file.outputStream().use{small.compress(Bitmap.CompressFormat.JPEG,70,it)};if(small!==bitmap)small.recycle()};previewTime=now};state.value=state.value.copy(bitmap=bitmap)}else{val v=JSONObject(String(data));when(v.optString("op")){"cursor"->{if(v.has("shape"))cursorSprite.value=v.optJSONObject("shape")?.let{decodeCursor(it)};cursor.value=StreamCursor(v.optDouble("x",0.0).toFloat(),v.optDouble("y",0.0).toFloat(),v.optBoolean("visible"),v.optInt("monitor"))};"audio_error"->{audioPending.set(false);audioError.value=v.optString("message");pcSound.value=false};"mirror_audio_error"->{PhoneCast.error.value=v.optString("message");PhoneCast.stop(getApplication())};"idle"->inFlight.updateAndGet{(it-1).coerceAtLeast(0)};"reply"->{val r=requests.remove(v.optString("request"));if(v.has("error"))r?.completeExceptionally(IllegalStateException(accessError(v.getString("error"))))else r?.complete(v.getJSONObject("data"))};"stream_settings"->{stream.value=v;activeConfig?.let{it.put("stream",v);save(it)}};"keyboard"->state.value=state.value.copy(keyboard=v.getJSONObject("keyboard"));"error"->state.value=state.value.copy(message=accessError(v.optString("message")))}}}}finally{writer.cancel();speaker.close();ssl.close()}}

    }catch(e:Exception){if(isActive&&sessionGeneration.get()==generation){val network=e is java.io.IOException;state.value=state.value.copy(connected=false,busy=false,bitmap=null,message=if(network)"Соединение прервано"else e.message?:"Не удалось подключиться");if(network&&e !is SSLHandshakeException&&autoConnect.value&&computers.value.any{it.optString("pin")==config.optString("pin")}){retry=scope.launch{delay(2500);if(!state.value.connected&&!state.value.busy)connect(config)}}}}finally{closeSocketAsync(ownSocket);synchronized(socketLock){if(socket===ownSocket)socket=null}}}}

    override fun onCleared(){disconnect();scope.cancel()}

}

