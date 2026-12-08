// Development-only data. Vite removes this import from production builds.
const state = {
  running: true, connected: 'Телефон Android', error: null, pairing: false,
  settings: {host:'192.168.1.20',host_interface:'Wi-Fi',port:48721,fps:60,quality:75,width:1920,monitor:0,
    mouse:true,keyboard:true,screen:true,files:true,processes:false,camera:false,startup:true,above_normal:false},
  interfaces:[{name:'Wi-Fi',ip:'192.168.1.20',mask:'255.255.255.0'},{name:'Ethernet',ip:'192.168.10.5',mask:'255.255.255.0'}],
  monitors:['Экран 1 · 1920 × 1080','Экран 2 · 1920 × 1080'],
  devices:[['preview-phone','Телефон Android'],['preview-tablet','Планшет']],
};
const params=new URLSearchParams(location.search);
if(params.has('empty')){state.connected=null;state.devices=[];}
if(params.has('stopped')){state.running=false;state.connected=null;}
if(params.has('error')) state.error='Session read: Соединение было прервано удалённым устройством (os error 10054)';
const calls=[];
export async function request(command,args={}) {
  calls.push({command,args});
  await new Promise(resolve=>setTimeout(resolve,70));
  switch(command) {
    case 'set_device_admin':state.device_admin??={};state.device_admin[args.id]=args.allowed;return;
    case 'wake_status':return {name:'Ethernet',description:'Сетевой адаптер',support:'supported',magic:'Disabled',board:'Материнская плата',fastStartup:true};
    case 'configure_wake':return {status:{name:'Ethernet',support:'supported',magic:'Enabled',board:'Материнская плата'}};
    case 'get_state': return structuredClone(state);
    case 'get_ui_style': return {accent:'#5865a8',computer_name:'Рабочий компьютер',admin:false,version:'0.27.0'};
    case 'start_server': state.running=true; return;
    case 'stop_server': state.running=false;state.connected=null;state.pairing=false;return;
    case 'disconnect_device': state.connected=null;return;
    case 'clear_event': state.error=null;return;
    case 'save_settings':
      if(params.has('save-error'))throw new Error('Проверочная ошибка сохранения настроек');
      if(state.running)throw new Error('Остановите сервер перед изменением настроек');
      state.settings=structuredClone(args.settings);return;
    case 'revoke_device':state.devices=state.devices.filter(([id])=>id!==args.id);state.connected=null;return;
    case 'open_pairing':state.pairing=true;return {uri:'rpc://'+btoa(JSON.stringify({v:1,host:'192.168.1.20',port:48721,pin:'preview',token:'preview'})),seconds:params.has('expired')?1:120};
    case 'close_pairing':state.pairing=false;return;
    case 'open_phone_view':return;
    default:throw new Error(`Неизвестная команда предварительного просмотра: ${command}`);
  }
}
window.__RPC_PREVIEW__={state,calls};
