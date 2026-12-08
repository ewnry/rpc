use serde_json::{json, Value};
use std::{collections::{HashSet,HashMap}, mem::size_of};
use windows_sys::Win32::{UI::{Input::{KeyboardAndMouse::*, Pointer::*}, WindowsAndMessaging::*}, Security::Cryptography::*, Foundation::*, System::{Memory::*,Threading::*}};

pub fn protect(data: &[u8], decrypt: bool) -> Result<Vec<u8>, String> {
    let input = CRYPT_INTEGER_BLOB { cbData: data.len() as u32, pbData: data.as_ptr() as *mut u8 };
    let mut output: CRYPT_INTEGER_BLOB = unsafe { std::mem::zeroed() };
    let ok = unsafe { if decrypt { CryptUnprotectData(&input, std::ptr::null_mut(), std::ptr::null(), std::ptr::null(), std::ptr::null(), CRYPTPROTECT_UI_FORBIDDEN, &mut output) } else { CryptProtectData(&input, std::ptr::null(), std::ptr::null(), std::ptr::null(), std::ptr::null(), CRYPTPROTECT_UI_FORBIDDEN, &mut output) } };
    if ok == 0 { return Err("Windows не смогла защитить локальные данные".into()); }
    let bytes = unsafe { std::slice::from_raw_parts(output.pbData, output.cbData as usize).to_vec() };
    unsafe { LocalFree(output.pbData as *mut _); }
    Ok(bytes)
}
pub fn priority(high: bool) { unsafe { SetPriorityClass(GetCurrentProcess(), if high { ABOVE_NORMAL_PRIORITY_CLASS } else { NORMAL_PRIORITY_CLASS }); } }

#[derive(Clone,Copy,Debug,PartialEq,Eq)]
struct KeyCode { vk:u16, scan:u16, flags:u32 }
fn key_code(vk:u16,mapped:u32)->KeyCode {
    // Pause has an E1 sequence; consumer/media keys keep their Windows VK handling.
    if mapped&0xff==0 || mapped>>8==0xe1 || vk==0x13 || (0xa6..=0xb7).contains(&vk) {
        KeyCode{vk,scan:0,flags:0}
    }else{
        KeyCode{vk:0,scan:(mapped&0xff) as u16,flags:KEYEVENTF_SCANCODE|if mapped>>8==0xe0{KEYEVENTF_EXTENDEDKEY}else{0}}
    }
}

#[derive(Default)]
pub struct InputState { keys: HashSet<u16>, key_codes: HashMap<u16,KeyCode>, buttons: HashSet<u32>, touches:HashMap<u32,(i32,i32)> }
impl InputState {
    fn send(input: INPUT) -> Result<(), String> { if unsafe { SendInput(1, &input, size_of::<INPUT>() as i32) } != 1 { Err("Windows отклонила ввод (возможно, открыто окно администратора)".into()) } else { Ok(()) } }
    pub fn key(&mut self, vk: u16, down: bool) -> Result<(), String> {
        if vk == 0 || vk > 254 { return Err("Некорректная клавиша".into()); }
        if down && self.keys.contains(&vk) { return Ok(()) }
        let code = self.key_codes.get(&vk).copied().unwrap_or_else(|| {
            let layout=unsafe{GetKeyboardLayout(GetWindowThreadProcessId(GetForegroundWindow(),std::ptr::null_mut()))};
            let mapped=unsafe{MapVirtualKeyExW(vk as u32,MAPVK_VK_TO_VSC_EX,layout)};
            key_code(vk,mapped)
        });
        let flags=code.flags | if down {0}else{KEYEVENTF_KEYUP};
        Self::send(INPUT { r#type: INPUT_KEYBOARD, Anonymous: INPUT_0 { ki: KEYBDINPUT { wVk: code.vk, wScan: code.scan, dwFlags: flags, time: 0, dwExtraInfo: 0 } } })?;
        if down { self.keys.insert(vk); self.key_codes.insert(vk,code); } else { self.keys.remove(&vk); self.key_codes.remove(&vk); } Ok(())
    }

    pub fn mouse(&mut self, flags: u32, dx: i32, dy: i32, data: u32) -> Result<(), String> {
        Self::send(INPUT { r#type: INPUT_MOUSE, Anonymous: INPUT_0 { mi: MOUSEINPUT { dx, dy, mouseData: data, dwFlags: flags, time: 0, dwExtraInfo: 0 } } })
    }
    pub fn button(&mut self, button: u32, down: bool) -> Result<(), String> {
        let flag = match (button,down) { (0,true)=>MOUSEEVENTF_LEFTDOWN, (0,false)=>MOUSEEVENTF_LEFTUP, (1,true)=>MOUSEEVENTF_RIGHTDOWN, (1,false)=>MOUSEEVENTF_RIGHTUP,(_,true)=>MOUSEEVENTF_MIDDLEDOWN,(_,false)=>MOUSEEVENTF_MIDDLEUP };
        self.mouse(flag,0,0,0)?;
        let id = button.min(2); if down {self.buttons.insert(id);} else {self.buttons.remove(&id);} Ok(())
    }
    pub fn release(&mut self) {let _=self.touch(&serde_json::json!({"contacts":[]}),0); for key in self.keys.clone() {let _ = self.key(key,false);} for btn in self.buttons.clone() {let _ = self.button(btn,false);} }
    pub fn touch(&mut self,v:&Value,screen:usize)->Result<(),String>{
        static READY:std::sync::OnceLock<bool>=std::sync::OnceLock::new();
        if !*READY.get_or_init(||unsafe{InitializeTouchInjection(10,TOUCH_FEEDBACK_NONE)!=0}){return Err("Windows Touch Injection недоступен".into())}
        let screens=screenshots::Screen::all().map_err(|e|e.to_string())?;let info=screens.get(screen).ok_or("Монитор недоступен")?.display_info;
        let contacts=v["contacts"].as_array().ok_or("Нет контактов")?;if contacts.len()>10{return Err("Не больше 10 касаний".into())}let mut next=HashMap::new();
        for contact in contacts{let id=contact["id"].as_u64().ok_or("Нет ID касания")? as u32;if id==0||id>10{return Err("Некорректный ID касания".into())}let x=info.x+(contact["x"].as_f64().unwrap_or(0.).clamp(0.,1.)*(info.width-1) as f64) as i32;let y=info.y+(contact["y"].as_f64().unwrap_or(0.).clamp(0.,1.)*(info.height-1) as f64) as i32;next.insert(id,(x,y));}
        let mut frame=Vec::new();
        for (&id,&(x,y)) in &next{let mut point:POINTER_TOUCH_INFO=unsafe{std::mem::zeroed()};point.pointerInfo.pointerType=PT_TOUCH;point.pointerInfo.pointerId=id;point.pointerInfo.pointerFlags=POINTER_FLAG_INRANGE|POINTER_FLAG_INCONTACT|if self.touches.contains_key(&id){POINTER_FLAG_UPDATE}else{POINTER_FLAG_DOWN};point.pointerInfo.ptPixelLocation=POINT{x,y};point.touchMask=TOUCH_MASK_CONTACTAREA|TOUCH_MASK_ORIENTATION|TOUCH_MASK_PRESSURE;point.rcContact=RECT{left:x-3,top:y-3,right:x+3,bottom:y+3};point.pressure=512;point.orientation=90;frame.push(point);}
        for (&id,&(x,y)) in &self.touches{if !next.contains_key(&id){let mut point:POINTER_TOUCH_INFO=unsafe{std::mem::zeroed()};point.pointerInfo.pointerType=PT_TOUCH;point.pointerInfo.pointerId=id;point.pointerInfo.pointerFlags=POINTER_FLAG_UP;point.pointerInfo.ptPixelLocation=POINT{x,y};frame.push(point);}}
        frame.sort_by_key(|p|p.pointerInfo.pointerId);
        if !frame.is_empty()&&unsafe{InjectTouchInput(frame.len() as u32,frame.as_ptr())}==0{return Err(format!("Touch Injection: {}",std::io::Error::last_os_error()))}
        self.touches=next;Ok(())
    }
    pub fn command(&mut self, v: &Value, screen: usize) -> Result<(), String> {
        match v["op"].as_str().unwrap_or("") {
            "text" => {let text=v["text"].as_str().filter(|t|t.len()<=4096).ok_or("Слишком большой текст")?;let mut inputs=Vec::new();for unit in text.encode_utf16(){for flag in [KEYEVENTF_UNICODE,KEYEVENTF_UNICODE|KEYEVENTF_KEYUP]{let mut event:INPUT=unsafe{std::mem::zeroed()};event.r#type=INPUT_KEYBOARD;event.Anonymous.ki=KEYBDINPUT{wVk:0,wScan:unit,dwFlags:flag,time:0,dwExtraInfo:0};inputs.push(event)}}if !inputs.is_empty()&&unsafe{SendInput(inputs.len() as u32,inputs.as_ptr(),std::mem::size_of::<INPUT>() as i32)}!=inputs.len() as u32{return Err("Windows отклонила ввод. Нужны права администратора".into())}Ok(())},
            "touch" => self.touch(v,screen),
            "move" => self.mouse(MOUSEEVENTF_MOVE,v["x"].as_i64().unwrap_or(0).clamp(-2000,2000) as i32,v["y"].as_i64().unwrap_or(0).clamp(-2000,2000) as i32,0),
            "pointer" => { let screens = screenshots::Screen::all().map_err(|e|e.to_string())?; let s = screens.get(screen).ok_or("Монитор недоступен")?.display_info; let x = v["x"].as_f64().unwrap_or(0.).clamp(0.,1.); let y = v["y"].as_f64().unwrap_or(0.).clamp(0.,1.); let left=unsafe{GetSystemMetrics(SM_XVIRTUALSCREEN)}; let top=unsafe{GetSystemMetrics(SM_YVIRTUALSCREEN)}; let width=unsafe{GetSystemMetrics(SM_CXVIRTUALSCREEN)}; let height=unsafe{GetSystemMetrics(SM_CYVIRTUALSCREEN)}; self.mouse(MOUSEEVENTF_MOVE|MOUSEEVENTF_ABSOLUTE|MOUSEEVENTF_VIRTUALDESK, (((s.x-left) as f64+x*(s.width-1) as f64)*65535./(width-1).max(1) as f64) as i32, (((s.y-top) as f64+y*(s.height-1) as f64)*65535./(height-1).max(1) as f64) as i32,0) },
            "button" => self.button(v["button"].as_u64().map(|n|n.min(2) as u32).unwrap_or(if v["right"].as_bool().unwrap_or(false){1}else{0}),v["down"].as_bool().unwrap_or(false)),
            "scroll" => self.mouse(MOUSEEVENTF_WHEEL,0,0,(v["delta"].as_i64().unwrap_or(0).clamp(-1200,1200) as i32) as u32),
            "key" => self.key(v["vk"].as_u64().unwrap_or(0) as u16,v["down"].as_bool().unwrap_or(false)),
            "release" => { self.release(); Ok(()) },
            "layout" => { let id = v["id"].as_str().ok_or("Нет раскладки")?; let h = isize::from_str_radix(id,16).map_err(|e|e.to_string())?; let layouts = layout_handles(); if !layouts.contains(&(h as *mut _)) {return Err("Раскладка не установлена".into());} unsafe {PostMessageW(GetForegroundWindow(),WM_INPUTLANGCHANGEREQUEST,0,h);} Ok(()) },
            _ => Err("Неизвестная команда".into())
        }
    }
}
impl Drop for InputState { fn drop(&mut self) {self.release();} }
fn layout_handles() -> Vec<HKL> { unsafe { let n=GetKeyboardLayoutList(0,std::ptr::null_mut()); let mut v=vec![std::ptr::null_mut();n.max(0) as usize]; GetKeyboardLayoutList(n,v.as_mut_ptr()); v } }
pub fn keyboard() -> Value {
    unsafe { let thread=GetWindowThreadProcessId(GetForegroundWindow(),std::ptr::null_mut()); let current=GetKeyboardLayout(thread); let layouts:Vec<Value>=layout_handles().iter().map(|h|json!({"id":format!("{:x}",*h as usize),"language":format!("{:04X}",(*h as usize)&0xffff)})).collect(); let mut labels=serde_json::Map::new(); let state=[0u8;256]; for vk in (0x30..=0x5a).chain(0xba..=0xe2) { let mut chars=[0u16;8]; let n=ToUnicodeEx(vk,MapVirtualKeyExW(vk,MAPVK_VK_TO_VSC,current),state.as_ptr(),chars.as_mut_ptr(),8,4,current); if n>0 {labels.insert(vk.to_string(),json!(String::from_utf16_lossy(&chars[..n as usize])));} } json!({"current":format!("{:x}",current as usize),"layouts":layouts,"labels":labels}) }
}


#[cfg(test)] mod key_tests {
 use super::*;
 #[test] fn encodes_physical_keys_and_consumer_fallbacks(){
  assert_eq!(key_code(65,0x1e),KeyCode{vk:0,scan:0x1e,flags:KEYEVENTF_SCANCODE});
  assert_eq!(key_code(37,0xe04b),KeyCode{vk:0,scan:0x4b,flags:KEYEVENTF_SCANCODE|KEYEVENTF_EXTENDEDKEY});
  assert_eq!(key_code(163,0xe01d).flags,KEYEVENTF_SCANCODE|KEYEVENTF_EXTENDEDKEY);
  assert_eq!(key_code(19,0xe11d).vk,19);
  assert_eq!(key_code(179,0xe022).vk,179);
 }
 #[test] #[ignore="injects a temporary Shift hold on the current desktop"] fn holds_scan_until_release(){
  let mut input=InputState::default();
  input.key(160,true).unwrap();std::thread::sleep(std::time::Duration::from_millis(40));
  assert_ne!(unsafe{GetAsyncKeyState(160)} as u16&0x8000,0);
  let code=input.key_codes[&160];assert_eq!(code.vk,0);assert_ne!(code.scan,0);
  input.key(160,true).unwrap();assert_eq!(input.key_codes[&160],code);
  input.key(160,false).unwrap();std::thread::sleep(std::time::Duration::from_millis(20));
  assert_eq!(unsafe{GetAsyncKeyState(160)} as u16&0x8000,0);
 }
}

pub fn ui_style()->Value{
 let mut color=0u32;let mut opaque=0;
 let accent=if unsafe{windows_sys::Win32::Graphics::Dwm::DwmGetColorizationColor(&mut color,&mut opaque)}>=0{format!("#{:06x}",color&0xffffff)}else{"#737b86".into()};
 json!({"accent":accent,"computer_name":std::env::var("COMPUTERNAME").unwrap_or_else(|_|"Этот компьютер".into()),"admin":unsafe{windows_sys::Win32::UI::Shell::IsUserAnAdmin()!=0},"version":env!("CARGO_PKG_VERSION")})
}
