package dev.rpc.controller
import org.junit.Assert.*
import org.junit.Test
class ProfileInputTest{
 @Test fun overlappingControlsKeepSharedKeyHeld(){val events=mutableListOf<Pair<ProfileBinding,Boolean>>();val engine=ProfileInput{key,down->events.add(key to down)};val shift=ProfileBinding(16);engine.set("sprint",setOf(shift));engine.set("combo",setOf(shift,ProfileBinding(65)));engine.set("sprint",emptySet());assertEquals(listOf(shift to true,ProfileBinding(65) to true),events);engine.set("combo",emptySet());assertEquals(1,events.count{it==shift to false});engine.release();assertEquals(4,events.size)}
 @Test fun stickReleasesOnlyDirectionThatChanged(){val events=mutableListOf<Pair<ProfileBinding,Boolean>>();val engine=ProfileInput{key,down->events.add(key to down)};engine.set("stick",stickKeys("wasd",1f,-1f));engine.set("stick",stickKeys("wasd",0f,-1f));assertEquals(ProfileBinding(68) to false,events.last());assertEquals(0,events.count{it==ProfileBinding(87) to false});engine.release();assertEquals(ProfileBinding(87) to false,events.last())}
 @Test fun closeReleasesKeysAndMouseExactlyOnce(){val events=mutableListOf<Pair<ProfileBinding,Boolean>>();val engine=ProfileInput{key,down->events.add(key to down)};engine.set("fire",profileKeys("LMB"));engine.set("other",profileKeys("LMB+Shift"));engine.release();engine.release();assertEquals(1,events.count{it==ProfileBinding(0,true) to false});assertEquals(1,events.count{it==ProfileBinding(16) to false})}
 @Test fun invalidBindingsAndDeadzoneAreHandled(){assertTrue(stickKeys("wasd",.1f,-.1f).isEmpty());assertEquals(setOf(ProfileBinding(17),ProfileBinding(83)),profileKeys("Ctrl+S"));assertEquals(ProfileBinding(123),profileKeys("F12").single());try{profileKeys("exec");fail()}catch(_:IllegalStateException){}}
}
