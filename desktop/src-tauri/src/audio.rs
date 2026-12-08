use cpal::{traits::{DeviceTrait, HostTrait, StreamTrait}, FromSample, SizedSample};
use std::{collections::VecDeque, sync::{Arc, Mutex}};

// Every packet is stereo PCM16 LE with a BE sample-rate prefix.
pub struct Loopback { _stream:cpal::Stream, packets:Arc<Mutex<VecDeque<Vec<u8>>>>, error:Arc<Mutex<Option<String>>> }
fn record<T: SizedSample>(device:&cpal::Device, config:&cpal::StreamConfig, packets:Arc<Mutex<VecDeque<Vec<u8>>>>, error:Arc<Mutex<Option<String>>>)->Result<cpal::Stream,String> where f32:FromSample<T> {
    let channels=config.channels as usize; let rate=config.sample_rate.0;
    let size=(rate/50) as usize*4; let mut pending=Vec::with_capacity(size);
    device.build_input_stream(config,move |data:&[T],_| {
        let mut q=packets.lock().unwrap();
        for frame in data.chunks_exact(channels) {
            for c in 0..2 { let value: f32=frame[c.min(channels-1)].to_sample(); pending.extend_from_slice(&((value.clamp(-1.,1.)*32767.) as i16).to_le_bytes()); }
            if pending.len()>=size {let mut packet=rate.to_be_bytes().to_vec();packet.append(&mut pending);q.push_back(packet);while q.len()>10{q.pop_front();}}
        }
    },move |e| {*error.lock().unwrap()=Some(format!("Захват звука: {e}"));},None).map_err(|e|e.to_string())
}
impl Loopback {
    pub fn start()->Result<Self,String>{
        let device=cpal::default_host().default_output_device().ok_or("Нет устройства воспроизведения Windows")?;
        let supported=device.default_output_config().map_err(|e|e.to_string())?;
        let packets=Arc::new(Mutex::new(VecDeque::new()));let error=Arc::new(Mutex::new(None));let config=supported.config();
        let stream=match supported.sample_format(){
            cpal::SampleFormat::F32=>record::<f32>(&device,&config,packets.clone(),error.clone()),
            cpal::SampleFormat::I16=>record::<i16>(&device,&config,packets.clone(),error.clone()),
            cpal::SampleFormat::U16=>record::<u16>(&device,&config,packets.clone(),error.clone()),
            _=>Err("Формат устройства звука не поддерживается".into())
        }?;stream.play().map_err(|e|e.to_string())?;Ok(Self{_stream:stream,packets,error})
    }
    pub fn pull(&self)->Result<Vec<Vec<u8>>,String>{if let Some(e)=self.error.lock().unwrap().take(){return Err(e)}let mut q=self.packets.lock().unwrap();Ok(q.drain(..).collect())}
}

pub struct Playback { _stream:cpal::Stream, samples:Arc<Mutex<VecDeque<[f32;2]>>>, error:Arc<Mutex<Option<String>>> }
fn output<T:SizedSample+FromSample<f32>>(device:&cpal::Device,config:&cpal::StreamConfig,samples:Arc<Mutex<VecDeque<[f32;2]>>>,error:Arc<Mutex<Option<String>>>)->Result<cpal::Stream,String>{
    let channels=config.channels as usize;let step=48000.0/config.sample_rate.0 as f64;let mut phase=0.;let mut current=[0.;2];let mut primed=false;
    device.build_output_stream(config,move |data:&mut[T],_|{
        let mut q=samples.lock().unwrap();if !primed&&q.len()>=1920{primed=true;current=q.pop_front().unwrap();}
        for frame in data.chunks_mut(channels){
            for(c,v)in frame.iter_mut().enumerate(){*v=T::from_sample(if primed {if c<2{current[c]}else{0.}}else{0.});}
            if primed{phase+=step;while phase>=1.{phase-=1.;if let Some(next)=q.pop_front(){current=next}else{primed=false;current=[0.;2];phase=0.;break;}}}
        }
    },move |e|{*error.lock().unwrap()=Some(format!("Воспроизведение звука: {e}"));},None).map_err(|e|e.to_string())
}
impl Playback {
    pub fn start()->Result<Self,String>{
        let device=cpal::default_host().default_output_device().ok_or("Нет устройства воспроизведения Windows")?;let supported=device.default_output_config().map_err(|e|e.to_string())?;
        let samples=Arc::new(Mutex::new(VecDeque::new()));let error=Arc::new(Mutex::new(None));let config=supported.config();
        let stream=match supported.sample_format(){cpal::SampleFormat::F32=>output::<f32>(&device,&config,samples.clone(),error.clone()),cpal::SampleFormat::I16=>output::<i16>(&device,&config,samples.clone(),error.clone()),cpal::SampleFormat::U16=>output::<u16>(&device,&config,samples.clone(),error.clone()),_=>Err("Формат устройства звука не поддерживается".into())}?;
        stream.play().map_err(|e|e.to_string())?;Ok(Self{_stream:stream,samples,error})
    }
    pub fn push(&self,pcm:&[u8])->Result<(),String>{
        if pcm.len()%4!=0||pcm.len()>38400{return Err("Некорректный аудиопакет".into())}if let Some(e)=self.error.lock().unwrap().take(){return Err(e)}
        let mut q=self.samples.lock().unwrap();for f in pcm.chunks_exact(4){q.push_back([i16::from_le_bytes([f[0],f[1]]) as f32/32768.,i16::from_le_bytes([f[2],f[3]]) as f32/32768.]);}while q.len()>11520{q.pop_front();}Ok(())
    }
}

#[cfg(test)]mod tests{use super::*;#[test]#[ignore="uses real WASAPI output"]fn wasapi_capture_and_playback(){let capture=Loopback::start().unwrap();let playback=Playback::start().unwrap();let tone:Vec<u8>=(0..48000).flat_map(|i|{let s=((i as f32*440.*std::f32::consts::TAU/48000.).sin()*3000.) as i16;[s.to_le_bytes(),s.to_le_bytes()].concat()}).collect();let mut found=false;for part in tone.chunks(3840){playback.push(part).unwrap();std::thread::sleep(std::time::Duration::from_millis(20));for p in capture.pull().unwrap(){assert!(p.len()>4);found|=p[4..].chunks_exact(2).any(|v|i16::from_le_bytes([v[0],v[1]]).abs()>100);}}assert!(found,"loopback did not receive audible PCM");}}
