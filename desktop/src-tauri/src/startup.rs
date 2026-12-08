use std::{os::windows::process::CommandExt,process::Command};
pub fn configure(enabled:bool)->Result<(),String>{
    let script=r#"
$ErrorActionPreference='Stop'
$name='RPC Remote Portable Controller'
if($env:RPC_STARTUP_ENABLED -eq '1') {
  $identity=[Security.Principal.WindowsIdentity]::GetCurrent()
  $sid=$identity.User.Value
  $admin=([Security.Principal.WindowsPrincipal]$identity).IsInRole([Security.Principal.WindowsBuiltInRole]::Administrator)
  if(!$admin){throw 'RPC должен быть запущен от имени администратора'}
  $level='Highest'
  $action=New-ScheduledTaskAction -Execute $env:RPC_STARTUP_EXE -Argument '--tray' -WorkingDirectory (Split-Path -LiteralPath $env:RPC_STARTUP_EXE)
  $trigger=New-ScheduledTaskTrigger -AtLogOn -User $sid
  $trigger.Delay='PT10S'
  $principal=New-ScheduledTaskPrincipal -UserId $sid -LogonType Interactive -RunLevel $level
  $settings=New-ScheduledTaskSettingsSet -AllowStartIfOnBatteries -DontStopIfGoingOnBatteries -StartWhenAvailable -MultipleInstances IgnoreNew -ExecutionTimeLimit ([TimeSpan]::Zero) -RestartCount 3 -RestartInterval (New-TimeSpan -Minutes 1)
  Register-ScheduledTask -TaskName $name -Action $action -Trigger $trigger -Principal $principal -Settings $settings -Description 'RPC: запуск в трее после входа в Windows. Отключается в настройках RPC.' -Force | Out-Null
  $task=Get-ScheduledTask -TaskName $name
  if($task.Actions.Execute -ne $env:RPC_STARTUP_EXE -or $task.State -eq 'Disabled' -or $task.Principal.RunLevel -ne 'Highest'){throw 'Не удалось проверить задачу автозапуска'}
} else {
  Get-ScheduledTask -TaskName $name -ErrorAction SilentlyContinue | Unregister-ScheduledTask -Confirm:$false
}
"#;
    let result=Command::new("powershell.exe").args(["-NoProfile","-NonInteractive","-Command",script]).env("RPC_STARTUP_ENABLED",if enabled{"1"}else{"0"}).env("RPC_STARTUP_EXE",std::env::current_exe().map_err(|e|e.to_string())?).creation_flags(0x08000000).output().map_err(|e|e.to_string())?;
    if !result.status.success(){return Err(format!("Не удалось изменить автозапуск. Запустите RPC от администратора и повторите. {}",String::from_utf8_lossy(&result.stderr)))}Ok(())
}
