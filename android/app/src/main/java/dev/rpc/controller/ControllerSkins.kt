package dev.rpc.controller
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.min

@Composable internal fun GlassyControllerFace(c:GameControl,pressed:Boolean,position:Offset,sensorError:Boolean,disabled:Boolean,value:Float,onChange:(Float)->Unit,onFinish:()->Unit,onToggle:(Boolean)->Unit){
 val white=Color.White
 BoxWithConstraints(Modifier.fillMaxSize().graphicsLayer{alpha=c.opacity},contentAlignment=Alignment.Center){when(c.type){
  "stick"->Canvas(Modifier.size(minOf(maxWidth,maxHeight,116.dp))){val r=min(size.width,size.height)*.46f;drawCircle(white.copy(alpha=.035f),r);drawCircle(white.copy(alpha=.48f),r,style=Stroke(1.2.dp.toPx()));drawCircle(white.copy(alpha=if(pressed).9f else .6f),r*.23f,center+position*r*.6f)}
  "button"->Box(Modifier.size(minOf(maxWidth,maxHeight,56.dp)).background(if(pressed)white.copy(alpha=.25f)else Color.Black.copy(alpha=.13f),CircleShape).border(1.dp,white.copy(alpha=if(pressed).95f else .5f),CircleShape),contentAlignment=Alignment.Center){ControllerKey(c,white)}
  "toggle"->Column(horizontalAlignment=Alignment.CenterHorizontally){GSwitch(pressed,onToggle,enabled=!disabled);GText(c.label,size=11,color=white,maxLines=1)}
  "slider"->Column(Modifier.fillMaxWidth().padding(horizontal=6.dp),horizontalAlignment=Alignment.CenterHorizontally){GText(c.label,size=11,color=white);FeatureSlider(value,onChange,enabled=!disabled,valueRange=0f..100f,onValueChangeFinished=onFinish)}
  "tilt"->Column(horizontalAlignment=Alignment.CenterHorizontally){GSymbol(Icons.Outlined.ScreenRotation,null,Modifier.size(22.dp),tint=white.copy(alpha=.7f));if(sensorError)GText("Нет датчика",size=11,color=white)else Box(Modifier.width(64.dp).height(2.dp).background(white.copy(alpha=.15f))){Box(Modifier.fillMaxWidth(((position.x+1)/2).coerceIn(0f,1f)).fillMaxHeight().background(white.copy(alpha=.65f)))}}
  else->Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha=.025f),RoundedCornerShape(16.dp)).border(.5.dp,white.copy(alpha=.12f),RoundedCornerShape(16.dp)),contentAlignment=Alignment.Center){GSymbol(Icons.Outlined.TouchApp,null,Modifier.size(20.dp),tint=white.copy(alpha=.2f))}
 }}
}
@Composable internal fun MaterialControllerFace(c:GameControl,pressed:Boolean,position:Offset,sensorError:Boolean,disabled:Boolean,value:Float,onChange:(Float)->Unit,onFinish:()->Unit,onToggle:(Boolean)->Unit){
 val colors=MaterialTheme.colorScheme
 BoxWithConstraints(Modifier.fillMaxSize().graphicsLayer{alpha=c.opacity},contentAlignment=Alignment.Center){when(c.type){
  "stick"->Canvas(Modifier.size(minOf(maxWidth,maxHeight,116.dp))){val r=min(size.width,size.height)*.46f;drawCircle(colors.surfaceContainerHighest.copy(alpha=.72f),r);drawCircle(colors.outlineVariant,r,style=Stroke(1.dp.toPx()));drawCircle(if(pressed)colors.primary else colors.secondary,r*.27f,center+position*r*.6f)}
  "button"->Surface(Modifier.size(minOf(maxWidth,maxHeight,56.dp)),shape=CircleShape,color=if(pressed)colors.primaryContainer else colors.surfaceContainerHigh,contentColor=if(pressed)colors.onPrimaryContainer else colors.onSurface,tonalElevation=2.dp){Box(contentAlignment=Alignment.Center){ControllerKey(c,LocalContentColor.current)}}
  "toggle"->Column(horizontalAlignment=Alignment.CenterHorizontally){Switch(pressed,onToggle,enabled=!disabled);Text(c.label,style=MaterialTheme.typography.labelSmall,maxLines=1)}
  "slider"->Column(Modifier.fillMaxWidth().padding(horizontal=6.dp),horizontalAlignment=Alignment.CenterHorizontally){Text(c.label,style=MaterialTheme.typography.labelSmall);Slider(value,onChange,enabled=!disabled,valueRange=0f..100f,onValueChangeFinished=onFinish)}
  "tilt"->Column(horizontalAlignment=Alignment.CenterHorizontally){Icon(Icons.Outlined.ScreenRotation,null,Modifier.size(22.dp));if(sensorError)Text("Нет датчика",style=MaterialTheme.typography.labelSmall)else LinearProgressIndicator(progress={((position.x+1)/2).coerceIn(0f,1f)},modifier=Modifier.width(64.dp).padding(top=4.dp))}
  else->Surface(Modifier.fillMaxSize(),shape=RoundedCornerShape(16.dp),color=colors.surfaceContainerLow.copy(alpha=.18f),border=BorderStroke(1.dp,colors.outlineVariant.copy(alpha=.3f))){Box(contentAlignment=Alignment.Center){Icon(Icons.Outlined.TouchApp,null,Modifier.size(20.dp),tint=colors.onSurface.copy(alpha=.3f))}}
 }}
}
@Composable private fun ControllerKey(c:GameControl,color:Color){
 if(c.action=="LMB"||c.action=="RMB"){Canvas(Modifier.size(22.dp)){val r=size.minDimension*.32f;drawCircle(color,r,style=Stroke(1.4.dp.toPx()));val center=center;val d=size.minDimension*.48f;drawLine(color,center-Offset(d,0f),center+Offset(d,0f),1.2.dp.toPx());drawLine(color,center-Offset(0f,d),center+Offset(0f,d),1.2.dp.toPx())}}
 else Text(when(c.action){"SPACE"->"↑";"SHIFT"->"⇧";"CTRL"->"⌃";"ENTER"->"↵";"ESC"->"esc";"TAB"->"⇥";else->c.label.take(5)},fontSize=16.sp,fontWeight=FontWeight.Medium,color=color,maxLines=1)
}
