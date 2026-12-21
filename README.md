# Need for Speed: ProStreet · Android

## Установка

**[Скачать ProStreet RU TU2 0.3.0 для Android ARM64](https://github.com/ASH2142/NFSProStreetRecompileAndroid/releases/download/v0.3.0/ProStreet-RU-TU2-0.3.0-arm64.apk)**

Понадобятся Android 10 или новее, около 8 ГБ свободного места и своя распакованная русская копия игры для Xbox 360 с Media ID `711A72AA` и обновлением TU2. Приложение проверено на Retroid Pocket 5.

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
