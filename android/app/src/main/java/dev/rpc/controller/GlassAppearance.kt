package dev.rpc.controller

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Constraints
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

@Composable fun GlassAppearance(remote:Remote,page:String,onPage:(String)->Unit){
    val design by remote.design.collectAsState();val theme by remote.theme.collectAsState();val preset by remote.liquidStyle.collectAsState()
    val blur by remote.liquidBlur.collectAsState();val tint by remote.liquidTint.collectAsState();val refraction by remote.liquidRefraction.collectAsState()
    val transparency by remote.reduceTransparency.collectAsState();val motion by remote.reduceMotion.collectAsState()
    when(page){
        "Дизайн"->GPage("Дизайн приложения"){
            item{Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(14.dp)){
                DesignPreview(remote,"Material",false,design=="material",Modifier.weight(1f)){remote.setDesign("material")}
                DesignPreview(remote,"Glassy",true,design=="glassy",Modifier.weight(1f)){remote.setDesign("glassy")}
            }}
            item{GText("Оформление меняет навигацию и контролы. Сохранённые компьютеры и настройки управления остаются доступны.",Modifier.padding(horizontal=12.dp,vertical=20.dp),size=13,secondary=true,maxLines=4)}
        }
        "Цветовая тема"->GPage("Цветовая тема"){
            item{Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(14.dp)){
                DesignPreview(remote,"Светлая",true,theme=="light",Modifier.weight(1f),previewDark=false){remote.setTheme("light")}
                DesignPreview(remote,"Тёмная",true,theme=="dark",Modifier.weight(1f),previewDark=true){remote.setTheme("dark")}
            }}
            item{Spacer(Modifier.height(28.dp));GGroup(footer="Системная тема следует настройкам Android."){GRow("Как в системе",icon=Icons.Outlined.Settings,onClick={remote.setTheme("system")},trailing={if(theme=="system")GSymbol(Icons.Outlined.Check,null,tint=MaterialTheme.colorScheme.primary)})}}
        }
        "Материал"->GPage("Материал"){
            items(3){i->
                val values=listOf(Triple("clear","Прозрачный Liquid","Минимум размытия"),Triple("blur","Blur Liquid","Мягкое преломление"),Triple("frosted","Frosted Glass","Плотная матовая поверхность"))
                val(id,label,subtitle)=values[i]
                MaterialPreview(remote,id,label,subtitle,preset==id){remote.setLiquidPreset(id)}
            }
            item{GGroup("ТОЧНАЯ НАСТРОЙКА",footer="Параметры применяются к панелям, кнопкам, тачпаду и меню Glassy."){Column(Modifier.padding(horizontal=16.dp,vertical=14.dp)){
                Row{GText("Размытие",Modifier.weight(1f));GText(blur.toInt().toString(),size=15,secondary=true)}
                GSlider(blur/40f,{remote.setLiquidBlur(it*40f,false)},{remote.setLiquidBlur(remote.liquidBlur.value)})
                Row{GText("Плотность",Modifier.weight(1f));GText("${(tint*100).toInt()} %",size=15,secondary=true)}
                GSlider((tint-.08f)/.72f,{remote.setLiquidTint(.08f+it*.72f,false)},{remote.setLiquidTint(remote.liquidTint.value)})
                Row{GText("Преломление",Modifier.weight(1f));GText(refraction.toInt().toString(),size=15,secondary=true)}
                GSlider(refraction/30f,{remote.setLiquidRefraction(it*30f,false)},{remote.setLiquidRefraction(remote.liquidRefraction.value)})
            }}}
        }
        else->GPage("Оформление"){
            item{GGroup{
                GRow("Дизайн приложения",icon=Icons.Outlined.Apps,value=if(design=="glassy")"Glassy"else"Material",onClick={onPage("Дизайн")});GSeparator(50.dp)
                GRow("Цветовая тема",icon=Icons.Outlined.Palette,value=when(theme){"light"->"Светлая";"dark"->"Тёмная";else->"Системная"},onClick={onPage("Цветовая тема")})
            }}
            item{GGroup("ПЕРСОНАЛИЗАЦИЯ"){
                GRow("Акцентный цвет",icon=Icons.Outlined.Palette,onClick={onPage("Акцент")});GSeparator(50.dp)
                GRow("Обои",icon=Icons.Outlined.Wallpaper,onClick={onPage("Обои")});GSeparator(50.dp)
                GRow("Материал",icon=Icons.Outlined.Palette,value=when(preset){"clear"->"Прозрачный";"frosted"->"Frosted";else->"Blur Liquid"},onClick={onPage("Материал")})
            }}
            item{GGroup("ДОСТУПНОСТЬ"){
                GRow("Меньше прозрачности",trailing={GSwitch(transparency,remote::setReduceTransparency)});GSeparator()
                GRow("Меньше движения",subtitle="Убирает перемещения панелей и пружины",trailing={GSwitch(motion,remote::setReduceMotion)})
            }}
        }
    }
}

@Composable private fun DesignPreview(remote:Remote,title:String,glass:Boolean,selected:Boolean,modifier:Modifier=Modifier,previewDark:Boolean=LocalRpcLook.current.dark,onClick:()->Unit){
    Column(modifier,horizontalAlignment=Alignment.CenterHorizontally){
        Box(Modifier.fillMaxWidth().aspectRatio(.59f).border(if(selected)2.dp else 1.dp,if(selected)MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface.copy(alpha=.14f),RoundedCornerShape(26.dp)).padding(5.dp).clip(RoundedCornerShape(21.dp))){
            Layout(content={RealAppearancePreview(remote,glass,previewDark)},modifier=Modifier.fillMaxSize()){measurables,constraints->
                val actualWidth=360.dp.roundToPx();val scale=constraints.maxWidth.toFloat()/actualWidth
                val actualHeight=(constraints.maxHeight/scale).toInt()
                val screen=measurables.single().measure(Constraints.fixed(actualWidth,actualHeight))
                layout(constraints.maxWidth,constraints.maxHeight){screen.placeWithLayer(0,0){scaleX=scale;scaleY=scale;transformOrigin=TransformOrigin(0f,0f)}}
            }
            Box(Modifier.matchParentSize().clickable(onClick=onClick))
        }
        GText(title,Modifier.padding(top=12.dp,bottom=10.dp),size=15,weight=FontWeight.Medium)
        Box(Modifier.size(24.dp).border(if(selected)0.dp else 1.5.dp,MaterialTheme.colorScheme.onSurfaceVariant,CircleShape).background(if(selected)MaterialTheme.colorScheme.primary else Color.Transparent,CircleShape).clickable(onClick=onClick),contentAlignment=Alignment.Center){if(selected)GSymbol(Icons.Outlined.Check,null,Modifier.size(15.dp),tint=MaterialTheme.colorScheme.onPrimary)}
    }
}

@Composable private fun RealAppearancePreview(remote:Remote,glass:Boolean,dark:Boolean){
    val context=LocalContext.current;val accent by remote.accent.collectAsState();val source=rememberLayerBackdrop()
    val dynamic=if(dark)dynamicDarkColorScheme(context)else dynamicLightColorScheme(context)
    val base=accentPalette(dynamic,accent,dark)
    val colors=if(!glass)base else base.copy(background=if(dark)Color.Black else Color(0xFFF2F2F7),surface=if(dark)Color(0xFF111114)else Color.White,surfaceContainer=if(dark)Color(0xFF1C1C1E)else Color.White,onSurface=if(dark)Color(0xFFF5F5F7)else Color(0xFF151518),onSurfaceVariant=if(dark)Color(0xFFA6A6AE)else Color(0xFF66666F))
    val look=LocalRpcLook.current.copy(glassy=glass,dark=dark,reduceMotion=true)
    MaterialTheme(colorScheme=colors){CompositionLocalProvider(LocalRpcLook provides look,LocalBackdrop provides source){
        Box(Modifier.fillMaxSize().background(colors.background)){
            if(glass){
                GlassWallpaper(remote,Modifier.rpcBackdropSource())
                Column(Modifier.fillMaxSize().padding(top=54.dp)){GlassSettings(remote,"",{})}
                Row(Modifier.fillMaxWidth().padding(horizontal=20.dp,vertical=5.dp),verticalAlignment=Alignment.CenterVertically){GIconButton(Icons.Outlined.Computer,"",{});Spacer(Modifier.weight(1f));GIconButton(Icons.Outlined.MoreHoriz,"",{})}
                Box(Modifier.align(Alignment.BottomCenter)){GlassTabBar(4){}}
            }else{
                Column(Modifier.fillMaxSize().padding(horizontal=16.dp,vertical=12.dp),verticalArrangement=Arrangement.spacedBy(16.dp)){
                    Surface(shape=RoundedCornerShape(28.dp),color=colors.surfaceContainerHigh){Row(Modifier.fillMaxWidth().padding(horizontal=20.dp,vertical=12.dp),verticalAlignment=Alignment.CenterVertically){Column(Modifier.weight(1f)){Text("Настройки",style=MaterialTheme.typography.titleLarge);Text("192.168.0.103",style=MaterialTheme.typography.labelMedium)};Icon(Icons.Outlined.Computer,null);Spacer(Modifier.width(16.dp));Icon(Icons.Outlined.MoreHoriz,null)}}
                    Box(Modifier.weight(1f)){SettingsPanel(remote)}
                    RpcDock(4){}
                }
            }
        }
    }}
}

@Composable private fun MaterialPreview(remote:Remote,id:String,title:String,subtitle:String,selected:Boolean,onSelect:()->Unit){
    val look=LocalRpcLook.current
    val sample=when(id){"clear"->look.copy(blur=3f,tint=.14f,refraction=22f);"frosted"->look.copy(blur=30f,tint=.58f,refraction=4f);else->look.copy(blur=20f,tint=.32f,refraction=16f)}
    val source=rememberLayerBackdrop()
    Column(Modifier.fillMaxWidth().padding(bottom=18.dp)){
        Box(Modifier.fillMaxWidth().height(114.dp).border(if(selected)2.dp else 1.dp,if(selected)MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface.copy(alpha=.1f),RoundedCornerShape(23.dp)).padding(4.dp).clip(RoundedCornerShape(19.dp))){
            CompositionLocalProvider(LocalRpcLook provides sample,LocalBackdrop provides source){
                GlassWallpaper(remote,Modifier.rpcBackdropSource())
                Row(Modifier.align(Alignment.Center).padding(horizontal=16.dp).fillMaxWidth().rpcChrome(RoundedCornerShape(24.dp)).padding(horizontal=16.dp,vertical=10.dp),verticalAlignment=Alignment.CenterVertically){
                    GSymbol(Icons.Outlined.VolumeUp,null,tint=MaterialTheme.colorScheme.primary);Spacer(Modifier.width(12.dp));GText("Звук",Modifier.weight(1f),weight=FontWeight.Medium);GSwitch(true,{},enabled=false)
                }
            }
            Box(Modifier.matchParentSize().clickable(onClick=onSelect))
        }
        Row(Modifier.fillMaxWidth().clickable(onClick=onSelect).padding(start=5.dp,top=10.dp),verticalAlignment=Alignment.CenterVertically){Column(Modifier.weight(1f)){GText(title,size=17,weight=FontWeight.Medium);GText(subtitle,size=13,secondary=true)};if(selected)GSymbol(Icons.Outlined.Check,null,tint=MaterialTheme.colorScheme.primary)}
    }
}
