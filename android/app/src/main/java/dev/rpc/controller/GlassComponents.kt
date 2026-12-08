package dev.rpc.controller

import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.*
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.*
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.kyant.backdrop.backdrops.rememberCombinedBackdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.*
import com.kyant.backdrop.highlight.Highlight
import com.kyant.backdrop.shadow.Shadow
import com.kyant.backdrop.shadow.InnerShadow
import kotlin.math.abs
import kotlin.math.roundToInt

@OptIn(androidx.compose.ui.text.ExperimentalTextApi::class)
private fun interFont(weight:Int)=Font(R.font.inter,weight=FontWeight(weight),variationSettings=FontVariation.Settings(FontVariation.weight(weight)))
val GlassFont=FontFamily(interFont(400),interFont(500),interFont(600),interFont(700))

@Composable fun GText(text:String,modifier:Modifier=Modifier,size:Int=17,weight:FontWeight=FontWeight.Normal,secondary:Boolean=false,color:Color=Color.Unspecified,maxLines:Int=1){
    Text(text,modifier,color=if(color!=Color.Unspecified)color else if(secondary)MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,fontFamily=GlassFont,fontSize=size.sp,fontWeight=weight,lineHeight=(size+5).sp,letterSpacing=if(size>=28)(-.7).sp else (-.25).sp,maxLines=maxLines,overflow=TextOverflow.Ellipsis)
}

@Composable fun GIconButton(icon:ImageVector,label:String,onClick:()->Unit,chrome:Boolean=true,enabled:Boolean=true){
    val source=remember{MutableInteractionSource()};val pressed by source.collectIsPressedAsState()
    val scale by animateFloatAsState(if(pressed).93f else 1f,if(LocalRpcLook.current.reduceMotion)snap()else spring(.8f,650f),label="button press")
    Box(Modifier.size(44.dp).graphicsLayer{scaleX=scale;scaleY=scale;alpha=if(enabled)1f else .35f}.then(if(chrome)Modifier.rpcChrome(CircleShape)else Modifier).clip(CircleShape).clickable(source,indication=null,enabled=enabled,onClick=onClick),contentAlignment=Alignment.Center){GSymbol(icon,label,Modifier.size(21.dp),tint=MaterialTheme.colorScheme.onSurface)}
}

@Composable fun GButton(title:String,onClick:()->Unit,modifier:Modifier=Modifier,destructive:Boolean=false,filled:Boolean=true,enabled:Boolean=true){
    val interactions=remember{MutableInteractionSource()};val pressed by interactions.collectIsPressedAsState()
    val scale by animateFloatAsState(if(pressed).97f else 1f,if(LocalRpcLook.current.reduceMotion)snap()else spring(.85f,650f),label="action press")
    val accent=if(destructive)Color(0xFFFF453A)else MaterialTheme.colorScheme.primary
    Box(modifier.heightIn(min=48.dp).graphicsLayer{scaleX=scale;scaleY=scale;alpha=if(enabled)1f else .4f}.rpcChrome(CircleShape).background(if(filled)accent.copy(alpha=.72f) else Color.Transparent,CircleShape).clip(CircleShape).clickable(interactions,null,enabled=enabled,onClick=onClick).padding(horizontal=22.dp,vertical=12.dp),contentAlignment=Alignment.Center){GText(title,size=17,weight=FontWeight.SemiBold,color=if(filled)MaterialTheme.colorScheme.onPrimary else accent)}
}

@Composable fun GGroup(title:String?=null,footer:String?=null,content:@Composable ColumnScope.()->Unit){
    Column(Modifier.fillMaxWidth()){
        if(title!=null)GText(title,Modifier.padding(start=16.dp,top=20.dp,bottom=7.dp),size=13,secondary=true)
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).rpcChrome(RoundedCornerShape(22.dp)),content=content)
        if(footer!=null)GText(footer,Modifier.padding(start=16.dp,end=16.dp,top=7.dp),size=13,secondary=true,maxLines=3)
    }
}

@Composable fun GSeparator(inset:Dp=16.dp){Box(Modifier.fillMaxWidth().padding(start=inset).height(.5.dp).background(MaterialTheme.colorScheme.onSurface.copy(alpha=.12f)))}

@Composable fun GRow(title:String,subtitle:String?=null,icon:ImageVector?=null,value:String?=null,onClick:(()->Unit)?=null,trailing:(@Composable ()->Unit)?=null,destructive:Boolean=false){
    val interactions=remember{MutableInteractionSource()};val pressed by interactions.collectIsPressedAsState()
    Row(Modifier.fillMaxWidth().background(if(pressed)MaterialTheme.colorScheme.onSurface.copy(alpha=.07f)else Color.Transparent).then(if(onClick!=null)Modifier.clickable(interactions,null,onClick=onClick)else Modifier).heightIn(min=52.dp).padding(horizontal=16.dp,vertical=10.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)){
        if(icon!=null)GSymbol(icon,null,Modifier.size(22.dp),tint=if(destructive)Color(0xFFFF453A)else MaterialTheme.colorScheme.primary)
        Column(Modifier.weight(1f)){GText(title,color=if(destructive)Color(0xFFFF453A)else Color.Unspecified);if(subtitle!=null)GText(subtitle,size=13,secondary=true,maxLines=2)}
        if(value!=null)GText(value,Modifier.widthIn(max=140.dp),secondary=true)
        if(trailing!=null)trailing()else if(onClick!=null)GSymbol(Icons.Outlined.ChevronRight,null,Modifier.size(17.dp),tint=MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha=.65f))
    }
}

@Composable fun GChoice(title:String,value:String,options:List<Pair<String,String>>,selected:String,onChoose:(String)->Unit,icon:ImageVector?=null){
    var open by remember{mutableStateOf(false)}
    Box{GRow(title,icon=icon,value=value,onClick={open=true});RpcGlassMenu(open,{open=false}){options.forEach{(id,label)->GMenuItem(label,selected=id==selected,onClick={onChoose(id);open=false})}}}
}

@Composable fun GMenuItem(title:String,icon:ImageVector?=null,selected:Boolean=false,destructive:Boolean=false,onClick:()->Unit){
    Row(Modifier.fillMaxWidth().heightIn(min=44.dp).clickable(onClick=onClick).padding(horizontal=16.dp,vertical=11.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)){
        GText(title,Modifier.weight(1f),color=if(destructive)Color(0xFFFF453A)else Color.Unspecified)
        if(selected)GSymbol(Icons.Outlined.Check,null,Modifier.size(19.dp))else if(icon!=null)GSymbol(icon,null,Modifier.size(20.dp),tint=if(destructive)Color(0xFFFF453A)else MaterialTheme.colorScheme.onSurface)
    }
}

@Composable fun GSearch(value:String,onValueChange:(String)->Unit,hint:String){
    Row(Modifier.fillMaxWidth().heightIn(min=44.dp).rpcChrome(RoundedCornerShape(12.dp)).padding(horizontal=11.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(7.dp)){
        GSymbol(Icons.Outlined.Search,null,Modifier.size(20.dp),tint=MaterialTheme.colorScheme.onSurfaceVariant)
        BasicTextField(value,onValueChange,Modifier.weight(1f).padding(vertical=10.dp),singleLine=true,textStyle=TextStyle(fontFamily=GlassFont,fontSize=17.sp,color=MaterialTheme.colorScheme.onSurface),cursorBrush=SolidColor(MaterialTheme.colorScheme.primary),keyboardOptions=KeyboardOptions(imeAction=ImeAction.Search),decorationBox={field->if(value.isEmpty())GText(hint,secondary=true);field()})
        if(value.isNotEmpty())GIconButton(Icons.Outlined.Cancel,"Очистить",{onValueChange("")},chrome=false)
    }
}

@Composable fun GSwitch(checked:Boolean,onChange:(Boolean)->Unit,enabled:Boolean=true){
    val choose by rememberUpdatedState(onChange);val look=LocalRpcLook.current
    var drag by remember{mutableStateOf<Float?>(null)};var pressed by remember{mutableStateOf(false)};var speed by remember{mutableFloatStateOf(0f)}
    val animated by animateFloatAsState(drag?:if(checked)1f else 0f,if(drag!=null||look.reduceMotion)snap()else spring(.8f,650f),label="liquid toggle position")
    val progress=(drag?:animated).coerceIn(0f,1f);val presentation by rememberUpdatedState(progress)
    val tapScale by animateFloatAsState(if(pressed&&drag==null).96f else 1f,if(look.reduceMotion)snap()else spring(.9f,800f),label="toggle tap feedback")
    val grip by animateFloatAsState(if(drag!=null)1f else 0f,if(look.reduceMotion)snap()else spring(.72f,700f),label="liquid toggle lens")
    val source=rememberLayerBackdrop();val page=LocalBackdrop.current;val toggleBackdrop=if(page!=null)rememberCombinedBackdrop(page,source)else source;val travel=with(LocalDensity.current){20.dp.toPx()}
    val off=Color(0xFF787880).copy(alpha=if(look.dark).36f else .2f);val on=if(look.customAccent)MaterialTheme.colorScheme.primary else if(look.dark)Color(0xFF30D158)else Color(0xFF34C759)
    val background=MaterialTheme.colorScheme.surfaceContainer
    Box(Modifier.size(80.dp,48.dp).graphicsLayer{alpha=if(enabled)1f else .4f}.semantics{role=Role.Switch;toggleableState=ToggleableState(checked);if(enabled)onClick{choose(!checked);true}else disabled()}.pointerInput(enabled,checked){
        if(!enabled)return@pointerInput
        awaitEachGesture{
            val down=awaitFirstDown(false);down.consume();pressed=true
            val start=presentation;var sliding=false
            val velocity=VelocityTracker();velocity.addPosition(down.uptimeMillis,down.position)
            try{while(true){
                val event=awaitPointerEvent();val p=event.changes.firstOrNull{it.id==down.id}?:break
                val dx=p.position.x-down.position.x;val dy=p.position.y-down.position.y
                if(p.isConsumed||(!sliding&&abs(dy)>viewConfiguration.touchSlop&&abs(dy)>abs(dx)))break
                velocity.addPosition(p.uptimeMillis,p.position)
                if(abs(dx)>viewConfiguration.touchSlop)sliding=true
                if(sliding){drag=(start+dx/travel).coerceIn(0f,1f);speed=velocity.calculateVelocity().x;p.consume()}
                if(!p.pressed){choose(if(sliding)(drag?:start)>=.5f else !checked);p.consume();break}
            }}finally{pressed=false;drag=null;speed=0f}
        }
    },contentAlignment=Alignment.Center){
        Box(Modifier.size(64.dp,28.dp).graphicsLayer{scaleX=tapScale;scaleY=tapScale}){
            Box(Modifier.size(80.dp,48.dp).align(Alignment.Center).layerBackdrop(source),contentAlignment=Alignment.Center){Box(Modifier.size(64.dp,28.dp).background(lerp(off,on,progress),CircleShape))}
            val deformation=(speed/2500f).coerceIn(-.15f,.15f)*grip
            val optical=if(!look.reduceTransparency)Modifier.drawBackdrop(
                backdrop=toggleBackdrop,shape={CircleShape},effects={blur(8.dp.toPx()*(1f-grip));lens(5.dp.toPx()*grip,10.dp.toPx()*grip,chromaticAberration=true)},
                highlight={Highlight.Ambient.copy(width=.33.dp,blurRadius=.17.dp,alpha=grip)},shadow={Shadow(radius=4.dp,color=Color.Black.copy(alpha=.08f))},innerShadow={InnerShadow(radius=4.dp*grip,alpha=grip)},
                layerBlock={scaleX=1f+.5f*grip+abs(deformation);scaleY=1f+.5f*grip-abs(deformation)*.4f},onDrawSurface={drawRect(Color.White.copy(alpha=(1f-grip).coerceIn(0f,1f)))})
            else Modifier.graphicsLayer{val scale=if(look.reduceMotion)1f else 1f+.5f*grip;scaleX=scale;scaleY=scale}.shadow(1.5.dp,CircleShape).background(Color.White,CircleShape)
            Box(Modifier.align(Alignment.CenterStart).offset{IntOffset((2.dp+20.dp*progress).roundToPx(),0)}.size(40.dp,24.dp).then(optical))
        }
    }
}

@Composable fun GSegment(options:List<String>,selected:Int,onSelect:(Int)->Unit){
    var drag by remember{mutableStateOf<Float?>(null)};val chosen by rememberUpdatedState(onSelect);val current by rememberUpdatedState(selected)
    val look=LocalRpcLook.current;val source=rememberLayerBackdrop()
    var released by remember{mutableStateOf<Float?>(null)};var settle by remember{mutableIntStateOf(0)}
    val position=remember{Animatable(selected.toFloat())}
    val grip by animateFloatAsState(if(drag!=null)1f else 0f,if(look.reduceMotion)snap()else spring(.95f,400f),label="segment lens grip")
    LaunchedEffect(selected,settle){if(drag==null){released?.let{position.snapTo(it)};released=null;if(look.reduceMotion)position.snapTo(selected.toFloat())else position.animateTo(selected.toFloat(),spring(.85f,650f))}}
    val value=(drag?:released?:position.value).coerceIn(0f,options.lastIndex.toFloat())
    BoxWithConstraints(Modifier.fillMaxWidth().height(48.dp),contentAlignment=Alignment.Center){
        val segment=(maxWidth-4.dp)/options.size;val px=with(LocalDensity.current){segment.toPx()}
        Box(Modifier.fillMaxWidth().height(34.dp).pointerInput(options){awaitEachGesture{
            val down=awaitFirstDown(false);down.consume();var moved=false
            try{while(true){val event=awaitPointerEvent();val p=event.changes.firstOrNull{it.id==down.id}?:break
                if(p.isConsumed)break
                if(abs(p.position.x-down.position.x)>viewConfiguration.touchSlop)moved=true
                if(!moved&&abs(p.position.y-down.position.y)>viewConfiguration.touchSlop*2)break
                if(moved)drag=((p.position.x-2.dp.toPx())/px-.5f).coerceIn(0f,options.lastIndex.toFloat())
                p.consume();if(!p.pressed){val target=if(moved)(drag?:current.toFloat()).roundToInt()else ((p.position.x-2.dp.toPx())/px).toInt().coerceIn(0,options.lastIndex);released=drag;drag=null;settle++;chosen(target);break}
            }}finally{if(drag!=null){released=drag;drag=null;settle++}}
        }}){
            Row(Modifier.fillMaxSize().layerBackdrop(source).rpcChrome(RoundedCornerShape(11.dp)).padding(horizontal=2.dp),verticalAlignment=Alignment.CenterVertically){options.forEachIndexed{i,label->
                Box(Modifier.weight(1f).fillMaxHeight().semantics{role=Role.Tab;this.selected=i==selected;onClick{chosen(i);true}},contentAlignment=Alignment.Center){GText(label,size=13,weight=if(i==selected)FontWeight.SemiBold else FontWeight.Medium)}
            }}
            val optical=if(look.reduceTransparency)Modifier.background(MaterialTheme.colorScheme.onSurface.copy(alpha=.14f),RoundedCornerShape(9.dp))else Modifier.drawBackdrop(source,{RoundedCornerShape(9.dp)},effects={if(grip>.001f)lens(5.dp.toPx()*grip,look.refraction.dp.toPx()*.6f*grip,chromaticAberration=true)},highlight={Highlight.Default.copy(width=.7.dp,blurRadius=1.dp,alpha=.25f+.6f*grip)},innerShadow={InnerShadow(radius=3.dp,alpha=.3f*grip)},shadow={Shadow(radius=5.dp,alpha=.5f*grip)},layerBlock={scaleX=1f+.03f*grip;scaleY=1f+.22f*grip},onDrawSurface={drawRect((if(look.dark)Color.White else Color.Black).copy(alpha=.12f*(1f-.5f*grip)))})
            Box(Modifier.offset{IntOffset((2.dp+segment*value).roundToPx(),2.dp.roundToPx())}.width(segment).height(30.dp).then(optical).clearAndSetSemantics{})
        }
    }
}
