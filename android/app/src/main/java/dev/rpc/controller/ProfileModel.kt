package dev.rpc.controller

import androidx.compose.runtime.*
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

internal data class GameControl(val id:String=UUID.randomUUID().toString(),val type:String="button",val label:String="Кнопка",val x:Float=.4f,val y:Float=.3f,val w:Float=.14f,val h:Float=.25f,val action:String="SPACE",val opacity:Float=.65f){
 fun json()=JSONObject().put("id",id).put("type",type).put("label",label).put("x",x).put("y",y).put("w",w).put("h",h).put("action",action).put("opacity",opacity)
 companion object{fun read(v:JSONObject):GameControl{fun f(key:String,default:Float)=v.optDouble(key,default.toDouble()).toFloat().takeIf{it.isFinite()}?:default
 val type=v.optString("type");require(type in listOf("button","stick","slider","toggle","touchpad","tilt")){"Неизвестный элемент управления"};val action=v.optString("action","SPACE").take(80);when(type){"button","toggle"->require(profileKeys(action).isNotEmpty()){ "Укажите клавишу" };"stick"->require(action in listOf("wasd","arrows","mouse"));"tilt"->require(action in listOf("ad","arrows","mouse"));"slider"->require(action in listOf("volume","wheel")||action.startsWith("key:")&&profileKeys(action.removePrefix("key:")).isNotEmpty())};val w=f("w",.14f).coerceIn(.06f,.9f);val h=f("h",.25f).coerceIn(.1f,.95f);return GameControl(id=v.optString("id").takeIf{it.length in 1..80}?:UUID.randomUUID().toString(),type=type,label=v.optString("label","Кнопка").take(64),x=f("x",.4f).coerceIn(0f,1f-w),y=f("y",.3f).coerceIn(0f,1f-h),w=w,h=h,action=v.optString("action","SPACE").take(80),opacity=f("opacity",.65f).coerceIn(.1f,1f))}}
}
internal data class GameProfile(val id:String=UUID.randomUUID().toString(),val name:String="Новый профиль",val stream:Boolean=true,val controls:List<GameControl> = emptyList()){
 fun json()=JSONObject().put("version",1).put("id",id).put("name",name).put("stream",stream).put("controls",JSONArray(controls.map{it.json()}))
 companion object{fun read(v:JSONObject):GameProfile{require(v.optInt("version",1)==1){"Эта версия профиля пока не поддерживается"};val a=v.getJSONArray("controls");require(a.length()<=40){"В профиле может быть не больше 40 элементов"};val controls=(0 until a.length()).map{GameControl.read(a.getJSONObject(it))};require(controls.map{it.id}.distinct().size==controls.size){"Повторяющиеся элементы управления"};return GameProfile(v.optString("id").takeIf{it.length in 1..80}?:UUID.randomUUID().toString(),v.optString("name","Профиль").take(64),v.optBoolean("stream",true),controls)}}
}
internal data class ProfileSession(val profile:GameProfile,val editing:Boolean)
internal class ProfileHub{var session by mutableStateOf<ProfileSession?>(null);var revision by mutableIntStateOf(0)}
internal val LocalProfileHub=staticCompositionLocalOf<ProfileHub?>{null}
internal fun savedProfiles(remote:Remote):List<GameProfile> = runCatching{val list=JSONArray(remote.readVault("profiles-v1.json")?:"[]");(0 until list.length()).map{GameProfile.read(list.getJSONObject(it)).let{p->if(p.id.startsWith("preset-"))p.copy(id="saved-${p.id}")else p}}}.getOrDefault(emptyList())
internal fun saveProfile(remote:Remote,profile:GameProfile){val entries=(listOf(profile)+savedProfiles(remote).filter{it.id!=profile.id}).take(32);remote.writeVault("profiles-v1.json",JSONArray(entries.map{it.json()}).toString())}
internal fun gamePresets():List<GameProfile>{
 fun key(label:String,action:String,x:Float,y:Float)=GameControl(label=label,action=action,x=x,y=y,w=.075f,h=.17f)
 return listOf(
 GameProfile(id="preset-fps",name="Шутер",controls=listOf(GameControl(type="stick",label="Движение",x=.03f,y=.49f,w=.17f,h=.44f,action="wasd"),GameControl(type="touchpad",label="Обзор",x=.43f,y=.12f,w=.37f,h=.55f,action="mouse"),key("Огонь","LMB",.85f,.52f),key("Прыжок","SPACE",.72f,.75f),key("R","R",.85f,.27f),GameControl(type="toggle",label="Бег",x=.3f,y=.75f,w=.15f,h=.2f,action="SHIFT"))),
 GameProfile(id="preset-racing",name="Гонки",controls=listOf(GameControl(type="tilt",label="Руль",x=.03f,y=.13f,w=.25f,h=.34f,action="ad"),GameControl(type="stick",label="Стрелки",x=.03f,y=.5f,w=.17f,h=.44f,action="arrows"),key("Газ","W",.84f,.3f),key("Тормоз","S",.7f,.58f),key("Ручник","SPACE",.84f,.67f),GameControl(type="toggle",label="Нитро",x=.63f,y=.12f,w=.18f,h=.2f,action="SHIFT"))),
 GameProfile(id="preset-desktop",name="Рабочий стол",controls=listOf(GameControl(type="touchpad",label="Тачпад",x=.04f,y=.08f,w=.6f,h=.63f,action="mouse"),key("ЛКМ","LMB",.04f,.75f),key("ПКМ","RMB",.19f,.75f),key("Enter","ENTER",.75f,.67f),key("Esc","ESC",.75f,.38f),GameControl(type="slider",label="Громкость",x=.7f,y=.08f,w=.27f,h=.2f,action="volume"))))
}
