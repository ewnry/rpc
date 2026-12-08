package dev.rpc.controller

import android.view.MotionEvent
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.pointerInteropFilter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import org.json.JSONArray
import org.json.JSONObject

@OptIn(ExperimentalComposeUiApi::class)
@Composable fun ColumnScope.GlassScreen(remote:Remote,state:RemoteState,onKeyboard:()->Unit,onTab:(Int)->Unit){
    val localBackdrop=com.kyant.backdrop.backdrops.rememberLayerBackdrop()
    val mode by remote.screenMode.collectAsState();val stream by remote.stream.collectAsState();val monitors by remote.monitors.collectAsState()
    val reduced=LocalRpcLook.current.reduceMotion
    val appear=if(reduced)EnterTransition.None else fadeIn(tween(140))+scaleIn(spring(.85f,500f),initialScale=.88f)
    val disappear=if(reduced)ExitTransition.None else fadeOut(tween(100))+scaleOut(tween(140),targetScale=.88f)
    var profilePicker by remember{mutableStateOf(false)};var zoomMode by remember{mutableStateOf(false)};var zoomReset by remember{mutableIntStateOf(0)};var typing by remember{mutableStateOf(false)}
    var size by remember{mutableStateOf(IntSize.Zero)};var toolbar by remember{mutableStateOf(true)};var dock by remember{mutableStateOf(false)};var buttons by remember{mutableStateOf(false)};var modeMenu by remember{mutableStateOf(false)};var screens by remember{mutableStateOf(false)}
    val contacts=remember(mode){mutableMapOf<Int,Int>()}
    DisposableEffect(mode,stream.optInt("monitor")){onDispose{contacts.clear();remote.send("touch","contacts" to JSONArray())}}
    if(profilePicker)ProfilePicker(remote){profilePicker=false}
    CompositionLocalProvider(LocalBackdrop provides localBackdrop,LocalGlassRenderCache provides null){Box(Modifier.fillMaxSize()){
        Box(Modifier.fillMaxSize().rpcBackdropSource().onSizeChanged{size=it},contentAlignment=Alignment.Center){
            val bitmap=state.bitmap
            Box(Modifier.fillMaxSize()){
                GlassWallpaper(remote,Modifier.fillMaxSize())
                if(bitmap!=null){Image(bitmap.asImageBitmap(),null,Modifier.fillMaxSize().blur(28.dp),contentScale=ContentScale.Crop);Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha=.2f)))}
            }
            if(!state.screen)GText("Просмотр экрана выключен на ПК",color=Color.White,maxLines=3)
            else if(bitmap==null)GText("Подключение к экрану…",color=Color.White)
            else StreamViewport(remote,state,zoomMode,zoomReset,Modifier.fillMaxSize())
        }
        androidx.compose.animation.AnimatedVisibility(toolbar,modifier=Modifier.align(Alignment.TopCenter).statusBarsPadding().padding(top=12.dp),enter=appear,exit=disappear){Row(Modifier.rpcChrome(CircleShape,clear=true).padding(horizontal=4.dp),verticalAlignment=Alignment.CenterVertically){
            GIconButton(Icons.Outlined.Apps,"Разделы",{dock=!dock;buttons=false},chrome=false)
            Box{GIconButton(if(mode=="touch")Icons.Outlined.TouchApp else Icons.Outlined.Mouse,"Режим управления",{modeMenu=true},chrome=false);RpcGlassMenu(modeMenu,{modeMenu=false}){GMenuItem("Игровые профили",Icons.Outlined.SportsEsports){modeMenu=false;profilePicker=true};GMenuItem(if(zoomMode)"Управлять ПК"else"Масштаб и перемещение",Icons.Outlined.Search,selected=zoomMode){remote.release();zoomMode=!zoomMode;modeMenu=false};GMenuItem("Масштаб 1:1",Icons.Outlined.Search){zoomReset++;modeMenu=false};GMenuItem("Сенсор",Icons.Outlined.TouchApp,selected=mode=="touch"){remote.release();remote.setMode("touch");zoomMode=false;modeMenu=false};GMenuItem("Мышь",Icons.Outlined.Mouse,selected=mode=="mouse"){remote.release();remote.setMode("mouse");zoomMode=false;modeMenu=false}}}
            Box{GIconButton(Icons.Outlined.DesktopWindows,"Выбрать монитор",{screens=true},chrome=false);RpcGlassMenu(screens,{screens=false}){monitors.forEachIndexed{i,name->GMenuItem(name,selected=i==stream.optInt("monitor")){remote.release();remote.configure("monitor",i);screens=false}}}}
            GIconButton(Icons.Outlined.Keyboard,"Клавиатура",{typing=!typing;buttons=false;dock=false},chrome=false)
            GIconButton(Icons.Outlined.MoreHoriz,"Кнопки мыши",{buttons=!buttons;dock=false},chrome=false)
            GIconButton(Icons.Outlined.ExpandLess,"Скрыть управление",{toolbar=false;buttons=false;dock=false},chrome=false)
        }}
        androidx.compose.animation.AnimatedVisibility(!toolbar,modifier=Modifier.align(Alignment.TopEnd).statusBarsPadding().padding(12.dp),enter=appear,exit=disappear){GIconButton(Icons.Outlined.ExpandMore,"Показать управление",{toolbar=true})}
        androidx.compose.animation.AnimatedVisibility(dock,modifier=Modifier.align(Alignment.BottomCenter),enter=if(reduced)EnterTransition.None else fadeIn(tween(160))+slideInVertically(spring(.8f,480f)){it/2},exit=if(reduced)ExitTransition.None else fadeOut(tween(100))+slideOutVertically(tween(160)){it/2}){GlassTabBar(1){dock=false;onTab(it)}}
        if(typing)Box(Modifier.align(Alignment.BottomCenter)){StreamKeyboard(remote,{typing=false},{typing=false;onKeyboard()})}
        androidx.compose.animation.AnimatedVisibility(buttons&&!dock,modifier=Modifier.align(Alignment.BottomCenter),enter=if(reduced)EnterTransition.None else fadeIn(tween(140))+slideInVertically(spring(.9f,550f)){it/3},exit=if(reduced)ExitTransition.None else fadeOut(tween(100))){Row(Modifier.navigationBarsPadding().padding(16.dp).rpcChrome(RoundedCornerShape(28.dp),clear=true).padding(8.dp),horizontalArrangement=Arrangement.spacedBy(8.dp)){
            listOf("Левая","Средняя","Правая").forEachIndexed{i,name->val button=listOf(0,2,1)[i];var pressed by remember{mutableStateOf(false)}
                Box(Modifier.width(88.dp).height(44.dp).background(if(pressed)MaterialTheme.colorScheme.primary else Color.Transparent,CircleShape).pointerInput(button){detectTapGestures(onPress={pressed=true;remote.send("button","button" to button,"down" to true);try{tryAwaitRelease()}finally{remote.send("button","button" to button,"down" to false);pressed=false}})},contentAlignment=Alignment.Center){GText(name,size=15,color=if(pressed)MaterialTheme.colorScheme.onPrimary else Color.Unspecified)}
            }
        }}
    }}
}
