package dev.rpc.controller

import android.content.Context
import android.text.InputType
import android.view.*
import android.view.inputmethod.*
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.*

@Composable fun StreamImmersive(enabled:Boolean){
 val activity=LocalContext.current as android.app.Activity
 DisposableEffect(enabled){val controller=WindowCompat.getInsetsController(activity.window,activity.window.decorView)
  if(enabled){controller.systemBarsBehavior=WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE;controller.hide(WindowInsetsCompat.Type.systemBars())}
  else controller.show(WindowInsetsCompat.Type.systemBars())
  onDispose{controller.show(WindowInsetsCompat.Type.systemBars())}
 }
}

private class RemoteEditor(context:Context,val remote:Remote,val shortcut:()->Boolean):View(context){
 private var composing=""
 init{isFocusable=true;isFocusableInTouchMode=true}
 override fun onCheckIsTextEditor()=true
 override fun onCreateInputConnection(info:EditorInfo):InputConnection{
  info.inputType=InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
  info.imeOptions=EditorInfo.IME_FLAG_NO_EXTRACT_UI or EditorInfo.IME_FLAG_NO_FULLSCREEN or EditorInfo.IME_ACTION_NONE
  return object:BaseInputConnection(this,true){
   override fun setComposingText(text:CharSequence?,newCursorPosition:Int):Boolean{composing=text?.toString().orEmpty();return true}
   override fun commitText(text:CharSequence?,newCursorPosition:Int):Boolean{composing="";text?.toString()?.takeIf{it.isNotEmpty()}?.let{if(shortcut()&&it.length==1&&it[0].code<128)remote.tapKey(it.uppercase()[0].code)else remote.send("text","text" to it.take(1024))};return true}
   override fun finishComposingText():Boolean{if(composing.isNotEmpty()){remote.send("text","text" to composing.take(1024));composing=""};return true}
   override fun deleteSurroundingText(beforeLength:Int,afterLength:Int):Boolean{if(composing.isNotEmpty())composing=composing.dropLast(beforeLength.coerceAtMost(composing.length))else repeat(beforeLength.coerceIn(0,100)){remote.tapKey(8)};repeat(afterLength.coerceIn(0,100)){remote.tapKey(46)};return true}
   override fun performEditorAction(actionCode:Int):Boolean{remote.tapKey(13);return true}
   override fun sendKeyEvent(event:KeyEvent):Boolean{
    val vk=when(event.keyCode){KeyEvent.KEYCODE_DEL->8;KeyEvent.KEYCODE_ENTER->13;KeyEvent.KEYCODE_TAB->9;KeyEvent.KEYCODE_ESCAPE->27;KeyEvent.KEYCODE_DPAD_LEFT->37;KeyEvent.KEYCODE_DPAD_UP->38;KeyEvent.KEYCODE_DPAD_RIGHT->39;KeyEvent.KEYCODE_DPAD_DOWN->40;in KeyEvent.KEYCODE_A..KeyEvent.KEYCODE_Z->65+event.keyCode-KeyEvent.KEYCODE_A;else->0}
    if(vk!=0){remote.send("key","vk" to vk,"down" to (event.action==KeyEvent.ACTION_DOWN));return true};return false
   }
  }
 }
}

@Composable fun StreamKeyboard(remote:Remote,onClose:()->Unit,onFull:()->Unit){
 val context=LocalContext.current;val held=remember{mutableStateListOf<Int>()};var editor by remember{mutableStateOf<RemoteEditor?>(null)}
 BackHandler{onClose()}
 DisposableEffect(Unit){onDispose{held.forEach{remote.send("key","vk" to it,"down" to false)};editor?.let{(context.getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager).hideSoftInputFromWindow(it.windowToken,0)}}}
 Column(Modifier.fillMaxWidth().imePadding().then(if(LocalRpcLook.current.glassy)Modifier.rpcChrome(RoundedCornerShape(22.dp))else Modifier)){
  AndroidView(factory={RemoteEditor(it,remote){held.any{key->key in listOf(162,164)}}.also{view->editor=view;view.requestFocus();view.postDelayed({(it.getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager).showSoftInput(view,InputMethodManager.SHOW_IMPLICIT)},100)}},modifier=Modifier.size(1.dp))
  Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(2.dp)){
   listOf("Esc" to 27,"Tab" to 9,"Win" to 91,"Ctrl" to 162,"Alt" to 164,"Shift" to 160,"←" to 37,"↑" to 38,"↓" to 40,"→" to 39,"Enter" to 13).forEach{(name,vk)->
    val modifier=vk in listOf(162,164,160)
    TextButton(onClick={if(modifier){if(vk in held){held.remove(vk);remote.send("key","vk" to vk,"down" to false)}else{held.add(vk);remote.send("key","vk" to vk,"down" to true)}}else remote.tapKey(vk)},colors=ButtonDefaults.textButtonColors(containerColor=if(vk in held)MaterialTheme.colorScheme.primaryContainer else androidx.compose.ui.graphics.Color.Transparent)){Text(name)}
   }
   TextButton(onClick=onFull){Text("Полная")};TextButton(onClick=onClose){Text("Скрыть")}
  }
 }
}
