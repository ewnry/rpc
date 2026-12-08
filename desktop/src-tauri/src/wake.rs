use serde_json::{json,Value};
use std::{path::Path,process::{Command,Stdio},os::windows::process::CommandExt,io::Read,time::{Instant,Duration}};
const INFO:&str=r#"
$ErrorActionPreference='Stop';[Console]::OutputEncoding=[Text.UTF8Encoding]::new($false)
$ip=Get-NetIPAddress -AddressFamily IPv4 -IPAddress $env:RPC_WAKE_IP -ErrorAction Stop | Select-Object -First 1
$a=Get-NetAdapter -InterfaceIndex $ip.InterfaceIndex
$pm=Get-NetAdapterPowerManagement -Name $a.Name -ErrorAction SilentlyContinue
$properties=@(Get-NetAdapterAdvancedProperty -Name $a.Name -ErrorAction SilentlyContinue | Where-Object RegistryKeyword -Match 'Wake|Wol')
$capability=if($pm){[string]$pm.WakeOnMagicPacket}else{'Unknown'}
$recognized=@($properties | Where-Object RegistryKeyword -EQ '*WakeOnMagicPacket')
$supported=if($capability -eq 'Unsupported'){'unsupported'}elseif($capability -in @('Enabled','Disabled') -or $recognized.Count -gt 0){'supported'}else{'unknown'}
$armed=@(powercfg /devicequery wake_armed);$programmed=($armed -contains $a.InterfaceDescription)
$fast=(Get-ItemProperty 'HKLM:\SYSTEM\CurrentControlSet\Control\Session Manager\Power' -Name HiberbootEnabled -ErrorAction SilentlyContinue).HiberbootEnabled
$board=Get-CimInstance Win32_BaseBoard -ErrorAction SilentlyContinue
[pscustomobject]@{name=$a.Name;description=$a.InterfaceDescription;mac=$a.MacAddress;ip=$ip.IPAddress;prefix=$ip.PrefixLength;support=$supported;magic=$capability;armed=$programmed;physical=[bool]$a.HardwareInterface;fastStartup=($fast -eq 1);board=([string]$board.Manufacturer+' '+[string]$board.Product);bios='unknown';properties=@($properties | ForEach-Object {[pscustomobject]@{key=$_.RegistryKeyword;value=$_.RegistryValue;label=$_.DisplayName}})} | ConvertTo-Json -Depth 6 -Compress
"#;
const CONFIG:&str=r#"
$ErrorActionPreference='Stop';[Console]::OutputEncoding=[Text.UTF8Encoding]::new($false)
$admin=([Security.Principal.WindowsPrincipal][Security.Principal.WindowsIdentity]::GetCurrent()).IsInRole([Security.Principal.WindowsBuiltInRole]::Administrator)
if(!$admin){throw 'os error 5: запустите RPC от имени администратора'}
$ip=Get-NetIPAddress -AddressFamily IPv4 -IPAddress $env:RPC_WAKE_IP | Select-Object -First 1
$a=Get-NetAdapter -InterfaceIndex $ip.InterfaceIndex
$pm=Get-NetAdapterPowerManagement -Name $a.Name -ErrorAction SilentlyContinue
$prop=Get-NetAdapterAdvancedProperty -Name $a.Name -RegistryKeyword '*WakeOnMagicPacket' -ErrorAction SilentlyContinue
if(!$pm -and !$prop){throw 'Драйвер не сообщает о поддержке Wake-on-LAN. Автоматическая настройка недоступна.'}
if($pm -and [string]$pm.WakeOnMagicPacket -eq 'Unsupported' -and !$prop){throw 'Этот адаптер не поддерживает Wake-on-LAN'}
$backup=[pscustomobject]@{name=$a.Name;description=$a.InterfaceDescription;magic=if($pm){[string]$pm.WakeOnMagicPacket}else{'Unknown'};property=if($prop){$prop.RegistryValue}else{$null};armed=@(powercfg /devicequery wake_armed) -contains $a.InterfaceDescription}
$backup | ConvertTo-Json -Depth 4 | Set-Content -LiteralPath $env:RPC_WAKE_BACKUP -Encoding UTF8
$messages=@()
if($prop){try{Set-NetAdapterAdvancedProperty -Name $a.Name -RegistryKeyword '*WakeOnMagicPacket' -RegistryValue 1 -NoRestart;$messages+='magic-property'}catch{$messages+=$_.Exception.Message}}
if($pm -and [string]$pm.WakeOnMagicPacket -ne 'Unsupported'){try{Enable-NetAdapterPowerManagement -Name $a.Name -WakeOnMagicPacket -NoRestart;$messages+='magic-power'}catch{$messages+=$_.Exception.Message}}
powercfg /deviceenablewake $a.InterfaceDescription 2>&1 | Out-Null
[pscustomobject]@{ok=$true;messages=$messages;restartMayBeNeeded=$true;bios='unknown'}|ConvertTo-Json -Depth 4 -Compress
"#;
fn run(script:&str,ip:&str,backup:&Path)->Result<Value,String>{
 let wrapped=format!("try {{ {script} }} catch {{ [Console]::Error.WriteLine($_.Exception.Message); exit 1 }}");
 let mut child=Command::new("powershell.exe").args(["-NoProfile","-NonInteractive","-Command",&wrapped]).env("RPC_WAKE_IP",ip).env("RPC_WAKE_BACKUP",backup).creation_flags(0x08000000).stdout(Stdio::piped()).stderr(Stdio::piped()).spawn().map_err(|e|e.to_string())?;
 let out=child.stdout.take().unwrap();let err=child.stderr.take().unwrap();let output=std::thread::spawn(move||{let mut b=Vec::new();let _=out.take(1_000_000).read_to_end(&mut b);b});let errors=std::thread::spawn(move||{let mut b=Vec::new();let _=err.take(100_000).read_to_end(&mut b);b});let start=Instant::now();let status=loop{if let Some(exit)=child.try_wait().map_err(|e|e.to_string())?{break exit}if start.elapsed()>Duration::from_secs(18){let _=child.kill();let _=child.wait();return Err("Проверка сетевого адаптера заняла слишком много времени".into())}std::thread::sleep(Duration::from_millis(20));};
 let out=output.join().unwrap_or_default();let err=errors.join().unwrap_or_default();if !status.success(){return Err(String::from_utf8_lossy(&err).to_string())}serde_json::from_slice(&out).map_err(|e|format!("Не удалось прочитать ответ сетевого адаптера: {e}"))
}
pub fn execute(v:&Value,ip:&str,dir:&Path)->Result<Value,String>{match v["op"].as_str().unwrap_or(""){"wake_info"=>run(INFO,ip,&dir.join("wake-backup.json")),"wake_configure"=>{if v["confirm"]!=true{return Err("Подтвердите настройку Wake-on-LAN".into())}let result=run(CONFIG,ip,&dir.join("wake-backup.json"))?;let status=run(INFO,ip,&dir.join("wake-backup.json"))?;crate::atomic_write(&dir.join("wake-status.json"),&serde_json::to_vec(&status).map_err(|e|e.to_string())?)?;Ok(json!({"configuration":result,"status":status}))},_=>Err("Неизвестное действие Wake-on-LAN".into())}}
#[cfg(test)]mod tests{#[test]#[ignore="queries the real adapter, changes no settings"]fn detects_real_adapter(){let interface=crate::interfaces().into_iter().find(|i|i.ip.starts_with("192.168.")).unwrap();let result=super::execute(&serde_json::json!({"op":"wake_info"}),&interface.ip,&std::env::temp_dir()).unwrap();assert!(result["mac"].is_string());assert!(["supported","unsupported","unknown"].contains(&result["support"].as_str().unwrap()));}}

pub fn network_info(ip:&str,dir:&Path)->Value{
 use network_interface::{NetworkInterface,NetworkInterfaceConfig,Addr};
 let saved=std::fs::read(dir.join("wake-status.json")).ok().and_then(|b|serde_json::from_slice::<Value>(&b).ok());
 for interface in NetworkInterface::show().unwrap_or_default(){for address in &interface.addr{if let Addr::V4(v)=address{if v.ip.to_string()==ip{let support=saved.as_ref().filter(|s|s["mac"].as_str()==interface.mac_addr.as_deref()).and_then(|s|s["support"].as_str()).unwrap_or("unknown");return json!({"mac":interface.mac_addr,"ip":ip,"prefix":v.netmask.map(|m|u32::from(m).count_ones()).unwrap_or(24),"support":support})}}}}
 Value::Null
}
