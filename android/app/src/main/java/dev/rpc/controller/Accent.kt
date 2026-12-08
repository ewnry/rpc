package dev.rpc.controller

import android.annotation.SuppressLint
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.android.material.color.utilities.Hct
import com.google.android.material.color.utilities.TonalPalette
import java.util.Locale
import kotlin.math.max

@SuppressLint("RestrictedApi")
internal fun accentPalette(base:ColorScheme,key:String,dark:Boolean):ColorScheme{
    if(key=="system")return base
    val seed=runCatching{android.graphics.Color.parseColor(key)}.getOrNull()?:return base
    val hct=Hct.fromInt(seed)
    val p=TonalPalette.fromHueAndChroma(hct.hue,max(48.0,hct.chroma));val s=TonalPalette.fromHueAndChroma(hct.hue,16.0);val t=TonalPalette.fromHueAndChroma((hct.hue+60.0)%360,24.0)
    val n=TonalPalette.fromHueAndChroma(hct.hue,4.0);val v=TonalPalette.fromHueAndChroma(hct.hue,8.0)
    fun c(palette:TonalPalette,tone:Int)=Color(palette.tone(tone))
    return if(dark)base.copy(primary=c(p,80),onPrimary=c(p,20),primaryContainer=c(p,30),onPrimaryContainer=c(p,90),secondary=c(s,80),onSecondary=c(s,20),secondaryContainer=c(s,30),onSecondaryContainer=c(s,90),tertiary=c(t,80),onTertiary=c(t,20),tertiaryContainer=c(t,30),onTertiaryContainer=c(t,90),background=c(n,6),onBackground=c(n,90),surface=c(n,6),onSurface=c(n,90),surfaceVariant=c(v,30),onSurfaceVariant=c(v,80),outline=c(v,60),outlineVariant=c(v,30),surfaceTint=c(p,80),inversePrimary=c(p,40),inverseSurface=c(n,90),inverseOnSurface=c(n,20),surfaceDim=c(n,6),surfaceBright=c(n,24),surfaceContainerLowest=c(n,4),surfaceContainerLow=c(n,10),surfaceContainer=c(n,12),surfaceContainerHigh=c(n,17),surfaceContainerHighest=c(n,22))
    else base.copy(primary=c(p,40),onPrimary=c(p,100),primaryContainer=c(p,90),onPrimaryContainer=c(p,10),secondary=c(s,40),onSecondary=c(s,100),secondaryContainer=c(s,90),onSecondaryContainer=c(s,10),tertiary=c(t,40),onTertiary=c(t,100),tertiaryContainer=c(t,90),onTertiaryContainer=c(t,10),background=c(n,98),onBackground=c(n,10),surface=c(n,98),onSurface=c(n,10),surfaceVariant=c(v,90),onSurfaceVariant=c(v,30),outline=c(v,50),outlineVariant=c(v,80),surfaceTint=c(p,40),inversePrimary=c(p,80),inverseSurface=c(n,20),inverseOnSurface=c(n,95),surfaceDim=c(n,87),surfaceBright=c(n,98),surfaceContainerLowest=c(n,100),surfaceContainerLow=c(n,96),surfaceContainer=c(n,94),surfaceContainerHigh=c(n,92),surfaceContainerHighest=c(n,90))
}

private val accentPresets=listOf("#007AFF","#34C759","#AF52DE","#FF2D55","#FF9500","#00A6A6","#5E5CE6","#8E8E93")
private class AccentDraft(initial:String,fallback:Color){
    var system by mutableStateOf(initial=="system");var hue by mutableFloatStateOf(0f);var saturation by mutableFloatStateOf(1f);var brightness by mutableFloatStateOf(1f);var hex by mutableStateOf("")
    init{setColor(runCatching{android.graphics.Color.parseColor(initial)}.getOrDefault(fallback.toArgb()))}
    fun setColor(argb:Int){val hsv=FloatArray(3);android.graphics.Color.colorToHSV(argb,hsv);update(hsv[0],hsv[1],hsv[2])}
    fun update(h:Float=hue,s:Float=saturation,v:Float=brightness){hue=h;saturation=s;brightness=v;hex=String.format(Locale.ROOT,"%06X",android.graphics.Color.HSVToColor(floatArrayOf(h,s,v)) and 0xFFFFFF)}
    val color get()=Color(android.graphics.Color.HSVToColor(floatArrayOf(hue,saturation,brightness)))
    val result get()=if(system)"system"else "#$hex"
}

@Composable fun AccentPickerDialog(remote:Remote,onDismiss:()->Unit){
    val current by remote.accent.collectAsState();val fallback=MaterialTheme.colorScheme.primary
    val draft=remember(current){AccentDraft(current,fallback)}
    AlertDialog(onDismissRequest=onDismiss,title={Text("Цвет акцента")},text={Column(Modifier.verticalScroll(rememberScrollState())){AccentEditor(draft,false)}},confirmButton={TextButton(enabled=draft.system||draft.hex.length==6,onClick={remote.setAccent(draft.result);onDismiss()}){Text("Применить")}},dismissButton={TextButton(onClick=onDismiss){Text("Отмена")}})
}

@Composable fun GlassAccentSettings(remote:Remote){
    val current by remote.accent.collectAsState();val fallback=MaterialTheme.colorScheme.primary;val draft=remember(current){AccentDraft(current,fallback)}
    GPage("Акцент"){
        item{GGroup{GRow("Системный цвет",onClick={draft.system=true},trailing={if(draft.system)GSymbol(Icons.Outlined.Check,null)})}}
        item{Spacer(Modifier.height(20.dp));AccentEditor(draft,true,showSystem=false)}
        item{Spacer(Modifier.height(20.dp));GButton(if(draft.result==current)"Цвет применён"else"Применить",{remote.setAccent(draft.result)},Modifier.fillMaxWidth(),enabled=draft.system||draft.hex.length==6)}
    }
}

@Composable private fun AccentEditor(draft:AccentDraft,glassy:Boolean,showSystem:Boolean=true){
    @Composable fun label(value:String){if(glassy)GText(value,Modifier.padding(top=12.dp,bottom=8.dp),size=13,secondary=true)else Text(value,Modifier.padding(top=12.dp,bottom=8.dp),style=MaterialTheme.typography.labelLarge)}
    if(showSystem)FilterChip(draft.system,{draft.system=true},label={Text("Системный")})
    label("Готовые цвета")
    Column(verticalArrangement=Arrangement.spacedBy(10.dp)){accentPresets.chunked(4).forEach{row->Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween){row.forEach{hex->
        val color=Color(android.graphics.Color.parseColor(hex));Box(Modifier.size(48.dp).border(if(!draft.system&&draft.result.equals(hex,true))3.dp else 0.dp,MaterialTheme.colorScheme.onSurface,CircleShape).padding(5.dp).background(color,CircleShape).clickable{draft.system=false;draft.setColor(color.toArgb())},contentAlignment=Alignment.Center){if(!draft.system&&draft.result.equals(hex,true)){if(glassy)GSymbol(Icons.Outlined.Check,null,Modifier.size(19.dp),tint=if(color.luminance()>.4f)Color.Black else Color.White)else Icon(Icons.Outlined.Check,null,Modifier.size(19.dp),tint=if(color.luminance()>.4f)Color.Black else Color.White)}}
    }}}}
    label("Свой цвет")
    val hueColor=Color(android.graphics.Color.HSVToColor(floatArrayOf(draft.hue,1f,1f)))
    Canvas(Modifier.fillMaxWidth().height(150.dp).clip(RoundedCornerShape(14.dp)).pointerInput(draft,draft.hue){awaitEachGesture{val down=awaitFirstDown(false);down.consume();fun set(x:Float,y:Float){draft.system=false;draft.update(s=(x/size.width).coerceIn(0f,1f),v=(1f-y/size.height).coerceIn(0f,1f))};set(down.position.x,down.position.y);while(true){val event=awaitPointerEvent();val p=event.changes.firstOrNull{it.id==down.id}?:break;if(p.isConsumed)break;set(p.position.x,p.position.y);p.consume();if(!p.pressed)break}}}){
        drawRect(Brush.horizontalGradient(listOf(Color.White,hueColor)));drawRect(Brush.verticalGradient(listOf(Color.Transparent,Color.Black)))
        val point=Offset((draft.saturation*size.width).coerceIn(8.dp.toPx(),size.width-8.dp.toPx()),((1-draft.brightness)*size.height).coerceIn(8.dp.toPx(),size.height-8.dp.toPx()))
        drawCircle(Color.Black.copy(alpha=.45f),8.dp.toPx(),point,style=androidx.compose.ui.graphics.drawscope.Stroke(4.dp.toPx()));drawCircle(Color.White,8.dp.toPx(),point,style=androidx.compose.ui.graphics.drawscope.Stroke(2.dp.toPx()))
    }
    Spacer(Modifier.height(12.dp))
    Canvas(Modifier.fillMaxWidth().height(36.dp).clip(RoundedCornerShape(12.dp)).pointerInput(draft){awaitEachGesture{val down=awaitFirstDown(false);down.consume();fun set(x:Float){draft.system=false;draft.update(h=(x/size.width*359.9f).coerceIn(0f,359.9f))};set(down.position.x);while(true){val event=awaitPointerEvent();val p=event.changes.firstOrNull{it.id==down.id}?:break;if(p.isConsumed)break;set(p.position.x);p.consume();if(!p.pressed)break}}}){
        drawRect(Brush.horizontalGradient(listOf(Color.Red,Color.Yellow,Color.Green,Color.Cyan,Color.Blue,Color.Magenta,Color.Red)))
        val x=(draft.hue/360*size.width).coerceIn(4.dp.toPx(),size.width-4.dp.toPx());drawRoundRect(Color.White,topLeft=Offset(x-3.dp.toPx(),2.dp.toPx()),size=androidx.compose.ui.geometry.Size(6.dp.toPx(),size.height-4.dp.toPx()),cornerRadius=androidx.compose.ui.geometry.CornerRadius(4.dp.toPx()))
    }
    Spacer(Modifier.height(12.dp))
    Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)){
        Box(Modifier.size(40.dp).background(draft.color,CircleShape))
        if(glassy)Row(Modifier.weight(1f).background(MaterialTheme.colorScheme.surfaceContainer,RoundedCornerShape(12.dp)).padding(12.dp)){GText("#",secondary=true);BasicTextField(draft.hex,{raw->val hex=raw.removePrefix("#").filter{it.isDigit()||it.lowercaseChar() in 'a'..'f'}.take(6).uppercase(Locale.ROOT);draft.hex=hex;draft.system=false;if(hex.length==6)draft.setColor(android.graphics.Color.parseColor("#$hex"))},textStyle=TextStyle(fontFamily=GlassFont,fontSize=17.sp,color=MaterialTheme.colorScheme.onSurface),singleLine=true)}
        else OutlinedTextField(draft.hex,{raw->val hex=raw.removePrefix("#").filter{it.isDigit()||it.lowercaseChar() in 'a'..'f'}.take(6).uppercase(Locale.ROOT);draft.hex=hex;draft.system=false;if(hex.length==6)draft.setColor(android.graphics.Color.parseColor("#$hex"))},Modifier.weight(1f),prefix={Text("#")},label={Text("HEX")},singleLine=true)
    }
}
