use serde_json::{json, Value};
use std::{os::windows::process::CommandExt, sync::Mutex, time::{Duration, Instant}};
use windows::{Win32::{System::Com::*, Media::Audio::{*, Endpoints::IAudioEndpointVolume}},
    Media::Control::{GlobalSystemMediaTransportControlsSessionManager, GlobalSystemMediaTransportControlsSessionPlaybackStatus}, Foundation::AsyncStatus};

static POWER_ERROR: Mutex<Option<String>> = Mutex::new(None);
struct Com;
impl Com { fn enter() -> Result<Self,String> { unsafe{CoInitializeEx(None,COINIT_MULTITHREADED).ok().map_err(win_error)?}; Ok(Self) } }
impl Drop for Com { fn drop(&mut self) { unsafe{CoUninitialize()} } }
fn win_error(e:windows::core::Error)->String {
    if e.code().0 as u32==0x80070005 { "os error 5: нужны права администратора".into() } else { e.to_string() }
}
unsafe fn endpoint()->windows::core::Result<IAudioEndpointVolume> {
    let enumerator:IMMDeviceEnumerator=CoCreateInstance(&MMDeviceEnumerator,None,CLSCTX_ALL)?;
    enumerator.GetDefaultAudioEndpoint(eRender,eMultimedia)?.Activate(CLSCTX_ALL,None)
}
fn volume(v:&Value)->Result<Value,String>{
    let _com=Com::enter()?;
    unsafe {
        let output=endpoint().map_err(win_error)?;
        if let Some(value)=v.get("volume") {
            let level=value.as_f64().filter(|v|v.is_finite()&&(0.0..=100.0).contains(v)).ok_or("Громкость должна быть от 0 до 100")?;
            output.SetMasterVolumeLevelScalar((level/100.) as f32,std::ptr::null()).map_err(win_error)?;
        }
        if let Some(value)=v.get("muted") {
            output.SetMute(value.as_bool().ok_or("Некорректное состояние звука")?,std::ptr::null()).map_err(win_error)?;
        }
        Ok(json!({"volume":(output.GetMasterVolumeLevelScalar().map_err(win_error)?*100.).round(),"muted":output.GetMute().map_err(win_error)?.as_bool()}))
    }
}
fn media_info()->Value {
    let read=||->windows::core::Result<Value>{
        let pending=GlobalSystemMediaTransportControlsSessionManager::RequestAsync()?;
        let start=Instant::now();
        while pending.Status()?==AsyncStatus::Started {
            if start.elapsed()>Duration::from_millis(300){return Ok(json!({}))}
            std::thread::sleep(Duration::from_millis(5));
        }
        let manager=pending.get()?;
        let session=manager.GetCurrentSession()?;
        let playing=session.GetPlaybackInfo()?.PlaybackStatus()?==GlobalSystemMediaTransportControlsSessionPlaybackStatus::Playing;
        let pending=session.TryGetMediaPropertiesAsync()?;
        let start=Instant::now();
        while pending.Status()?==AsyncStatus::Started {
            if start.elapsed()>Duration::from_millis(300){return Ok(json!({"playing":playing}))}
            std::thread::sleep(Duration::from_millis(5));
        }
        let properties=pending.get()?;
        Ok(json!({"title":properties.Title()?.to_string(),"artist":properties.Artist()?.to_string(),"playing":playing}))
    };
    read().unwrap_or_else(|_|json!({}))
}
fn media_key(action:&str)->Result<u16,String>{
    match action { "previous"=>Ok(177),"next"=>Ok(176),"play_pause"=>Ok(179),"stop"=>Ok(178),_=>Err("Неизвестное действие плеера".into()) }
}
fn power_action(action:&str)->Result<&str,String>{
    match action {"lock"|"display_off"|"sleep"|"hibernate"|"restart"|"shutdown"=>Ok(action),_=>Err("Неизвестное действие питания".into())}
}
fn power(action:&str)->Result<(),String>{
    use windows_sys::Win32::{UI::WindowsAndMessaging::*,System::{Power::*,Shutdown::LockWorkStation}};
    match action {
        "lock"=>if unsafe{LockWorkStation()}==0 {return Err(std::io::Error::last_os_error().to_string())},
        "display_off"=>if unsafe{PostMessageW(HWND_BROADCAST,WM_SYSCOMMAND,SC_MONITORPOWER as usize,2)}==0 {return Err(std::io::Error::last_os_error().to_string())},
        "sleep"|"hibernate"=>if unsafe{SetSuspendState((action=="hibernate") as u8,0,0)}==0 {return Err(std::io::Error::last_os_error().to_string())},
        "restart"|"shutdown"=>{
            let executable=std::path::PathBuf::from(std::env::var_os("SystemRoot").unwrap_or_else(||"C:\\Windows".into())).join("System32/shutdown.exe");
            // /t 0 without /f lets Windows applications block shutdown for unsaved work.
            let output=std::process::Command::new(executable).args([if action=="restart"{"/r"}else{"/s"},"/t","0"]).creation_flags(0x08000000).output().map_err(|e|e.to_string())?;
            if !output.status.success(){return Err(if output.status.code()==Some(5){"os error 5: нужны права администратора".into()}else{format!("Windows отклонила команду питания ({})",output.status)})}
        },
        _=>return Err("Неизвестное действие питания".into())
    }
    Ok(())
}
pub fn execute(v:&Value)->Result<Value,String>{
    match v["op"].as_str().unwrap_or(""){
        "system_status"=>{
            let _com=Com::enter()?;
            let mut result=volume(&json!({})).unwrap_or_else(|e|json!({"volumeError":e}));
            result["media"]=media_info();
            if let Some(error)=POWER_ERROR.lock().unwrap().take(){result["powerError"]=json!(error)}
            Ok(result)
        },
        "system_volume"=>volume(v),
        "system_media"=>{
            let key=media_key(v["action"].as_str().unwrap_or(""))?;
            let mut input=crate::native::InputState::default();input.key(key,true)?;input.key(key,false)?;
            Ok(json!({"accepted":true}))
        },
        "system_power"=>{
            let action=power_action(v["action"].as_str().unwrap_or(""))?.to_owned();
            if !matches!(action.as_str(),"lock"|"display_off")&&v["confirmed"]!=true{return Err("Подтвердите действие на телефоне".into())}
            *POWER_ERROR.lock().unwrap()=None;
            if matches!(action.as_str(),"sleep"|"hibernate"){
                std::thread::spawn(move||{
                    std::thread::sleep(Duration::from_millis(500));
                    if let Err(error)=power(&action){*POWER_ERROR.lock().unwrap()=Some(error)}
                });
            }else{power(&action)?;}
            Ok(json!({"accepted":true}))
        },
        _=>Err("Неизвестная команда управления ПК".into())
    }
}
#[cfg(test)]mod tests{
    use super::*;
    #[test]fn validates_without_executing_power(){
        assert!(power_action("restart").is_ok());assert!(power_action("shutdown /f").is_err());
        assert!(execute(&json!({"op":"system_power","action":"shutdown","confirmed":false})).is_err());
        assert!(media_key("next").is_ok());assert!(media_key("launch").is_err());
    }
    #[test]#[ignore="reads actual default audio device"]fn reads_system_status(){
        let status=execute(&json!({"op":"system_status"})).unwrap();
        assert!(status["volume"].as_f64().is_some_and(|v|(0.0..=100.0).contains(&v)),"{status}");
        assert!(status["muted"].is_boolean());
    }
}
