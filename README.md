<div align="center">

<img src="docs/banner.svg" width="100%" alt="RPC — Remote Portable Controller" />

<br />
<br />

**Компьютер под рукой. Экран, клавиатура и файлы — с телефона.**

[![Release](https://img.shields.io/github/v/release/ewnry/rpc?include_prereleases&style=for-the-badge&color=b6cec6&label=RPC)](https://github.com/ewnry/rpc/releases)
[![Platform](https://img.shields.io/badge/Windows%2011%20·%20Android%2012+-39485f?style=for-the-badge)](https://github.com/ewnry/rpc/releases)
[![Downloads](https://img.shields.io/github/downloads/ewnry/rpc/total?style=for-the-badge&color=657b9f)](https://github.com/ewnry/rpc/releases)

### [Скачать RPC →](https://github.com/ewnry/rpc/releases)

[Возможности](#возможности) · [Быстрый старт](#быстрый-старт) · [Сборка](#сборка) · [Компоненты](#компоненты)

</div>

---

**RPC** — Remote Portable Controller. Android-приложение и Windows-клиент для управления своим компьютером по локальной сети. На телефоне доступны Material 3 и Glassy; на компьютере — интерфейс на Fluent UI.

## Возможности

| | Что умеет RPC |
| :--- | :--- |
| **Управление** | Тачпад, колесо прокрутки, удержание кнопок мыши и полноценная клавиатура с сочетаниями |
| **Экран** | Трансляция, выбор монитора, масштабирование, мышь и многопальцевый сенсорный ввод |
| **Звук и камера** | Звук компьютера на телефоне, веб-камера, трансляция экрана телефона |
| **Файлы** | Диски и быстрый доступ, загрузка, отправка и открытие поддерживаемых файлов |
| **Инструменты** | Процессы, буфер обмена, медиа, громкость и питание |
| **Устройства** | Сохранённые компьютеры, сопряжение по коду или QR, Wake-on-LAN |
| **Оформление** | Material 3 / Glassy, системный и свой акцент, светлая и тёмная темы |

## Быстрый старт

1. Скачайте Windows EXE и Android APK из [Releases](https://github.com/ewnry/rpc/releases).
2. Запустите RPC на Windows и установите APK на телефон.
3. Подключите устройства к одной локальной сети. Выберите действующий сетевой интерфейс на компьютере.
4. Добавьте компьютер по QR или адресу и подтвердите сопряжение.
5. Настройте разрешения устройства и автозапуск в Windows-клиенте.

Windows-сборка запрашивает права администратора. Приложение видно в трее и диспетчере задач. Доступ устройств можно отозвать. Порты в интернет открывать не требуется.

> [!NOTE]
> Первая опубликованная сборка — предварительная. Скорость трансляции зависит от сети и оборудования; 60 FPS не гарантируются. Для функций, использующих FFmpeg, нужен `ffmpeg.exe` рядом с приложением или в PATH. Android APK подписана отладочным ключом.

## Сборка

**Windows:** Rust, Node.js, Visual Studio Build Tools с C++ и Windows SDK, WebView2.

```powershell
cd desktop
npm ci
npm run tauri build
```

**Android:** JDK 21, Android SDK 35 и Gradle 8.11.1. Укажите SDK через `ANDROID_HOME` или локальный `android/local.properties`.

```powershell
gradle -p android :app:assembleDebug
```

## Компоненты

- `desktop/` — Rust / Tauri 2, React и Fluent UI.
- `android/` — Kotlin, Jetpack Compose, Material 3 и Backdrop.
- [Лицензии интерфейса Android](android/app/src/main/assets/licenses/NOTICE.txt).
- [Сторонние компоненты Windows](desktop/THIRD_PARTY_NOTICES.md).

Glassy использует открытые Cupertino Icons, а не лицензированные SF Symbols. Приложение не связано с Apple или Microsoft. Лицензии сторонних компонентов сохранены в исходниках.
