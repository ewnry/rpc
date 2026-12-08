use serde_json::Value;
use windows_sys::Win32::{Foundation::*,Security::*,System::Threading::*,UI::WindowsAndMessaging::*};
pub const DENIED:&str="RPC запрещает этому устройству административные действия. Разрешите их на ПК: Устройства → Администраторские действия.";
pub fn process_is_admin(pid:u32)->bool{unsafe{let process=OpenProcess(PROCESS_QUERY_LIMITED_INFORMATION,0,pid);if process.is_null(){return true}let mut token=std::ptr::null_mut();let ok=OpenProcessToken(process,TOKEN_QUERY,&mut token);CloseHandle(process);if ok==0{return true}let mut value:TOKEN_ELEVATION=std::mem::zeroed();let mut size=0;let read=GetTokenInformation(token,TokenElevation,&mut value as *mut _ as *mut _,std::mem::size_of::<TOKEN_ELEVATION>() as u32,&mut size);CloseHandle(token);read==0||value.TokenIsElevated!=0}}
fn elevated_window(window:HWND)->bool{if window.is_null(){return false}let mut pid=0;unsafe{GetWindowThreadProcessId(window,&mut pid)};pid!=0&&process_is_admin(pid)}
pub fn protected_request(v:&Value,monitor:usize)->bool{
 let op=v["op"].as_str().unwrap_or("");
 if matches!(op,"process_stop"|"wake_configure"|"file_write"|"file_mkdir"|"file_rename"){return true}
 if op=="system_power"&&!matches!(v["action"].as_str(),Some("lock"|"display_off")){return true}
 if op=="process_activate"{return v["pid"].as_u64().is_some_and(|p|p<=u32::MAX as u64&&process_is_admin(p as u32))}
 if op=="key"&&v["down"]==false||op=="button"&&v["down"]==false||op=="release"{return false}
 if matches!(op,"key"|"layout"|"text"){return elevated_window(unsafe{GetForegroundWindow()})}
 if matches!(op,"button"|"scroll"){let mut point=POINT{x:0,y:0};unsafe{GetCursorPos(&mut point)};return elevated_window(unsafe{WindowFromPoint(point)})}
 if op=="touch"{if let Some(contacts)=v["contacts"].as_array(){if contacts.is_empty(){return false}if let Ok(screens)=screenshots::Screen::all(){if let Some(screen)=screens.get(monitor){let d=screen.display_info;return contacts.iter().any(|c|{let point=POINT{x:d.x+(c["x"].as_f64().unwrap_or(0.).clamp(0.,1.)*d.width as f64) as i32,y:d.y+(c["y"].as_f64().unwrap_or(0.).clamp(0.,1.)*d.height as f64) as i32};elevated_window(unsafe{WindowFromPoint(point)})})}}}return true}
 false
}
#[cfg(test)]mod tests{use super::*;use serde_json::json;#[test]fn privileged_actions_require_device_permission(){for op in ["process_stop","wake_configure","file_write","file_mkdir","file_rename"]{assert!(protected_request(&json!({"op":op}),0))}assert!(protected_request(&json!({"op":"system_power","action":"shutdown"}),0));for op in ["file_list","file_read","clipboard_history","wake_info","release"]{assert!(!protected_request(&json!({"op":op}),0))}assert!(!protected_request(&json!({"op":"key","down":false}),0));assert!(!protected_request(&json!({"op":"touch","contacts":[]}),0));}}
