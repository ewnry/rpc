package dev.rpc.controller

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp

@Composable fun KeyboardTouchpad(remote:Remote,modifier:Modifier=Modifier){
    val glass=LocalRpcLook.current.glassy
    val fill=if(glass)MaterialTheme.colorScheme.onSurface.copy(alpha=.065f)else MaterialTheme.colorScheme.surfaceContainerHighest
    DisposableEffect(Unit){onDispose{remote.release()}}
    Column(modifier,verticalArrangement=Arrangement.spacedBy(5.dp)){
        Row(Modifier.weight(1f),horizontalArrangement=Arrangement.spacedBy(5.dp)){
            Box(Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(12.dp)).background(fill)
                .pointerInput(Unit){detectTapGestures(onTap={remote.click()},onDoubleTap={remote.click();remote.click()})}
                .pointerInput(Unit){detectDragGestures{change,delta->change.consume();remote.send("move","x" to (delta.x*remote.sensitivity.value).toInt(),"y" to (delta.y*remote.sensitivity.value).toInt())}},contentAlignment=Alignment.Center){
                if(glass)GSymbol(Icons.Outlined.Mouse,"Тачпад",tint=MaterialTheme.colorScheme.onSurface.copy(alpha=.22f))
                else Icon(Icons.Outlined.Mouse,"Тачпад",tint=MaterialTheme.colorScheme.onSurface.copy(alpha=.22f))
            }
            Box(Modifier.width(22.dp).fillMaxHeight().clip(RoundedCornerShape(11.dp)).background(fill).pointerInput(Unit){var rest=0f;detectDragGestures{change,delta->change.consume();rest-=delta.y*3;val step=rest.toInt();if(step!=0){remote.send("scroll","delta" to step);rest-=step}}},contentAlignment=Alignment.Center){
                if(glass)GSymbol(Icons.Outlined.SwapVert,"Прокрутка",Modifier.size(16.dp))else Icon(Icons.Outlined.SwapVert,"Прокрутка",Modifier.size(16.dp))
            }
        }
        Row(Modifier.fillMaxWidth().height(48.dp),horizontalArrangement=Arrangement.spacedBy(5.dp)){
            listOf(0 to "ЛКМ",2 to "СКМ",1 to "ПКМ").forEach{(button,label)->
                var held by remember{mutableStateOf(false)}
                Box(Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(8.dp)).background(if(held)MaterialTheme.colorScheme.primary else fill)
                    .pointerInput(button){detectTapGestures(onPress={held=true;remote.send("button","button" to button,"down" to true);try{tryAwaitRelease()}finally{remote.send("button","button" to button,"down" to false);held=false}})},contentAlignment=Alignment.Center){
                    if(glass)GText(label,size=11,color=if(held)MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface)
                    else Text(label,style=MaterialTheme.typography.labelSmall,color=if(held)MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface)
                }
            }
        }
    }
}
