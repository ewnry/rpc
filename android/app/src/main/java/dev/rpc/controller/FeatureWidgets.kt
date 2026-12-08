package dev.rpc.controller

import androidx.compose.foundation.*
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable internal fun FeatureSlider(value:Float,onValueChange:(Float)->Unit,modifier:Modifier=Modifier,enabled:Boolean=true,valueRange:ClosedFloatingPointRange<Float> = 0f..1f,onValueChangeFinished:()->Unit={}){
 if(LocalRpcLook.current.glassy)Box(modifier.graphicsLayer{alpha=if(enabled)1f else .4f}){GSlider(((value-valueRange.start)/(valueRange.endInclusive-valueRange.start)).coerceIn(0f,1f),{onValueChange(valueRange.start+it*(valueRange.endInclusive-valueRange.start))},onValueChangeFinished,enabled)}else Slider(value,onValueChange,modifier,enabled=enabled,valueRange=valueRange,onValueChangeFinished=onValueChangeFinished)
}
@Composable internal fun FeatureSwitch(checked:Boolean,onCheckedChange:(Boolean)->Unit,modifier:Modifier=Modifier,enabled:Boolean=true){Box(modifier){if(LocalRpcLook.current.glassy)GSwitch(checked,onCheckedChange,enabled)else Switch(checked,onCheckedChange,enabled=enabled)}}
@Composable internal fun FeatureField(value:String,onValueChange:(String)->Unit,modifier:Modifier=Modifier,label:(@Composable ()->Unit)?=null,supportingText:(@Composable ()->Unit)?=null,singleLine:Boolean=true){
 if(!LocalRpcLook.current.glassy){OutlinedTextField(value,onValueChange,modifier,label=label,supportingText=supportingText,singleLine=singleLine);return}
 val colors=MaterialTheme.colorScheme
 Column(modifier,verticalArrangement=Arrangement.spacedBy(6.dp)){
  if(label!=null)CompositionLocalProvider(LocalTextStyle provides MaterialTheme.typography.labelMedium.copy(fontFamily=GlassFont),LocalContentColor provides colors.onSurfaceVariant){label()}
  BasicTextField(value,onValueChange,Modifier.fillMaxWidth().background(colors.onSurface.copy(alpha=.065f),RoundedCornerShape(12.dp)).padding(12.dp),singleLine=singleLine,textStyle=TextStyle(fontFamily=GlassFont,fontSize=17.sp,color=colors.onSurface),cursorBrush=SolidColor(colors.primary))
  if(supportingText!=null)CompositionLocalProvider(LocalTextStyle provides MaterialTheme.typography.bodySmall.copy(fontFamily=GlassFont),LocalContentColor provides colors.onSurfaceVariant){supportingText()}
 }
}
@OptIn(ExperimentalMaterial3Api::class)
@Composable internal fun FeatureOptions(options:List<Pair<String,String>>,selected:String,onSelect:(String)->Unit){
 val index=options.indexOfFirst{it.first==selected}.coerceAtLeast(0)
 if(LocalRpcLook.current.glassy){GSegment(options.map{it.second},index){onSelect(options[it].first)}}else SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()){options.forEachIndexed{i,(value,label)->SegmentedButton(selected=value==selected,onClick={onSelect(value)},shape=SegmentedButtonDefaults.itemShape(i,options.size)){Text(label)}}}
}
internal fun readableNotice(message:String):Pair<String,String>{
 val raw=message.lowercase()
 return when{
  "не разрешила переключить" in raw||"не переключила активное" in raw||"foreground" in raw->"Не удалось открыть окно" to "Windows не разрешила переключиться на это приложение. Попробуйте выбрать его на компьютере."
  "os error 5" in raw||"отказано в доступе" in raw||"access is denied" in raw->"Нужны права администратора" to "Перезапустите RPC с правами администратора и подтвердите запрос на ПК."
  "timed out" in raw||"не ответил" in raw->"Компьютер не отвечает" to "Проверьте подключение и повторите попытку."
  "0x800" in raw->"Не удалось выполнить действие" to "Windows отклонила запрос. Повторите попытку."
  else->"RPC" to message
 }
}
@Composable internal fun RpcNotice(message:String,onDismiss:()->Unit,modifier:Modifier=Modifier){
 if(message.isBlank())return
 var details by remember(message){mutableStateOf(false)};val(title,body)=readableNotice(message);val glass=LocalRpcLook.current.glassy;val colors=MaterialTheme.colorScheme
 val success=message.startsWith("Скопировано")||message.startsWith("Раскладка сохранена")||message.startsWith("Добавлено")
 Surface(modifier.fillMaxWidth().then(if(glass)Modifier.rpcChrome(RoundedCornerShape(22.dp)).background(colors.surfaceContainer.copy(alpha=.56f),RoundedCornerShape(22.dp))else Modifier),shape=RoundedCornerShape(if(glass)22.dp else 16.dp),color=if(glass)Color.Transparent else if(success)colors.secondaryContainer else colors.errorContainer,contentColor=if(glass)colors.onSurface else if(success)colors.onSecondaryContainer else colors.onErrorContainer){
  Row(Modifier.padding(start=14.dp,top=10.dp,bottom=10.dp,end=4.dp),verticalAlignment=Alignment.Top,horizontalArrangement=Arrangement.spacedBy(10.dp)){
   FeatureIcon(if(success)Icons.Outlined.CheckCircle else Icons.Outlined.Info,null,Modifier.padding(top=2.dp).size(22.dp),tint=if(glass)if(success)colors.primary else Color(0xFFFF9F0A)else LocalContentColor.current)
   Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(3.dp)){if(title!="RPC")Text(title,style=MaterialTheme.typography.titleSmall);Text(body,style=MaterialTheme.typography.bodyMedium,maxLines=3,overflow=androidx.compose.ui.text.style.TextOverflow.Ellipsis);if(body!=message||message.length>160)TextButton(onClick={details=true},contentPadding=PaddingValues(0.dp)){Text("Подробности")}}
   if(glass)GIconButton(Icons.Outlined.Close,"Закрыть сообщение",onDismiss,chrome=false)else IconButton(onClick=onDismiss){Icon(Icons.Outlined.Close,"Закрыть сообщение")}
  }
 }
 if(details)RpcAlert(title="Подробности",message=message.take(500),confirmLabel="Закрыть",onDismiss={details=false},onConfirm={details=false},cancelLabel="Назад")
}

internal fun glassTypography(base:Typography):Typography=base.copy(displayLarge=base.displayLarge.copy(fontFamily=GlassFont),displayMedium=base.displayMedium.copy(fontFamily=GlassFont),displaySmall=base.displaySmall.copy(fontFamily=GlassFont),headlineLarge=base.headlineLarge.copy(fontFamily=GlassFont),headlineMedium=base.headlineMedium.copy(fontFamily=GlassFont),headlineSmall=base.headlineSmall.copy(fontFamily=GlassFont),titleLarge=base.titleLarge.copy(fontFamily=GlassFont),titleMedium=base.titleMedium.copy(fontFamily=GlassFont),titleSmall=base.titleSmall.copy(fontFamily=GlassFont),bodyLarge=base.bodyLarge.copy(fontFamily=GlassFont),bodyMedium=base.bodyMedium.copy(fontFamily=GlassFont),bodySmall=base.bodySmall.copy(fontFamily=GlassFont),labelLarge=base.labelLarge.copy(fontFamily=GlassFont),labelMedium=base.labelMedium.copy(fontFamily=GlassFont),labelSmall=base.labelSmall.copy(fontFamily=GlassFont))

@Composable internal fun FeatureIconButton(onClick:()->Unit,modifier:Modifier=Modifier,enabled:Boolean=true,content:@Composable ()->Unit){
 if(!LocalRpcLook.current.glassy){IconButton(onClick,modifier,enabled=enabled,content=content);return}
 val interactions=remember{androidx.compose.foundation.interaction.MutableInteractionSource()};val pressed by interactions.collectIsPressedAsState()
 Box(modifier.size(40.dp).background(MaterialTheme.colorScheme.onSurface.copy(alpha=if(pressed).09f else 0f),RoundedCornerShape(20.dp)).clickable(interactions,null,enabled=enabled,onClick=onClick).graphicsLayer{alpha=if(enabled)1f else .35f},contentAlignment=Alignment.Center){content()}
}
