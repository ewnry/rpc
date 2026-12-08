package dev.rpc.controller

import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import kotlin.math.*


private data class DockGeometry(val left:Float,val widths:List<Float>,val centers:List<Float>,val labels:List<Float>,val emphasis:List<Float>){val width get()=widths.sum()}

@Composable fun RpcDock(tab:Int,onSelect:(Int)->Unit){
    val names=listOf("Тачпад","Экран","Клавиатура","Инструменты","Настройки")
    val glyphs=listOf(Icons.Outlined.Mouse,Icons.Outlined.DesktopWindows,Icons.Outlined.Keyboard,Icons.Outlined.Widgets,Icons.Outlined.Settings)
    val density=LocalDensity.current
    val measurer=rememberTextMeasurer();val type=MaterialTheme.typography.labelLarge
    val labels=names.map{with(density){measurer.measure(it,type,maxLines=1).size.width.toDp().value}+8f}
    val choose by rememberUpdatedState(onSelect)
    val currentTab by rememberUpdatedState(tab)
    var dragFocus by remember{mutableStateOf<Float?>(null)}
    var dragCenter by remember{mutableStateOf<Float?>(null)}
    var speed by remember{mutableFloatStateOf(0f)}
    val reduced=LocalRpcLook.current.reduceMotion
    val idleWeights=names.indices.map{i->val w by animateFloatAsState(if(tab==i)1f else 0f,if(reduced)snap()else spring(.9f,600f),label="tab label $i");w.coerceIn(0f,1f)}
    val held by animateFloatAsState(if(dragFocus!=null)1f else 0f,spring(.72f,550f),label="dock grip")
    BoxWithConstraints(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal=12.dp,vertical=12.dp),contentAlignment=Alignment.Center){
        val available=maxWidth.value
        // Labels share the remaining width; icon touch targets never shrink below 48 dp.
        fun geometry(f:Float,grip:Float,weights:List<Float>?=null):DockGeometry{
            val emphasis=weights?:names.indices.map{i->(1f-abs(i-f)).coerceIn(0f,1f).pow(1f-.3f*grip)}
            val wanted=labels.indices.map{labels[it]*emphasis[it]}
            val room=(available-12f-48f*names.size).coerceAtLeast(0f)
            val fit=if(wanted.sum()>room)room/wanted.sum().coerceAtLeast(1f)else 1f
            val visible=labels.map{it*fit};val widths=names.indices.map{48f+visible[it]*emphasis[it]}
            val left=(available-widths.sum())/2f
            var edge=left
            val centers=widths.map{w->(edge+w/2f).also{edge+=w}}
            return DockGeometry(left,widths,centers,visible,emphasis)
        }
        val f=(dragFocus?:tab.toFloat()).coerceIn(0f,4f)
        val g=geometry(f,held,if(dragFocus==null)idleWeights else null)
        val currentGeometry by rememberUpdatedState(g)
        val index=f.toInt().coerceIn(0,4);val next=(index+1).coerceAtMost(4);val fraction=f-index
        val center=g.centers[index]+(g.centers[next]-g.centers[index])*fraction
        val selectedWidth=g.widths[index]+(g.widths[next]-g.widths[index])*fraction
        val stretch=(6f+speed.coerceAtMost(1f)*12f)*held
        val targetWidth=(selectedWidth+stretch).coerceAtMost(g.width+6f)
        val animatedWidth by animateFloatAsState(targetWidth,if(dragFocus!=null||reduced)snap()else spring(.82f,550f),label="tab pill width")
        val animatedCenter by animateFloatAsState(center,if(dragFocus!=null||reduced)snap()else spring(.86f,550f),label="tab pill center")
        val pillWidth=if(dragFocus!=null)targetWidth else animatedWidth.coerceIn(24f,g.width+6f)
        val pillCenter=(dragCenter?:animatedCenter).coerceIn(g.left+pillWidth/2f-3f,g.left+g.width-pillWidth/2f+3f)
        val pointerModifier=Modifier.pointerInput(available,labels){
            awaitEachGesture{
                val down=awaitFirstDown(requireUnconsumed=false)
                val start=currentGeometry
                val downX=with(density){down.position.x.toDp().value}
                if(downX<start.left-6f||downX>start.left+start.width+6f)return@awaitEachGesture
                down.consume()
                val tracker=VelocityTracker();tracker.addPosition(down.uptimeMillis,down.position)
                var cancelled=false;var moved=false
                var fingerX=downX
                val touched=start.centers.indices.minBy{abs(start.centers[it]-downX)}
                val grab=if(touched==currentTab)downX-start.centers[currentTab]else 0f
                fun follow(x:Float){
                    val desired=x-grab
                    var lo=0f;var hi=4f
                    repeat(12){val mid=(lo+hi)/2f;val model=geometry(mid,1f);val a=mid.toInt().coerceIn(0,4);val b=(a+1).coerceAtMost(4);val point=model.centers[a]+(model.centers[b]-model.centers[a])*(mid-a);if(point<desired)lo=mid else hi=mid}
                    dragFocus=(lo+hi)/2f;dragCenter=desired
                }
                try{while(true){val event=awaitPointerEvent();val p=event.changes.firstOrNull{it.id==down.id}?:break
                    if(p.isConsumed){cancelled=true;break}
                    tracker.addPosition(p.uptimeMillis,p.position)
                    if(abs(p.position.x-down.position.x)>viewConfiguration.touchSlop)moved=true
                    if(!moved&&abs(p.position.y-down.position.y)>viewConfiguration.touchSlop*2){cancelled=true;break}
                    fingerX=with(density){p.position.x.toDp().value}
                    speed=abs(tracker.calculateVelocity().x)/1800f
                    if(moved)follow(fingerX)
                    p.consume()
                    if(!p.pressed)break
                }
                if(!cancelled){val candidate=if(moved)(dragFocus?:currentTab.toFloat()).roundToInt().coerceIn(0,4)else touched;choose(candidate)}
                }finally{dragCenter=null;dragFocus=null;speed=0f}
            }
        }
        Box(Modifier.fillMaxWidth().height(64.dp).then(pointerModifier),contentAlignment=Alignment.Center){
            Box(Modifier.width((g.width+12f).dp).height(64.dp).rpcChrome(RoundedCornerShape(36.dp)))
            Box(Modifier.align(Alignment.CenterStart).offset{IntOffset(with(density){(pillCenter-pillWidth/2f).dp.roundToPx()},0)}.width(pillWidth.dp).height((52f+3f*held).dp).background(if(LocalRpcLook.current.glassy)MaterialTheme.colorScheme.onSurface.copy(alpha=.11f)else MaterialTheme.colorScheme.secondaryContainer,RoundedCornerShape(32.dp)))
            Row(Modifier.width(g.width.dp),verticalAlignment=Alignment.CenterVertically){
                names.forEachIndexed{i,name->
                    val weight=g.emphasis[i]
                    Row(Modifier.width(g.widths[i].dp).height(52.dp).semantics(mergeDescendants=true){role=Role.Tab;selected=tab==i;contentDescription=name;onClick{choose(i);true}}.focusable().padding(horizontal=12.dp),verticalAlignment=Alignment.CenterVertically){
                        Icon(glyphs[i],null,Modifier.size(24.dp).graphicsLayer{val scale=1f+.06f*weight*held;scaleX=scale;scaleY=scale},tint=lerp(MaterialTheme.colorScheme.onSurfaceVariant,MaterialTheme.colorScheme.onSecondaryContainer,weight))
                        Box(Modifier.width((g.labels[i]*weight).dp).clipToBounds().graphicsLayer{alpha=weight}){
                            Text(name,Modifier.requiredWidth(g.labels[i].dp).padding(start=8.dp),style=type,maxLines=1,softWrap=false,overflow=TextOverflow.Ellipsis,color=MaterialTheme.colorScheme.onSecondaryContainer)
                        }
                    }
                }
            }
        }
    }
}
