package dev.rpc.controller

import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.*
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.unit.*
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import androidx.compose.ui.window.PopupPositionProvider
import kotlin.math.abs
import kotlin.math.roundToInt

@Composable fun RpcSwitch(checked:Boolean,onCheckedChange:(Boolean)->Unit,modifier:Modifier=Modifier,enabled:Boolean=true){
    val changed by rememberUpdatedState(onCheckedChange)
    var drag by remember{mutableStateOf<Float?>(null)}
    val animated by animateFloatAsState(drag?:if(checked)1f else 0f,if(drag!=null)snap()else spring(dampingRatio=.72f,stiffness=550f),label="switch position")
    val value=(drag?:animated).coerceIn(0f,1f)
    val width by animateDpAsState(if(drag!=null)28.dp else 24.dp,spring(.8f,650f),label="switch grip")
    val travel=with(LocalDensity.current){20.dp.toPx()}
    val colors=MaterialTheme.colorScheme
    Box(modifier.size(60.dp,48.dp).graphicsLayer{alpha=if(enabled)1f else .38f}.semantics(mergeDescendants=true){
        role=Role.Switch;toggleableState=ToggleableState(checked)
        if(!enabled)disabled()else onClick{changed(!checked);true}
    }.focusable(enabled).pointerInput(enabled,checked){
        if(!enabled)return@pointerInput
        awaitEachGesture{
            val down=awaitFirstDown(requireUnconsumed=false);down.consume()
            val start=if(checked)1f else 0f;var sliding=false;var cancelled=false
            try{while(true){val event=awaitPointerEvent();val p=event.changes.firstOrNull{it.id==down.id}?:break
                val dx=p.position.x-down.position.x;val dy=p.position.y-down.position.y
                if(p.isConsumed){cancelled=true;break}
                if(!sliding&&abs(dy)>viewConfiguration.touchSlop&&abs(dy)>abs(dx)){cancelled=true;break}
                if(!sliding&&abs(dx)>viewConfiguration.touchSlop)sliding=true
                if(sliding){drag=(start+dx/travel).coerceIn(0f,1f);p.consume()}
                if(!p.pressed){if(!cancelled){changed(if(sliding)(drag?:start)>=.5f else !checked);p.consume()};break}
            }}finally{drag=null}
        }
    },contentAlignment=Alignment.Center){
        Box(Modifier.size(52.dp,32.dp).background(lerp(colors.surfaceContainerHighest,colors.primary,value),CircleShape).border(2.dp,lerp(colors.outline,colors.primary,value),CircleShape)){
            Box(Modifier.offset{IntOffset(with(this){(4.dp+(52.dp-8.dp-width)*value).roundToPx()},0)}.align(Alignment.CenterStart).width(width).height(24.dp).background(lerp(colors.outline,colors.onPrimary,value),CircleShape))
        }
    }
}

/** Anchored menu with continuous spring entry/exit; the rows remain Material 3. */
@Composable fun RpcDropdownMenu(expanded:Boolean,onDismissRequest:()->Unit,content:@Composable ColumnScope.()->Unit){
    if(LocalRpcLook.current.glassy){RpcGlassMenu(expanded,onDismissRequest,content);return}
    val gap=with(LocalDensity.current){8.dp.roundToPx()}
    val position=remember(gap){object:PopupPositionProvider{
        override fun calculatePosition(anchorBounds:IntRect,windowSize:IntSize,layoutDirection:LayoutDirection,popupContentSize:IntSize):IntOffset{
            val margin=gap*2
            val x=(if(layoutDirection==LayoutDirection.Ltr)anchorBounds.right-popupContentSize.width else anchorBounds.left).coerceIn(margin,(windowSize.width-popupContentSize.width-margin).coerceAtLeast(margin))
            val below=anchorBounds.bottom+gap
            val y=(if(below+popupContentSize.height<=windowSize.height-margin)below else anchorBounds.top-popupContentSize.height-gap).coerceIn(margin,(windowSize.height-popupContentSize.height-margin).coerceAtLeast(margin))
            return IntOffset(x,y)
        }
    }}
    val visible=remember{MutableTransitionState(false)};visible.targetState=expanded
    val transition=updateTransition(visible,label="choice menu")
    val scale by transition.animateFloat(transitionSpec={spring(dampingRatio=.82f,stiffness=480f)},label="menu scale"){if(it)1f else .9f}
    val alpha by transition.animateFloat(transitionSpec={tween(120)},label="menu opacity"){if(it)1f else 0f}
    if(visible.currentState||visible.targetState)Popup(popupPositionProvider=position,onDismissRequest=onDismissRequest,properties=PopupProperties(focusable=true)){
        Surface(Modifier.widthIn(min=220.dp,max=320.dp).graphicsLayer{scaleX=scale;scaleY=scale;this.alpha=alpha;transformOrigin=TransformOrigin(1f,0f)},shape=RoundedCornerShape(24.dp),color=MaterialTheme.colorScheme.surfaceContainerHigh,shadowElevation=8.dp){Column(Modifier.heightIn(max=360.dp).verticalScroll(rememberScrollState()).padding(vertical=8.dp),content=content)}
    }
}
