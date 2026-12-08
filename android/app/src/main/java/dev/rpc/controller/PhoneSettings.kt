package dev.rpc.controller
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

@Composable fun PhoneSettings(remote:Remote){
    val monitors by remote.monitors.collectAsState()
    val stream by remote.stream.collectAsState()
    var fps by remember(stream){mutableFloatStateOf(stream.optInt("fps",12).toFloat())}
    var quality by remember(stream){mutableFloatStateOf(stream.optInt("quality",65).toFloat())}
    val monitor=stream.optInt("monitor",0)
    val theme by remote.theme.collectAsState()
    val awake by remote.keepAwake.collectAsState()
    val auto by remote.autoConnect.collectAsState()
    val sensitivity by remote.sensitivity.collectAsState()
    val computers by remote.computers.collectAsState()
    Column(Modifier.verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(12.dp)){
        Text("Настройки сеанса",style=MaterialTheme.typography.headlineMedium)

        Row {Text("Не гасить экран",Modifier.weight(1f));RpcSwitch(awake,remote::setAwake)}
        Row{listOf("system","light","dark").forEach{value->FilterChip(theme==value,{remote.setTheme(value)},label={Text(when(value){"system"->"Система";"light"->"Светлая";else->"Тёмная"})})}}
        Row {Text("Автоподключение",Modifier.weight(1f));RpcSwitch(auto,remote::setAuto)}
        Text("Чувствительность мыши: ${String.format("%.1f",sensitivity)}")
        Slider(sensitivity,remote::setSensitivity,valueRange=0.3f..3f)
        Text("Сохранённые компьютеры",style=MaterialTheme.typography.titleMedium)
        computers.forEach {pc->OutlinedButton(onClick={remote.chooseComputer(pc.getString("pin"))}){Text(pc.optString("name",pc.optString("host")))}}
        Text("Частота: ${fps.toInt()} кадров/с")
        Slider(fps,{fps=it},valueRange=1f..120f,steps=0,onValueChangeFinished={remote.send("stream_settings","fps" to fps.toInt())})
        Text("Качество: ${quality.toInt()}%")
        Slider(quality,{quality=it},valueRange=30f..90f,onValueChangeFinished={remote.send("stream_settings","quality" to quality.toInt())})
        Text("Монитор",style=MaterialTheme.typography.titleMedium)
        monitors.forEachIndexed{i,name->FilterChip(selected=monitor==i,onClick={remote.send("stream_settings","monitor" to i)},label={Text(name)})}
        Text("Изменения действуют в текущем подключении. Разрешения доступа задаются на ПК.",style=MaterialTheme.typography.bodySmall)
        OutlinedButton(onClick={remote.release()}){Text("Отпустить клавиши и кнопки")}
        OutlinedButton(onClick={remote.disconnect()}){Text("Отключиться")}
        TextButton(onClick={remote.forget()}){Text("Забыть компьютер")}
    }
}
