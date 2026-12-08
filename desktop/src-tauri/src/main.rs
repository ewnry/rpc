#![cfg_attr(not(debug_assertions), windows_subsystem = "windows")]
mod native;
mod cursor;
mod system_control;
mod remote_tools;
mod capture;
mod audio;
mod startup;
mod clipboard;
mod wake;
mod authority;
use base64::{engine::general_purpose::URL_SAFE_NO_PAD as B64, Engine};
use network_interface::{NetworkInterface,NetworkInterfaceConfig};
use rand::RngCore;
use rustls::{pki_types::{CertificateDer,PrivateKeyDer,PrivatePkcs8KeyDer},ServerConfig,ServerConnection,StreamOwned};
use serde::{Deserialize,Serialize};
use serde_json::{json,Value};
use sha2::{Sha256,Digest};
use std::{collections::HashMap,io::{Read,Write},net::{Ipv4Addr,TcpListener,TcpStream,Shutdown},path::PathBuf,sync::{Arc,Mutex,atomic::{AtomicBool,Ordering}},time::{Duration,Instant}};
use tauri::{Manager,menu::{Menu,MenuItem},tray::TrayIconBuilder};

#[derive(Clone,Serialize,Deserialize)]
#[serde(default)]
struct Settings { host:String, host_interface:String, port:u16, fps:u8, quality:u8, width:u32, monitor:usize, above_normal:bool, mouse:bool, keyboard:bool, screen:bool, startup:bool, files:bool, processes:bool, camera:bool }
impl Default for Settings {fn default()->Self{Self{host:String::new(),host_interface:String::new(),port:48721,fps:12,quality:65,width:1280,monitor:0,above_normal:false,mouse:true,keyboard:true,screen:true,startup:false,files:false,processes:false,camera:false}}}
#[derive(Serialize,Deserialize)]
struct Identity { cert:Vec<u8>, key:Vec<u8>, devices:HashMap<String,Device> }
#[derive(Clone,Serialize,Deserialize)]
struct Device { name:String, token_hash:String, #[serde(default)] admin_actions:bool }
#[derive(Clone,Serialize)]
struct Interface {name:String,ip:String,mask:String}
#[derive(Clone,Serialize)]
struct Status {pairing:bool,running:bool,connected:Option<String>,error:Option<String>,settings:Settings,interfaces:Vec<Interface>,monitors:Vec<String>,devices:Vec<(String,String)>,device_admin:HashMap<String,bool>}
struct Shared {settings:Mutex<Settings>,identity:Mutex<Identity>,status:Mutex<(bool,Option<String>,Option<String>)>,pair:Mutex<Option<(String,Instant)>>,running:AtomicBool,desired:AtomicBool,client:Mutex<Option<TcpStream>>,mirror:Mutex<Option<String>>,app:Option<tauri::AppHandle>,dir:PathBuf}
type State=Arc<Shared>;
fn secret()->String {let mut b=[0;32];rand::thread_rng().fill_bytes(&mut b);B64.encode(b)}
fn hash(bytes:&[u8])->String{B64.encode(Sha256::digest(bytes))}
fn interfaces()->Vec<Interface>{let mut result:Vec<Interface>=NetworkInterface::show().unwrap_or_default().into_iter().flat_map(|i|{let name=i.name; i.addr.into_iter().filter_map(move |a| match a {network_interface::Addr::V4(a) if a.ip.is_private() && !a.ip.is_loopback()=>a.netmask.map(|mask|Interface{name:name.clone(),ip:a.ip.to_string(),mask:mask.to_string()}),_=>None})}).collect();result.sort_by_key(|i|{let n=i.name.to_lowercase();(if ["tun","tap","vpn","happ","wsl","vethernet","hyper-v","virtual"].iter().any(|x|n.contains(x)){1}else{0},i.name.clone())});result}
fn same_lan(host:&str,peer:Ipv4Addr)->bool {interfaces().iter().any(|i| i.ip==host && {let ip=i.ip.parse::<Ipv4Addr>().unwrap();let mask=i.mask.parse::<Ipv4Addr>().unwrap();let m=u32::from(mask);let p=u32::from(peer);let network=u32::from(ip)&m; m!=0 && p&m==network && p!=network && p!=network|!m})}
fn save_identity(s:&State)->Result<(),String>{let identity=s.identity.lock().unwrap();let bytes=serde_json::to_vec(&*identity).map_err(|e|e.to_string())?;let protected=native::protect(&bytes,false)?; atomic_write(&s.dir.join("identity.bin"),&protected)}
fn atomic_write(path:&std::path::Path,bytes:&[u8])->Result<(),String>{let tmp=path.with_extension("tmp");std::fs::write(&tmp,bytes).map_err(|e|e.to_string())?;std::fs::rename(tmp,path).map_err(|e|e.to_string())}
fn new_identity()->Result<Identity,String>{let cert=rcgen::generate_simple_self_signed(vec!["rpc.local".into()]).map_err(|e|e.to_string())?;Ok(Identity{cert:cert.cert.der().to_vec(),key:cert.key_pair.serialize_der(),devices:HashMap::new()})}
fn state_snapshot(s:&State)->Status{
 let status={s.status.lock().unwrap().clone()};
 let settings={s.settings.lock().unwrap().clone()};
 let devices={let identity=s.identity.lock().unwrap();identity.devices.iter().map(|(id,d)|(id.clone(),d.name.clone())).collect()};
 let pairing={s.pair.lock().unwrap().as_ref().is_some_and(|(_,time)|time.elapsed()<Duration::from_secs(120))};
 let device_admin=s.identity.lock().unwrap().devices.iter().map(|(id,d)|(id.clone(),d.admin_actions)).collect();
 Status{device_admin,pairing,running:status.0,connected:status.1,error:status.2,settings,interfaces:interfaces(),monitors:screenshots::Screen::all().unwrap_or_default().iter().enumerate().map(|(i,s)|format!("Экран {} · {} × {}",i+1,s.display_info.width,s.display_info.height)).collect(),devices}
}
#[tauri::command]
fn get_ui_style()->Value{native::ui_style()}
#[tauri::command]
fn clear_event(s:tauri::State<State>){s.status.lock().unwrap().2=None;}

#[tauri::command]
fn get_phone_frame(s:tauri::State<State>)->Option<String>{s.mirror.lock().unwrap().clone()}
#[tauri::command]
fn open_phone_view(app:tauri::AppHandle)->Result<(),String>{if let Some(w)=app.get_webview_window("phone"){let _=w.show();let _=w.set_focus();return Ok(())}tauri::WebviewWindowBuilder::new(&app,"phone",tauri::WebviewUrl::App("phone.html".into())).title("RPC — Экран телефона").inner_size(460.,840.).build().map_err(|e|e.to_string())?;Ok(())}
#[tauri::command]
fn get_state(s:tauri::State<State>)->Status{state_snapshot(&s)}
#[tauri::command]
fn open_pairing(s:tauri::State<State>)->Result<Value,String>{let settings=s.settings.lock().unwrap().clone();if !s.running.load(Ordering::SeqCst){return Err("Сначала запустите сервер".into());}let token=secret();*s.pair.lock().unwrap()=Some((token.clone(),Instant::now()));let pin=hash(&s.identity.lock().unwrap().cert);let payload=json!({"v":1,"host":settings.host,"port":settings.port,"pin":pin,"token":token});Ok(json!({"uri":format!("rpc://{}",B64.encode(payload.to_string())),"seconds":120}))}
#[tauri::command]
fn close_pairing(s:tauri::State<State>){*s.pair.lock().unwrap()=None;}
#[tauri::command]
fn set_device_admin(s:tauri::State<State>,id:String,allowed:bool)->Result<(),String>{let old={let mut identity=s.identity.lock().unwrap();let device=identity.devices.get_mut(&id).ok_or("Устройство не найдено")?;let old=device.admin_actions;device.admin_actions=allowed;old};if let Err(e)=save_identity(&s){if let Some(device)=s.identity.lock().unwrap().devices.get_mut(&id){device.admin_actions=old}return Err(e)}if !allowed{disconnect(&s)}Ok(())}
#[tauri::command]
async fn wake_status(s:tauri::State<'_,State>)->Result<Value,String>{let host=s.settings.lock().unwrap().host.clone();let dir=s.dir.clone();tauri::async_runtime::spawn_blocking(move||wake::execute(&json!({"op":"wake_info"}),&host,&dir)).await.map_err(|e|e.to_string())?}
#[tauri::command]
async fn configure_wake(s:tauri::State<'_,State>)->Result<Value,String>{let host=s.settings.lock().unwrap().host.clone();let dir=s.dir.clone();tauri::async_runtime::spawn_blocking(move||wake::execute(&json!({"op":"wake_configure","confirm":true}),&host,&dir)).await.map_err(|e|e.to_string())?}
#[tauri::command]
fn revoke_device(s:tauri::State<State>,id:String)->Result<(),String>{s.identity.lock().unwrap().devices.remove(&id); disconnect(&s);save_identity(&s)}
fn disconnect(s:&State){if let Some(stream)=s.client.lock().unwrap().take(){let _=stream.shutdown(Shutdown::Both);}}
fn stop(s:&State){s.desired.store(false,Ordering::SeqCst);s.running.store(false,Ordering::SeqCst);disconnect(s);*s.pair.lock().unwrap()=None;s.status.lock().unwrap().0=false;}
#[tauri::command]
fn stop_server(s:tauri::State<State>){stop(&s)}
#[tauri::command]
fn disconnect_device(s:tauri::State<State>){disconnect(&s)}
#[tauri::command]
fn start_server(s:tauri::State<State>)->Result<(),String>{start(s.inner().clone())}
#[tauri::command]
fn save_settings(s:tauri::State<State>,mut settings:Settings)->Result<(),String>{if s.running.load(Ordering::SeqCst){return Err("Остановите сервер перед изменением настроек".into());}if settings.port<1024{return Err("Порт должен быть от 1024 до 65535".into());}if !interfaces().iter().any(|i|i.ip==settings.host){return Err("Выберите доступный IPv4-адрес локальной сети".into());}settings.fps=settings.fps.clamp(1,120);settings.width=settings.width.clamp(640,1920);settings.quality=settings.quality.clamp(30,90);settings.host_interface=interfaces().into_iter().find(|i|i.ip==settings.host).map(|i|i.name).unwrap_or_default();set_startup(settings.startup)?;native::priority(settings.above_normal);atomic_write(&s.dir.join("settings.json"),&serde_json::to_vec_pretty(&settings).unwrap())?;*s.settings.lock().unwrap()=settings;Ok(())}
fn set_startup(enabled:bool)->Result<(),String>{startup::configure(enabled)}
fn start(s:State)->Result<(),String>{s.desired.store(true,Ordering::SeqCst);if s.running.load(Ordering::SeqCst){return Ok(());}let mut cfg=s.settings.lock().unwrap().clone();let available=interfaces();if !available.iter().any(|i|i.ip==cfg.host){if let Some(i)=available.iter().find(|i|i.name==cfg.host_interface){cfg.host=i.ip.clone();*s.settings.lock().unwrap()=cfg.clone();}}if !interfaces().iter().any(|i|i.ip==cfg.host){return Err("Адрес сети изменился. Выберите интерфейс в настройках".into());}let listener=TcpListener::bind((cfg.host.as_str(),cfg.port)).map_err(|e|format!("Не удалось открыть порт: {e}"))?;listener.set_nonblocking(true).map_err(|e|e.to_string())?;
let identity=s.identity.lock().unwrap();let tls=ServerConfig::builder().with_no_client_auth().with_single_cert(vec![CertificateDer::from(identity.cert.clone())],PrivateKeyDer::Pkcs8(PrivatePkcs8KeyDer::from(identity.key.clone()))).map_err(|e|e.to_string())?;drop(identity);let tls=Arc::new(tls);s.running.store(true,Ordering::SeqCst);*s.status.lock().unwrap()=(true,None,None);
std::thread::spawn(move ||{while s.running.load(Ordering::SeqCst){match listener.accept(){Ok((socket,addr))=>{let allowed=match addr.ip(){std::net::IpAddr::V4(peer)=>same_lan(&cfg.host,peer),_=>false};if !allowed || s.client.lock().unwrap().is_some(){continue;}if let Err(e)=socket.set_nonblocking(false){s.status.lock().unwrap().2=Some(format!("Socket mode: {e}"));continue;}let _=socket.set_nodelay(true);let _=socket.set_read_timeout(Some(Duration::from_secs(15)));let _=socket.set_write_timeout(Some(Duration::from_secs(3)));*s.client.lock().unwrap()=socket.try_clone().ok();let state=s.clone();let tls=tls.clone();std::thread::spawn(move ||{let result=std::panic::catch_unwind(std::panic::AssertUnwindSafe(||session(&state,socket,tls)));*state.client.lock().unwrap()=None;*state.mirror.lock().unwrap()=None;let mut status=state.status.lock().unwrap();status.1=None;if let Ok(Err(e))=result{status.2=Some(e);}else if result.is_err(){status.2=Some("Сеанс завершился после внутренней ошибки".into());}});},Err(e) if e.kind()==std::io::ErrorKind::WouldBlock=>std::thread::sleep(Duration::from_millis(50)),Err(e)=>{s.status.lock().unwrap().2=Some(e.to_string());break;}}}s.status.lock().unwrap().0=false;});Ok(())}
fn read_packet(stream:&mut impl Read)->Result<Value,String>{read_packet_limit(stream,16384)}
fn read_packet_limit(stream:&mut impl Read,max:usize)->Result<Value,String>{let mut len=[0;4];stream.read_exact(&mut len).map_err(|e|if matches!(e.kind(),std::io::ErrorKind::WouldBlock|std::io::ErrorKind::TimedOut){"Телефон не прислал данные в течение 15 секунд. Повторите подключение; проверьте, не свернулось ли приложение и не сменился ли IP.".to_owned()}else{e.to_string()})?;let len=u32::from_be_bytes(len) as usize;if len==0||len>max{return Err("Некорректный размер сообщения".into());}let mut payload=vec![0;len];stream.read_exact(&mut payload).map_err(|e|e.to_string())?;serde_json::from_slice(&payload).map_err(|e|e.to_string())}
fn send(stream:&mut impl Write,kind:u8,payload:&[u8])->Result<(),String>{stream.write_all(&((payload.len()+1) as u32).to_be_bytes()).and_then(|_|stream.write_all(&[kind])).and_then(|_|stream.write_all(payload)).and_then(|_|stream.flush()).map_err(|e|e.to_string())}
fn send_json(stream:&mut impl Write,v:Value)->Result<(),String>{send(stream,0,v.to_string().as_bytes())}
fn session(s:&State,socket:TcpStream,tls:Arc<ServerConfig>)->Result<(),String>{let conn=ServerConnection::new(tls).map_err(|e|e.to_string())?;let mut stream=StreamOwned::new(conn,socket);let auth=read_packet(&mut stream).map_err(|e|format!("TLS/auth: {e}"))?;if auth["op"]!="auth"{return Err("Нужно сопряжение".into());}let id=auth["id"].as_str().filter(|s|s.len()<=128).ok_or("Нет идентификатора")?.to_owned();let token=auth["token"].as_str().filter(|s|s.len()<=128).ok_or("Нет ключа")?;
let known=s.identity.lock().unwrap().devices.get(&id).is_some_and(|d|d.token_hash==hash(token.as_bytes()));let new_token=if known{None}else{let mut pair=s.pair.lock().unwrap();if !pair.as_ref().is_some_and(|(secret,time)| time.elapsed()<Duration::from_secs(120)&&secret==token){send_json(&mut stream,json!({"op":"denied"}))?;std::thread::sleep(Duration::from_millis(800));return Err("Подключение без действующего ключа отклонено".into());}*pair=None;let next=secret();let name=auth["name"].as_str().unwrap_or("Android").chars().filter(|c|!c.is_control()).take(64).collect();s.identity.lock().unwrap().devices.insert(id.clone(),Device{name,token_hash:hash(next.as_bytes()),admin_actions:false});save_identity(s)?;Some(next)};
let name=s.identity.lock().unwrap().devices.get(&id).unwrap().name.clone();s.status.lock().unwrap().1=Some(name);let mut settings=s.settings.lock().unwrap().clone();send_json(&mut stream,json!({"op":"ready","admin":unsafe{windows_sys::Win32::UI::Shell::IsUserAnAdmin()!=0},"wake":wake::network_info(&settings.host,&s.dir),"name":std::env::var("COMPUTERNAME").unwrap_or_default(),"quality":settings.quality,"token":new_token,"keyboard":native::keyboard(),"monitors":state_snapshot(s).monitors,"monitor":settings.monitor,"fps":settings.fps,"mouse":settings.mouse,"keys":settings.keyboard,"screen":settings.screen}))?;
let mut cursor=cursor::Tracker::new();let mut sound:Option<audio::Loopback>=None;let mut phone_sound:Option<audio::Playback>=None;let mut webcam:Option<(String,capture::Capture)>=None;let mut capture:Option<capture::Capture>=None;let mut input=native::InputState::default();let mut frame=Instant::now()-Duration::from_secs(1);let mut keyboard_time=Instant::now();
while s.running.load(Ordering::SeqCst){let v=read_packet_limit(&mut stream,12_000_000).map_err(|e|format!("Session read: {e}"))?;let op=v["op"].as_str().unwrap_or("");let admin_allowed=s.identity.lock().unwrap().devices.get(&id).is_some_and(|d|d.admin_actions);if !admin_allowed&&authority::protected_request(&v,settings.monitor){if v["request"].is_string(){send_json(&mut stream,json!({"op":"reply","request":v["request"],"error":authority::DENIED}))?;}else{send_json(&mut stream,json!({"op":"error","message":authority::DENIED}))?;}continue;}if op=="audio_pull" {let result=(||->Result<Vec<u8>,String>{if !settings.screen{return Err("Просмотр экрана выключен на ПК".into())}if s.mirror.lock().unwrap().is_some(){return Ok(Vec::new())}if sound.is_none(){sound=Some(audio::Loopback::start()?);}let packets=sound.as_ref().unwrap().pull()?;let mut combined=Vec::new();for p in packets {if combined.is_empty(){combined.extend_from_slice(&p)}else{combined.extend_from_slice(&p[4..])}}Ok(combined)})();match result{Ok(bytes)=>send(&mut stream,2,&bytes)?,Err(e)=>{sound=None;send_json(&mut stream,json!({"op":"audio_error","message":e}))?;}}}
else if op=="audio_stop" {sound=None;}
else if op=="mirror_audio" {if s.mirror.lock().unwrap().is_some(){let result=(||->Result<(),String>{let data=v["pcm"].as_str().filter(|x|x.len()<=51200).ok_or("Некорректный аудиопакет")?;let pcm=base64::engine::general_purpose::STANDARD.decode(data).map_err(|e|e.to_string())?;if phone_sound.is_none(){phone_sound=Some(audio::Playback::start()?)}phone_sound.as_ref().unwrap().push(&pcm)})();if let Err(e)=result{phone_sound=None;send_json(&mut stream,json!({"op":"mirror_audio_error","message":e}))?;}}}
else if op=="mirror_start" {sound=None;*s.mirror.lock().unwrap()=Some(String::new());if let Some(app)=&s.app{let handle=app.clone();let _=app.run_on_main_thread(move||{let _=open_phone_view(handle);});}}
else if op=="mirror_stop" {phone_sound=None;*s.mirror.lock().unwrap()=None;}
else if op=="mirror_frame" {if let Some(image)=v["image"].as_str().filter(|i|i.len()<1_900_000){if B64.decode(image).or_else(|_|base64::engine::general_purpose::STANDARD.decode(image)).is_ok(){*s.mirror.lock().unwrap()=Some(image.to_owned());}}}
else if op=="elevate"{let exe=std::env::current_exe().map_err(|e|e.to_string())?;send_json(&mut stream,json!({"op":"reply","request":v["request"],"data":{"prompt":true}}))?;std::thread::spawn(move||{use std::os::windows::process::CommandExt;let result=std::process::Command::new("powershell.exe").args(["-NoProfile","-NonInteractive","-Command","try { Start-Process -FilePath $env:RPC_ELEVATE_PATH -ArgumentList '--elevated' -Verb RunAs -ErrorAction Stop; exit 0 } catch { exit 1 }"]).env("RPC_ELEVATE_PATH",exe).creation_flags(0x08000000).status();if result.is_ok_and(|r|r.success()){std::process::exit(0)}});}

else if op=="screen_stop" {capture=None;sound=None;}
else if op=="camera_stop" {webcam=None;}
else if op=="camera_frame"{let response=(||->Result<Value,String>{if !s.settings.lock().unwrap().camera{return Err("Доступ к камере выключен на ПК".into())}let name=v["name"].as_str().filter(|n|!n.is_empty()&&n.len()<256).ok_or("Выберите камеру")?;if webcam.as_ref().is_none_or(|(old,_)|old!=name){webcam=Some((name.to_owned(),capture::Capture::camera(name)?));}let frame=webcam.as_mut().unwrap().1.frame()?;Ok(json!({"image":frame.map(|bytes|base64::engine::general_purpose::STANDARD.encode(bytes))}))})();send_json(&mut stream,match response{Ok(data)=>json!({"op":"reply","request":v["request"],"data":data}),Err(e)=>{webcam=None;json!({"op":"reply","request":v["request"],"error":e})}})?;}
else if op.starts_with("system_"){let result=if settings.keyboard{system_control::execute(&v)}else{Err("Разрешите управление клавиатурой в RPC на ПК".into())};send_json(&mut stream,match result{Ok(data)=>json!({"op":"reply","request":v["request"],"data":data}),Err(e)=>json!({"op":"reply","request":v["request"],"error":e})})?;}
else if op.starts_with("clipboard_")||op.starts_with("wake_"){let allowed=s.settings.lock().unwrap().keyboard;let result=if !allowed{Err("Разрешите управление клавиатурой в RPC на ПК".into())}else if op.starts_with("clipboard_"){clipboard::execute(&v)}else{wake::execute(&v,&settings.host,&s.dir)};send_json(&mut stream,match result{Ok(data)=>json!({"op":"reply","request":v["request"],"data":data}),Err(e)=>json!({"op":"reply","request":v["request"],"error":e})})?;}
else if op.starts_with("file_")||op.starts_with("process_")||op.starts_with("camera_"){let permission=s.settings.lock().unwrap().clone();let result=remote_tools::execute(&v,permission.files,permission.processes,permission.camera);send_json(&mut stream,match result{Ok(data)=>json!({"op":"reply","request":v["request"],"data":data}),Err(e)=>json!({"op":"reply","request":v["request"],"error":e})})?;}
else if op=="stream_settings" {capture=None;settings.fps=v["fps"].as_u64().unwrap_or(settings.fps as u64).clamp(1,120) as u8;settings.quality=v["quality"].as_u64().unwrap_or(settings.quality as u64).clamp(30,90) as u8;let monitor=v["monitor"].as_u64().unwrap_or(settings.monitor as u64) as usize;if monitor<screenshots::Screen::all().map_err(|e|e.to_string())?.len(){settings.monitor=monitor;}send_json(&mut stream,json!({"op":"stream_settings","fps":settings.fps,"quality":settings.quality,"monitor":settings.monitor}))?;}
else if op=="frame" {if settings.screen{send_json(&mut stream,cursor.packet(settings.monitor))?;}if settings.screen && frame.elapsed()>=Duration::from_millis(1000/settings.fps as u64){if capture.is_none(){capture=Some(capture::Capture::start(settings.monitor,settings.fps,settings.width,settings.quality)?);}if let Some(bytes)=capture.as_mut().unwrap().frame()?{send(&mut stream,1,&bytes)?;}else{send_json(&mut stream,json!({"op":"idle"}))?;}frame=Instant::now();}else{send_json(&mut stream,json!({"op":"idle"}))?;}}
else if op=="ping" {send_json(&mut stream,json!({"op":"pong"}))?;}
else if op=="release" || (settings.keyboard && matches!(op,"key"|"layout"|"text")) || (settings.mouse&&matches!(op,"move"|"pointer"|"button"|"scroll"|"touch")){if let Err(error)=input.command(&v,settings.monitor){send_json(&mut stream,json!({"op":"error","message":error}))?;}else if settings.screen&&matches!(op,"move"|"pointer"){send_json(&mut stream,cursor.packet(settings.monitor))?;}}
if keyboard_time.elapsed()>Duration::from_secs(1){send_json(&mut stream,json!({"op":"keyboard","keyboard":native::keyboard()}))?;keyboard_time=Instant::now();}}
Ok(())}
fn fit_main_window(app:&tauri::App){
 if let Some(w)=app.get_webview_window("main"){
  if let (Ok(Some(m)),Ok(outer),Ok(inner))=(w.current_monitor(),w.outer_size(),w.inner_size()){
   let area=m.work_area();let margin=(12.0*m.scale_factor()).round() as u32;
   let frame_w=outer.width.saturating_sub(inner.width);let frame_h=outer.height.saturating_sub(inner.height);
   let width=inner.width.min(area.size.width.saturating_sub(margin*2+frame_w)).max(1);
   let height=inner.height.min(area.size.height.saturating_sub(margin*2+frame_h)).max(1);
   let _=w.set_min_size(Some(tauri::PhysicalSize::new(((800.0*m.scale_factor()) as u32).min(width),((480.0*m.scale_factor()) as u32).min(height))));
   let _=w.set_size(tauri::PhysicalSize::new(width,height));
   let x=area.position.x+(area.size.width.saturating_sub(width+frame_w)/2) as i32;
   let y=area.position.y+(area.size.height.saturating_sub(height+frame_h)/2) as i32;
   let _=w.set_position(tauri::PhysicalPosition::new(x,y));
  }
 }
}
fn main(){if std::env::args().any(|a|a=="--enable-startup"||a=="--disable-startup"){let enabled=std::env::args().any(|a|a=="--enable-startup");match startup::configure(enabled){Ok(())=>std::process::exit(0),Err(e)=>{let _=std::fs::write(std::env::temp_dir().join("rpc-startup-error.txt"),e);std::process::exit(1)}}}if std::env::args().any(|a|a=="--elevated"){std::thread::sleep(Duration::from_secs(2));}let _instance=unsafe{let name:Vec<u16>="Local\\RPC-Remote-Portable-Controller".encode_utf16().chain(Some(0)).collect();let handle=windows_sys::Win32::System::Threading::CreateMutexW(std::ptr::null(),0,name.as_ptr());if !handle.is_null()&&windows_sys::Win32::Foundation::GetLastError()==183{return;}handle};let _=rustls::crypto::ring::default_provider().install_default();tauri::Builder::default().setup(|app|{fit_main_window(app);let dir=app.path().app_local_data_dir()?;std::fs::create_dir_all(&dir)?;let identity_path=dir.join("identity.bin");let identity=if identity_path.exists(){let bytes=native::protect(&std::fs::read(&identity_path)?,true).map_err(std::io::Error::other)?;serde_json::from_slice(&bytes)?}else{new_identity().map_err(std::io::Error::other)?};let mut settings:Settings=std::fs::read(dir.join("settings.json")).ok().and_then(|b|serde_json::from_slice(&b).ok()).unwrap_or_default();if settings.host.is_empty(){settings.host=interfaces().first().map(|i|i.ip.clone()).unwrap_or_default();}if settings.host_interface.is_empty(){let available=interfaces();settings.host_interface=available.iter().find(|i|i.ip==settings.host).or_else(||available.first()).map(|i|i.name.clone()).unwrap_or_default();}native::priority(settings.above_normal);let state=Arc::new(Shared{settings:Mutex::new(settings),identity:Mutex::new(identity),status:Mutex::new((false,None,None)),pair:Mutex::new(None),running:AtomicBool::new(false),desired:AtomicBool::new(true),client:Mutex::new(None),mirror:Mutex::new(None),app:Some(app.handle().clone()),dir});save_identity(&state).map_err(std::io::Error::other)?;app.manage(state.clone());let show=MenuItem::with_id(app,"show","Открыть RPC",true,None::<&str>)?;let stop_item=MenuItem::with_id(app,"stop","Остановить доступ",true,None::<&str>)?;let admin=MenuItem::with_id(app,"admin","Restart as administrator",true,None::<&str>)?;let exit=MenuItem::with_id(app,"exit","Выйти из RPC",true,None::<&str>)?;let menu=Menu::with_items(app,&[&show,&stop_item,&admin,&exit])?;let mut rgba=vec![0u8;32*32*4];for y in 0..32{for x in 0..32{let i=(y*32+x)*4;let on=(6..26).contains(&x)&&(7..23).contains(&y);rgba[i..i+4].copy_from_slice(if on{&[225,229,235,255]}else{&[52,56,64,255]});}}TrayIconBuilder::with_id("rpc").icon(tauri::image::Image::new_owned(rgba,32,32)).tooltip("RPC — Remote Portable Controller").menu(&menu).on_menu_event(|app,event|{let s=app.state::<State>();match event.id.as_ref(){"show"=>{if let Some(w)=app.get_webview_window("main"){let _=w.show();let _=w.set_focus();}},"admin"=>{use std::os::windows::process::CommandExt;let exe=std::env::current_exe().unwrap();let result=std::process::Command::new("powershell.exe").args(["-NoProfile","-NonInteractive","-Command","try { Start-Process -FilePath $env:RPC_ELEVATE_PATH -ArgumentList '--elevated' -Verb RunAs -ErrorAction Stop; exit 0 } catch { exit 1 }"]).env("RPC_ELEVATE_PATH",exe).creation_flags(0x08000000).status();if result.is_ok_and(|s|s.success()){stop(&s);app.exit(0);}},"stop"=>stop(&s),"exit"=>{stop(&s);app.exit(0);},_=>{}}}).build(app)?;if let Err(e)=start(state.clone()){state.status.lock().unwrap().2=Some(e);}let retry_state=state.clone();std::thread::spawn(move||loop{std::thread::sleep(Duration::from_secs(5));if retry_state.desired.load(Ordering::SeqCst)&&!retry_state.running.load(Ordering::SeqCst){if let Err(e)=start(retry_state.clone()){retry_state.status.lock().unwrap().2=Some(e);}}});if std::env::args().any(|a|a=="--tray"){if let Some(w)=app.get_webview_window("main"){let _=w.hide();}}Ok(())}).on_window_event(|window,event|{if let tauri::WindowEvent::CloseRequested{api,..}=event{api.prevent_close();let _=window.hide();}}).invoke_handler(tauri::generate_handler![set_device_admin,wake_status,configure_wake,get_ui_style,clear_event,get_phone_frame,open_phone_view,get_state,start_server,stop_server,disconnect_device,save_settings,open_pairing,close_pairing,revoke_device]).run(tauri::generate_context!()).expect("Не удалось запустить RPC");}

#[cfg(test)] mod tests {use super::*;#[test]fn secrets_are_unique(){assert_ne!(secret(),secret());assert_eq!(secret().len(),43);}#[test]fn rejects_oversized_message(){let mut input=std::io::Cursor::new(20000u32.to_be_bytes());assert!(read_packet(&mut input).is_err());}#[test]fn defaults_are_bounded(){let s=Settings::default();assert!(s.fps<=20);assert!(!s.startup);assert!(s.mouse&&s.screen&&s.keyboard);}#[test]fn dpapi_round_trip(){let bytes=b"RPC test data";let encrypted=native::protect(bytes,false).unwrap();assert_ne!(&encrypted,bytes);assert_eq!(native::protect(&encrypted,true).unwrap(),bytes);}}

#[cfg(test)] mod socket_tests {
 use super::*;
 #[test] fn accepted_socket_waits_for_delayed_packet() {
  let listener=TcpListener::bind("127.0.0.1:0").unwrap();let addr=listener.local_addr().unwrap();listener.set_nonblocking(true).unwrap();
  let client=std::thread::spawn(move||{let mut socket=TcpStream::connect(addr).unwrap();std::thread::sleep(Duration::from_millis(200));let body=br#"{"op":"ping"}"#;socket.write_all(&(body.len() as u32).to_be_bytes()).unwrap();socket.write_all(body).unwrap();});
  let socket=loop{match listener.accept(){Ok((s,_))=>break s,Err(e) if e.kind()==std::io::ErrorKind::WouldBlock=>std::thread::sleep(Duration::from_millis(5)),Err(e)=>panic!("{e}")}};
  socket.set_nonblocking(false).unwrap();socket.set_read_timeout(Some(Duration::from_secs(2))).unwrap();let mut socket=socket;assert_eq!(read_packet(&mut socket).unwrap()["op"],"ping");client.join().unwrap();
 }
}

#[cfg(test)] mod integration_tests {
 use super::*;
 #[test] fn encrypted_auth_settings_and_file_tools(){
  let _=rustls::crypto::ring::default_provider().install_default();
  let mut identity=new_identity().unwrap();let cert=identity.cert.clone();let token=secret();identity.devices.insert("test".into(),Device{name:"test".into(),token_hash:hash(token.as_bytes()),admin_actions:true});
  let tls=ServerConfig::builder().with_no_client_auth().with_single_cert(vec![CertificateDer::from(cert.clone())],PrivateKeyDer::Pkcs8(PrivatePkcs8KeyDer::from(identity.key.clone()))).unwrap();
  let dir=std::env::temp_dir().join(format!("rpc-integration-{}",secret()));std::fs::create_dir(&dir).unwrap();
  let state=Arc::new(Shared{settings:Mutex::new(Settings{files:true,..Settings::default()}),identity:Mutex::new(identity),status:Mutex::new((true,None,None)),pair:Mutex::new(None),running:AtomicBool::new(true),desired:AtomicBool::new(true),client:Mutex::new(None),mirror:Mutex::new(None),app:None,dir:dir.clone()});
  let listener=TcpListener::bind("127.0.0.1:0").unwrap();let addr=listener.local_addr().unwrap();let server_state=state.clone();let server=std::thread::spawn(move||{let(socket,_)=listener.accept().unwrap();socket.set_nonblocking(false).unwrap();let _=session(&server_state,socket,Arc::new(tls));});
  let mut roots=rustls::RootCertStore::empty();roots.add(CertificateDer::from(cert)).unwrap();let config=rustls::ClientConfig::builder().with_root_certificates(roots).with_no_client_auth();let connection=rustls::ClientConnection::new(Arc::new(config),"rpc.local".try_into().unwrap()).unwrap();let socket=TcpStream::connect(addr).unwrap();socket.set_read_timeout(Some(Duration::from_secs(5))).unwrap();let mut client=StreamOwned::new(connection,socket);
  fn write(client:&mut impl Write,v:Value){let b=v.to_string();client.write_all(&(b.len() as u32).to_be_bytes()).unwrap();client.write_all(b.as_bytes()).unwrap();client.flush().unwrap();}
  fn read(client:&mut impl Read)->Value{let mut n=[0;4];client.read_exact(&mut n).unwrap();let mut b=vec![0;u32::from_be_bytes(n) as usize];client.read_exact(&mut b).unwrap();assert_eq!(b[0],0);serde_json::from_slice(&b[1..]).unwrap()}
  write(&mut client,json!({"op":"auth","id":"test","token":token}));assert_eq!(read(&mut client)["op"],"ready");
  write(&mut client,json!({"op":"mirror_start"}));write(&mut client,json!({"op":"mirror_frame","image":"/9j/2Q=="}));write(&mut client,json!({"op":"ping"}));assert_eq!(read(&mut client)["op"],"pong");assert_eq!(state.mirror.lock().unwrap().as_deref(),Some("/9j/2Q=="));write(&mut client,json!({"op":"mirror_stop"}));write(&mut client,json!({"op":"ping"}));assert_eq!(read(&mut client)["op"],"pong");assert!(state.mirror.lock().unwrap().is_none());
  write(&mut client,json!({"op":"stream_settings","fps":60,"quality":77}));let response=read(&mut client);assert_eq!(response["fps"],60);assert_eq!(response["quality"],77);
  write(&mut client,json!({"op":"file_list","request":"files","path":dir.to_string_lossy()}));assert!(read(&mut client)["data"]["entries"].is_array());
  for _ in 0..5{write(&mut client,json!({"op":"ping"}));assert_eq!(read(&mut client)["op"],"pong");}
  drop(client);state.running.store(false,Ordering::SeqCst);server.join().unwrap();std::fs::remove_dir(&dir).unwrap();
 }
}
