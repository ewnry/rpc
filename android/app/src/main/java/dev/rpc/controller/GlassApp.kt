package dev.rpc.controller

import android.graphics.BitmapFactory
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.*
import androidx.compose.animation.*
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.distinctUntilChanged

private data class GlassRoute(val tab:Int,val devices:Boolean,val page:String){val key get()="$tab/$devices/$page";val screen get()=tab==1&&!devices}
internal data class GPrompt(val title:String,val message:String="",val action:String="Продолжить",val destructive:Boolean=false,val input:String?=null,val confirm:(String)->Unit)
internal val LocalGPrompt=staticCompositionLocalOf<(GPrompt)->Unit>{{}}
internal val LocalGError=staticCompositionLocalOf<(String)->Unit>{{}}
private val LocalGScroll=staticCompositionLocalOf<(Boolean)->Unit>{{}}

@Composable fun GPage(title:String,content:LazyListScope.()->Unit){
    val state=rememberLazyListState();val changed by rememberUpdatedState(LocalGScroll.current)
    LaunchedEffect(state){snapshotFlow{state.firstVisibleItemIndex>0||state.firstVisibleItemScrollOffset>32}.distinctUntilChanged().collect{changed(it)}}
    Box(Modifier.fillMaxSize(),contentAlignment=Alignment.TopCenter){LazyColumn(Modifier.widthIn(max=760.dp).fillMaxHeight(),state=state,contentPadding=PaddingValues(start=20.dp,end=20.dp,bottom=112.dp)){
        item{GText(title,Modifier.padding(top=8.dp,bottom=14.dp),size=34,weight=FontWeight.Bold)}
        content()
    }}
}

@Composable fun GlassApp(remote:Remote,onScan:()->Unit){
    val state by remote.state.collectAsState();val needsAdmin by remote.needsElevation.collectAsState()
    val scope=rememberCoroutineScope();val activity=LocalContext.current as android.app.Activity
    var tab by rememberSaveable{mutableIntStateOf(0)};var devices by rememberSaveable{mutableStateOf(false)}
    var tool by rememberSaveable{mutableStateOf("")};var settings by rememberSaveable{mutableStateOf("")}
    val settingsHistory=remember{mutableStateListOf<String>()}
    var collapsed by remember{mutableStateOf(false)};var menu by remember{mutableStateOf(false)}
    var pairing by remember{mutableStateOf(false)};var prompt by remember{mutableStateOf<GPrompt?>(null)};var message by remember{mutableStateOf("")}
    var keyboardFull by rememberSaveable{mutableStateOf(false)};var keyboardReturn by rememberSaveable{mutableIntStateOf(0)}
    val landscape=LocalConfiguration.current.orientation==android.content.res.Configuration.ORIENTATION_LANDSCAPE
    val lifecycle=androidx.lifecycle.compose.LocalLifecycleOwner.current.lifecycle
    val awake by remote.keepAwake.collectAsState()
    val viewing by rememberUpdatedState(tab==1&&state.connected&&!devices)
    LaunchedEffect(tab,devices,state.connected){remote.release();remote.viewing=viewing;collapsed=false}
    DisposableEffect(lifecycle){val observer=LifecycleEventObserver{_,event->if(event==Lifecycle.Event.ON_START)remote.viewing=viewing;if(event==Lifecycle.Event.ON_STOP){remote.release();remote.viewing=false;remote.send("camera_stop")}};lifecycle.addObserver(observer);onDispose{lifecycle.removeObserver(observer);remote.release();remote.viewing=false}}
    DisposableEffect(awake){if(awake)activity.window.addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)else activity.window.clearFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);onDispose{}}
    KeyboardOrientation(tab==2&&keyboardFull)
    fun selectTab(next:Int){
        if(next==2&&tab!=2){keyboardReturn=tab;keyboardFull=landscape}
        else if(next!=2)keyboardFull=false
        tab=next
    }
    fun leaveKeyboard(){remote.release();tab=keyboardReturn.takeIf{it in 0..4&&it!=2}?:0;keyboardFull=false}
    fun back(){when{devices->devices=false;tab==3&&tool.isNotEmpty()->tool="";tab==4&&settings.isNotEmpty()->settings=if(settingsHistory.isNotEmpty())settingsHistory.removeAt(settingsHistory.lastIndex)else"";tab==2->leaveKeyboard()}}
    val nested=devices||(tab==3&&tool.isNotEmpty())||(tab==4&&settings.isNotEmpty())||tab==2
    BackHandler(nested){back()}
    val title=if(devices||!state.connected)"Компьютеры"else when(tab){0->"Тачпад";1->"Экран";2->"Клавиатура";3->tool.ifEmpty{"Сервисы"};else->settings.ifEmpty{"Настройки"}}
    val chrome=tab!=1&&!(landscape&&tab==2)&&!keyboardFull
    StreamImmersive((viewing&&landscape)||(tab==2&&(landscape||keyboardFull)))
    val ime=WindowInsets.ime.getBottom(LocalDensity.current)>0
    val showDock=state.connected&&!devices&&tab!=1&&!(tab==2&&(landscape||keyboardFull))&&!ime
    val rail=showDock&&landscape
    val route=GlassRoute(tab,devices||!state.connected,when(tab){3->tool;4->settings;else->""})
    val pages=rememberSaveableStateHolder();val pageTransition=updateTransition(route,label="glassy navigation")
    val reduceMotion=LocalRpcLook.current.reduceMotion
    val headerAlpha by animateFloatAsState(if(collapsed||(tab==0&&state.connected&&!devices))1f else 0f,label="navigation title")
    LaunchedEffect(needsAdmin){if(needsAdmin){remote.needsElevation.value=false;prompt=GPrompt("Нужны права администратора","Подтвердите окно UAC на компьютере.","Запросить на ПК"){scope.launch{runCatching{remote.request("elevate")}.onFailure{message=it.message.orEmpty()}}}}}
    CompositionLocalProvider(LocalGPrompt provides {prompt=it},LocalGError provides {message=it},LocalGScroll provides {collapsed=it}){
        Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)){
            Box(Modifier.fillMaxSize()){
            GlassWallpaper(remote,Modifier.rpcBackdropSource())
            Column(Modifier.fillMaxSize().padding(start=if(rail)80.dp else 0.dp).then(if(tab==1)Modifier else Modifier.statusBarsPadding()).padding(top=if(chrome&&tab!=1)56.dp else 0.dp)){
                if(message.isNotEmpty())RpcNotice(message,{message=""},Modifier.padding(horizontal=20.dp,vertical=8.dp))
                pageTransition.AnimatedContent(modifier=Modifier.fillMaxSize(),transitionSpec={
                    if(reduceMotion)fadeIn(tween(60)) togetherWith fadeOut(tween(60))else{
                        val nested=targetState.tab==initialState.tab
                        val direction=if(nested){if(targetState.page.isNotEmpty()||targetState.devices)1 else -1}else if(targetState.tab>=initialState.tab)1 else -1
                        ((fadeIn(tween(180))+slideInHorizontally(spring(.95f,450f)){width->direction*width/(if(nested)1 else 10)}) togetherWith (fadeOut(tween(110))+slideOutHorizontally(spring(.95f,450f)){width->-direction*width/(if(nested)3 else 10)})).using(SizeTransform(clip=false))
                    }
                },contentKey={it.key}){current->pages.SaveableStateProvider(current.key){Column(Modifier.fillMaxSize()){
                when{
                    current.devices->GlassComputers(remote,onScan,{devices=false},{pairing=true})
                    current.tab==0->GlassTouchpad(remote)
                    current.tab==1->GlassScreen(remote,state,onKeyboard={selectTab(2)},onTab={selectTab(it)})
                    current.tab==2->{Column(Modifier.fillMaxSize().padding(start=8.dp,end=8.dp,bottom=if(showDock)100.dp else 0.dp)){
                        KeyboardToolbar(remote,state,landscape||keyboardFull,{back()},{keyboardFull=true})
                        Keyboard(remote,state)
                    }}
                    current.tab==3->GlassServices(remote,current.page,{tool=it})
                    else->GlassSettings(remote,current.page,{settingsHistory.add(settings);settings=it})
                }
                }}}
            }
            }
            if(chrome)Row(Modifier.fillMaxWidth().statusBarsPadding().padding(start=if(rail)100.dp else 20.dp,end=20.dp,top=6.dp,bottom=6.dp),verticalAlignment=Alignment.CenterVertically){
                GIconButton(if(nested)Icons.Outlined.ChevronLeft else Icons.Outlined.Computer,if(nested)"Назад"else"Мои компьютеры",{if(nested)back()else devices=true})
                Box(Modifier.weight(1f),contentAlignment=Alignment.Center){GText(title,Modifier.graphicsLayer{alpha=headerAlpha},size=17,weight=FontWeight.SemiBold)}
                Box{GIconButton(Icons.Outlined.MoreHoriz,"Меню",{menu=true});RpcGlassMenu(menu,{menu=false}){GMenuItem("Мои компьютеры",Icons.Outlined.Computer){menu=false;devices=true};if(state.connected)GMenuItem("Отключиться",Icons.Outlined.LinkOff){menu=false;remote.disconnect()}else GMenuItem("Подключиться",Icons.Outlined.Link){menu=false;remote.reconnect()}}}
            }
            AnimatedVisibility(showDock&&!landscape,modifier=Modifier.align(Alignment.BottomCenter),enter=if(reduceMotion)EnterTransition.None else fadeIn(tween(150))+slideInVertically(spring(.9f,550f)){it/3},exit=if(reduceMotion)ExitTransition.None else fadeOut(tween(110))+slideOutVertically(tween(150)){it/3}){GlassTabBar(tab){selectTab(it)}}
            if(rail)Box(Modifier.align(Alignment.CenterStart).padding(start=8.dp).statusBarsPadding().navigationBarsPadding()){LandscapeRail(tab){selectTab(it)}}
            if(pairing)PairingCodeSheet({pairing=false},{pairing=false;remote.pair(it)},{pairing=false;onScan()})
            prompt?.let{current->GAlert(current,{prompt=null}){value->prompt=null;current.confirm(value)}}
        }
    }
}

@Composable private fun BoxScope.GAlert(prompt:GPrompt,onClose:()->Unit,onConfirm:(String)->Unit){
 var value by remember(prompt){mutableStateOf(prompt.input.orEmpty())}
 RpcAlert(title=prompt.title,message=prompt.message,confirmLabel=prompt.action,onDismiss=onClose,onConfirm={onConfirm(value)},destructive=prompt.destructive,inputValue=if(prompt.input!=null)value else null,onValueChange={value=it})
}

@Composable private fun GlassComputers(remote:Remote,onScan:()->Unit,onSelect:()->Unit,onManual:()->Unit){
 val pcs by remote.computers.collectAsState();val state by remote.state.collectAsState()
 val selected=pcs.sortedByDescending{state.connected&&state.host==it.optString("host")}
 GPage("Компьютеры"){
  items(selected,key={it.optString("pin")}){pc->
   val current=state.connected&&state.host==pc.optString("host")
   val image by produceState<android.graphics.Bitmap?>(null,pc.optString("pin")){value=withContext(Dispatchers.IO){BitmapFactory.decodeFile(remote.previewPath(pc.getString("pin")).absolutePath)}}
   Column(Modifier.fillMaxWidth().padding(bottom=20.dp).clip(RoundedCornerShape(26.dp))){
    Box(Modifier.fillMaxWidth().aspectRatio(if(current)1.55f else 1.8f),contentAlignment=Alignment.Center){
     if(image!=null)Image(image!!.asImageBitmap(),"Последний экран компьютера",Modifier.fillMaxSize(),contentScale=ContentScale.Crop)else Box(Modifier.fillMaxSize().rpcChrome(RoundedCornerShape(26.dp)),contentAlignment=Alignment.Center){GSymbol(Icons.Outlined.Computer,null,Modifier.size(50.dp))}
     Box(Modifier.fillMaxSize().background(androidx.compose.ui.graphics.Brush.verticalGradient(listOf(Color.Transparent,Color.Black.copy(alpha=.1f),Color.Black.copy(alpha=.65f)))))
     Row(Modifier.align(Alignment.BottomStart).padding(16.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(7.dp)){
      if(current)Box(Modifier.size(7.dp).background(Color(0xFF30D158),androidx.compose.foundation.shape.CircleShape))
      GText(if(current)"Подключён сейчас"else"Сохранённый компьютер",size=13,weight=FontWeight.Medium,color=Color.White)
     }
    }
    Column(Modifier.fillMaxWidth().rpcChrome(RoundedCornerShape(bottomStart=26.dp,bottomEnd=26.dp)).padding(18.dp)){
     GText(pc.optString("name",pc.optString("host")),size=22,weight=FontWeight.SemiBold)
     GText(pc.optString("host"),Modifier.padding(top=3.dp,bottom=16.dp),size=13,secondary=true)
     GButton(if(current)"Продолжить управление"else"Подключиться",{if(!current)remote.chooseComputer(pc.getString("pin"));onSelect()},Modifier.fillMaxWidth(),filled=current,enabled=!state.busy)
     if(!current&&pc.optJSONObject("wake")!=null&&pc.optJSONObject("wake")?.optString("support")!="unsupported"){Spacer(Modifier.height(12.dp));GButton("Разбудить",{remote.wakeComputer(pc)},Modifier.fillMaxWidth(),enabled=!state.busy)}
    }
   }
  }
  if(pcs.isEmpty())item{GText("Добавьте компьютер, чтобы управлять им с телефона.",Modifier.padding(vertical=32.dp),secondary=true,maxLines=3)}
  item{Spacer(Modifier.height(12.dp));GGroup{GRow("Добавить компьютер",icon=Icons.Outlined.Computer,onClick=onScan);GSeparator(50.dp);GRow("Ввести код сопряжения",icon=Icons.Outlined.Keyboard,onClick=onManual)}}
  if(!state.connected)item{GText(state.message,Modifier.padding(top=14.dp),size=13,secondary=true,maxLines=3)}
 }
}

@Composable private fun ColumnScope.GlassTouchpad(remote:Remote){
    val config=LocalConfiguration.current
    if(config.orientation==android.content.res.Configuration.ORIENTATION_LANDSCAPE){
        Row(Modifier.fillMaxSize().padding(start=20.dp,end=20.dp,top=8.dp,bottom=12.dp),horizontalArrangement=Arrangement.spacedBy(16.dp)){
            GlassPadArea(remote,Modifier.weight(1f).fillMaxHeight())
            Column(Modifier.width((config.screenWidthDp*.30f).coerceIn(240f,320f).dp).fillMaxHeight(),verticalArrangement=Arrangement.spacedBy(10.dp)){
                GlassMouseKeys(remote,Modifier.fillMaxWidth())
                TouchpadUtilities(remote,Modifier.fillMaxWidth().weight(1f))
            }
        }
    }else{
        GlassPadArea(remote,Modifier.weight(1f).padding(start=20.dp,end=20.dp,top=8.dp))
        GlassMouseKeys(remote,Modifier.padding(start=20.dp,end=20.dp,top=14.dp,bottom=8.dp))
        TouchpadUtilities(remote,Modifier.navigationBarsPadding().padding(start=20.dp,end=20.dp,bottom=96.dp))
    }
}
@Composable private fun GlassPadArea(remote:Remote,modifier:Modifier){
    Row(modifier,horizontalArrangement=Arrangement.spacedBy(12.dp)){
        Box(Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(28.dp)).rpcChrome(RoundedCornerShape(28.dp),clear=true).pointerInput(Unit){detectTapGestures(onTap={remote.click()},onDoubleTap={remote.click();remote.click()})}.pointerInput(Unit){detectDragGestures{change,delta->change.consume();remote.send("move","x" to (delta.x*remote.sensitivity.value).toInt(),"y" to (delta.y*remote.sensitivity.value).toInt())}},contentAlignment=Alignment.Center){GSymbol(Icons.Outlined.TouchApp,null,Modifier.size(38.dp),tint=MaterialTheme.colorScheme.onSurface.copy(alpha=.08f))}
        Box(Modifier.width(38.dp).fillMaxHeight().clip(RoundedCornerShape(24.dp)).rpcChrome(RoundedCornerShape(24.dp),clear=true).pointerInput(Unit){var remainder=0f;detectDragGestures{change,delta->change.consume();remainder-=delta.y*3;val step=remainder.toInt();if(step!=0){remote.send("scroll","delta" to step);remainder-=step}}},contentAlignment=Alignment.Center){GSymbol(Icons.Outlined.SwapVert,"Прокрутка",Modifier.size(20.dp),tint=MaterialTheme.colorScheme.onSurfaceVariant)}
    }
}
@Composable private fun GlassMouseKeys(remote:Remote,modifier:Modifier){
    Row(modifier,horizontalArrangement=Arrangement.spacedBy(8.dp)){
        listOf("Левая","Средняя","Правая").forEachIndexed{i,label->var down by remember{mutableStateOf(false)};val button=listOf(0,2,1)[i]
            Box(Modifier.weight(1f).height(48.dp).clip(RoundedCornerShape(18.dp)).rpcChrome(RoundedCornerShape(18.dp),clear=true).background(if(down)MaterialTheme.colorScheme.primary.copy(alpha=.5f)else Color.Transparent).pointerInput(button){detectTapGestures(onPress={down=true;remote.send("button","button" to button,"down" to true);try{tryAwaitRelease()}finally{remote.send("button","button" to button,"down" to false);down=false}})},contentAlignment=Alignment.Center){GText(label,size=15,weight=FontWeight.Medium,color=if(down)MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface)}
        }
    }
}

@Composable internal fun GlassSettings(remote:Remote,page:String,onPage:(String)->Unit){
    val auto by remote.autoConnect.collectAsState();val awake by remote.keepAwake.collectAsState();val design by remote.design.collectAsState();val theme by remote.theme.collectAsState();val reduced by remote.reduceTransparency.collectAsState();val motion by remote.reduceMotion.collectAsState();val pcAudio by remote.pcSound.collectAsState();val phoneAudio by remote.castSound.collectAsState();val speed by remote.sensitivity.collectAsState();val stream by remote.stream.collectAsState();val prompt=LocalGPrompt.current
    if(page in listOf("Оформление","Дизайн","Цветовая тема","Материал")){GlassAppearance(remote,page,onPage);return}
    if(page=="Курсор"){GPage("Курсор"){item{GGroup{CursorSizeControl(remote)}}};return}
    if(page=="Акцент"){GlassAccentSettings(remote);return}
    if(page=="Обои"){GlassWallpaperSettings(remote);return}
    GPage(page.ifEmpty{"Настройки"}){
        when(page){
            "Оформление"->{
                item{GText("ДИЗАЙН ПРИЛОЖЕНИЯ",Modifier.padding(start=16.dp,top=20.dp,bottom=3.dp),size=13,secondary=true);GSegment(listOf("Material","Glassy"),if(design=="glassy")1 else 0){remote.setDesign(if(it==0)"material"else"glassy")}}
                item{GText("ЦВЕТОВАЯ ТЕМА",Modifier.padding(start=16.dp,top=20.dp,bottom=3.dp),size=13,secondary=true);GSegment(listOf("Система","Светлая","Тёмная"),when(theme){"light"->1;"dark"->2;else->0}){remote.setTheme(listOf("system","light","dark")[it])}}
                item{GGroup{GRow("Акцентный цвет",icon=Icons.Outlined.Palette,onClick={onPage("Акцент")});GSeparator(50.dp);GRow("Обои",icon=Icons.Outlined.Wallpaper,onClick={onPage("Обои")})}}
                item{GGroup("ДОСТУПНОСТЬ"){GRow("Меньше прозрачности",trailing={GSwitch(reduced,remote::setReduceTransparency)});GSeparator();GRow("Меньше движения",trailing={GSwitch(motion,remote::setReduceMotion)})}}
            }
            "Изображение"->item{GGroup{GChoice("Частота кадров","${stream.optInt("fps",12)} FPS",listOf(15,30,60,90,120).map{it.toString() to "$it кадров/с"},stream.optInt("fps",12).toString(),{remote.configure("fps",it.toInt())});GSeparator();GChoice("Качество",when{stream.optInt("quality",65)<50->"Экономное";stream.optInt("quality",65)>75->"Высокое";else->"Обычное"},listOf("40" to "Экономное","65" to "Обычное","85" to "Высокое"),stream.optInt("quality",65).toString(),{remote.configure("quality",it.toInt())})}}
            "Звук"->item{GGroup(footer="Звук телефона передаётся во время трансляции его экрана."){GRow("Слушать компьютер",trailing={GSwitch(pcAudio,remote::setPcSound)});GSeparator();GRow("Телефон → компьютер",trailing={GSwitch(phoneAudio,remote::setCastSound)})}}
            else->{
                item{GGroup{GRow("Оформление",icon=Icons.Outlined.Palette,value=if(design=="glassy")"Glassy"else"Material",onClick={onPage("Оформление")})}}
                item{GGroup("ПРИЛОЖЕНИЕ"){GRow("Автоподключение",trailing={GSwitch(auto,remote::setAuto)});GSeparator();GRow("Не гасить экран",trailing={GSwitch(awake,remote::setAwake)})}}
                item{GGroup("УПРАВЛЕНИЕ"){GChoice("Указатель",when{speed<.8f->"Медленно";speed>1.5f->"Быстро";else->"Обычно"},listOf("0.5" to "Медленно","1.0" to "Обычно","2.0" to "Быстро"),speed.toString(),{remote.setSensitivity(it.toFloat())},Icons.Outlined.Mouse);GSeparator(50.dp);GRow("Размер курсора",value="${remote.cursorSize.collectAsState().value.toInt()}",icon=Icons.Outlined.Mouse,onClick={onPage("Курсор")});GSeparator(50.dp);GRow("Изображение",icon=Icons.Outlined.DesktopWindows,onClick={onPage("Изображение")});GSeparator(50.dp);GRow("Звук",icon=Icons.Outlined.VolumeUp,onClick={onPage("Звук")})}}
                item{GGroup("СОЕДИНЕНИЕ"){GRow("Отключиться",icon=Icons.Outlined.LinkOff,onClick={remote.disconnect()});GSeparator(50.dp);GRow("Забыть компьютер",destructive=true,onClick={prompt(GPrompt("Забыть компьютер?","Для следующего подключения потребуется новый код.","Забыть",true){remote.forget()})})}}
            }
        }
    }
}
