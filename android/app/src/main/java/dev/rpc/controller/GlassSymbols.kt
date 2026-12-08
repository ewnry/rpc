package dev.rpc.controller

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.BasicText
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.*
import androidx.compose.ui.text.font.*
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.*

// Cupertino Icons 2.0.0 (MIT), separate from Material's icon family.
private val cupertino=FontFamily(Font(R.font.cupertino))
private val symbols=mapOf(
    "SportsEsports" to 0xf43a,
    "Image" to 0xf767,
    "Bookmark" to 0xf3ea,
    "BookmarkBorder" to 0xf3e9,
    "DeleteOutline" to 0xf4c4,
    "ScreenRotation" to 0xf7c7,
    "BackHand" to 0xf6b1,
    "FlashlightOff" to 0xf6df,
    "FlashlightOn" to 0xf6dd,
    "QrCodeScanner" to 0xf78d,
    "ContentPaste" to 0xf632,
    "Add" to 0xf489,
    "Remove" to 0xf70f,
    "VolumeOff" to 0xf7ee,
    "Stop" to 0xf82b,
    "Pause" to 0xf478,
    "PlayArrow" to 0xf488,
    "SkipNext" to 0xf67f,
    "SkipPrevious" to 0xf578,
    "RestartAlt" to 0xf49a,
    "NightsStay" to 0xf716,
    "Bedtime" to 0xf71c,
    "Monitor" to 0xf625,
    "Lock" to 0xf4c8,
    "PowerSettingsNew" to 0xf785,
    "MusicNote" to 0xf46b,
    "Apps" to 0xf804,
    "Cancel" to 0xf36e,
    "Check" to 0xf3fd,
    "ChevronLeft" to 0xf3d2,
    "ChevronRight" to 0xf3d3,
    "Close" to 0xf404,
    "Computer" to 0xf625,
    "DesktopWindows" to 0xf625,
    "CreateNewFolder" to 0xf678,
    "Description" to 0xf62d,
    "Download" to 0xf4fb,
    "Edit" to 0xf37e,
    "ExpandLess" to 0xf5e5,
    "ExpandMore" to 0xf5d5,
    "Folder" to 0xf434,
    "FormatColorReset" to 0xf405,
    "Fullscreen" to 0xf386,
    "Home" to 0xf447,
    "Keyboard" to 0xf6d1,
    "Link" to 0xf6e5,
    "LinkOff" to 0xf405,
    "MoreHoriz" to 0xf46a,
    "Mouse" to 0xf61e,
    "OpenInNew" to 0xf539,
    "Palette" to 0xf8c8,
    "PhotoLibrary" to 0xf76a,
    "Refresh" to 0xf49a,
    "ScreenShare" to 0xf7b0,
    "Search" to 0xf4a5,
    "Settings" to 0xf43c,
    "Sort" to 0xf906,
    "SwapVert" to 0xf51f,
    "TouchApp" to 0xf6ab,
    "UploadFile" to 0xf528,
    "Videocam" to 0xf4cc,
    "VolumeUp" to 0xf7eb,
    "Wallpaper" to 0xf767,
)
private val filledSymbols=mapOf(
    "Apps" to 0xf805,
    "Description" to 0xf631,
    "Folder" to 0xf435,
    "FormatColorReset" to 0xf36e,
    "Home" to 0xf6ca,
    "LinkOff" to 0xf36e,
    "OpenInNew" to 0xf53a,
    "Palette" to 0xf8c9,
    "Settings" to 0xf43d,
    "TouchApp" to 0xf6ac,
    "UploadFile" to 0xf529,
    "Videocam" to 0xf4cd,
    "VolumeUp" to 0xf7ec,
    "Wallpaper" to 0xf768,
)
@Composable fun GSymbol(imageVector:ImageVector,contentDescription:String?,modifier:Modifier=Modifier,tint:Color=MaterialTheme.colorScheme.onSurface,filled:Boolean=false){
    val name=imageVector.name.substringAfterLast('.')
    val code=if(filled)filledSymbols[name]?:symbols[name] else symbols[name]
    val text=remember(code){String(Character.toChars(code?:0xf4a5))}
    val context=androidx.compose.ui.platform.LocalContext.current
    val typeface=remember(context){androidx.core.content.res.ResourcesCompat.getFont(context,R.font.cupertino)}
    androidx.compose.foundation.Canvas(modifier.size(24.dp).clearAndSetSemantics{if(contentDescription!=null){this.contentDescription=contentDescription;role=Role.Image}}.then(Modifier.drawWithCache{
        val paint=android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply{this.typeface=typeface;textSize=minOf(size.width,size.height);color=tint.toArgb()}
        val path=android.graphics.Path();paint.getTextPath(text,0,text.length,0f,0f,path)
        val bounds=android.graphics.RectF();path.computeBounds(bounds,true)
        val x=(size.width-bounds.width())/2f-bounds.left;val y=(size.height-bounds.height())/2f-bounds.top
        onDrawBehind{drawIntoCanvas{canvas->canvas.nativeCanvas.save();canvas.nativeCanvas.translate(x,y);canvas.nativeCanvas.drawPath(path,paint);canvas.nativeCanvas.restore()}}
    })){}
}
