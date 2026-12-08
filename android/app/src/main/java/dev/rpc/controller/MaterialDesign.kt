package dev.rpc.controller

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

internal val RpcMaterialType=Typography(
    headlineMedium=Typography().headlineMedium.copy(fontWeight=FontWeight.Medium),
    titleLarge=Typography().titleLarge.copy(fontWeight=FontWeight.Medium),
    labelLarge=Typography().labelLarge.copy(fontWeight=FontWeight.SemiBold)
)

@Composable fun MaterialConnectionBar(remote:Remote,title:String,onComputers:()->Unit){
    val state by remote.state.collectAsState();val computers by remote.computers.collectAsState()
    val name=computers.firstOrNull{it.optString("host")==state.host}?.optString("name").orEmpty()
    Surface(Modifier.fillMaxWidth().padding(top=8.dp),shape=RoundedCornerShape(28.dp),color=MaterialTheme.colorScheme.surfaceContainerLow){
        Row(Modifier.padding(start=20.dp,end=8.dp,top=12.dp,bottom=12.dp),verticalAlignment=Alignment.CenterVertically){
            Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(4.dp)){
                Text(title,style=MaterialTheme.typography.titleLarge)
                Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(6.dp)){
                    if(state.connected)Box(Modifier.size(6.dp).background(MaterialTheme.colorScheme.primary,CircleShape))
                    Text(if(state.connected)name.ifEmpty{"Подключено"}else if(state.busy)"Подключение…"else"Управление компьютером",style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant,maxLines=1,overflow=androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                }
            }
            IconButton(onClick=onComputers){Icon(Icons.Outlined.Devices,"Мои компьютеры")}
            FilledTonalIconButton(onClick={if(state.connected)remote.disconnect()else remote.reconnect()},enabled=!state.busy){Icon(if(state.connected)Icons.Outlined.LinkOff else Icons.Outlined.Link,if(state.connected)"Отключиться"else"Подключиться")}
        }
    }
}

@Composable fun ColumnScope.MaterialPages(tab:Int,content:@Composable ColumnScope.(Int)->Unit){
    val holder=rememberSaveableStateHolder();val reduced=LocalRpcLook.current.reduceMotion
    AnimatedContent(tab,modifier=Modifier.weight(1f).fillMaxWidth(),transitionSpec={
        if(reduced)EnterTransition.None togetherWith ExitTransition.None
        else (fadeIn(tween(180))+slideInHorizontally(spring(.95f,550f)){if(targetState>initialState)it/16 else -it/16}) togetherWith
            (fadeOut(tween(100))+slideOutHorizontally(tween(180)){if(targetState>initialState)-it/16 else it/16})
    },label="Material page"){page->holder.SaveableStateProvider(page){Column(Modifier.fillMaxSize(),verticalArrangement=Arrangement.spacedBy(16.dp),horizontalAlignment=Alignment.CenterHorizontally){content(page)}}}
}
