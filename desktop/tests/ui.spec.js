import {test,expect} from '@playwright/test';
import path from 'node:path';
const capture=name=>path.resolve('../../../work',`desktop-${name}.png`);

test('connection, paired-phone QR, expiry and notifications use app UI',async({page})=>{
  const errors=[];page.on('pageerror',error=>errors.push(error.message));
  page.on('dialog',()=>{throw Error('Native JS dialog must not be used');});
  await page.goto('/?preview');
  const mark=await page.locator('.brand-mark').boundingBox();expect(mark.width).toBe(mark.height);
  await expect(page.getByRole('heading',{name:'Рабочий компьютер'})).toBeVisible();
  await page.screenshot({path:capture('connection-dark')});
  await page.getByRole('button',{name:'Подключить телефон',exact:true}).click();
  await expect(page.getByRole('dialog',{name:'Подключить телефон'})).toBeVisible();
  await page.waitForTimeout(1500);
  await expect(page.getByRole('dialog',{name:'Подключить телефон'})).toBeVisible();
  await page.screenshot({path:capture('pairing-dark')});
  await page.getByRole('button',{name:'Закрыть сопряжение'}).click();
  await page.getByText('Адрес подключения',{exact:true}).click();
  await page.getByRole('button',{name:'Скопировать адрес',exact:true}).click();
  await expect(page.getByText('Адрес скопирован').first()).toBeVisible();
  await page.getByRole('button',{name:'Уведомления',exact:true}).click();
  await expect(page.locator('.notification-center').getByText('Адрес скопирован')).toBeVisible();
  expect(errors).toEqual([]);
});

test('dirty settings stay across polls, discard and apply have Fluent confirmations',async({page})=>{
  await page.goto('/?preview');
  await page.getByRole('button',{name:'Настройки',exact:true}).click();
  await page.getByRole('spinbutton',{name:'Порт подключения'}).fill('48722');
  await page.waitForTimeout(1500);
  await expect(page.getByRole('spinbutton',{name:'Порт подключения'})).toHaveValue('48722');
  await page.getByRole('button',{name:'Устройства',exact:false}).first().click();
  await expect(page.getByRole('dialog',{name:'Есть несохранённые изменения'})).toBeVisible();
  await page.screenshot({path:capture('discard-dialog')});
  await page.getByRole('button',{name:'Отмена',exact:true}).click();
  await expect(page.getByRole('spinbutton',{name:'Порт подключения'})).toHaveValue('48722');
  await page.getByRole('button',{name:'Применить',exact:true}).click();
  await expect(page.getByRole('dialog',{name:'Применить настройки?'})).toBeVisible();
  await page.getByRole('dialog').getByRole('button',{name:'Применить',exact:true}).click();
  await expect(page.getByText('Настройки применены').first()).toBeVisible();
  const calls=await page.evaluate(()=>window.__RPC_PREVIEW__.calls.map(c=>c.command));
  const index=calls.indexOf('save_settings');expect(calls[index-1]).toBe('stop_server');expect(calls[index+1]).toBe('start_server');
  expect(await page.evaluate(()=>window.__RPC_PREVIEW__.state.settings.port)).toBe(48722);
});

test('revoke needs confirmation, cancellation does not revoke',async({page})=>{
  await page.goto('/?preview');await page.getByRole('button',{name:'Устройства',exact:false}).first().click();
  await page.screenshot({path:capture('devices-dark')});
  await page.getByRole('button',{name:'Отозвать доступ Планшет',exact:true}).click();
  await expect(page.getByRole('dialog')).toContainText('Отозвать доступ «Планшет»?');
  await page.getByRole('button',{name:'Отмена',exact:true}).click();
  expect(await page.evaluate(()=>window.__RPC_PREVIEW__.calls.some(c=>c.command==='revoke_device'))).toBe(false);
  await page.getByRole('button',{name:'Отозвать доступ Планшет',exact:true}).click();
  await page.getByRole('dialog').getByRole('button',{name:'Отозвать доступ',exact:true}).click();
  await expect(page.getByRole('heading',{name:'Планшет',exact:true})).toHaveCount(0);
});

test('themes and settings fit the minimum window width',async({page})=>{
  await page.goto('/?preview');await page.getByRole('button',{name:'Настройки',exact:true}).click();
  for(const name of ['Сеть','Экран','Доступ','Запуск','Оформление']){
    await page.getByRole('tab',{name,exact:true}).click();
    await page.screenshot({path:capture(`settings-${name}`)});
  }
  await page.getByRole('radio',{name:'Светлая',exact:true}).click();
  await expect(page.locator('html')).toHaveAttribute('data-theme','light');
  await page.getByRole('button',{name:'Подключение',exact:true}).click();
  await page.screenshot({path:capture('connection-light')});
  await page.setViewportSize({width:800,height:620});
  await page.getByRole('button',{name:'Настройки',exact:true}).click();
  await page.getByRole('tab',{name:'Сеть',exact:true}).click();
  expect(await page.evaluate(()=>document.documentElement.scrollWidth<=innerWidth)).toBe(true);
  const controls=await page.locator('.setting-control').evaluateAll(nodes=>nodes.every(n=>n.getBoundingClientRect().right<=innerWidth));expect(controls).toBe(true);
  await page.screenshot({path:capture('minimum-window')});
});

test('save errors preserve the draft and restore the running listener',async({page})=>{
  await page.goto('/?preview&save-error');await page.getByRole('button',{name:'Настройки',exact:true}).click();
  await page.getByRole('spinbutton',{name:'Порт подключения'}).fill('48725');
  await page.getByRole('button',{name:'Применить',exact:true}).click();
  await page.getByRole('dialog').getByRole('button',{name:'Применить',exact:true}).click();
  await expect(page.getByRole('dialog',{name:'Не удалось применить настройки'})).toBeVisible();
  await page.screenshot({path:capture('error-dialog')});
  expect(await page.evaluate(()=>window.__RPC_PREVIEW__.state.running)).toBe(true);
  await page.getByRole('button',{name:'Понятно',exact:true}).click();
  await expect(page.getByRole('spinbutton',{name:'Порт подключения'})).toHaveValue('48725');
});

test('expired and empty states remain actionable',async({page})=>{
  await page.goto('/?preview&expired&empty');
  await page.getByRole('button',{name:'Подключить телефон',exact:true}).click();
  await expect(page.getByText('Время действия истекло')).toBeVisible({timeout:5000});
  await page.screenshot({path:capture('pair-expired')});
  await page.getByRole('button',{name:'Закрыть сопряжение'}).click();
  await page.getByRole('button',{name:'Устройства',exact:true}).click();
  await expect(page.getByRole('heading',{name:'Подключите первый телефон'})).toBeVisible();
});


test('short windows keep content scrollable and footer and dialogs inside the viewport',async({page})=>{
  await page.setViewportSize({width:800,height:480});await page.goto('/?preview');
  await expect(page.getByRole('heading',{name:'Рабочий компьютер'})).toBeVisible();
  const shell=page.locator('.rpc-shell'),scroll=page.locator('.page-scroll');
  expect((await shell.boundingBox()).height).toBe(480);
  expect(await scroll.evaluate(n=>n.scrollHeight>n.clientHeight)).toBe(true);
  await scroll.evaluate(n=>n.scrollTop=n.scrollHeight);
  await expect(page.getByText('Камера',{exact:true})).toBeInViewport();
  await page.getByRole('button',{name:'Настройки',exact:true}).click();
  await page.getByRole('tab',{name:'Доступ',exact:true}).click();
  await scroll.evaluate(n=>n.scrollTop=n.scrollHeight);
  await expect(page.getByRole('switch',{name:'Камера',exact:true})).toBeInViewport();
  const footer=await page.locator('.save-bar').boundingBox();expect(footer.y+footer.height).toBeLessThanOrEqual(480);
  await page.screenshot({path:capture('short-window-scrolled')});
  await page.getByRole('button',{name:'Подключение',exact:true}).click();
  await page.getByRole('button',{name:'Подключить телефон',exact:true}).click();
  const dialog=page.getByRole('dialog',{name:'Подключить телефон'});
  await dialog.getByText('Подключить с помощью текста',{exact:true}).click();
  const rect=await dialog.boundingBox();expect(rect.y).toBeGreaterThanOrEqual(0);expect(rect.y+rect.height).toBeLessThanOrEqual(480);
  await expect(dialog.getByRole('button',{name:'Готово',exact:true})).toBeInViewport();
  const body=dialog.locator('.fui-DialogContent');expect(await body.evaluate(n=>n.scrollHeight>n.clientHeight)).toBe(true);
  await body.evaluate(n=>n.scrollTop=n.scrollHeight);
  await expect(dialog.getByRole('button',{name:'Скопировать код',exact:true})).toBeInViewport();
  await page.screenshot({path:capture('short-pairing-scrolled')});
});


test('administrator permission requires confirmation and wake setup belongs to desktop',async({page})=>{
 await page.goto('/?preview');await page.getByRole('button',{name:'Устройства',exact:false}).first().click();
 await page.getByRole('switch',{name:'Администраторские действия Телефон Android',exact:true}).click();
 await expect(page.getByRole('dialog',{name:'Разрешить административные действия?'})).toBeVisible();
 await page.getByRole('button',{name:'Отмена',exact:true}).click();
 expect(await page.evaluate(()=>window.__RPC_PREVIEW__.calls.filter(c=>c.command==='set_device_admin').length)).toBe(0);
 await page.getByRole('switch',{name:'Администраторские действия Телефон Android',exact:true}).click();await page.getByRole('button',{name:'Разрешить',exact:true}).click();
 await expect(page.getByRole('switch',{name:'Администраторские действия Телефон Android',exact:true})).toBeChecked();
 await page.getByRole('button',{name:'Настройки',exact:true}).click();await page.getByRole('tab',{name:'Пробуждение',exact:true}).click();await expect(page.getByText('Поддерживается',{exact:true})).toBeVisible();
 await page.getByRole('button',{name:'Настроить',exact:true}).click();await expect(page.getByRole('dialog',{name:'Настроить пробуждение?'})).toBeVisible();await page.getByRole('button',{name:'Отмена',exact:true}).click();
 expect(await page.evaluate(()=>window.__RPC_PREVIEW__.calls.filter(c=>c.command==='configure_wake').length)).toBe(0);
 await page.screenshot({path:capture('wake-desktop')});
});
