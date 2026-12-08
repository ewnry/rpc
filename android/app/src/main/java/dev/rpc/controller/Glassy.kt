package dev.rpc.controller

import android.app.ActivityManager
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import com.kyant.backdrop.backdrops.LayerBackdrop
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.*
import com.kyant.backdrop.shadow.Shadow
import kotlin.math.roundToInt

data class RpcLook(val glassy:Boolean=false,val dark:Boolean=false,val reduceTransparency:Boolean=false,val reduceMotion:Boolean=false,val customAccent:Boolean=false,val liquidStyle:String="blur",val blur:Float=20f,val tint:Float=.32f,val refraction:Float=16f)
val LocalRpcLook=staticCompositionLocalOf{RpcLook()}
internal val LocalBackdrop=staticCompositionLocalOf<LayerBackdrop?>{null}
internal data class GlassMenu(val key:Any,val anchor:Rect,val backdrop:LayerBackdrop?,val renderCache:GlassRenderCache?,val dismiss:()->Unit,val content:@Composable ColumnScope.()->Unit)
class RpcOverlay { internal var menu by mutableStateOf<GlassMenu?>(null);internal var open by mutableStateOf(false) }
val LocalRpcOverlay=staticCompositionLocalOf<RpcOverlay?>{null}

@Composable fun RpcDesign(remote:Remote,dark:Boolean,content:@Composable ()->Unit){
    val liquidStyle by remote.liquidStyle.collectAsState();val liquidBlur by remote.liquidBlur.collectAsState();val liquidTint by remote.liquidTint.collectAsState();val liquidRefraction by remote.liquidRefraction.collectAsState();val accent by remote.accent.collectAsState();val design by remote.design.collectAsState();val transparency by remote.reduceTransparency.collectAsState();val motion by remote.reduceMotion.collectAsState()
    val activity=LocalContext.current as? android.app.Activity
    DisposableEffect(dark){activity?.let{val bars=androidx.core.view.WindowCompat.getInsetsController(it.window,it.window.decorView);bars.isAppearanceLightStatusBars=!dark;bars.isAppearanceLightNavigationBars=!dark};onDispose{}}
    val context=LocalContext.current;val lowRam=remember{context.getSystemService(ActivityManager::class.java).isLowRamDevice}
    val look=RpcLook(design=="glassy",dark,transparency||lowRam,motion,accent!="system",liquidStyle,liquidBlur,liquidTint,liquidRefraction)
    val source=rememberLayerBackdrop();val renderCache=rememberGlassRenderCache(source,look.blur);val overlay=remember{RpcOverlay()};val profiles=remember{ProfileHub()};val modal=remember{RpcModalState()};val system=MaterialTheme.colorScheme;val base=remember(system,accent,dark){accentPalette(system,accent,dark)}
    val colors=if(!look.glassy)base else if(dark)base.copy(background=Color(0xFF000000),surface=Color(0xFF111114),surfaceContainer=Color(0xFF1C1C1E),surfaceContainerHigh=Color(0xFF242426),surfaceContainerHighest=Color(0xFF303033),onSurface=Color(0xFFF5F5F7),onSurfaceVariant=Color(0xFFA6A6AE),outline=Color(0xFF64646B))else base.copy(background=Color(0xFFF2F2F7),surface=Color.White,surfaceContainer=Color.White,surfaceContainerHigh=Color(0xFFF8F8FC),surfaceContainerHighest=Color(0xFFE6E6EB),onSurface=Color(0xFF151518),onSurfaceVariant=Color(0xFF66666F),outline=Color(0xFF9A9AA2))
    val finalColors=if(look.glassy&&accent!="system"){val seed=runCatching{Color(android.graphics.Color.parseColor(accent))}.getOrDefault(colors.primary);colors.copy(primary=seed,onPrimary=if(seed.luminance()>.4f)Color.Black else Color.White)}else colors
    MaterialTheme(colorScheme=finalColors,typography=if(look.glassy)glassTypography(MaterialTheme.typography) else RpcMaterialType){CompositionLocalProvider(LocalRpcLook provides look,LocalContentColor provides finalColors.onSurface,LocalBackdrop provides source,LocalGlassRenderCache provides renderCache,LocalRpcOverlay provides overlay,LocalProfileHub provides profiles,LocalRpcModal provides modal){Box(Modifier.fillMaxSize()){content();ProfileSessionOverlay(remote,profiles);GlassMenuHost(overlay);RpcModalHost(modal)}}}
}

@Composable fun Modifier.rpcBackdropSource(enabled:Boolean=true):Modifier {
    val look=LocalRpcLook.current;val source=LocalBackdrop.current
    val cache=LocalGlassRenderCache.current
    return if(enabled&&look.glassy&&!look.reduceTransparency&&source!=null){
        if(cache!=null&&source===cache.original)this.layerBackdrop(cache.filtered).layerBackdrop(source)else this.layerBackdrop(source)
    }else this
}

@Composable fun Modifier.rpcChrome(shape:Shape,clear:Boolean=false):Modifier {
    val look=LocalRpcLook.current;val colors=MaterialTheme.colorScheme;val backdrop=LocalBackdrop.current
    if(!look.glassy)return background(colors.surfaceContainerHigh,shape)
    if(look.reduceTransparency||backdrop==null||Build.VERSION.SDK_INT<31)return background(colors.surfaceContainerHigh,shape)
    val cache=LocalGlassRenderCache.current?.takeIf{it.original===backdrop}
    val chrome=remember(look,colors,backdrop,shape,cache){
        val tint=(if(look.dark)Color(0xFF24242A)else Color.White).copy(alpha=look.tint)
        Modifier.drawBackdrop(backdrop=cache?.filtered?:backdrop,shape={shape},effects={
            if(cache==null){vibrancy();blur(look.blur.dp.toPx())}
            if(Build.VERSION.SDK_INT>=33)lens(10.dp.toPx(),look.refraction.dp.toPx(),depthEffect=true,chromaticAberration=false)
        },shadow={Shadow(radius=10.dp,color=Color.Black.copy(alpha=if(look.dark).16f else .08f))},onDrawSurface={drawRect(tint)})
    }
    return this.then(chrome)
}

@Composable fun GlassHeader(connected:Boolean,host:String,busy:Boolean,onComputers:()->Unit,onConnection:()->Unit){
    Row(Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal=16.dp,vertical=8.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)){
        Row(Modifier.weight(1f).height(48.dp).rpcChrome(RoundedCornerShape(28.dp)).clickable(onClick=onComputers).padding(horizontal=16.dp),verticalAlignment=Alignment.CenterVertically){GSymbol(Icons.Outlined.Computer,null,Modifier.size(20.dp));Spacer(Modifier.width(10.dp));Text(if(connected)host else "Мои компьютеры",Modifier.weight(1f),style=MaterialTheme.typography.labelLarge,maxLines=1);GSymbol(Icons.Outlined.ExpandMore,null,Modifier.size(18.dp))}
        Box(Modifier.size(48.dp).rpcChrome(RoundedCornerShape(28.dp)),contentAlignment=Alignment.Center){IconButton(onClick=onConnection,enabled=!busy){GSymbol(if(connected)Icons.Outlined.LinkOff else Icons.Outlined.Link,if(connected)"Отключиться" else "Подключиться")}}
    }
}

@Composable fun GlassTitle(text:String){Text(text,Modifier.fillMaxWidth().padding(top=8.dp,bottom=4.dp),style=MaterialTheme.typography.headlineLarge.copy(fontWeight=FontWeight.Bold,letterSpacing=(-.7).sp))}

@Composable fun RpcGlassMenu(expanded:Boolean,onDismissRequest:()->Unit,content:@Composable ColumnScope.()->Unit){
    val host=LocalRpcOverlay.current?:return;val key=remember{Any()};val coordinates=remember{arrayOfNulls<androidx.compose.ui.layout.LayoutCoordinates>(1)}
    val currentContent by rememberUpdatedState(content);val dismiss by rememberUpdatedState(onDismissRequest)
    val backdrop=LocalBackdrop.current;val renderCache=LocalGlassRenderCache.current?.takeIf{it.original===backdrop}
    Box(Modifier.size(0.dp).onGloballyPositioned{coordinates[0]=it.parentLayoutCoordinates})
    val configuration=LocalConfiguration.current
    LaunchedEffect(expanded,configuration.screenWidthDp,configuration.screenHeightDp){withFrameNanos{};val anchor=coordinates[0]?.takeIf{it.isAttached}?.boundsInRoot();if(expanded&&anchor!=null){host.menu=GlassMenu(key,anchor,backdrop,renderCache,{dismiss()},{currentContent()});host.open=true}else if(host.menu?.key===key)host.open=false}
    DisposableEffect(key){onDispose{if(host.menu?.key===key)host.open=false}}
}

@Composable private fun BoxScope.GlassMenuHost(host:RpcOverlay){
    val visible=remember{MutableTransitionState(false)};visible.targetState=host.open
    val reduced=LocalRpcLook.current.reduceMotion
    val transition=updateTransition(visible,label="glass menu")
    val opacity by transition.animateFloat(transitionSpec={if(reduced)snap()else tween(110)},label="menu opacity"){if(it)1f else 0f}
    val scale by transition.animateFloat(transitionSpec={if(reduced)snap()else spring(.82f,520f)},label="menu shape"){if(it)1f else .92f}
    val entry=host.menu
    LaunchedEffect(visible.currentState,visible.targetState){if(!visible.currentState&&!visible.targetState)host.menu=null}
    if(entry==null||(!visible.currentState&&!visible.targetState))return
    BackHandler{entry.dismiss()}
    BoxWithConstraints(Modifier.fillMaxSize().background(Color.Black.copy(alpha=.08f*opacity)).clickable(interactionSource=remember{MutableInteractionSource()},indication=null){entry.dismiss()}){
        val density=LocalDensity.current;var menuSize by remember{mutableStateOf(IntSize.Zero)}
        val margin=with(density){16.dp.toPx()};val gap=with(density){8.dp.toPx()};val w=with(density){maxWidth.toPx()};val h=with(density){maxHeight.toPx()}
        val direction=LocalLayoutDirection.current;val safe=WindowInsets.safeDrawing
        val left=maxOf(margin,safe.getLeft(density,direction).toFloat());val right=maxOf(margin,safe.getRight(density,direction).toFloat())
        val safeTop=maxOf(margin,safe.getTop(density).toFloat());val bottom=maxOf(margin,safe.getBottom(density).toFloat())
        val x=(entry.anchor.right-menuSize.width).coerceIn(left,(w-menuSize.width-right).coerceAtLeast(left))
        val below=entry.anchor.bottom+gap;val top=(if(below+menuSize.height<h-bottom)below else entry.anchor.top-menuSize.height-gap).coerceIn(safeTop,(h-menuSize.height-bottom).coerceAtLeast(safeTop))
        val origin=if(top<entry.anchor.top)1f else 0f
        CompositionLocalProvider(LocalBackdrop provides entry.backdrop,LocalGlassRenderCache provides entry.renderCache){
        Surface(Modifier.offset{IntOffset(x.roundToInt(),top.roundToInt())}.widthIn(min=240.dp,max=320.dp).onGloballyPositioned{menuSize=it.size}.graphicsLayer{alpha=opacity;scaleX=scale;scaleY=scale;transformOrigin=TransformOrigin(1f,origin)}.rpcChrome(RoundedCornerShape(26.dp)).semantics{paneTitle="Меню выбора"},shape=RoundedCornerShape(26.dp),color=Color.Transparent){Column(Modifier.heightIn(max=380.dp).padding(vertical=8.dp),content=entry.content)}
        }
    }
}
