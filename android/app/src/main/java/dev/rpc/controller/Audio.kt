package dev.rpc.controller

import android.media.*
import java.nio.ByteBuffer
import java.util.concurrent.ArrayBlockingQueue
import java.util.concurrent.atomic.AtomicBoolean

/** Separate audio worker keeps AudioTrack backpressure away from the TLS reader. */
class PcAudio(private val onError:(String)->Unit):AutoCloseable {
 private val running=AtomicBoolean(true)
 private val queue=ArrayBlockingQueue<ByteArray>(8)
 private val worker=Thread({
  var track:AudioTrack?=null;var rate=0
  try{while(running.get()){
   val packet=queue.take()
   if(packet.isEmpty()){track?.release();track=null;rate=0;continue}
   if(packet.size<8||(packet.size-4)%4!=0)continue
   val hz=ByteBuffer.wrap(packet,0,4).int
   if(hz !in 8000..192000)continue
   if(hz!=rate){track?.release();rate=hz
    val format=AudioFormat.Builder().setEncoding(AudioFormat.ENCODING_PCM_16BIT).setSampleRate(hz).setChannelMask(AudioFormat.CHANNEL_OUT_STEREO).build()
    val minimum=AudioTrack.getMinBufferSize(hz,AudioFormat.CHANNEL_OUT_STEREO,AudioFormat.ENCODING_PCM_16BIT)
    track=AudioTrack.Builder().setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).setAllowedCapturePolicy(AudioAttributes.ALLOW_CAPTURE_BY_NONE).build()).setAudioFormat(format).setBufferSizeInBytes(maxOf(minimum,hz*4/10)).setTransferMode(AudioTrack.MODE_STREAM).build().also{it.play()}
   }
   var offset=4
   while(running.get()&&offset<packet.size){val n=track!!.write(packet,offset,packet.size-offset,AudioTrack.WRITE_BLOCKING);check(n>0){"Не удалось воспроизвести звук ПК"};offset+=n}
  }}catch(_:InterruptedException){}catch(e:Exception){if(running.get())onError(e.message?:"Звук недоступен")}finally{track?.release()}
 },"RPC PC audio").apply{start()}
 fun offer(packet:ByteArray){if(packet.isNotEmpty()&&!queue.offer(packet)){queue.clear();queue.offer(byteArrayOf());queue.offer(packet)}}
 fun clear(){queue.clear();queue.offer(byteArrayOf())}
 override fun close(){running.set(false);worker.interrupt();queue.clear()}
}
