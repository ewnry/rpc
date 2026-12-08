package dev.rpc.controller

import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.*
import com.kyant.backdrop.backdrops.*
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.highlight.Highlight
import kotlin.math.*

@Composable fun LandscapeRail(selected:Int,onSelect:(Int)->Unit){
    val names=listOf("Тачпад","Экран","Клавиатура","Сервисы","Настройки")
    val icons=listOf(Icons.Outlined.Mouse,Icons.Outlined.DesktopWindows,Icons.Outlined.Keyboard,Icons.Outlined.Apps,Icons.Outlined.Settings)
    val look=LocalRpcLook.current
    if(!look.glassy){
        NavigationRail(containerColor=MaterialTheme.colorScheme.surfaceContainerLow,windowInsets=WindowInsets(0)){
            Spacer(Modifier.weight(1f))
            icons.forEachIndexed{i,icon->NavigationRailItem(selected=i==selected,onClick={onSelect(i)},icon={Icon(icon,names[i])},label={Text(names[i])},alwaysShowLabel=false)}
            Spacer(Modifier.weight(1f))
        };return
    }
    val source=rememberLayerBackdrop();val position=remember{Animatable(selected.toFloat())}
    var drag by remember{mutableStateOf<Float?>(null)};var released by remember{mutableStateOf<Float?>(null)};var serial by remember{mutableIntStateOf(0)}
    val choose by rememberUpdatedState(onSelect);val current by rememberUpdatedState(selected)
    val held by animateFloatAsState(if(drag!=null)1f else 0f,if(look.reduceMotion)snap()else spring(.9f,450f),label="rail grip")
    LaunchedEffect(selected,serial){if(drag==null){released?.let{position.snapTo(it)};released=null;if(look.reduceMotion)position.snapTo(selected.toFloat())else position.animateTo(selected.toFloat(),spring(.8f,540f))}}
    Box(Modifier.width(64.dp).height(268.dp).pointerInput(Unit){awaitEachGesture{
        val down=awaitFirstDown(false);down.consume();var moved=false
        try{while(true){val event=awaitPointerEvent();val p=event.changes.firstOrNull{it.id==down.id}?:break
            if(p.isConsumed)break
            if(abs(p.position.y-down.position.y)>viewConfiguration.touchSlop)moved=true
            if(moved)drag=((p.position.y-4.dp.toPx())/52.dp.toPx()-.5f).coerceIn(0f,4f)
            p.consume();if(!p.pressed){val target=if(moved)(drag?:current.toFloat()).roundToInt()else((p.position.y-4.dp.toPx())/52.dp.toPx()).toInt().coerceIn(0,4);released=drag;drag=null;serial++;choose(target);break}
        }}finally{if(drag!=null){released=drag;drag=null;serial++}}
    }}){
        Column(Modifier.fillMaxSize().layerBackdrop(source).rpcChrome(CircleShape).padding(4.dp)){
            icons.forEachIndexed{i,icon->Box(Modifier.fillMaxWidth().height(52.dp).semantics(mergeDescendants=true){role=Role.Tab;this.selected=i==selected;contentDescription=names[i];onClick{choose(i);true}},contentAlignment=Alignment.Center){GSymbol(icon,null,tint=if(i==selected)MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface)}}
        }
        val optical=if(look.reduceTransparency)Modifier.background(MaterialTheme.colorScheme.onSurface.copy(alpha=.12f),CircleShape)
        else Modifier.drawBackdrop(source,{CircleShape},effects={if(held>.001f)lens(8.dp.toPx()*held,look.refraction.dp.toPx()*held,chromaticAberration=true)},
            highlight={Highlight.Default.copy(width=.8.dp,blurRadius=1.dp,alpha=.25f+.5f*held)},shadow=null,
            layerBlock={scaleX=1f+.2f*held;scaleY=1f+.1f*held},onDrawSurface={drawRect((if(look.dark)Color.White else Color.Black).copy(alpha=.12f*(1f-.5f*held)))})
        Box(Modifier.offset{IntOffset(4.dp.roundToPx(),(6.dp+52.dp*(drag?:released?:position.value)).roundToPx())}.size(56.dp,48.dp).then(optical).clearAndSetSemantics{})
    }
}
