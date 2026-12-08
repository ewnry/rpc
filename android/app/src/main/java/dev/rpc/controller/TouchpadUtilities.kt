package dev.rpc.controller

import androidx.activity.compose.BackHandler
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.*
import org.json.JSONObject

private data class PowerChoice(val id:String,val label:String,val icon:ImageVector)
private val powerChoices=listOf(
    PowerChoice("lock","Блокировка",Icons.Outlined.Lock),PowerChoice("display_off","Экран выкл.",Icons.Outlined.Monitor),
    PowerChoice("sleep","Сон",Icons.Outlined.Bedtime),PowerChoice("hibernate","Гибернация",Icons.Outlined.NightsStay),
    PowerChoice("restart","Перезапуск",Icons.Outlined.RestartAlt),PowerChoice("shutdown","Выключить",Icons.Outlined.PowerSettingsNew)
)

@Composable fun TouchpadUtilities(remote:Remote,modifier:Modifier=Modifier){
    val look=LocalRpcLook.current;val glass=look.glassy;val scope=rememberCoroutineScope()
    val state by remote.state.collectAsState();val prompt=LocalGPrompt.current
    val landscape=LocalConfiguration.current.orientation==android.content.res.Configuration.ORIENTATION_LANDSCAPE
    var opened by rememberSaveable{mutableIntStateOf(if(landscape)0 else -1)}
    var info by remember{mutableStateOf(JSONObject())};var error by remember{mutableStateOf("")}
    var notice by remember{mutableStateOf("")};var busy by remember{mutableStateOf(false)}
    var volume by remember{mutableFloatStateOf(0f)};var adjusting by remember{mutableStateOf(false)}
    var confirmation by remember{mutableStateOf<PowerChoice?>(null)}
    val shape=RoundedCornerShape(24.dp)
    val enabled=state.connected&&state.keys
    suspend fun refresh(){
        val result=remote.request("system_status")
        info=result
        if(!adjusting&&result.has("volume"))volume=result.optDouble("volume",0.0).toFloat().coerceIn(0f,100f)
        result.optString("powerError").takeIf{it.isNotEmpty()}?.let{error=remote.accessError(it)}
    }
    fun send(op:String,vararg args:Pair<String,Any>){scope.launch{
        busy=true;error="";notice=""
        try{
            val result=remote.request(op,*args)
            if(op=="system_volume"){
                info=JSONObject(info.toString()).put("volume",result.optDouble("volume")).put("muted",result.optBoolean("muted"))
                volume=result.optDouble("volume",volume.toDouble()).toFloat()
            }else if(op=="system_power")notice="Команда отправлена"
            else {delay(180);refresh()}
        }catch(e:CancellationException){throw e}catch(e:Exception){error=remote.accessError(e.message?:"Не удалось выполнить команду")}
        finally{busy=false;adjusting=false}
    }}
    fun power(choice:PowerChoice){
        if(choice.id in listOf("lock","display_off")){send("system_power","action" to choice.id);return}
        if(glass)prompt(GPrompt("${choice.label}?",if(choice.id in listOf("restart","shutdown"))"Сохраните открытые документы на компьютере."else"Подключение возобновится после пробуждения ПК.",choice.label,choice.id in listOf("restart","shutdown")){
            send("system_power","action" to choice.id,"confirmed" to true)
        })else confirmation=choice
    }
    BackHandler(opened>=0){opened=-1}
    LaunchedEffect(opened,state.connected){
        adjusting=false
        if(opened<0||!state.connected)return@LaunchedEffect
        error=""
        while(isActive){
            if(!busy&&!adjusting)try{refresh()}catch(e:CancellationException){throw e}catch(e:Exception){error=remote.accessError(e.message?:"ПК не отвечает")}
            delay(1500)
        }
    }
    Column(modifier.fillMaxWidth().then(if(glass)Modifier.rpcChrome(shape)else Modifier.background(MaterialTheme.colorScheme.surfaceContainer,shape)).clip(shape)){
        Row(Modifier.fillMaxWidth().padding(4.dp),horizontalArrangement=Arrangement.spacedBy(4.dp)){
            listOf(Icons.Outlined.MusicNote to "Медиа",Icons.Outlined.VolumeUp to "Громкость",Icons.Outlined.PowerSettingsNew to "Питание").forEachIndexed{i,(icon,label)->
                Column(Modifier.weight(1f).height(52.dp).clip(RoundedCornerShape(20.dp))
                    .background(if(opened==i)MaterialTheme.colorScheme.primary.copy(alpha=.13f)else Color.Transparent)
                    .clickable(enabled=enabled){opened=if(opened==i)-1 else i;notice=""}
                    .semantics{contentDescription=label;stateDescription=if(opened==i)"Развёрнуто"else"Свёрнуто"},
                    horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.Center){
                    val tint=if(opened==i)MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                    if(glass)GSymbol(icon,null,Modifier.size(21.dp),tint=tint)else Icon(icon,null,Modifier.size(21.dp),tint=tint)
                    if(glass)GText(label,size=11,color=tint)else Text(label,style=MaterialTheme.typography.labelSmall,color=tint,maxLines=1)
                }
            }
        }
        AnimatedVisibility(opened>=0,enter=if(look.reduceMotion)EnterTransition.None else expandVertically(spring(.9f,500f))+fadeIn(tween(140)),exit=if(look.reduceMotion)ExitTransition.None else shrinkVertically(tween(160))+fadeOut(tween(100))){
            val maxHeight=(LocalConfiguration.current.screenHeightDp*(if(landscape).70f else .30f)).coerceIn(100f,if(landscape)360f else 240f).dp
            Column(Modifier.fillMaxWidth().heightIn(max=maxHeight).animateContentSize(animationSpec=if(look.reduceMotion)snap()else spring(.9f,500f)).verticalScroll(rememberScrollState()).padding(horizontal=12.dp,vertical=8.dp),verticalArrangement=Arrangement.spacedBy(6.dp)){
                when(opened){
                    0->{
                        val media=info.optJSONObject("media")?:JSONObject()
                        Text(media.optString("title").ifEmpty{"Медиа на компьютере"},style=MaterialTheme.typography.titleSmall,color=MaterialTheme.colorScheme.onSurface,maxLines=1,overflow=TextOverflow.Ellipsis)
                        if(media.optString("artist").isNotEmpty())Text(media.optString("artist"),style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant,maxLines=1,overflow=TextOverflow.Ellipsis)
                        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceEvenly){
                            UtilityButton(Icons.Outlined.SkipPrevious,"Предыдущий",enabled&&!busy){send("system_media","action" to "previous")}
                            UtilityButton(if(media.optBoolean("playing"))Icons.Outlined.Pause else Icons.Outlined.PlayArrow,if(media.optBoolean("playing"))"Пауза"else"Воспроизвести",enabled&&!busy){send("system_media","action" to "play_pause")}
                            UtilityButton(Icons.Outlined.SkipNext,"Следующий",enabled&&!busy){send("system_media","action" to "next")}
                            UtilityButton(Icons.Outlined.Stop,"Стоп",enabled&&!busy){send("system_media","action" to "stop")}
                        }
                    }
                    1->{
                        Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
                            UtilityButton(if(info.optBoolean("muted"))Icons.Outlined.VolumeOff else Icons.Outlined.VolumeUp,if(info.optBoolean("muted"))"Включить звук"else"Без звука",enabled&&!busy){send("system_volume","muted" to !info.optBoolean("muted"))}
                            Text("${volume.toInt()}%",Modifier.weight(1f),style=MaterialTheme.typography.titleMedium,color=MaterialTheme.colorScheme.onSurface)
                            UtilityButton(Icons.Outlined.Remove,"Тише",enabled&&!busy){send("system_volume","volume" to (volume-5).coerceAtLeast(0f))}
                            UtilityButton(Icons.Outlined.Add,"Громче",enabled&&!busy){send("system_volume","volume" to (volume+5).coerceAtMost(100f))}
                        }
                        if(info.has("volume")){
                            if(glass)GSlider(volume/100f,{if(!busy){adjusting=true;volume=it*100f}},{if(adjusting)send("system_volume","volume" to volume)})
                            else Slider(volume,{adjusting=true;volume=it},valueRange=0f..100f,enabled=enabled&&!busy,onValueChangeFinished={send("system_volume","volume" to volume)})
                        }else Text(info.optString("volumeError","Получение громкости…"),style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant,maxLines=2)
                    }
                    2->{
                        powerChoices.chunked(3).forEach{row->Row(Modifier.fillMaxWidth()){
                            row.forEach{choice->Column(Modifier.weight(1f).heightIn(min=62.dp).clip(RoundedCornerShape(16.dp)).clickable(enabled=enabled&&!busy){power(choice)}.padding(vertical=8.dp),horizontalAlignment=Alignment.CenterHorizontally){
                                val tint=if(choice.id=="shutdown")MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface
                                if(glass)GSymbol(choice.icon,null,tint=tint)else Icon(choice.icon,null,tint=tint)
                                Spacer(Modifier.height(4.dp));if(glass)GText(choice.label,size=11,color=tint)else Text(choice.label,style=MaterialTheme.typography.labelSmall,color=tint,maxLines=1)
                            }}
                        }}
                    }
                }
                if(error.isNotEmpty())RpcNotice(error,{error=""})
                else if(notice.isNotEmpty())RpcNotice(notice,{notice=""})
            }
        }
    }
    confirmation?.let{choice->AlertDialog(onDismissRequest={confirmation=null},title={Text("${choice.label}?")},text={Text(if(choice.id in listOf("restart","shutdown"))"Сохраните открытые документы на компьютере."else"Подключение возобновится после пробуждения ПК.")},confirmButton={TextButton(onClick={confirmation=null;send("system_power","action" to choice.id,"confirmed" to true)}){Text(choice.label)}},dismissButton={TextButton(onClick={confirmation=null}){Text("Отмена")}})}
}

@Composable private fun UtilityButton(icon:ImageVector,label:String,enabled:Boolean,onClick:()->Unit){
    IconButton(onClick=onClick,enabled=enabled){if(LocalRpcLook.current.glassy)GSymbol(icon,label)else Icon(icon,label)}
}
