use std::{io::Read,process::{Child,Command,Stdio},sync::{Arc,Mutex}};
use std::os::windows::process::CommandExt;
pub struct Capture {child:Child,latest:Arc<Mutex<Option<Vec<u8>>>>}
impl Capture {
 pub fn start(monitor:usize,fps:u8,width:u32,quality:u8)->Result<Self,String>{
  let screens=screenshots::Screen::all().map_err(|e|e.to_string())?;let info=screens.get(monitor).ok_or("Монитор недоступен")?.display_info;
  let q=(31-(quality as u32*29/100)).clamp(2,24).to_string();
  let mut args=vec!["-hide_banner".to_string(),"-loglevel".into(),"error".into()];
  args.extend(["-f".into(),"lavfi".into(),"-i".into(),format!("ddagrab=output_idx={monitor}:framerate={fps}:draw_mouse=0"),"-vf".into(),format!("hwdownload,format=bgra,scale='min({width},iw)':-2")]);
  args.extend(["-c:v".into(),"mjpeg".into(),"-q:v".into(),q,"-threads".into(),"2".into(),"-f".into(),"image2pipe".into(),"pipe:1".into()]);
  Self::spawn(args)
 }
 pub fn camera(name:&str)->Result<Self,String>{Self::spawn(vec!["-hide_banner".into(),"-loglevel".into(),"error".into(),"-f".into(),"dshow".into(),"-i".into(),format!("video={name}"),"-vf".into(),"scale=640:-2".into(),"-c:v".into(),"mjpeg".into(),"-q:v".into(),"5".into(),"-threads".into(),"2".into(),"-f".into(),"image2pipe".into(),"pipe:1".into()])}
 fn spawn(args:Vec<String>)->Result<Self,String>{
  let mut child=Command::new("ffmpeg.exe").args(args).creation_flags(0x08000000).stdout(Stdio::piped()).stderr(Stdio::null()).spawn().map_err(|e|format!("FFmpeg: {e}"))?;
  let mut stdout=child.stdout.take().ok_or("Нет канала захвата")?;let latest=Arc::new(Mutex::new(None));let output=latest.clone();
  std::thread::spawn(move||{let mut chunk=[0;32768];let mut jpeg=Vec::new();let mut previous=0;let mut inside=false;while let Ok(n)=stdout.read(&mut chunk){if n==0{break}for &byte in &chunk[..n]{if !inside{if previous==0xff&&byte==0xd8{jpeg.clear();jpeg.extend_from_slice(&[0xff,0xd8]);inside=true;}}else{jpeg.push(byte);if previous==0xff&&byte==0xd9{*output.lock().unwrap()=Some(std::mem::take(&mut jpeg));inside=false;}else if jpeg.len()>16_000_000{jpeg.clear();inside=false;}}previous=byte;}}});
  Ok(Self{child,latest})
 }
 pub fn frame(&mut self)->Result<Option<Vec<u8>>,String>{if let Some(status)=self.child.try_wait().map_err(|e|e.to_string())?{return Err(format!("FFmpeg завершил захват: {status}"))}Ok(self.latest.lock().unwrap().take())}
}
impl Drop for Capture {fn drop(&mut self){let _=self.child.kill();let _=self.child.wait();}}
