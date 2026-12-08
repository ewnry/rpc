package dev.rpc.controller

import android.util.Base64
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import org.json.JSONObject

internal fun validPairingCode(value:String):Boolean=runCatching{
    val code=value.trim();require(code.startsWith("rpc://")&&code.length<=12000)
    val data=JSONObject(String(Base64.decode(code.removePrefix("rpc://"),Base64.URL_SAFE or Base64.NO_PADDING or Base64.NO_WRAP)))
    require(data.getString("host").isNotBlank()&&data.getInt("port") in 1024..65535&&data.getString("pin").isNotBlank()&&data.getString("token").isNotBlank())
    true
}.getOrDefault(false)

@OptIn(ExperimentalMaterial3Api::class)
@Composable fun PairingCodeSheet(onDismiss:()->Unit,onConfirm:(String)->Unit,onScan:(()->Unit)?=null){
    var value by remember{mutableStateOf("")};var error by remember{mutableStateOf(false)}
    val clipboard=LocalClipboardManager.current;val glass=LocalRpcLook.current.glassy;val reduced=LocalRpcLook.current.reduceMotion
    fun submit(){if(validPairingCode(value)){onConfirm(value.trim())}else error=true}
    if(glass){RpcAlert(title="Подключить компьютер",message="Вставьте код из RPC на компьютере.",confirmLabel="Подключить",onDismiss=onDismiss,onConfirm={submit()},enabled=value.isNotBlank(),inputValue=value,onValueChange={value=it;error=false},placeholder="Код подключения",error=if(error)"Скопируйте код целиком из RPC на ПК."else"",alternativeLabel=if(onScan!=null)"Сканировать QR-код"else null,onAlternative=onScan);return}
    @Composable fun form(){
        Column(Modifier.fillMaxWidth().padding(horizontal=24.dp).padding(bottom=24.dp),verticalArrangement=Arrangement.spacedBy(16.dp)){
            if(glass)GText("Подключение",size=24,weight=FontWeight.Bold,maxLines=2)
            else Text("Подключить компьютер",style=MaterialTheme.typography.headlineSmall)
            val help=if(glass)"Вставьте код из RPC на компьютере."else"В RPC на компьютере откройте сопряжение и скопируйте код сюда."
            if(glass)GText(help,size=15,secondary=true,maxLines=3)else Text(help,style=MaterialTheme.typography.bodyMedium,color=MaterialTheme.colorScheme.onSurfaceVariant)
            if(glass){
                Row(Modifier.fillMaxWidth().heightIn(min=56.dp).clip(RoundedCornerShape(16.dp)).background(MaterialTheme.colorScheme.onSurface.copy(alpha=.06f)).padding(start=16.dp,end=4.dp),verticalAlignment=Alignment.CenterVertically){
                    BasicTextField(value,{value=it;error=false},Modifier.weight(1f).padding(vertical=16.dp),
                        textStyle=TextStyle(fontFamily=GlassFont,fontSize=17.sp,color=MaterialTheme.colorScheme.onSurface),
                        cursorBrush=SolidColor(MaterialTheme.colorScheme.primary),singleLine=true,
                        keyboardOptions=KeyboardOptions(imeAction=ImeAction.Done),keyboardActions=KeyboardActions(onDone={submit()}),
                        decorationBox={field->if(value.isEmpty())GText("Код подключения",secondary=true);field()})
                    IconButton(onClick={clipboard.getText()?.text?.let{value=it;error=false}}){GSymbol(Icons.Outlined.ContentPaste,"Вставить код",tint=MaterialTheme.colorScheme.primary)}
                }
            }else OutlinedTextField(value,{value=it;error=false},Modifier.fillMaxWidth(),label={Text("Код сопряжения")},placeholder={Text("Вставьте скопированный код")},
                shape=RoundedCornerShape(16.dp),maxLines=3,isError=error,
                trailingIcon={IconButton(onClick={clipboard.getText()?.text?.let{value=it;error=false}}){Icon(Icons.Outlined.ContentPaste,"Вставить код")}},
                keyboardOptions=KeyboardOptions(imeAction=ImeAction.Done),keyboardActions=KeyboardActions(onDone={submit()}))
            if(error)Text("Не удалось прочитать код. Скопируйте его целиком из RPC на ПК.",color=MaterialTheme.colorScheme.error,style=MaterialTheme.typography.bodySmall)
            if(glass)Box(Modifier.fillMaxWidth().height(52.dp).clip(RoundedCornerShape(26.dp)).background(MaterialTheme.colorScheme.primary.copy(alpha=if(value.isBlank()).18f else 1f)).clickable(enabled=value.isNotBlank()){submit()},contentAlignment=Alignment.Center){GText("Подключиться",weight=FontWeight.SemiBold,color=if(value.isBlank())MaterialTheme.colorScheme.onSurface.copy(alpha=.35f)else MaterialTheme.colorScheme.onPrimary)}
            else Button(onClick={submit()},Modifier.fillMaxWidth().heightIn(min=56.dp),enabled=value.isNotBlank()){Text("Подключиться")}
            if(onScan!=null){
                if(glass)Row(Modifier.fillMaxWidth().height(44.dp).clickable(onClick=onScan),horizontalArrangement=Arrangement.Center,verticalAlignment=Alignment.CenterVertically){GSymbol(Icons.Outlined.QrCodeScanner,null,tint=MaterialTheme.colorScheme.primary);Spacer(Modifier.width(8.dp));GText("Сканировать QR-код",color=MaterialTheme.colorScheme.primary)}
                else TextButton(onClick=onScan,Modifier.fillMaxWidth()){Icon(Icons.Outlined.QrCodeScanner,null);Spacer(Modifier.width(8.dp));Text("Сканировать QR")}
            }
        }
    }
    if(!glass){
        ModalBottomSheet(onDismissRequest=onDismiss,sheetState=rememberModalBottomSheetState(skipPartiallyExpanded=true),containerColor=MaterialTheme.colorScheme.surfaceContainerLow){form()}
    }else{
        val scope=rememberCoroutineScope();val offset=remember{Animatable(0f)};val entrance=remember{Animatable(if(reduced)1f else 0f)}
        LaunchedEffect(Unit){entrance.animateTo(1f,spring(.9f,450f))}
        BackHandler(onBack=onDismiss)
        Box(Modifier.fillMaxSize()){
            Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha=.12f*entrance.value)).clickable(onClick=onDismiss))
            Box(Modifier.fillMaxSize().imePadding()){Column(Modifier.align(Alignment.BottomCenter).widthIn(max=560.dp).fillMaxWidth().graphicsLayer{translationY=(1f-entrance.value)*300.dp.toPx()+offset.value;alpha=entrance.value.coerceIn(0f,1f)}
                .clip(RoundedCornerShape(topStart=32.dp,topEnd=32.dp)).background(MaterialTheme.colorScheme.surfaceContainer)
                .clickable(interactionSource=remember{androidx.compose.foundation.interaction.MutableInteractionSource()},indication=null){}
                .navigationBarsPadding()){
                Row(Modifier.fillMaxWidth().height(56.dp).pointerInput(Unit){detectVerticalDragGestures(onVerticalDrag={change,amount->change.consume();scope.launch{offset.snapTo((offset.value+amount).coerceAtLeast(0f))}},onDragEnd={if(offset.value>100.dp.toPx())onDismiss()else scope.launch{offset.animateTo(0f,spring(.85f,500f))}})},verticalAlignment=Alignment.CenterVertically){
                    Spacer(Modifier.width(56.dp));Box(Modifier.weight(1f),contentAlignment=Alignment.Center){Box(Modifier.width(36.dp).height(5.dp).background(MaterialTheme.colorScheme.onSurface.copy(alpha=.2f),RoundedCornerShape(5.dp)))}
                    IconButton(onClick=onDismiss){Box(Modifier.size(30.dp).background(MaterialTheme.colorScheme.onSurface.copy(alpha=.08f),RoundedCornerShape(15.dp)),contentAlignment=Alignment.Center){GSymbol(Icons.Outlined.Close,"Закрыть",Modifier.size(15.dp),tint=MaterialTheme.colorScheme.onSurfaceVariant)}}
                }
                Column(Modifier.heightIn(max=560.dp).verticalScroll(rememberScrollState())){form()}
            }}
        }
    }
}
