# ProStreet · Android

**Xbox 360 RU TU2**　/　**Android ARM64**　/　**Vulkan · Turnip**

Экспериментальный порт Need for Speed: ProStreet для Retroid Pocket 5. Игровой код перекомпилируется локально для ARM64. Работают встроенный геймпад, видео, звук и заезды с соперниками. На RX-8 в Портленде измерено около 43–44 FPS. На других устройствах результат может отличаться.

[Сборка APK](docs/BUILD.md) · [Установка](#установка) · [Если игра не запускается](#если-игра-не-запускается)

## Установка

**[Скачать ProStreet RU TU2 0.3.0 для Android ARM64](https://github.com/ASH2142/NFSProStreetRecompileAndroid/releases/download/v0.3.0/ProStreet-RU-TU2-0.3.0-arm64.apk)**

Выберите файл **ProStreet-RU-TU2-0.3.0-arm64.apk**. Внутри уже есть перекомпилированный модуль и мобильные шейдеры. Понадобится своя распакованная русская копия Xbox 360 с Media ID `711A72AA` и обновлением TU2. Подготовьте около 8 ГБ свободного места. Целевая платформа — Retroid Pocket 5, Android 10 или новее.

1. Установите APK и откройте **ProStreet RU TU2** один раз.
2. Скопируйте папку `game` целиком в `Android/data/dev.ash.prostreet.personal/files/ProStreet/` во внутренней памяти устройства.
3. Нажмите **Проверить файлы**. Приложение проверит версию игры, извлечёт обновление и установит поддерживаемые DLC. Оставьте папку на устройстве, игра читает архивы и ролики напрямую.

### Вручную

Проверьте структуру папок. В `NFSPS` нужен оригинальный дисковый `default.xex` без заранее применённого TU2. Каталог `45410822` необязателен.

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

### Через USB и ADB

Если файловый менеджер закрывает доступ к Android/data, включите отладку по USB и выполните команды из папки, где рядом лежат APK и каталог `game`.

```sh
adb install -r ProStreet-RU-TU2-0.3.0-arm64.apk
adb shell mkdir -p /sdcard/Android/data/dev.ash.prostreet.personal/files/ProStreet
adb push game /sdcard/Android/data/dev.ash.prostreet.personal/files/ProStreet/
```

### Управление и переход со старой версии

- Кнопка **ПАД** включает сенсорное управление, **СКРЫТЬ** убирает панель. Стрелки управляют меню и поворотами, **RT** — газ, **LT** — тормоз и задний ход, **A** — выбор, **B** — назад.
- **ProStreet Launcher** с внешним модулем — отдельное приложение. Для установки через `game` файл `ProStreet-Launcher-…` не нужен. Сохранения между приложениями автоматически не переносятся.
- Тестовый APK с подписью RP5Lab имеет тот же идентификатор, что и новый APK, но другую подпись. Android не установит обновление поверх него. Не удаляйте тестовую версию без резервной копии игры и сохранений. Если прогресс нельзя экспортировать, оставьте тестовую версию.

## Если игра не запускается

Проверьте вложенность. Путь должен заканчиваться на `ProStreet/game/NFSPS/default.xex`. Исключите двойное вложение `game/game`. ISO и ZIP не поддерживаются. Если приложение запрашивает отдельный модуль, проверьте название установленного APK.

[Инструкция для старого загрузчика](docs/LAUNCHER.md) · [Сборка и лицензии](docs/RELEASE.md)

## Благодарности

Проект опирается на [ProStreet NX](https://github.com/Wivi2013/prostreet-nx), [NFSMW Recompiled Mobile](https://github.com/victorgbd/NFSMW-Recompiled-Mobile), [ReXGlue](https://github.com/rexglue/rexglue-sdk) и [libadrenotools](https://github.com/bylaws/libadrenotools). Неофициальный проект, не связан с Electronic Arts.
