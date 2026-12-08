import {invoke} from '@tauri-apps/api/core';

const preview = import.meta.env.DEV && new URLSearchParams(location.search).has('preview');
let developmentApi;
export async function request(command, args) {
  if (preview) {
    developmentApi ??= import('./preview.js');
    return (await developmentApi).request(command, args);
  }
  return invoke(command, args);
}
export async function windowTheme(value) {
  if (preview) return;
  const {getCurrentWindow} = await import('@tauri-apps/api/window');
  await getCurrentWindow().setTheme(value === 'system' ? null : value);
}
export const isPreview = preview;
