package dev.rpc.controller

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.BitmapFactory
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.*
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.google.zxing.*
import com.google.zxing.common.HybridBinarizer
import com.journeyapps.barcodescanner.*
import com.journeyapps.barcodescanner.camera.CenterCropStrategy
import kotlinx.coroutines.*

class PortraitScanner:ComponentActivity(){
    private var allowed by mutableStateOf(false)
    private var image by mutableStateOf<android.net.Uri?>(null)
    private var completed=false
    private val permission=registerForActivityResult(ActivityResultContracts.RequestPermission()){allowed=it}
    private val photo=registerForActivityResult(ActivityResultContracts.OpenDocument()){image=it}
    override fun onCreate(savedInstanceState:Bundle?){
        super.onCreate(savedInstanceState);window.setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);enableEdgeToEdge();androidx.core.view.WindowCompat.getInsetsController(window,window.decorView).apply{isAppearanceLightStatusBars=false;isAppearanceLightNavigationBars=false}
        allowed=ContextCompat.checkSelfPermission(this,Manifest.permission.CAMERA)==PackageManager.PERMISSION_GRANTED
        if(!allowed)permission.launch(Manifest.permission.CAMERA)
        val prefs=getSharedPreferences("rpc",0)
        setContent{
            val dark=when(prefs.getString("theme","system")){"light"->false;"dark"->true;else->isSystemInDarkTheme()}
            val colors=accentPalette(if(dark)dynamicDarkColorScheme(this)else dynamicLightColorScheme(this),prefs.getString("accent","system")?:"system",dark)
            val glass=prefs.getString("design","material")=="glassy"
            MaterialTheme(colorScheme=colors){CompositionLocalProvider(LocalRpcLook provides RpcLook(glassy=glass,dark=dark,reduceMotion=prefs.getBoolean("reduceMotion",false))){Scanner()}}
        }
    }
    override fun onResume(){super.onResume();allowed=ContextCompat.checkSelfPermission(this,Manifest.permission.CAMERA)==PackageManager.PERMISSION_GRANTED}
    private fun accept(value:String){
        if(completed)return
        completed=true
        window.decorView.performHapticFeedback(android.view.HapticFeedbackConstants.CONFIRM)
        setResult(RESULT_OK,Intent().putExtra("SCAN_RESULT",value).putExtra("SCAN_RESULT_FORMAT","QR_CODE"));finish()
    }
    @Composable private fun Scanner(){
        var preview by remember{mutableStateOf<BarcodeView?>(null)}
        var torch by remember{mutableStateOf(false)};var code by remember{mutableStateOf(false)}
        var error by remember{mutableStateOf("")};var loading by remember{mutableStateOf(false)}
        var side by remember{mutableFloatStateOf(0f)}
        val density=LocalDensity.current;val glass=LocalRpcLook.current.glassy
        val lifecycle=LocalLifecycleOwner.current.lifecycle
        val flash=remember{packageManager.hasSystemFeature(PackageManager.FEATURE_CAMERA_FLASH)}
        val accent=if(glass)Color.White else MaterialTheme.colorScheme.primary
        DisposableEffect(lifecycle,preview,allowed,code){
            val camera=preview
            val observer=LifecycleEventObserver{_,event->if(event==Lifecycle.Event.ON_RESUME&&allowed&&!code)camera?.resume();if(event==Lifecycle.Event.ON_PAUSE)camera?.pause()}
            lifecycle.addObserver(observer)
            if(allowed&&!code&&lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED))camera?.resume()else camera?.pause()
            onDispose{lifecycle.removeObserver(observer);camera?.pause()}
        }
        LaunchedEffect(image){val uri=image?:return@LaunchedEffect;loading=true;error=""
            try{
                val text=withContext(Dispatchers.IO){
                    val bounds=BitmapFactory.Options().apply{inJustDecodeBounds=true}
                    contentResolver.openInputStream(uri)?.use{BitmapFactory.decodeStream(it,null,bounds)}
                    require(bounds.outWidth>0&&bounds.outHeight>0)
                    var sample=1;while(maxOf(bounds.outWidth,bounds.outHeight)/sample>2048)sample*=2
                    val bitmap=contentResolver.openInputStream(uri)?.use{BitmapFactory.decodeStream(it,null,BitmapFactory.Options().apply{inSampleSize=sample})}?:error("Не удалось открыть изображение")
                    try{val pixels=IntArray(bitmap.width*bitmap.height);bitmap.getPixels(pixels,0,bitmap.width,0,0,bitmap.width,bitmap.height)
                        MultiFormatReader().decode(BinaryBitmap(HybridBinarizer(RGBLuminanceSource(bitmap.width,bitmap.height,pixels))),mapOf(DecodeHintType.POSSIBLE_FORMATS to listOf(BarcodeFormat.QR_CODE),DecodeHintType.TRY_HARDER to true)).text
                    }finally{bitmap.recycle()}
                }
                if(validPairingCode(text))accept(text)else error="На изображении нет кода RPC"
            }catch(e:CancellationException){throw e}catch(_:Exception){error="QR-код не найден. Попробуйте другое изображение."}finally{loading=false;image=null}
        }
        Box(Modifier.fillMaxSize().background(Color.Black).onSizeChanged{side=minOf(it.width*.76f,it.height*.46f,with(density){320.dp.toPx()})}){
            if(allowed)AndroidView(factory={context->BarcodeView(context).also{camera->
                camera.addStateListener(object:CameraPreview.StateListener{
                    override fun previewSized(){}
                    override fun previewStarted(){}
                    override fun previewStopped(){}
                    override fun cameraClosed(){}
                    override fun cameraError(exception:Exception){error="Камера недоступна. Можно выбрать код из фото."}
                })
                camera.decoderFactory=DefaultDecoderFactory(listOf(BarcodeFormat.QR_CODE))
                camera.setPreviewScalingStrategy(CenterCropStrategy())
                camera.cameraSettings.isAutoFocusEnabled=true
                camera.decodeContinuous(object:BarcodeCallback{
                    override fun barcodeResult(result:BarcodeResult){if(validPairingCode(result.text))accept(result.text)else error="Это не код сопряжения RPC"}
                    override fun possibleResultPoints(points:MutableList<ResultPoint>?){}
                });preview=camera
            }},update={camera->if(side>0)camera.framingRectSize=com.journeyapps.barcodescanner.Size(side.toInt(),side.toInt());camera.setTorch(torch)},modifier=Modifier.fillMaxSize())
            Canvas(Modifier.fillMaxSize()){
                val left=(size.width-side)/2;val top=(size.height-side)/2
                val cutout=Path().apply{fillType=PathFillType.EvenOdd;addRect(Rect(Offset.Zero,size));addRoundRect(RoundRect(left,top,left+side,top+side,CornerRadius(28.dp.toPx())))}
                drawPath(cutout,Color.Black.copy(alpha=.5f))
                drawRoundRect(accent,Offset(left,top),Size(side,side),CornerRadius(28.dp.toPx()),style=Stroke(2.dp.toPx()))
            }
            Row(Modifier.fillMaxWidth().statusBarsPadding().padding(16.dp),verticalAlignment=Alignment.CenterVertically){
                ScannerButton(Icons.Outlined.Close,"Закрыть"){finish()};Spacer(Modifier.weight(1f))
                Text("Сканировать QR",color=Color.White,style=MaterialTheme.typography.titleMedium)
                Spacer(Modifier.weight(1f));if(flash)ScannerButton(if(torch)Icons.Outlined.FlashlightOff else Icons.Outlined.FlashlightOn,if(torch)"Выключить фонарик"else"Включить фонарик"){torch=!torch}else Spacer(Modifier.size(48.dp))
            }
            if(!allowed)Column(Modifier.align(Alignment.Center).padding(32.dp),horizontalAlignment=Alignment.CenterHorizontally){
                Text("Нужен доступ к камере",color=Color.White,style=MaterialTheme.typography.titleLarge)
                Spacer(Modifier.height(16.dp));Button(onClick={permission.launch(Manifest.permission.CAMERA)}){Text("Разрешить камеру")};TextButton(onClick={startActivity(Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,android.net.Uri.parse("package:$packageName")))}){Text("Открыть настройки",color=Color.White)}
            }
            Column(Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(24.dp),horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.spacedBy(12.dp)){
                Text(if(error.isEmpty())"Наведите камеру на код в RPC на компьютере"else error,color=Color.White,style=MaterialTheme.typography.bodyLarge,textAlign=androidx.compose.ui.text.style.TextAlign.Center)
                if(loading)LinearProgressIndicator(Modifier.fillMaxWidth())
                Row(horizontalArrangement=Arrangement.spacedBy(12.dp)){
                    FilledTonalButton(onClick={photo.launch(arrayOf("image/*"))},enabled=!loading){if(glass)GSymbol(Icons.Outlined.PhotoLibrary,null)else Icon(Icons.Outlined.PhotoLibrary,null);Spacer(Modifier.width(8.dp));Text("Из фото")}
                    FilledTonalButton(onClick={code=true}){if(glass)GSymbol(Icons.Outlined.Keyboard,null)else Icon(Icons.Outlined.Keyboard,null);Spacer(Modifier.width(8.dp));Text("Ввести код")}
                }
            }
            if(code)PairingCodeSheet({code=false},{accept(it)})
        }
    }
}

@Composable private fun ScannerButton(icon:androidx.compose.ui.graphics.vector.ImageVector,label:String,onClick:()->Unit){
    IconButton(onClick,Modifier.size(48.dp).background(Color.Black.copy(alpha=.3f),CircleShape)){
        if(LocalRpcLook.current.glassy)GSymbol(icon,label,tint=Color.White)else Icon(icon,label,tint=Color.White)
    }
}
