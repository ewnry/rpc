package dev.rpc.controller

class RpcApplication:android.app.Application(){
 override fun onCreate(){super.onCreate();val previous=Thread.getDefaultUncaughtExceptionHandler();val file=java.io.File(filesDir,"last-crash.txt")
  Thread.setDefaultUncaughtExceptionHandler{thread,error->runCatching{file.writeText("RPC 0.26.0 · ${java.time.Instant.now()} · ${thread.name}\n${error.stackTraceToString()}")};previous?.uncaughtException(thread,error)}
 }
}
