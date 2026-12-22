<p align="center">
  <img src="docs/media/icon.svg" width="112" alt="Иконка ProStreet RU TU2">
</p>

<h1 align="center">Need for Speed: ProStreet</h1>

<p align="center">Android ARM64 · Русская версия TU2 · Геймпад и сенсорное управление</p>

<p align="center">
  <a href="https://github.com/ASH2142/NFSProStreetRecompileAndroid/releases/download/v0.3.1/ProStreet-RU-TU2-0.3.1-arm64.apk"><img src="docs/media/download.svg" width="420" alt="Скачать APK 0.3.1 для Android ARM64 (87,4 МБ)"></a>
</p>

<p align="center">
  <a href="#установка">Установка</a> ·
  <a href="https://github.com/ASH2142/NFSProStreetRecompileAndroid/releases/download/v0.3.1/ProStreet-RU-TU2-0.3.1-arm64.apk.sha256">SHA-256</a> ·
  <a href="https://github.com/ASH2142/NFSProStreetRecompileAndroid/releases/tag/v0.3.1">Страница релиза</a>
</p>

**Новое в 0.3.1** — исправлен сбой при запуске на Snapdragon 8 Elite (SM8750). Системный драйвер Vulkan выбирается автоматически. На Retroid Pocket 5 по-прежнему используется Turnip.

## Скриншоты с Retroid Pocket 5

<p align="center">
  <a href="docs/media/menu.png"><img src="docs/media/menu.png" width="49%" alt="Главное меню карьеры"></a>
  <a href="docs/media/pack.png"><img src="docs/media/pack.png" width="49%" alt="Борьба за позицию в первом повороте"></a><br>
  <a href="docs/media/hood.png"><img src="docs/media/hood.png" width="49%" alt="Вид с капота на трассе в Чикаго"></a>
  <a href="docs/media/finish.png"><img src="docs/media/finish.png" width="49%" alt="Финишная прямая третьего круга"></a>
</p>

## Установка

**Обновление с релизной версии 0.3.0.** Установите APK поверх текущей версии. Удалять приложение и заново копировать папку `game` не нужно.

**Первая установка**

Понадобятся Android 10 или новее, около 8 ГБ свободного места и своя распакованная русская копия игры для Xbox 360 с Media ID `711A72AA` и обновлением TU2.

1. Установите APK и один раз откройте **ProStreet RU TU2**.
2. Скопируйте папку `game` целиком в `Android/data/dev.ash.prostreet.personal/files/ProStreet/` во внутренней памяти устройства.
3. Вернитесь в приложение и нажмите **Проверить файлы**. Приложение само применит TU2 и установит поддерживаемые DLC.

**Оставьте папку `game` на устройстве.** Игра читает файлы прямо из неё.

### Содержимое папки game

Используйте оригинальный `default.xex` с диска без заранее применённого TU2. Папка `45410822` с DLC необязательна.

```text
ProStreet/
└── game/
    ├── NFSPS/
    │   ├── default.xex
    │   ├── NFS/
    │   └── Movies/
    ├── NFSProStreetRussianTU2/
    │   └── Cache/
    │       └── TU_12K2212_0000020000000.00000000000GG
    └── 45410822/
        └── 00000002/
```

Если приложение не находит игру, проверьте путь `ProStreet/game/NFSPS/default.xex`. Частая ошибка — лишняя папка `game/game`.

<details>
<summary>Если нет доступа к Android/data, скопируйте игру через ADB</summary>

Включите отладку по USB, подключите устройство к компьютеру и выполните команды из каталога, в котором лежит папка `game`.

```sh
adb shell mkdir -p /sdcard/Android/data/dev.ash.prostreet.personal/files/ProStreet
adb push game /sdcard/Android/data/dev.ash.prostreet.personal/files/ProStreet/
```

</details>

Для сенсорного управления нажмите **ПАД** в левом верхнем углу игры. Кнопка **СКРЫТЬ** убирает панель.

## Благодарности

Проект опирается на [ProStreet NX](https://github.com/Wivi2013/prostreet-nx), [NFSMW Recompiled Mobile](https://github.com/victorgbd/NFSMW-Recompiled-Mobile), [ReXGlue](https://github.com/rexglue/rexglue-sdk) и [libadrenotools](https://github.com/bylaws/libadrenotools). Неофициальный проект, не связан с Electronic Arts.

[Сведения о лицензиях](docs/RELEASE.md)
