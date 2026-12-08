package dev.rpc.controller

internal data class ProfileBinding(val code:Int,val mouse:Boolean=false)
internal class ProfileInput(private val emit:(ProfileBinding,Boolean)->Unit){
 private val owners=mutableMapOf<String,Set<ProfileBinding>>()
 fun set(owner:String,bindings:Set<ProfileBinding>){
  val before=owners.values.flatten().toSet()
  if(bindings.isEmpty())owners.remove(owner)else owners[owner]=bindings
  val after=owners.values.flatten().toSet()
  (before-after).forEach{emit(it,false)};(after-before).forEach{emit(it,true)}
 }
 fun release(){val keys=owners.values.flatten().toSet();owners.clear();keys.forEach{emit(it,false)}}
}
internal fun profileKeys(value:String):Set<ProfileBinding>{
 val special=mapOf("CTRL" to 17,"SHIFT" to 16,"ALT" to 18,"WIN" to 91,"SPACE" to 32,"ENTER" to 13,"ESC" to 27,"TAB" to 9,"BACKSPACE" to 8,"UP" to 38,"DOWN" to 40,"LEFT" to 37,"RIGHT" to 39,"DELETE" to 46,"INSERT" to 45,"HOME" to 36,"END" to 35,"PGUP" to 33,"PGDN" to 34,"LMB" to -1,"RMB" to -2,"MMB" to -3)
 val names=value.uppercase().split('+').map{it.trim()}.filter{it.isNotEmpty()};require(names.size<=6){"Не больше шести клавиш в сочетании"}
 return names.map{key->val code=special[key]?:if(key.length==1&&key[0] in 'A'..'Z'||key.length==1&&key[0] in '0'..'9')key[0].code else if(key.startsWith("F")&&key.drop(1).toIntOrNull() in 1..24)111+key.drop(1).toInt()else error("Неизвестная клавиша: $key");if(code<0)ProfileBinding(-code-1,true)else ProfileBinding(code)}.toSet()
}
internal fun stickKeys(action:String,x:Float,y:Float):Set<ProfileBinding>{
 if(action=="mouse")return emptySet();val keys=if(action=="arrows")listOf(38,37,40,39)else listOf(87,65,83,68)
 return buildSet{if(y<-.25f)add(ProfileBinding(keys[0]));if(x<-.25f)add(ProfileBinding(keys[1]));if(y>.25f)add(ProfileBinding(keys[2]));if(x>.25f)add(ProfileBinding(keys[3]))}
}
