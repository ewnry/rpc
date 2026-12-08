use base64::{engine::general_purpose::STANDARD, Engine};
use image::{DynamicImage, ImageOutputFormat, RgbaImage};
use serde_json::{json, Value};
use std::{io::Cursor, mem::{size_of, zeroed}, time::{Duration, Instant}};
use windows_sys::Win32::{Graphics::Gdi::*, UI::WindowsAndMessaging::*};

pub struct Tracker {
    screens: Vec<screenshots::Screen>,
    handle: usize,
    checked: Instant,
    shape: Option<Value>,
}
impl Tracker {
    pub fn new() -> Self {
        Self { screens: screenshots::Screen::all().unwrap_or_default(), handle: 0,
            checked: Instant::now() - Duration::from_secs(3), shape: None }
    }
    pub fn packet(&mut self, monitor: usize) -> Value {
        let mut packet = json!({"op":"cursor", "monitor":monitor, "visible":false});
        let Some(screen) = self.screens.get(monitor) else { return packet };
        let d = screen.display_info;
        let mut info: CURSORINFO = unsafe { zeroed() };
        info.cbSize = size_of::<CURSORINFO>() as u32;
        if unsafe { GetCursorInfo(&mut info) } == 0 || info.flags & CURSOR_SHOWING == 0 { return packet }
        let x = (info.ptScreenPos.x as f64 - d.x as f64) / d.width.max(1) as f64;
        let y = (info.ptScreenPos.y as f64 - d.y as f64) / d.height.max(1) as f64;
        packet["x"] = json!(x); packet["y"] = json!(y);
        packet["visible"] = json!((0.0..1.0).contains(&x) && (0.0..1.0).contains(&y));
        let changed = self.handle != info.hCursor as usize;
        if changed || self.checked.elapsed() > Duration::from_secs(2) {
            let shape = unsafe { capture(info.hCursor) };
            if changed || shape != self.shape { packet["shape"] = shape.clone().unwrap_or(Value::Null); }
            self.shape = shape; self.handle = info.hCursor as usize; self.checked = Instant::now();
        }
        packet
    }
}

struct Icon(ICONINFO);
impl Drop for Icon {
    fn drop(&mut self) { unsafe {
        if !self.0.hbmColor.is_null() { DeleteObject(self.0.hbmColor); }
        if !self.0.hbmMask.is_null() { DeleteObject(self.0.hbmMask); }
    }}
}
struct Dib { dc: HDC, bitmap: HBITMAP, previous: HGDIOBJ, bits: *mut u8, len: usize }
impl Dib {
    unsafe fn new(w: i32, h: i32) -> Option<Self> {
        let dc = CreateCompatibleDC(std::ptr::null_mut());
        if dc.is_null() { return None }
        let mut bmi: BITMAPINFO = zeroed();
        bmi.bmiHeader.biSize = size_of::<BITMAPINFOHEADER>() as u32;
        bmi.bmiHeader.biWidth = w; bmi.bmiHeader.biHeight = -h;
        bmi.bmiHeader.biPlanes = 1; bmi.bmiHeader.biBitCount = 32; bmi.bmiHeader.biCompression = BI_RGB;
        let mut bits = std::ptr::null_mut();
        let bitmap = CreateDIBSection(dc, &bmi, DIB_RGB_COLORS, &mut bits, std::ptr::null_mut(), 0);
        if bitmap.is_null() { DeleteDC(dc); return None }
        let previous = SelectObject(dc, bitmap);
        Some(Self { dc, bitmap, previous, bits: bits.cast(), len: w as usize * h as usize * 4 })
    }
    unsafe fn render(&self, cursor: HCURSOR, w: i32, h: i32, background: u8) -> Option<Vec<u8>> {
        std::ptr::write_bytes(self.bits, background, self.len);
        if DrawIconEx(self.dc, 0, 0, cursor, w, h, 0, std::ptr::null_mut(), DI_NORMAL) == 0 { return None }
        GdiFlush();
        Some(std::slice::from_raw_parts(self.bits, self.len).to_vec())
    }
}
impl Drop for Dib {
    fn drop(&mut self) { unsafe { SelectObject(self.dc, self.previous); DeleteObject(self.bitmap); DeleteDC(self.dc); } }
}

// Two backgrounds recover straight alpha for both ARGB and classic masked cursors.
fn rgba_from_backgrounds(black: &[u8], white: &[u8]) -> Vec<u8> {
    black.chunks_exact(4).zip(white.chunks_exact(4)).flat_map(|(b,w)| {
        let transmission = (0..3).map(|i| w[i].saturating_sub(b[i])).max().unwrap_or(255);
        let a = 255 - transmission;
        let channel = |i: usize| if a == 0 { 0 } else { ((b[i] as u32 * 255 + a as u32 / 2) / a as u32).min(255) as u8 };
        [channel(2), channel(1), channel(0), a]
    }).collect()
}
unsafe fn capture(cursor: HCURSOR) -> Option<Value> {
    let mut info: ICONINFO = zeroed();
    if GetIconInfo(cursor, &mut info) == 0 { return None }
    let icon = Icon(info);
    let color = !icon.0.hbmColor.is_null();
    let bitmap = if color { icon.0.hbmColor } else { icon.0.hbmMask };
    let mut object: BITMAP = zeroed();
    if GetObjectW(bitmap, size_of::<BITMAP>() as i32, (&mut object as *mut BITMAP).cast()) == 0 { return None }
    let w = object.bmWidth; let h = if color { object.bmHeight } else { object.bmHeight / 2 };
    if !(1..=512).contains(&w) || !(1..=512).contains(&h) { return None }
    let dib = Dib::new(w,h)?;
    let rgba = rgba_from_backgrounds(&dib.render(cursor,w,h,0)?, &dib.render(cursor,w,h,255)?);
    let image = RgbaImage::from_raw(w as u32, h as u32, rgba)?;
    let mut left = w as u32; let mut top = h as u32; let mut right = 0; let mut bottom = 0;
    for (x,y,p) in image.enumerate_pixels() {
        if p[3] > 0 { left=left.min(x); top=top.min(y); right=right.max(x+1); bottom=bottom.max(y+1); }
    }
    if right <= left || bottom <= top { return None }
    let cropped = image::imageops::crop_imm(&image,left,top,right-left,bottom-top).to_image();
    let mut bytes = Cursor::new(Vec::new());
    DynamicImage::ImageRgba8(cropped).write_to(&mut bytes, ImageOutputFormat::Png).ok()?;
    Some(json!({"png":STANDARD.encode(bytes.into_inner()),"width":right-left,"height":bottom-top,
        "hotX":icon.0.xHotspot as i32-left as i32,"hotY":icon.0.yHotspot as i32-top as i32}))
}

#[cfg(test)] mod tests {
    use super::*;
    #[test] fn restores_transparency_and_color() {
        assert_eq!(rgba_from_backgrounds(&[0,0,0,0, 0,0,128,0, 0,0,0,0], &[255,255,255,0, 127,127,255,0, 0,0,0,0]),
            vec![0,0,0,0, 255,0,0,128, 0,0,0,255]);
    }
    #[test] #[ignore = "reads the current Windows cursor"] fn captures_windows_asset() {
        let mut info: CURSORINFO = unsafe { zeroed() }; info.cbSize=size_of::<CURSORINFO>() as u32;
        assert_ne!(unsafe{GetCursorInfo(&mut info)},0);
        let shape=unsafe{capture(info.hCursor)}.expect("current cursor bitmap");
        let bytes=STANDARD.decode(shape["png"].as_str().unwrap()).unwrap();
        let image=image::load_from_memory(&bytes).unwrap().to_rgba8();
        assert_eq!(image.width() as u64,shape["width"].as_u64().unwrap());
        assert!(image.pixels().any(|p|p[3]>0));
        if let Ok(path)=std::env::var("RPC_CURSOR_TEST_PNG") { std::fs::write(path,bytes).unwrap(); }
    }
}
