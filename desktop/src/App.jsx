import React, {useCallback,useEffect,useMemo,useRef,useState} from 'react';
import {createRoot} from 'react-dom/client';
import {
  FluentProvider, Button, Switch, Dropdown, Option, Input, Slider, Field, TabList, Tab,
  Dialog,DialogSurface,DialogBody,DialogTitle,DialogContent,DialogActions,
  Toaster,Toast,ToastTitle,ToastBody,useToastController,useId,
  Popover,PopoverTrigger,PopoverSurface,Tooltip,Spinner,Badge,ProgressBar,
  MessageBar,MessageBarBody,MessageBarTitle,MessageBarActions,
} from '@fluentui/react-components';
import {
  Desktop24Regular,Phone24Regular,Settings24Regular,ShieldCheckmark24Regular,
  Link24Regular,LinkDismiss24Regular,QrCode24Regular,Copy20Regular,Dismiss20Regular,
  Info20Regular,Alert24Regular,ArrowClockwise20Regular,Keyboard24Regular,Cursor24Regular,
  Folder24Regular,Apps24Regular,Camera24Regular,Power24Regular,Wifi124Regular,
  ChevronRight20Regular,DesktopArrowRight24Regular,Checkmark20Regular,
} from '@fluentui/react-icons';
import QRCode from 'qrcode';
import {request,windowTheme,isPreview} from './api';
import {makeTheme,preference,persist} from './theme';
import './style.css';

const navigation=[['connection','Подключение',Desktop24Regular],['devices','Устройства',Phone24Regular],['settings','Настройки',Settings24Regular]];
const sections=[['network','Сеть'],['stream','Экран'],['access','Доступ'],['startup','Запуск'],['wake','Пробуждение'],['appearance','Оформление']];
const permissions=[
  ['mouse','Мышь','Тачпад, кнопки и прокрутка',Cursor24Regular],
  ['keyboard','Клавиатура','Клавиши Windows и переключение языка',Keyboard24Regular],
  ['screen','Экран','Просмотр экрана и передача звука',Desktop24Regular],
  ['files','Файлы','Просмотр дисков и передача файлов',Folder24Regular],
  ['processes','Процессы','Просмотр, переключение и завершение',Apps24Regular],
  ['camera','Камера','Трансляция веб-камеры компьютера',Camera24Regular],
];
const clone=value=>structuredClone(value);
const detailsOf=error=>typeof error==='string'?error:error?.message??String(error);

function App(){
  const [appearance,setAppearance]=useState(()=>preference('rpc.desktop.theme','system'));
  const [systemDark,setSystemDark]=useState(()=>matchMedia('(prefers-color-scheme: dark)').matches);
  const [meta,setMeta]=useState({accent:null,computer_name:'Этот компьютер',version:'',admin:false});
  const dark=appearance==='dark'||(appearance==='system'&&systemDark);
  const theme=useMemo(()=>makeTheme(dark,meta.accent),[dark,meta.accent]);
  useEffect(()=>{
    const query=matchMedia('(prefers-color-scheme: dark)');const change=e=>setSystemDark(e.matches);
    query.addEventListener('change',change);return()=>query.removeEventListener('change',change);
  },[]);
  useEffect(()=>{
    document.documentElement.dataset.theme=dark?'dark':'light';
    document.documentElement.style.setProperty('--app-accent',theme.colorBrandBackground);
    persist('rpc.desktop.theme',appearance);windowTheme(appearance).catch(()=>{});
  },[appearance,dark,theme]);
  return <FluentProvider theme={theme} className="fluent-root"><Controller {...{meta,setMeta,appearance,setAppearance}}/></FluentProvider>;
}

function Controller({meta,setMeta,appearance,setAppearance}){
  const [state,setState]=useState(null);const [bootError,setBootError]=useState('');
  const [page,setPage]=useState('connection');const [section,setSection]=useState('network');
  const [draft,setDraft]=useState(null);const [busy,setBusy]=useState(false);const busyRef=useRef(false);
  const [dialog,setDialog]=useState(null);const decision=useRef(null);
  const [pair,setPair]=useState(null);const pairRef=useRef(null);
  const [events,setEvents]=useState([]);const lastError=useRef(null);const initial=useRef(true);
  const toasterId=useId('rpc-notifications');const {dispatchToast}=useToastController(toasterId);
  const dirty=!!draft&&JSON.stringify(draft)!==JSON.stringify(state?.settings);
  const settings=draft??state?.settings;

  const notify=useCallback((title,body='',intent='success')=>{
    setEvents(previous=>[{id:crypto.randomUUID(),title,body,intent,time:Date.now()},...previous].slice(0,20));
    dispatchToast(<Toast><ToastTitle>{title}</ToastTitle>{body&&<ToastBody>{body}</ToastBody>}</Toast>,{intent,timeout:intent==='error'?10000:5000});
  },[dispatchToast]);
  const confirm=options=>new Promise(resolve=>{
    decision.current?.(false);decision.current=resolve;setDialog({kind:'confirm',...options});
  });
  const dismissDialog=value=>{setDialog(null);decision.current?.(value);decision.current=null;};
  const showError=(title,error)=>{
    const detail=detailsOf(error);
    setDialog({kind:'error',title,detail,description:'Попробуйте ещё раз. Если ошибка повторится, скопируйте подробности.'});
    setEvents(previous=>[{id:crypto.randomUUID(),title,body:detail,intent:'error',time:Date.now()},...previous].slice(0,20));
  };
  const refresh=useCallback(async()=>{
    const next=await request('get_state');
    setState(previous=>JSON.stringify(previous)===JSON.stringify(next)?previous:next);setBootError('');return next;
  },[]);
  useEffect(()=>{
    let stopped=false,timer,turn=0;
    async function poll(){
      try{
        if(!busyRef.current)await refresh();
        if(turn++%10===0){const info=await request('get_ui_style');if(!stopped)setMeta(info);}
      }catch(error){if(!stopped)setBootError(detailsOf(error));}
      if(!stopped)timer=setTimeout(poll,1200);
    }
    poll();return()=>{stopped=true;clearTimeout(timer);};
  },[refresh,setMeta]);
  useEffect(()=>{
    if(!state)return;
    if(!initial.current&&state.error&&state.error!==lastError.current)notify('Событие подключения','Подробности доступны на главной.','warning');
    lastError.current=state.error;initial.current=false;
    const pairing=pairRef.current;
    if(pairing){
      if(state.pairing===true)pairing.seen=true;
      if(pairing.seen&&state.pairing===false&&Date.now()<pairing.deadline&&state.running){
        pairRef.current=null;setPair(null);notify('Устройство подключено','Теперь можно управлять компьютером с телефона.');
      }
    }
  },[state,notify]);
  const run=async(title,action)=>{
    if(busyRef.current)return;
    busyRef.current=true;setBusy(true);
    try{await action();await refresh();}catch(error){showError(title,error);}
    finally{busyRef.current=false;setBusy(false);}
  };
  const navigate=async(target,nextSection)=>{
    if(target!==page&&dirty){
      if(!await confirm({title:'Есть несохранённые изменения',description:'Сохраните настройки перед переходом или отмените изменения.',accept:'Не сохранять'}))return;
      setDraft(null);
    }
    setPage(target);if(nextSection)setSection(nextSection);
  };
  useEffect(()=>{
    const shortcut=e=>{if(e.ctrlKey&&e.key===','){e.preventDefault();navigate('settings');}};
    document.addEventListener('keydown',shortcut);return()=>document.removeEventListener('keydown',shortcut);
  });
  const copy=async(value,label='Скопировано')=>{
    try{await navigator.clipboard.writeText(value);notify(label);}catch(error){showError('Не удалось скопировать',error);}
  };
  const change=(key,value)=>setDraft(previous=>({...clone(previous??state.settings),[key]:value}));
  const server=async()=>{
    if(state.running&&state.connected&&!await confirm({title:'Остановить доступ к компьютеру?',description:`Подключение «${state.connected}» будет завершено. Вы сможете включить доступ в любой момент.`,accept:'Остановить',destructive:true}))return;
    const stopping=state.running;
    run('Не удалось изменить состояние доступа',async()=>{await request(stopping?'stop_server':'start_server');notify(stopping?'Доступ остановлен':'Доступ включён');});
  };
  const disconnect=async()=>{
    if(!await confirm({title:'Отключить телефон?',description:'Сопряжение сохранится. Телефон сможет подключиться повторно.',accept:'Отключить'}))return;
    run('Не удалось отключить телефон',async()=>{await request('disconnect_device');notify('Телефон отключён');});
  };
  const revoke=async(id,name)=>{
    if(!await confirm({title:`Отозвать доступ «${name}»?`,description:'Текущее подключение будет завершено. Для повторного доступа потребуется новый QR-код.',accept:'Отозвать доступ',destructive:true}))return;
    run('Не удалось отозвать доступ',async()=>{await request('revoke_device',{id});notify('Доступ устройства отозван');});
  };
  const deviceAdmin=async(id,name,allowed)=>{
    if(!await confirm({title:allowed?'Разрешить административные действия?':'Отключить административные действия?',description:allowed?`«${name}» сможет управлять повышенными окнами, изменять файлы и завершать процессы.`:'Для применения ограничения текущее подключение завершится.',accept:allowed?'Разрешить':'Отключить'}))return;
    run('Не удалось изменить разрешение',async()=>{await request('set_device_admin',{id,allowed});notify('Разрешение изменено');});
  };
  const openPair=()=>run('Не удалось открыть сопряжение',async()=>{
    const data=await request('open_pairing');const value={...data,deadline:Date.now()+data.seconds*1000,seen:false};
    pairRef.current=value;setPair(value);
  });
  const closePair=()=>{
    pairRef.current=null;setPair(null);request('close_pairing').catch(error=>notify('Не удалось закрыть сопряжение',detailsOf(error),'error'));
  };
  const expirePair=()=>{pairRef.current=null;request('close_pairing').catch(()=>{});};
  const save=async()=>{
    const next={...settings,port:Number(settings.port),fps:Number(settings.fps),quality:Number(settings.quality),width:Number(settings.width),monitor:Number(settings.monitor)};
    if(!Number.isInteger(next.port)||next.port<1024||next.port>65535){showError('Проверьте порт подключения','Укажите целое число от 1024 до 65535.');return;}
    if(!next.host){showError('Выберите локальную сеть','Выберите доступный сетевой интерфейс на вкладке «Сеть».');setSection('network');return;}
    const wasRunning=state.running;
    if(wasRunning&&!await confirm({title:'Применить настройки?',description:state.connected?'Подключение телефона будет ненадолго прервано. RPC перезапустит доступ с новыми настройками.':'RPC ненадолго перезапустит доступ, чтобы применить изменения.',accept:'Применить'}))return;
    run('Не удалось применить настройки',async()=>{
      let saved=false;
      if(wasRunning)await request('stop_server');
      try{await request('save_settings',{settings:next});saved=true;setDraft(null);}
      finally{if(wasRunning){try{await request('start_server');}catch(error){if(saved)notify('Настройки сохранены','Не удалось включить доступ. Проверьте выбранную сеть.','warning');else throw error;}}}
      notify('Настройки применены');
    });
  };
  const status=state?.connected?'Подключено':state?.running?'Доступ включён':'Доступ выключен';
  return <div className="rpc-shell" aria-busy={busy}>
    <aside className="sidebar">
      <div className="brand"><span className="brand-mark"><Desktop24Regular/></span><div><strong>RPC</strong></div></div>
      <nav aria-label="Основная навигация">{navigation.map(([key,label,Icon])=><button key={key} className={`nav-item ${page===key?'selected':''}`} aria-current={page===key?'page':undefined} onClick={()=>navigate(key)}><Icon/><span>{label}</span>{key==='devices'&&!!state?.devices?.length&&<span className="nav-count">{state.devices.length}</span>}</button>)}</nav>
      <div className="sidebar-bottom"><button className="nav-item about-nav" onClick={()=>setDialog({kind:'about',title:'О приложении RPC'})}><Info20Regular/><span>О приложении</span></button></div>
    </aside>
    <main className="workspace">
      <header className="page-header"><div><h1>{navigation.find(([key])=>key===page)?.[1]}</h1></div>
        <div className="header-actions">{state&&<span className={`state-label ${state.connected?'connected':state.running?'ready':'off'}`}><span/>{status}</span>}<NotificationCenter events={events} onClear={()=>setEvents([])}/></div>
      </header>
      <div className="page-scroll" key={page}>
        <div className="page-content">
          {isPreview&&<div className="preview-notice">Предварительный просмотр · демонстрационные данные</div>}
          {!state?(bootError?<div className="boot-state"><Info20Regular/><h2>RPC пока недоступен</h2><p>Не удалось получить состояние приложения.</p><Button icon={<ArrowClockwise20Regular/>} onClick={()=>refresh().catch(error=>setBootError(detailsOf(error)))}>Повторить</Button><details><summary>Подробности</summary><p className="technical">{bootError}</p></details></div>:<div className="boot-state"><Spinner label="Загрузка RPC…"/></div>):<>
            {bootError&&<MessageBar intent="warning"><MessageBarBody>Состояние подключения временно недоступно. RPC попробует обновить его автоматически.</MessageBarBody></MessageBar>}
            {page==='connection'&&<ConnectionPage state={state} meta={meta} busy={busy} server={server} pair={openPair} disconnect={disconnect} copy={copy} settings={()=>navigate('settings','access')} clearError={()=>run('Не удалось закрыть событие',()=>request('clear_event'))} showPhone={()=>run('Не удалось открыть трансляцию',()=>request('open_phone_view'))} startup={()=>navigate('settings','startup')}/>}
            {page==='devices'&&<DevicesPage state={state} busy={busy} pair={openPair} revoke={revoke} deviceAdmin={deviceAdmin}/>}
            {page==='settings'&&<SettingsPage {...{state,settings,section,setSection,change,busy,appearance,setAppearance,meta}}/>}
          </>}
        </div>
      </div>
      {page==='settings'&&state&&!['appearance','wake'].includes(section)&&<div className={`save-bar ${dirty?'dirty':''}`}><span>{busy?'Применение настроек…':dirty?'Есть несохранённые изменения':'Все изменения сохранены'}</span><div><Button disabled={!dirty||busy} onClick={()=>setDraft(null)}>Отменить</Button><Button appearance="primary" disabled={!dirty||busy} onClick={save}>{busy?<Spinner size="tiny"/>:'Применить'}</Button></div></div>}
    </main>
    <Toaster toasterId={toasterId} position="bottom-end" limit={3} pauseOnHover pauseOnWindowBlur/>
    <Dialog open={!!dialog} onOpenChange={(_,data)=>{if(!data.open)dismissDialog(false);}}>
      <DialogSurface className="rpc-dialog"><DialogBody><DialogTitle action={<Button appearance="subtle" icon={<Dismiss20Regular/>} aria-label="Закрыть окно" onClick={()=>dismissDialog(false)}/>}>{dialog?.title}</DialogTitle>
        <DialogContent>{dialog?.kind==='about'?<About meta={meta}/>:<><p className="dialog-description">{dialog?.description}</p>{dialog?.kind==='error'&&<div className="error-details"><strong>Подробности</strong><pre>{dialog.detail}</pre><Button size="small" icon={<Copy20Regular/>} onClick={()=>copy(dialog.detail,'Подробности скопированы')}>Скопировать</Button></div>}</>}</DialogContent>
        <DialogActions>{dialog?.kind==='confirm'?<><Button onClick={()=>dismissDialog(false)}>Отмена</Button><Button appearance="primary" className={dialog.destructive?'danger-button':''} onClick={()=>dismissDialog(true)}>{dialog.accept}</Button></>:<Button appearance="primary" onClick={()=>dismissDialog(false)}>Понятно</Button>}</DialogActions>
      </DialogBody></DialogSurface>
    </Dialog>
    <PairingDialog value={pair} onClose={closePair} onExpire={expirePair} onRenew={openPair} busy={busy} copy={copy}/>
  </div>;
}

function ConnectionPage({state,meta,busy,server,pair,disconnect,copy,settings,clearError,showPhone,startup}){
  const address=`${state.settings.host||'Сеть не выбрана'}:${state.settings.port}`;
  return <>
    {state.error&&<MessageBar intent="warning" className="event-message"><MessageBarBody><MessageBarTitle>Событие подключения</MessageBarTitle><details><summary>Посмотреть подробности</summary><p className="technical">{state.error}</p></details></MessageBarBody><MessageBarActions containerAction={<Button appearance="transparent" aria-label="Закрыть событие" icon={<Dismiss20Regular/>} onClick={clearError}/>}/></MessageBar>}
    <div className="connection-grid">
      <section className="computer-panel panel"><div className="panel-heading"><div className="heading-label"><Desktop24Regular/><h2>Доступ к компьютеру</h2></div><Switch checked={state.running} disabled={busy} aria-label="Доступ к компьютеру" onChange={server}/></div>
        <div className="computer-identity"><span className="computer-glyph"><Desktop24Regular/></span><div><h3>{meta.computer_name}</h3><p>{state.running?'Готов к управлению с телефона':'Включите доступ для подключения'}</p></div></div>
        <details className="connection-details"><summary>Адрес подключения</summary><div className="address-line"><Wifi124Regular/><div><span>Адрес в локальной сети</span><strong>{address}</strong></div><Tooltip content="Скопировать адрес" relationship="label"><Button appearance="subtle" icon={<Copy20Regular/>} aria-label="Скопировать адрес" disabled={!state.settings.host} onClick={()=>copy(address,'Адрес скопирован')}/></Tooltip></div></details>
        <div className="computer-actions"><Button appearance="primary" icon={<QrCode24Regular/>} disabled={!state.running||busy} onClick={pair}>Подключить телефон</Button></div>
      </section>
      <section className="session-panel panel"><h2>Текущий сеанс</h2><div className={`phone-state ${state.connected?'active':''}`}><span className="phone-glyph"><Phone24Regular/></span><h3>{state.connected||'Телефон не подключён'}</h3><p>{state.connected?'Соединение установлено':state.running?'Добавьте устройство с помощью QR-кода.':'Сначала включите доступ к компьютеру.'}</p></div>{state.connected&&<div className="session-actions"><Button icon={<DesktopArrowRight24Regular/>} onClick={showPhone} disabled={busy}>Экран телефона</Button><Button appearance="subtle" icon={<LinkDismiss24Regular/>} onClick={disconnect} disabled={busy}>Отключить</Button></div>}</section>
    </div>
    <section className="permissions-section"><div className="section-heading"><h2>Доступно с телефона</h2><Button appearance="subtle" icon={<Settings24Regular/>} onClick={settings}>Настроить</Button></div><div className="permission-list">{permissions.map(([key,label,,Icon])=><div className={`permission-item ${state.settings[key]?'':'inactive'}`} key={key}><Icon/><span>{label}</span><span className="permission-status">{state.settings[key]?'Разрешено':'Выключено'}</span></div>)}</div></section>

  </>;
}

function DevicesPage({state,busy,pair,revoke,deviceAdmin}){
  return <section className="devices-page"><div className="section-heading"><h2>{state.devices.length?'Сопряжённые устройства':'Ваши устройства'}</h2><Button appearance="primary" icon={<Link24Regular/>} disabled={!state.running||busy} onClick={pair}>Добавить устройство</Button></div>
    {!state.devices.length?<div className="empty-devices panel"><span className="empty-device-icon"><Phone24Regular/></span><h3>Подключите первый телефон</h3><p>Откройте RPC на Android и отсканируйте QR-код на этом компьютере.</p>{!state.running&&<p>Для сопряжения включите доступ на странице «Подключение».</p>}</div>:<div className="device-list">{state.devices.map(([id,name])=><div className="device-row panel" key={id}><span className="device-icon"><Phone24Regular/></span><div className="device-name"><h3>{name}</h3><p>Можно подключаться</p><label className="device-admin"><Switch aria-label={`Администраторские действия ${name}`} checked={!!state.device_admin?.[id]} disabled={busy} onChange={(_,data)=>deviceAdmin(id,name,data.checked)}/>Администраторские действия</label></div><Button disabled={busy} aria-label={`Отозвать доступ ${name}`} onClick={()=>revoke(id,name)}>Отозвать доступ</Button></div>)}</div>}
    {state.connected&&<div className="current-device"><span className="session-dot"/>Сейчас подключено: <strong>{state.connected}</strong></div>}
    
  </section>;
}

function SettingRow({icon:Icon,title,description,children}){
  return <div className="setting-card">{Icon&&<Icon className="setting-icon"/>}<div className="setting-description"><h3>{title}</h3>{description&&<p>{description}</p>}</div><div className="setting-control">{children}</div></div>;
}
function Select({label,value,options,onChange,disabled=false}){
  return <Dropdown aria-label={label} selectedOptions={[String(value)]} value={options.find(([key])=>String(key)===String(value))?.[1]??'Выбрать'} disabled={disabled} onOptionSelect={(_,data)=>onChange(data.optionValue)}>{options.map(([key,text])=><Option key={key} value={String(key)}>{text}</Option>)}</Dropdown>;
}
function SettingsPage({state,settings:s,section,setSection,change,busy,appearance,setAppearance,meta}){
  return <section className="settings-page"><TabList selectedValue={section} onTabSelect={(_,data)=>setSection(data.value)} aria-label="Разделы настроек" className="settings-tabs">{sections.map(([key,text])=><Tab key={key} value={key}>{text}</Tab>)}</TabList>
    <div className="settings-section" key={section}>
      {section==='network'&&<><div className="settings-intro"><h2>Локальная сеть</h2><p>Телефон и компьютер должны находиться в одной сети.</p></div><div className="settings-group">
        <SettingRow icon={Wifi124Regular} title="Сетевой интерфейс" description="Сеть, к которой подключён телефон."><Select label="Сетевой интерфейс" value={s.host} options={state.interfaces.map(i=>[i.ip,`${i.name} · ${i.ip}`])} onChange={value=>change('host',value)} disabled={busy}/></SettingRow>
        <SettingRow icon={Link24Regular} title="Порт подключения" description="Меняйте, только если не удаётся подключиться."><Field validationState={Number(s.port)>=1024&&Number(s.port)<=65535?'none':'error'} validationMessage={Number(s.port)>=1024&&Number(s.port)<=65535?undefined:'От 1024 до 65535'}><Input aria-label="Порт подключения" type="number" min={1024} max={65535} value={String(s.port)} onChange={(_,data)=>change('port',data.value)} disabled={busy}/></Field></SettingRow>
      </div></>}
      {section==='stream'&&<><div className="settings-intro"><h2>Изображение с компьютера</h2></div><div className="settings-group">
        <SettingRow icon={Desktop24Regular} title="Монитор" description="Экран, который откроется на телефоне."><Select label="Монитор" value={s.monitor} options={state.monitors.map((name,index)=>[index,name])} onChange={value=>change('monitor',Number(value))} disabled={busy}/></SettingRow>
        <SettingRow title="Частота кадров" description="Высокая частота делает движение плавнее и увеличивает нагрузку."><Select label="Частота кадров" value={s.fps} options={[5,10,12,15,20,30,60,90,120].map(n=>[n,`${n} кадров/с`])} onChange={value=>change('fps',Number(value))} disabled={busy}/></SettingRow>
        <SettingRow title="Максимальная ширина" description="Пропорции экрана сохраняются."><Select label="Максимальная ширина" value={s.width} options={[640,960,1280,1600,1920].map(n=>[n,`${n} пикселей`])} onChange={value=>change('width',Number(value))} disabled={busy}/></SettingRow>
        <SettingRow title="Качество изображения" description="Больше деталей — выше расход трафика в локальной сети."><div className="slider-control"><Slider aria-label="Качество изображения" min={30} max={90} value={s.quality} disabled={busy} onChange={(_,data)=>change('quality',data.value)}/><output>{s.quality}%</output></div></SettingRow>
      </div></>}
      {section==='access'&&<><div className="settings-intro"><h2>Разрешения телефона</h2><p>Разрешите только те функции, которыми хотите пользоваться.</p></div><div className="settings-group">{permissions.map(([key,title,description,Icon])=><SettingRow key={key} icon={Icon} title={title} description={description}><Switch aria-label={title} checked={s[key]} disabled={busy} onChange={(_,data)=>change(key,data.checked)}/></SettingRow>)}</div></>}
      {section==='wake'&&<WakeSettings/>}
      {section==='startup'&&<><div className="settings-intro"><h2>Запуск и работа в фоне</h2></div><div className="settings-group">
        <SettingRow icon={Power24Regular} title="Запускать при входе в Windows" description="Подключайтесь с телефона сразу после входа."><Switch aria-label="Запускать при входе в Windows" checked={s.startup} disabled={busy} onChange={(_,data)=>change('startup',data.checked)}/></SettingRow>

      </div><details className="advanced-settings"><summary>Дополнительно</summary><div className="settings-group">        <SettingRow title="Приоритет выше обычного" description="Может помочь при высокой нагрузке на компьютер."><Switch aria-label="Приоритет выше обычного" checked={s.above_normal} disabled={busy} onChange={(_,data)=>change('above_normal',data.checked)}/></SettingRow></div></details><div className="inline-information"><Info20Regular/><p>Закрытие окна сворачивает RPC в трей. Чтобы полностью остановить приложение, выберите «Выйти из RPC» в меню значка.</p></div></>}
      {section==='appearance'&&<><div className="settings-intro"><h2>Оформление приложения</h2></div><div className="theme-picker" role="radiogroup" aria-label="Цветовая тема">{[['system','Как в Windows'],['light','Светлая'],['dark','Тёмная']].map(([key,label])=><button role="radio" aria-checked={appearance===key} className={`theme-choice ${appearance===key?'chosen':''}`} key={key} onClick={()=>setAppearance(key)}><span className={`theme-mini theme-${key}`}><span className="mini-sidebar"><i/><i/><i/></span><span className="mini-content"><i/><b/><b/></span></span><span>{label}{appearance===key&&<Checkmark20Regular/>}</span></button>)}</div><div className="settings-group appearance-info"><SettingRow title="Цвет акцента" description="Как в Windows."><span className="accent-swatch" style={{background:meta.accent??'#737b86'}} aria-label="Системный цвет акцента"/></SettingRow></div></>}
    </div>
  </section>;
}

function NotificationCenter({events,onClear}){
  return <Popover positioning={{position:'below',align:'end'}}><PopoverTrigger disableButtonEnhancement><Button appearance="subtle" className="notifications-button" icon={<Alert24Regular/>} aria-label="Уведомления">{events.length>0&&<span className="notification-dot"/>}</Button></PopoverTrigger><PopoverSurface className="notification-center"><div className="section-heading"><h2>Уведомления</h2>{events.length>0&&<Button appearance="subtle" size="small" onClick={onClear}>Очистить</Button>}</div>{events.length?<div className="notification-list">{events.map(item=><div className={`notification-entry ${item.intent}`} key={item.id}><Info20Regular/><div><strong>{item.title}</strong>{item.body&&<p>{item.body}</p>}<time>{new Date(item.time).toLocaleTimeString('ru-RU',{hour:'2-digit',minute:'2-digit'})}</time></div></div>)}</div>:<div className="notifications-empty"><Checkmark20Regular/><p>Новых уведомлений нет</p></div>}</PopoverSurface></Popover>;
}

function PairingDialog({value,onClose,onExpire,onRenew,busy,copy}){
  const canvas=useRef(null);const [remaining,setRemaining]=useState(120);const [qrError,setQrError]=useState(false);
  useEffect(()=>{
    if(!value)return;
    setRemaining(Math.max(0,Math.ceil((value.deadline-Date.now())/1000)));setQrError(false);
    let expired=false;
    const timer=setInterval(()=>{const left=Math.max(0,Math.ceil((value.deadline-Date.now())/1000));setRemaining(left);if(!left&&!expired){expired=true;onExpire();}},500);
    QRCode.toCanvas(canvas.current,value.uri,{width:288,margin:2,errorCorrectionLevel:'M',color:{dark:'#151515',light:'#ffffff'}}).catch(()=>setQrError(true));
    return()=>clearInterval(timer);
  },[value]);
  return <Dialog open={!!value} onOpenChange={(_,data)=>{if(!data.open)onClose();}}><DialogSurface className="rpc-dialog pairing-dialog"><DialogBody><DialogTitle action={<Button appearance="subtle" icon={<Dismiss20Regular/>} aria-label="Закрыть сопряжение" onClick={onClose}/>}>Подключить телефон</DialogTitle><DialogContent>
    <p className="dialog-description">Откройте RPC на телефоне и отсканируйте этот код. Устройства должны быть в одной Wi-Fi сети.</p>
    <div className={`qr-well ${remaining===0?'expired':''}`}><canvas ref={canvas} aria-label="QR-код сопряжения"/>{(remaining===0||qrError)&&<div className="qr-overlay"><ArrowClockwise20Regular/><strong>{qrError?'Не удалось создать QR-код':'Время действия истекло'}</strong><Button appearance="primary" onClick={onRenew} disabled={busy}>Создать новый код</Button></div>}</div>
    <div className="pair-expiry"><span>{remaining?`Код действует ещё ${Math.floor(remaining/60)}:${String(remaining%60).padStart(2,'0')}`:'Создайте новый код для подключения'}</span><ProgressBar value={remaining/(value?.seconds||120)} aria-label="Время действия кода"/></div>
    <details className="manual-pairing"><summary>Подключить с помощью текста</summary><p>Скопируйте код и вставьте его в RPC на телефоне.</p><textarea readOnly value={value?.uri??''} aria-label="Код сопряжения" onFocus={e=>e.target.select()}/><Button icon={<Copy20Regular/>} onClick={()=>copy(value.uri,'Код сопряжения скопирован')} disabled={!remaining}>Скопировать код</Button></details>
  </DialogContent><DialogActions><Button onClick={onClose}>Готово</Button></DialogActions></DialogBody></DialogSurface></Dialog>;
}

function About({meta}){
  return <div className="about-content"><span className="about-mark"><Desktop24Regular/></span><h2>Remote Portable Controller</h2><p>Управление компьютером с телефона в локальной сети.</p><dl><div><dt>Версия</dt><dd>{meta.version||'—'}</dd></div><div><dt>Запуск</dt><dd>{meta.admin?'С правами администратора':'Обычный'}</dd></div></dl></div>;
}

class ErrorBoundary extends React.Component{
  state={error:null};static getDerivedStateFromError(error){return{error};}
  render(){return this.state.error?<div className="fatal-error"><h1>Не удалось открыть интерфейс RPC</h1><p>Подключение продолжает работать в фоне. Попробуйте перезагрузить окно.</p><button onClick={()=>location.reload()}>Перезагрузить</button><details><summary>Подробности</summary><pre>{detailsOf(this.state.error)}</pre></details></div>:this.props.children;}
}
createRoot(document.getElementById('app')).render(<ErrorBoundary><App/></ErrorBoundary>);

function WakeSettings(){
 const [info,setInfo]=useState(null),[loading,setLoading]=useState(false),[error,setError]=useState(''),[confirm,setConfirm]=useState(false);
 const load=async(configure=false)=>{setLoading(true);setError('');try{const data=await request(configure?'configure_wake':'wake_status');setInfo(configure?data.status:data);}catch(e){setError(detailsOf(e));}finally{setLoading(false);}};
 useEffect(()=>{load();},[]);
 return <><div className="settings-intro"><h2>Пробуждение с телефона</h2><p>Настройте этот компьютер один раз. На телефоне появится кнопка «Разбудить».</p></div>
 {loading&&<Spinner label="Проверяем сетевой адаптер…"/>}
 {error&&<MessageBar intent="error"><MessageBarBody>{error}</MessageBarBody></MessageBar>}
 {info&&<div className="settings-group"><SettingRow title={info.name} description={info.description}><span>{info.support==='supported'?'Поддерживается':info.support==='unsupported'?'Не поддерживается':'Требуется проверка'}</span></SettingRow>
 <SettingRow title="Пробуждение по сети" description={info.magic==='Enabled'?'Magic Packet включён в драйвере.':'Включим доступные настройки сетевого адаптера.'}><Button appearance="primary" disabled={loading||info.support==='unsupported'} onClick={()=>setConfirm(true)}>Настроить</Button></SettingRow>
 <div className="setting-card"><div><h3>Настройка BIOS</h3><p>При включении компьютера откройте BIOS клавишей Del или F2. В разделе Power или Advanced включите Wake on LAN, Power On by PCI-E или Resume by LAN. Название зависит от платы.</p><p>{info.board}</p><p>После сохранения проверьте пробуждение из сна. Параметр BIOS нельзя надёжно проверить из Windows.</p>{info.fastStartup&&<p>Быстрый запуск Windows включён: пробуждение после выключения может не работать. Сначала проверьте режим сна.</p>}</div></div></div>}
 <Button disabled={loading} onClick={()=>load()} style={{marginTop:16}}>Проверить снова</Button>
 <Dialog open={confirm} onOpenChange={(_,data)=>setConfirm(data.open)}><DialogSurface className="rpc-dialog"><DialogBody><DialogTitle>Настроить пробуждение?</DialogTitle><DialogContent>RPC включит Magic Packet для выбранного адаптера. Подключение не будет перезапущено. Драйверу может потребоваться перезагрузка ПК.</DialogContent><DialogActions><Button onClick={()=>setConfirm(false)}>Отмена</Button><Button appearance="primary" onClick={()=>{setConfirm(false);load(true);}}>Настроить</Button></DialogActions></DialogBody></DialogSurface></Dialog>
 </>;
}
