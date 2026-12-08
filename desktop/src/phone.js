import {invoke} from '@tauri-apps/api/core';
const screen=document.querySelector('#screen'),message=document.querySelector('#message');
document.querySelector('#fullscreen').onclick=()=>document.fullscreenElement?document.exitFullscreen():document.body.requestFullscreen();
let last=null;async function poll(){try{const frame=await invoke('get_phone_frame');screen.hidden=!frame;message.hidden=!!frame;if(frame&&frame!==last){screen.src='data:image/jpeg;base64,'+frame;last=frame}if(frame===null){screen.removeAttribute('src');last=null;message.textContent='Трансляция остановлена. Запустите её в RPC на телефоне.'}}catch{message.textContent='Соединение с RPC недоступно'}finally{setTimeout(poll,70)}}poll();

document.addEventListener('fullscreenchange',()=>{document.querySelector('#fullscreen').textContent=document.fullscreenElement?'Выйти из полного экрана':'На весь экран'});
