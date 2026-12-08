package dev.rpc.controller
import androidx.compose.foundation.clickable
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

@OptIn(ExperimentalMaterial3Api::class)
@Composable fun SettingsPanel(remote:Remote){
 val design by remote.design.collectAsState();val reduceTransparency by remote.reduceTransparency.collectAsState();val reduceMotion by remote.reduceMotion.collectAsState();val look=LocalRpcLook.current
 val pcSound by remote.pcSound.collectAsState();val castSound by remote.castSound.collectAsState();val audioError by remote.audioError.collectAsState();val stream by remote.stream.collectAsState();val theme by remote.theme.collectAsState();val awake by remote.keepAwake.collectAsState();val auto by remote.autoConnect.collectAsState();val sensitivity by remote.sensitivity.collectAsState();var choice by remember{mutableStateOf("")};var accentOpen by remember{mutableStateOf(false)};val accent by remote.accent.collectAsState()
 @Composable fun item(title:String,value:String,key:String){
  val options=when(key){"theme"->listOf("system" to "Как в системе","light" to "Светлая","dark" to "Тёмная");"sensitivity"->listOf("0.5" to "Медленная","1.0" to "Обычная","2.0" to "Быстрая");"fps"->listOf("15" to "15 кадров/с","30" to "30 кадров/с","60" to "60 кадров/с","90" to "90 кадров/с","120" to "120 кадров/с");else->listOf("40" to "Экономное","65" to "Сбалансированное","85" to "Высокое")}
  val current=when(key){"theme"->theme;"sensitivity"->sensitivity.toString();"fps"->stream.optInt("fps",12).toString();else->stream.optInt("quality",65).toString()}
  Box{ListItem(colors=ListItemDefaults.colors(containerColor=if(look.glassy)MaterialTheme.colorScheme.surfaceContainer else MaterialTheme.colorScheme.surface),headlineContent={Text(title)},supportingContent={Text(value)},trailingContent={Icon(Icons.Outlined.ExpandMore,"Выбрать")},modifier=Modifier.clickable{choice=key})
   RpcDropdownMenu(choice==key,{choice=""}){options.forEach{(selected,label)->DropdownMenuItem(text={Text(label)},trailingIcon={if(selected==current)Icon(Icons.Outlined.Check,null)},onClick={when(key){"theme"->remote.setTheme(selected);"sensitivity"->remote.setSensitivity(selected.toFloat());"fps"->remote.configure("fps",selected.toInt());else->remote.configure("quality",selected.toInt())};choice=""})}}
  }
 }
 Column(Modifier.widthIn(max=760.dp).verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(12.dp)){
  Text("Дизайн",style=MaterialTheme.typography.titleMedium,modifier=Modifier.padding(top=8.dp))
  SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()){
   listOf("material" to "Material","glassy" to "Glassy").forEachIndexed{i,(id,name)->SegmentedButton(selected=design==id,onClick={remote.setDesign(id)},shape=SegmentedButtonDefaults.itemShape(i,2)){Text(name)}}
  }
  if(look.glassy)Surface(shape=RoundedCornerShape(20.dp),color=MaterialTheme.colorScheme.surfaceContainer){Column{
   ListItem(colors=ListItemDefaults.colors(containerColor=if(look.glassy)MaterialTheme.colorScheme.surfaceContainer else MaterialTheme.colorScheme.surface),headlineContent={Text("Меньше прозрачности")},trailingContent={RpcSwitch(reduceTransparency,remote::setReduceTransparency)})
   ListItem(colors=ListItemDefaults.colors(containerColor=if(look.glassy)MaterialTheme.colorScheme.surfaceContainer else MaterialTheme.colorScheme.surface),headlineContent={Text("Меньше движения")},trailingContent={RpcSwitch(reduceMotion,remote::setReduceMotion)})
  }}
  ListItem(headlineContent={Text("Цвет акцента")},supportingContent={Text(if(accent=="system")"Системный"else accent.uppercase())},trailingContent={Box(Modifier.size(24.dp).background(MaterialTheme.colorScheme.primary,androidx.compose.foundation.shape.CircleShape))},modifier=Modifier.clickable{accentOpen=true})
  Text("Приложение",style=MaterialTheme.typography.titleMedium,modifier=Modifier.padding(top=8.dp))
  Surface(shape=RoundedCornerShape(20.dp),color=MaterialTheme.colorScheme.surfaceContainer){Column{
   item("Цветовая тема",when(theme){"light"->"Светлая";"dark"->"Тёмная";else->"Как в системе"},"theme")
   ListItem(colors=ListItemDefaults.colors(containerColor=if(look.glassy)MaterialTheme.colorScheme.surfaceContainer else MaterialTheme.colorScheme.surface),headlineContent={Text("Автоподключение")},supportingContent={Text("К последнему выбранному компьютеру")},trailingContent={RpcSwitch(auto,remote::setAuto)})
   ListItem(colors=ListItemDefaults.colors(containerColor=if(look.glassy)MaterialTheme.colorScheme.surfaceContainer else MaterialTheme.colorScheme.surface),headlineContent={Text("Не гасить экран")},trailingContent={RpcSwitch(awake,remote::setAwake)})
  }}
  Text("Управление",style=MaterialTheme.typography.titleMedium,modifier=Modifier.padding(top=12.dp))
  Surface(shape=RoundedCornerShape(20.dp),color=MaterialTheme.colorScheme.surfaceContainer){item("Скорость указателя",when{sensitivity<0.8f->"Медленная";sensitivity>1.5f->"Быстрая";else->"Обычная"},"sensitivity")}
  Surface(shape=RoundedCornerShape(20.dp),color=MaterialTheme.colorScheme.surfaceContainer){CursorSizeControl(remote)}
  Text("Звук",style=MaterialTheme.typography.titleMedium,modifier=Modifier.padding(top=12.dp))
  Surface(shape=RoundedCornerShape(20.dp),color=MaterialTheme.colorScheme.surfaceContainer){Column{
   ListItem(colors=ListItemDefaults.colors(containerColor=if(look.glassy)MaterialTheme.colorScheme.surfaceContainer else MaterialTheme.colorScheme.surface),headlineContent={Text("Слушать компьютер")},supportingContent={Text(if(audioError.isEmpty())"В режиме просмотра экрана" else audioError)},trailingContent={RpcSwitch(pcSound,remote::setPcSound)})
   ListItem(colors=ListItemDefaults.colors(containerColor=if(look.glassy)MaterialTheme.colorScheme.surfaceContainer else MaterialTheme.colorScheme.surface),headlineContent={Text("Звук телефона на ПК")},supportingContent={Text("При следующем запуске трансляции телефона")},trailingContent={RpcSwitch(castSound,remote::setCastSound)})
  }}
  Text("Изображение",style=MaterialTheme.typography.titleMedium,modifier=Modifier.padding(top=12.dp))
  Surface(shape=RoundedCornerShape(20.dp),color=MaterialTheme.colorScheme.surfaceContainer){Column{
   item("Плавность","${stream.optInt("fps",12)} кадров/с","fps")
   item("Качество",when{stream.optInt("quality",65)<50->"Экономное";stream.optInt("quality",65)>75->"Высокое";else->"Сбалансированное"},"quality")
  }}
  Spacer(Modifier.height(8.dp));OutlinedButton(onClick={remote.disconnect()},Modifier.fillMaxWidth()){Text("Отключиться")};TextButton(onClick={choice="forget"},Modifier.fillMaxWidth()){Text("Забыть этот компьютер")};if(look.glassy)Spacer(Modifier.height(100.dp))
 }
 if(accentOpen)AccentPickerDialog(remote){accentOpen=false}
 if(choice=="forget")AlertDialog(onDismissRequest={choice=""},title={Text("Забыть компьютер?")},text={Text("Для следующего подключения потребуется новый код.")},confirmButton={TextButton(onClick={choice="";remote.forget()}){Text("Забыть")}},dismissButton={TextButton(onClick={choice=""}){Text("Отмена")}})
}
