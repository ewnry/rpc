package dev.rpc.controller

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

@Composable fun KeyboardToolbar(remote:Remote,state:RemoteState,fullscreen:Boolean,onBack:()->Unit,onExpand:()->Unit){
    val touchpad by remote.keyboardTouchpad.collectAsState()
    var menu by remember{mutableStateOf(false)};val glass=LocalRpcLook.current.glassy
    val layouts=state.keyboard.optJSONArray("layouts")
    val items=(0 until (layouts?.length()?:0)).map{layouts!!.getJSONObject(it)}
    fun name(language:String)=when(language){"0419"->"Русский";"0409"->"English";else->language}
    val current=items.firstOrNull{it.optString("id")==state.keyboard.optString("current")}
    Row(Modifier.fillMaxWidth().height(48.dp),verticalAlignment=Alignment.CenterVertically){
        IconButton(onClick=onBack){if(glass)GSymbol(Icons.Outlined.ChevronLeft,"Выйти из клавиатуры")else Icon(Icons.Outlined.ArrowBack,"Выйти из клавиатуры")}
        if(!fullscreen){if(glass)GText("Клавиатура")else Text("Клавиатура",style=MaterialTheme.typography.titleMedium)}
        Spacer(Modifier.weight(1f))
        FilledTonalIconButton(onClick={remote.setKeyboardTouchpad(!touchpad)},colors=IconButtonDefaults.filledTonalIconButtonColors(containerColor=if(touchpad)MaterialTheme.colorScheme.primaryContainer else androidx.compose.ui.graphics.Color.Transparent)){
            val icon=if(touchpad)Icons.Outlined.Keyboard else Icons.Outlined.Mouse
            val label=if(touchpad)"Показать служебные клавиши"else"Тачпад вместо служебных клавиш"
            if(glass)GSymbol(icon,label)else Icon(icon,label)
        }
        Box{
            TextButton(onClick={menu=true},enabled=items.isNotEmpty()){
                val label=current?.let{name(it.optString("language"))}?:"Язык"
                if(glass)GText(label,color=MaterialTheme.colorScheme.primary)else Text(label)
                Spacer(Modifier.width(4.dp))
                if(glass)GSymbol(Icons.Outlined.ExpandMore,null,Modifier.size(16.dp),tint=MaterialTheme.colorScheme.primary)else Icon(Icons.Outlined.ExpandMore,null,Modifier.size(16.dp))
            }
            RpcDropdownMenu(menu,{menu=false}){
                items.forEach{layout->
                    if(glass)GMenuItem(name(layout.optString("language")),selected=layout.optString("id")==state.keyboard.optString("current")){remote.send("layout","id" to layout.getString("id"));menu=false}
                    else DropdownMenuItem(text={Text(name(layout.optString("language")))},onClick={remote.send("layout","id" to layout.getString("id"));menu=false},trailingIcon={if(layout.optString("id")==state.keyboard.optString("current"))Icon(Icons.Outlined.Check,null)})
                }
            }
        }
        if(!fullscreen)IconButton(onClick=onExpand){if(glass)GSymbol(Icons.Outlined.Fullscreen,"На весь экран")else Icon(Icons.Outlined.Fullscreen,"На весь экран")}
    }
}
