import {defineConfig} from 'vite';
import {resolve} from 'node:path';
export default defineConfig({server:{host:'127.0.0.1',watch:{ignored:['**/src-tauri/**']}},build:{rollupOptions:{input:{main:resolve('index.html'),phone:resolve('phone.html')},onwarn(warning,warn){if(warning.code==='MODULE_LEVEL_DIRECTIVE'&&warning.message.includes('use client'))return;warn(warning);}}}});
