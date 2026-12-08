package dev.rpc.controller

import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import com.kyant.backdrop.backdrops.*
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.*
import com.kyant.backdrop.highlight.Highlight
import com.kyant.backdrop.shadow.Shadow
import com.kyant.backdrop.shadow.InnerShadow
import androidx.compose.ui.zIndex
import kotlin.math.*

// Refraction source and indicator are separate layers, following Backdrop's catalog.
// Tap changes the destination directly; only a real drag enables the enlarged lens.
@Composable fun GlassTabBar(selected:Int,onSelect:(Int)->Unit){
    val names=listOf("Тачпад","Экран","Клавиатура","Сервисы","Настройки")
    val icons=listOf(Icons.Outlined.Mouse,Icons.Outlined.DesktopWindows,Icons.Outlined.Keyboard,Icons.Outlined.Apps,Icons.Outlined.Settings)
    val look=LocalRpcLook.current;val page=LocalBackdrop.current?:return
    val renderedTabs=rememberLayerBackdrop()
        val selection=remember{Animatable(selected.toFloat())}
    var raw by remember{mutableStateOf<Float?>(null)};var speed by remember{mutableFloatStateOf(0f)}
    var settle by remember{mutableIntStateOf(0)};var released by remember{mutableStateOf<Float?>(null)};var releaseVelocity by remember{mutableFloatStateOf(0f)}
    val choose by rememberUpdatedState(onSelect);val tab by rememberUpdatedState(selected)
    val held by animateFloatAsState(if(raw!=null)1f else 0f,if(look.reduceMotion)snap()else spring(.95f,350f),label="lens grip")
    val smoothSpeed by animateFloatAsState(speed,if(raw!=null)snap()else spring(.95f,350f),label="lens velocity")
    LaunchedEffect(selected,settle){if(raw==null){released?.let{selection.snapTo(it)};released=null;if(look.reduceMotion)selection.snapTo(selected.toFloat())else selection.animateTo(selected.toFloat(),spring(.78f,540f),initialVelocity=releaseVelocity);releaseVelocity=0f}}
    BoxWithConstraints(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal=16.dp).height(88.dp),contentAlignment=Alignment.Center){
        val width=minOf(maxWidth,440.dp);val slot=(width-8.dp)/5;val px=with(LocalDensity.current){slot.toPx()}
        val value={ (raw?:released?:selection.value).coerceIn(0f,4f) }
        val stretch={ (abs(smoothSpeed)/2000f).coerceAtMost(.14f)*held }
        val focused by remember{derivedStateOf{if(raw!=null)value().roundToInt()else tab}}
        Box(Modifier.width(width).height(64.dp).pointerInput(px){awaitEachGesture{
            val down=awaitFirstDown(false);down.consume();val finger=(down.position.x-4.dp.toPx())/px
            val touched=floor(finger).toInt().coerceIn(0,4);val initial=selection.value
            val grab=if(touched==tab)finger-(initial+.5f)else 0f
            val tracker=VelocityTracker();tracker.addPosition(down.uptimeMillis,down.position)
            var dragging=false;var cancelled=false
            try{while(true){val event=awaitPointerEvent();val p=event.changes.firstOrNull{it.id==down.id}?:break
                if(p.isConsumed){cancelled=true;break}
                val dx=p.position.x-down.position.x;val dy=p.position.y-down.position.y
                if(!dragging&&abs(dy)>viewConfiguration.touchSlop*2&&abs(dy)>abs(dx)){cancelled=true;break}
                if(abs(dx)>viewConfiguration.touchSlop)dragging=true
                tracker.addPosition(p.uptimeMillis,p.position)
                if(dragging){raw=((p.position.x-4.dp.toPx())/px-.5f-grab).coerceIn(0f,4f);speed=tracker.calculateVelocity().x}
                p.consume();if(!p.pressed)break
            }
            val end=raw
            if(end!=null){released=end;releaseVelocity=(speed/px).coerceIn(-12f,12f);raw=null;settle++}
            if(!cancelled)choose(if(dragging)(end?:tab.toFloat()).roundToInt().coerceIn(0,4)else touched)
            }finally{if(raw!=null){released=raw;raw=null;settle++};speed=0f}
        }},contentAlignment=Alignment.CenterStart){
            Row(Modifier.fillMaxWidth().height(64.dp).layerBackdrop(renderedTabs).rpcChrome(CircleShape,clear=true).padding(4.dp),verticalAlignment=Alignment.CenterVertically){icons.forEachIndexed{i,icon->
                val strength=if(i==focused)1f else 0f
                Column(Modifier.width(slot).fillMaxHeight().semantics(mergeDescendants=true){role=Role.Tab;this.selected=i==selected;contentDescription=names[i];onClick{choose(i);true}}.graphicsLayer{val proximity=if(raw!=null)(1f-abs(value()-i)).coerceIn(0f,1f)else strength;scaleX=1f+.08f*proximity*held;scaleY=scaleX},verticalArrangement=Arrangement.Center,horizontalAlignment=Alignment.CenterHorizontally){
                    GSymbol(icon,null,Modifier.size(24.dp),tint=if(strength>.5f)MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface)
                    GText(names[i],Modifier.graphicsLayer{alpha=.65f+.35f*strength},size=10,weight=if(i==selected)FontWeight.SemiBold else FontWeight.Medium,color=if(strength>.5f)MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface)
                }
            }}
            val optical=if(look.reduceTransparency)Modifier.background(MaterialTheme.colorScheme.onSurface.copy(alpha=.09f),CircleShape)else Modifier.drawBackdrop(renderedTabs,{CircleShape},effects={if(held>.001f)lens(10.dp.toPx()*held,look.refraction.dp.toPx()*held,chromaticAberration=true)},highlight={Highlight.Default.copy(width=1.dp,blurRadius=1.5.dp,alpha=.25f+.75f*held)},shadow={Shadow(radius=8.dp,alpha=held)},innerShadow={InnerShadow(radius=6.dp,alpha=.35f*held)},layerBlock={scaleX=1f+.12f*held+stretch();scaleY=1f+.25f*held-stretch()*.4f;translationY=-2.dp.toPx()*held},onDrawSurface={drawRect((if(look.dark)Color.White else Color.Black).copy(alpha=(if(look.dark).18f else .1f)*(1f-.6f*held)))})
            Box(Modifier.padding(start=4.dp).offset{IntOffset((slot*value()).roundToPx(),0)}.width(slot).height(56.dp).zIndex(1f).then(optical).clearAndSetSemantics{})
        }
    }
}
