package dev.rpc.controller

import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Mouse
import androidx.compose.material.icons.outlined.SwapVert
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.dp

@Composable fun MouseButtons(remote:Remote) {
    Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
        listOf("Левая","Средняя","Правая").forEachIndexed { index,name ->
            val button=listOf(0,2,1)[index]
            var pressed by remember { mutableStateOf(false) }
            Surface(shape=RoundedCornerShape(20.dp),color=if(pressed)MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.secondaryContainer,modifier=Modifier.weight(1f).height(56.dp).pointerInput(button){detectTapGestures(onPress={pressed=true;remote.send("button","button" to button,"down" to true);try{tryAwaitRelease()}finally{remote.send("button","button" to button,"down" to false);pressed=false}})}) {
                Box(contentAlignment=Alignment.Center){Text(name,style=MaterialTheme.typography.labelLarge)}
            }
        }
    }
}

@Composable private fun MaterialPadArea(remote:Remote,modifier:Modifier){
    Row(modifier,horizontalArrangement=Arrangement.spacedBy(12.dp)) {
        Surface(shape=RoundedCornerShape(28.dp),color=MaterialTheme.colorScheme.surfaceContainerLow,modifier=Modifier.weight(1f).fillMaxHeight().pointerInput(Unit){detectTapGestures(onTap={remote.click()},onDoubleTap={remote.click();remote.click()})}.pointerInput(Unit){detectDragGestures{change,delta->change.consume();remote.send("move","x" to (delta.x*remote.sensitivity.value).toInt(),"y" to (delta.y*remote.sensitivity.value).toInt())}}) {Box(contentAlignment=Alignment.Center){Icon(Icons.Outlined.Mouse,null,Modifier.size(48.dp),tint=MaterialTheme.colorScheme.primary.copy(alpha=.18f))}}
        Surface(shape=RoundedCornerShape(24.dp),color=MaterialTheme.colorScheme.secondaryContainer,modifier=Modifier.width(48.dp).fillMaxHeight().pointerInput(Unit){var remainder=0f;detectDragGestures{change,delta->change.consume();remainder-=delta.y*3;val step=remainder.toInt();if(step!=0){remote.send("scroll","delta" to step);remainder-=step}}}) {Box(contentAlignment=Alignment.Center){Icon(Icons.Outlined.SwapVert,"Прокрутка",tint=MaterialTheme.colorScheme.onSecondaryContainer)}}
    }
}
@Composable fun ColumnScope.Touchpad(remote:Remote){
    val config=LocalConfiguration.current
    if(config.orientation==android.content.res.Configuration.ORIENTATION_LANDSCAPE){
        Row(Modifier.fillMaxSize(),horizontalArrangement=Arrangement.spacedBy(16.dp)){
            MaterialPadArea(remote,Modifier.weight(1f).fillMaxHeight())
            Column(Modifier.width((config.screenWidthDp*.30f).coerceIn(240f,320f).dp).fillMaxHeight(),verticalArrangement=Arrangement.spacedBy(12.dp)){
                MouseButtons(remote);TouchpadUtilities(remote,Modifier.fillMaxWidth().weight(1f))
            }
        }
    }else{
        MaterialPadArea(remote,Modifier.weight(1f));MouseButtons(remote);TouchpadUtilities(remote)
    }
}
