package dev.rpc.controller

import android.graphics.BitmapFactory
import android.util.Base64
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.*
import org.json.JSONObject
import kotlin.math.*

data class CursorSprite(val image:ImageBitmap,val hotX:Float,val hotY:Float)

fun decodeCursor(shape:JSONObject):CursorSprite?=runCatching{
    val encoded=shape.getString("png");require(encoded.length<=1_500_000)
    val bytes=Base64.decode(encoded,Base64.DEFAULT)
    val bounds=BitmapFactory.Options().apply{inJustDecodeBounds=true}
    BitmapFactory.decodeByteArray(bytes,0,bytes.size,bounds)
    require(bounds.outWidth in 1..512&&bounds.outHeight in 1..512)
    val bitmap=BitmapFactory.decodeByteArray(bytes,0,bytes.size)?:return@runCatching null
    CursorSprite(bitmap.asImageBitmap(),shape.optInt("hotX").coerceIn(-512,512).toFloat(),shape.optInt("hotY").coerceIn(-512,512).toFloat())
}.getOrNull()

fun DrawScope.drawRemoteCursor(sprite:CursorSprite?,point:Offset,extent:Float){
    if(sprite!=null){
        val scale=extent/max(sprite.image.width,sprite.image.height)
        drawImage(sprite.image,dstOffset=IntOffset((point.x-sprite.hotX*scale).roundToInt(),(point.y-sprite.hotY*scale).roundToInt()),
            dstSize=IntSize((sprite.image.width*scale).roundToInt().coerceAtLeast(1),(sprite.image.height*scale).roundToInt().coerceAtLeast(1)),filterQuality=FilterQuality.High)
    }else{
        // Visible fallback until the first Windows asset arrives.
        val x=point.x;val y=point.y;val u=extent
        val arrow=Path().apply{moveTo(x,y);lineTo(x+u*.04f,y+u*.86f);lineTo(x+u*.25f,y+u*.65f);lineTo(x+u*.43f,y+u);lineTo(x+u*.59f,y+u*.92f);lineTo(x+u*.42f,y+u*.58f);lineTo(x+u*.73f,y+u*.58f);close()}
        drawPath(arrow,Color.Black,style=Stroke(width=2.dp.toPx(),join=StrokeJoin.Round));drawPath(arrow,Color.White)
    }
}

@Composable fun CursorSizeControl(remote:Remote){
    val value by remote.cursorSize.collectAsState();val sprite by remote.cursorSprite.collectAsState()
    val glass=LocalRpcLook.current.glassy
    Column(Modifier.fillMaxWidth().padding(16.dp)){
        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween){
            if(glass){GText("Размер курсора");GText("${value.toInt()}",secondary=true)}else{Text("Размер курсора");Text("${value.toInt()}",color=MaterialTheme.colorScheme.onSurfaceVariant)}
        }
        Canvas(Modifier.fillMaxWidth().height(120.dp)){
            val extent=value.dp.toPx()
            val s=sprite
            val point=if(s==null)Offset(center.x-extent*.36f,center.y-extent/2)else{
                val scale=extent/max(s.image.width,s.image.height)
                Offset(center.x-s.image.width*scale/2+s.hotX*scale,center.y-s.image.height*scale/2+s.hotY*scale)
            }
            drawRemoteCursor(s,point,extent)
        }
        if(glass)GSlider((value-16f)/80f,{remote.setCursorSize(16f+it*80f,false)},{remote.setCursorSize(remote.cursorSize.value)})
        else Slider(value,{remote.setCursorSize(it,false)},valueRange=16f..96f,onValueChangeFinished={remote.setCursorSize(remote.cursorSize.value)})
    }
}
