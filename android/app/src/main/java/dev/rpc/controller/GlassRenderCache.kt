package dev.rpc.controller

import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.RenderEffect
import android.graphics.Shader
import androidx.compose.runtime.*
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import com.kyant.backdrop.backdrops.LayerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop

@Stable internal class GlassRenderCache(val original:LayerBackdrop,val filtered:LayerBackdrop)
internal val LocalGlassRenderCache=staticCompositionLocalOf<GlassRenderCache?>{null}

/** Shared full-resolution prefilter. Refraction stays local to each control. */
@Composable internal fun rememberGlassRenderCache(original:LayerBackdrop,blur:Float):GlassRenderCache{
    val layer=rememberGraphicsLayer()
    val radius=with(LocalDensity.current){blur.dp.toPx()}
    val effect=remember(radius){
        val saturation=RenderEffect.createColorFilterEffect(ColorMatrixColorFilter(ColorMatrix().apply{setSaturation(1.5f)}))
        (if(radius>0f)RenderEffect.createBlurEffect(radius,radius,saturation,Shader.TileMode.CLAMP)else saturation).asComposeRenderEffect()
    }
    SideEffect{layer.renderEffect=effect}
    val capture:ContentDrawScope.()->Unit=remember(original,layer){ {
        val dimensions=original.graphicsLayer.size
        if(dimensions.width>0&&dimensions.height>0){
            layer.record(this,layoutDirection,dimensions){drawLayer(original.graphicsLayer)}
            drawLayer(layer)
        }
    } }
    val filtered=rememberLayerBackdrop(onDraw=capture)
    return remember(original,filtered){GlassRenderCache(original,filtered)}
}
