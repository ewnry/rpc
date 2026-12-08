import {webDarkTheme,webLightTheme} from '@fluentui/react-components';

export function preference(key,fallback){try{return localStorage.getItem(key)??fallback;}catch{return fallback;}}
export function persist(key,value){try{localStorage.setItem(key,value);}catch{/* UI still works without storage. */}}
function rgb(hex){return [1,3,5].map(i=>parseInt(hex.slice(i,i+2),16));}
function hex(values){return '#'+values.map(n=>Math.round(n).toString(16).padStart(2,'0')).join('');}
export function blend(color,target,amount){const a=rgb(color),b=rgb(target);return hex(a.map((n,i)=>n+(b[i]-n)*amount));}
function luminance(color){const v=rgb(color).map(n=>n/255).map(n=>n<=.04045?n/12.92:((n+.055)/1.055)**2.4);return v[0]*.2126+v[1]*.7152+v[2]*.0722;}
export function contrast(a,b){const x=luminance(a),y=luminance(b);return (Math.max(x,y)+.05)/(Math.min(x,y)+.05);}
export function foreground(accent){return contrast(accent,'#ffffff')>=contrast(accent,'#000000')?'#ffffff':'#000000';}
export function makeTheme(dark,accent){
  if(!/^#[0-9a-f]{6}$/i.test(accent??''))accent=dark?'#b4bbc5':'#68717e';
  const background=dark?'#272727':'#f9f9f9';let link=accent;
  for(let i=0;i<12&&contrast(link,background)<4.5;i++)link=blend(link,dark?'#ffffff':'#000000',.12);
  return {...(dark?webDarkTheme:webLightTheme),
    fontFamilyBase:'"Segoe UI Variable Text", "Segoe UI", sans-serif',
    borderRadiusSmall:'4px',borderRadiusMedium:'6px',borderRadiusLarge:'8px',borderRadiusXLarge:'12px',
    colorNeutralBackground1:dark?'#323232':'#ffffff',colorNeutralBackground2:background,
    colorNeutralBackground3:dark?'#202020':'#f3f3f3',
    colorBrandBackground:accent,colorBrandBackgroundHover:blend(accent,dark?'#ffffff':'#000000',.08),
    colorBrandBackgroundPressed:blend(accent,dark?'#ffffff':'#000000',.15),
    colorBrandForeground1:link,colorBrandForeground2:link,colorBrandForegroundLink:link,colorBrandForegroundLinkHover:link,
    colorCompoundBrandBackground:accent,colorCompoundBrandBackgroundHover:accent,colorCompoundBrandBackgroundPressed:accent,
    colorCompoundBrandForeground1:link,colorCompoundBrandStroke:accent,
    colorNeutralForegroundOnBrand:foreground(accent),colorBrandStroke1:accent,
    colorBrandBackground2:blend(accent,background,.88),colorBrandBackground2Hover:blend(accent,background,.82),
  };
}
