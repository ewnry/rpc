package dev.rpc.controller



import android.os.Bundle
import kotlinx.coroutines.launch

import androidx.activity.ComponentActivity

import androidx.activity.compose.setContent

import androidx.activity.enableEdgeToEdge

import androidx.activity.result.contract.ActivityResultContracts

import androidx.activity.viewModels

import androidx.compose.foundation.*

import androidx.compose.foundation.gestures.detectDragGestures

import androidx.compose.foundation.gestures.detectTapGestures

import androidx.compose.foundation.layout.*

import androidx.compose.foundation.shape.RoundedCornerShape

import androidx.compose.material.icons.Icons

import androidx.compose.material.icons.outlined.*

import androidx.compose.material3.*

import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.spring
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.foundation.gestures.detectHorizontalDragGestures

import androidx.compose.ui.Alignment

import androidx.compose.ui.Modifier

import androidx.compose.ui.graphics.Color

import androidx.compose.ui.graphics.asImageBitmap

import androidx.compose.ui.input.pointer.pointerInput

import androidx.compose.ui.layout.ContentScale

import androidx.compose.ui.platform.LocalContext

import androidx.compose.ui.unit.dp

import androidx.lifecycle.Lifecycle

import androidx.lifecycle.LifecycleEventObserver

import androidx.lifecycle.compose.LocalLifecycleOwner

import com.journeyapps.barcodescanner.ScanContract

import com.journeyapps.barcodescanner.ScanOptions



class MainActivity:ComponentActivity(){

    private val remote:Remote by viewModels()

    private val cast=registerForActivityResult(ActivityResultContracts.StartActivityForResult()){result->if(result.resultCode==RESULT_OK&&result.data!=null){PhoneCast.remote=remote;androidx.core.content.ContextCompat.startForegroundService(this,android.content.Intent(this,PhoneCastService::class.java).putExtra("data",result.data))}}
    private val audioPermission=registerForActivityResult(ActivityResultContracts.RequestPermission()){allowed->PhoneCast.captureAudio=allowed&&remote.castSound.value;if(!allowed)android.widget.Toast.makeText(this,"Трансляция без звука: доступ к записи звука не разрешён",android.widget.Toast.LENGTH_LONG).show();launchCast()}
    private fun launchCast(){if(remote.state.value.connected)cast.launch(getSystemService(android.media.projection.MediaProjectionManager::class.java).createScreenCaptureIntent())}
    fun startPhoneCast(){if(!remote.state.value.connected)return;PhoneCast.captureAudio=remote.castSound.value;if(remote.castSound.value&&checkSelfPermission(android.Manifest.permission.RECORD_AUDIO)!=android.content.pm.PackageManager.PERMISSION_GRANTED)audioPermission.launch(android.Manifest.permission.RECORD_AUDIO)else launchCast()}
    private val scanner=registerForActivityResult(ScanContract()){if(it.contents!=null)remote.pair(it.contents)}

    override fun onCreate(savedInstanceState:Bundle?){super.onCreate(savedInstanceState);window.setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);enableEdgeToEdge();setContent{val theme by remote.theme.collectAsState();val dark=if(theme=="system")isSystemInDarkTheme()else theme=="dark";val ctx=LocalContext.current;val scheme=if(dark)dynamicDarkColorScheme(ctx)else dynamicLightColorScheme(ctx);MaterialTheme(colorScheme=scheme){RpcDesign(remote,dark){val scan:()->Unit={scanner.launch(ScanOptions().setDesiredBarcodeFormats(ScanOptions.QR_CODE).setPrompt("Отсканируйте код в RPC на компьютере").setBeepEnabled(false).setCaptureActivity(PortraitScanner::class.java).setOrientationLocked(true))};if(LocalRpcLook.current.glassy)GlassApp(remote,scan)else Rpc(remote,scan)}}}}

}

@Composable fun Rpc(remote:Remote,scan:()->Unit){val s by remote.state.collectAsState();var tab by rememberSaveable{mutableIntStateOf(0)};var code by remember{mutableStateOf("")};var manual by remember{mutableStateOf(false)};var fullKeyboard by rememberSaveable{mutableStateOf(false)};var showScreenDock by remember{mutableStateOf(false)};var showComputers by remember{mutableStateOf(false)};var keyboardReturn by rememberSaveable{mutableIntStateOf(0)};val landscape=androidx.compose.ui.platform.LocalConfiguration.current.orientation==android.content.res.Configuration.ORIENTATION_LANDSCAPE;val lifecycle=LocalLifecycleOwner.current.lifecycle

val isViewing by rememberUpdatedState(tab==1&&s.connected)
DisposableEffect(lifecycle){val observer=LifecycleEventObserver{_,event->if(event==Lifecycle.Event.ON_START)remote.viewing=isViewing;if(event==Lifecycle.Event.ON_STOP){remote.release();remote.viewing=false;remote.send("camera_stop")}};lifecycle.addObserver(observer);onDispose{lifecycle.removeObserver(observer);remote.release()}}

LaunchedEffect(tab,s.connected){remote.release();remote.viewing=tab==1&&s.connected}

StreamImmersive((tab==1&&s.connected&&landscape)||(tab==2&&(landscape||fullKeyboard)))
val activity=LocalContext.current as android.app.Activity
val awake by remote.keepAwake.collectAsState()
DisposableEffect(awake){if(awake)activity.window.addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)else activity.window.clearFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);onDispose{}}
KeyboardOrientation(tab==2&&fullKeyboard)
fun selectTab(next:Int){if(next==2&&tab!=2){keyboardReturn=tab;fullKeyboard=landscape}else if(next!=2)fullKeyboard=false;tab=next;showScreenDock=false}
fun leaveKeyboard(){remote.release();tab=keyboardReturn.takeIf{it in 0..4&&it!=2}?:0;fullKeyboard=false}
androidx.activity.compose.BackHandler(tab==2){leaveKeyboard()}
val look=LocalRpcLook.current
val dockVisible=s.connected&&!showComputers&&tab!=1&&!(tab==2&&(fullKeyboard||landscape))
Scaffold(containerColor=MaterialTheme.colorScheme.background,bottomBar={if(!look.glassy&&dockVisible&&!landscape)RpcDock(tab){selectTab(it)}}){padding->Box(Modifier.fillMaxSize()){Column(Modifier.fillMaxSize().then(if(tab==1)Modifier else Modifier.padding(padding)).padding(start=if(dockVisible&&landscape)88.dp else 0.dp).padding(horizontal=if(tab==1)0.dp else 16.dp).rpcBackdropSource(enabled=tab!=1).background(MaterialTheme.colorScheme.background).padding(top=if(look.glassy&&!landscape&&!fullKeyboard)64.dp else 0.dp,bottom=if(look.glassy&&dockVisible&&(tab==0||tab==2))88.dp else 0.dp),verticalArrangement=Arrangement.spacedBy(if(tab==2&&landscape)0.dp else 16.dp)){if(look.glassy&&!landscape&&!fullKeyboard)GlassTitle(if(showComputers||!s.connected)"Мои компьютеры"else listOf("Тачпад","Экран","Клавиатура","Инструменты","Настройки")[tab]);if(tab!=1&&!look.glassy&&!landscape&&!fullKeyboard)MaterialConnectionBar(remote,if(s.connected)listOf("Тачпад","Экран","Клавиатура","Инструменты","Настройки")[tab]else"RPC"){showComputers=true}

if(showComputers||!s.connected){ComputerPicker(remote,onScan={showComputers=false;scan()},onManual={manual=true},onSelected={showComputers=false})}

else MaterialPages(tab){page->when(page){0->{Touchpad(remote)}

1->{ScreenControl(remote,s,showDock=showScreenDock,onSelect={selectTab(it)},onDock={showScreenDock=!showScreenDock},onKeyboard={selectTab(2)})}

2->{KeyboardToolbar(remote,s,landscape||fullKeyboard,{leaveKeyboard()},{fullKeyboard=true});Keyboard(remote,s);if(!landscape)TextButton(onClick={remote.release()}){Text("Отпустить все клавиши")}}


3->{Tools(remote)}
4->{SettingsPanel(remote)}

}};if(tab!=1)Spacer(Modifier.height(4.dp))}
if(look.glassy&&!landscape&&!fullKeyboard)GlassHeader(s.connected,s.host,s.busy,{showComputers=true},{if(s.connected)remote.disconnect()else remote.reconnect()})
if(dockVisible&&landscape)Box(Modifier.align(Alignment.CenterStart).statusBarsPadding().navigationBarsPadding()){LandscapeRail(tab){selectTab(it)}}
if(look.glassy&&dockVisible&&!landscape)Box(Modifier.align(Alignment.BottomCenter)){RpcDock(tab){selectTab(it)}}
}}

val needsElevation by remote.needsElevation.collectAsState()
val requestScope=rememberCoroutineScope()
if(needsElevation)AlertDialog(onDismissRequest={remote.needsElevation.value=false},title={Text("Нужны права администратора")},text={Text("Запросить перезапуск RPC? Подтвердите окно UAC на компьютере.")},confirmButton={TextButton(onClick={remote.needsElevation.value=false;requestScope.launch{runCatching{remote.request("elevate")}}}){Text("Запросить на ПК")}},dismissButton={TextButton(onClick={remote.needsElevation.value=false}){Text("Отмена")}})
if(manual)PairingCodeSheet({manual=false},{manual=false;remote.pair(it)},{manual=false;scan()})

}

