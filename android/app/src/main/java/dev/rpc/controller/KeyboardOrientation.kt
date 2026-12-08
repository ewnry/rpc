package dev.rpc.controller

import android.app.Activity
import android.content.pm.ActivityInfo
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.platform.LocalContext

/** One owner for the orientation override; keep-awake changes cannot reset it. */
@Composable fun KeyboardOrientation(active:Boolean){
    val activity=LocalContext.current as Activity
    var previous by rememberSaveable{mutableIntStateOf(ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED)}
    var ownsOverride by rememberSaveable{mutableStateOf(false)}
    LaunchedEffect(active,activity){
        if(active){
            if(!ownsOverride){previous=if(activity.requestedOrientation==ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE)ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED else activity.requestedOrientation;ownsOverride=true}
            activity.requestedOrientation=ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        }else if(ownsOverride||activity.requestedOrientation==ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE){
            activity.requestedOrientation=if(ownsOverride&&previous!=ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE)previous else ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED;ownsOverride=false
        }
    }
    DisposableEffect(activity){onDispose{
        if(ownsOverride&&!activity.isChangingConfigurations)activity.requestedOrientation=if(previous==ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE)ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED else previous
    }}
}
