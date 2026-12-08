use serde_json::{json,Value};
use windows::{ApplicationModel::DataTransfer::*,Storage::Streams::*,Win32::System::Com::*,core::HSTRING};
use windows::core::Interface;
use base64::{Engine,engine::general_purpose::STANDARD};
fn err(e:windows::core::Error)->String{e.to_string()}
fn pump(){unsafe{use windows_sys::Win32::UI::WindowsAndMessaging::*;let mut message:MSG=std::mem::zeroed();while PeekMessageW(&mut message,std::ptr::null_mut(),0,0,PM_REMOVE)!=0{TranslateMessage(&message);DispatchMessageW(&message);}}}
fn wait<T:windows::core::RuntimeType>(operation:windows::Foundation::IAsyncOperation<T>)->Result<T,String>{let started=std::time::Instant::now();while operation.Status().map_err(err)?==windows::Foundation::AsyncStatus::Started{if started.elapsed()>std::time::Duration::from_secs(3){return Err("Windows долго обрабатывает содержимое буфера. Повторите попытку.".into())}pump();std::thread::sleep(std::time::Duration::from_millis(2));}operation.get().map_err(err)}
fn items()->Result<Vec<ClipboardHistoryItem>,String>{
 let result=wait(Clipboard::GetHistoryItemsAsync().map_err(err)?)?;
 if result.Status().map_err(err)?!=ClipboardHistoryItemsResultStatus::Success{return Err("Windows не разрешила прочитать историю буфера. Проверьте её включение в параметрах Windows.".into())}
 let list=result.Items().map_err(err)?;let mut out=Vec::new();for i in 0..list.Size().map_err(err)?.min(25){out.push(list.GetAt(i).map_err(err)?)}Ok(out)
}
fn describe(id:&str,data:&DataPackageView)->Result<Value,String>{
 let text=if data.Contains(&StandardDataFormats::Text().map_err(err)?).map_err(err)?{Some(wait(data.GetTextAsync().map_err(err)?)?.to_string())}else{None};
 let image=data.Contains(&StandardDataFormats::Bitmap().map_err(err)?).map_err(err)?;
 Ok(json!({"id":id,"kind":if text.is_some(){"text"}else if image{"image"}else{"other"},"text":text.map(|t|t.chars().take(32768).collect::<String>())}))
}
fn image(data:&DataPackageView,preview:bool)->Result<Value,String>{
 let stream=wait(wait(data.GetBitmapAsync().map_err(err)?)?.OpenReadAsync().map_err(err)?)?;
 let size=stream.Size().map_err(err)?;if size>16_000_000{return Err("Изображение слишком большое для буфера RPC (16 МБ). Передайте его как файл.".into())}
 let reader=DataReader::CreateDataReader(&stream).map_err(err)?;wait::<u32>(reader.LoadAsync(size as u32).map_err(err)?.cast().map_err(err)?)?;let mut bytes=vec![0;size as usize];reader.ReadBytes(&mut bytes).map_err(err)?;
 let mut bitmap=image::load_from_memory(&bytes).map_err(|e|e.to_string())?;if preview{bitmap=bitmap.thumbnail(384,384)};let mut output=std::io::Cursor::new(Vec::new());bitmap.write_to(&mut output,if preview{image::ImageOutputFormat::Jpeg(78)}else{image::ImageOutputFormat::Png}).map_err(|e|e.to_string())?;
 if output.get_ref().len()>8_000_000{return Err("Изображение слишком большое. Передайте его как файл.".into())}Ok(json!({"kind":"image","image":STANDARD.encode(output.into_inner())}))
}
fn execute_inner(v:&Value)->Result<Value,String>{
 match v["op"].as_str().unwrap_or(""){
 "clipboard_history"=>{let enabled=Clipboard::IsHistoryEnabled().map_err(err)?;let mut result=Vec::new();let mut warning=None;
  match items(){Ok(history)=>for item in history{if let (Ok(id),Ok(data))=(item.Id(),item.Content()){if let Ok(entry)=describe(&id.to_string(),&data){result.push(entry)}}},Err(e)=>warning=Some(e)}
  if let Ok(data)=Clipboard::GetContent(){if let Ok(current)=describe("current",&data){if current["kind"]!="other"&&!result.iter().any(|entry|entry["kind"]=="text"&&entry["text"]==current["text"]){result.insert(0,current)}}}
  Ok(json!({"enabled":enabled,"entries":result,"warning":warning}))},
 "clipboard_read"|"clipboard_preview"=>{let id=v["id"].as_str().unwrap_or("current");let data=if id=="current"{Clipboard::GetContent().map_err(err)?}else{items()?.into_iter().find(|i|i.Id().is_ok_and(|x|x.to_string()==id)).ok_or("Этого элемента уже нет в истории Windows")?.Content().map_err(err)?};let entry=describe(id,&data)?;if entry["kind"]=="image"{image(&data,v["op"]=="clipboard_preview")}else{Ok(entry)}},
 "clipboard_write"=>{let package=DataPackage::new().map_err(err)?;
  if let Some(text)=v["text"].as_str(){if text.len()>100_000{return Err("Текст слишком большой (100 КБ)".into())}package.SetText(&HSTRING::from(text)).map_err(err)?;}
  else if let Some(encoded)=v["image"].as_str(){if encoded.len()>10_700_000{return Err("Изображение слишком большое".into())}let bytes=STANDARD.decode(encoded).map_err(|_|"Некорректное изображение")?;let decoded=image::load_from_memory(&bytes).map_err(|_|"Некорректное изображение")?;if decoded.width()>4096||decoded.height()>4096{return Err("Изображение больше 4096 пикселей".into())}
   let stream=InMemoryRandomAccessStream::new().map_err(err)?;let writer=DataWriter::CreateDataWriter(&stream).map_err(err)?;writer.WriteBytes(&bytes).map_err(err)?;wait::<u32>(writer.StoreAsync().map_err(err)?.cast().map_err(err)?)?;writer.DetachStream().map_err(err)?;stream.Seek(0).map_err(err)?;package.SetBitmap(&RandomAccessStreamReference::CreateFromStream(&stream).map_err(err)?).map_err(err)?;
  }else{return Err("Нет содержимого буфера".into())}
  Clipboard::SetContent(&package).map_err(err)?;Clipboard::Flush().map_err(err)?;Ok(json!({"ok":true}))},
 "clipboard_settings"=>{use std::os::windows::process::CommandExt;std::process::Command::new("powershell.exe").args(["-NoProfile","-Command","Start-Process 'ms-settings:clipboard'"]).creation_flags(0x08000000).spawn().map_err(|e|e.to_string())?;Ok(json!({"ok":true}))},
 _=>Err("Неизвестное действие буфера".into())
 }
}
type Work=(Value,std::sync::mpsc::SyncSender<Result<Value,String>>);
static WORKER:std::sync::OnceLock<std::sync::mpsc::SyncSender<Work>>=std::sync::OnceLock::new();
pub fn execute(v:&Value)->Result<Value,String>{
 let worker=WORKER.get_or_init(||{let(sender,receiver)=std::sync::mpsc::sync_channel::<Work>(1);std::thread::spawn(move||{let initialized=unsafe{CoInitializeEx(None,COINIT_APARTMENTTHREADED)}.ok().map_err(err);loop{pump();match receiver.recv_timeout(std::time::Duration::from_millis(10)){Ok((request,reply))=>{let result=match &initialized{Ok(())=>execute_inner(&request),Err(e)=>Err(e.clone())};let _=reply.send(result);},Err(std::sync::mpsc::RecvTimeoutError::Timeout)=>{},Err(_)=>break}}if initialized.is_ok(){unsafe{CoUninitialize()}}});sender});
 let(sender,receiver)=std::sync::mpsc::sync_channel(1);worker.try_send((v.clone(),sender)).map_err(|_|"Windows ещё обрабатывает буфер. Повторите попытку.".to_string())?;
 receiver.recv_timeout(std::time::Duration::from_secs(5)).map_err(|_|"Windows не ответила на запрос буфера обмена. Попробуйте позже.".to_string())?
}

#[cfg(test)]mod tests{#[test]#[ignore="reads clipboard metadata on the real desktop without printing contents"]fn reads_history_on_desktop(){let result=super::execute(&serde_json::json!({"op":"clipboard_history"})).unwrap();assert!(result["entries"].is_array());assert!(result["enabled"].is_boolean());if result["enabled"]==true{assert!(result["warning"].is_null());}for entry in result["entries"].as_array().unwrap().iter().filter(|e|e["kind"]=="image").take(2){let image=super::execute(&serde_json::json!({"op":"clipboard_preview","id":entry["id"]})).unwrap();assert!(image["image"].as_str().unwrap().len()>50);}}}
