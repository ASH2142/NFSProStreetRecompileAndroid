<p align="center">
  <img src="docs/media/icon.svg" width="112" alt="Иконка ProStreet RU TU2">
</p>

<h1 align="center">Need for Speed: ProStreet</h1>

<p align="center"><a href="README.md">English</a> · <b>Русский</b></p>

<p align="center">Android ARM64 · Русская версия TU2 · Геймпад и сенсорное управление</p>

<p align="center">
  <a href="https://github.com/ASH2142/NFSProStreetRecompileAndroid/releases/download/v0.7.0/ProStreet-RU-TU2-0.7.0-arm64.apk"><img src="docs/media/download.svg" width="420" alt="Скачать APK 0.7.0 для Android ARM64 (87,4 МБ)"></a>
</p>

<p align="center">
  <a href="#установка">Установка</a> ·
  <a href="https://github.com/ASH2142/NFSProStreetRecompileAndroid/releases/download/v0.7.0/ProStreet-RU-TU2-0.7.0-arm64.apk.sha256">SHA-256</a> ·
  <a href="https://github.com/ASH2142/NFSProStreetRecompileAndroid/releases/tag/v0.7.0">Страница релиза</a>
</p>

## Что нового в 0.7.0

- **Стартовый экран.** Выберите папку игры, разрешение и драйвер, затем нажмите **ИГРАТЬ**. Управляется касанием и геймпадом.
- **Разрешение игры.** От 640×360 до 1920×1080, по умолчанию 1280×720, как на Xbox 360. Меньше — быстрее, больше — чётче.
- **Любая папка.** Игра может лежать в любой папке в памяти устройства. Сам корень памяти Android выбрать не даёт. SD-карта не проверялась.
- **Запуск на Adreno 610.** Чёрного экрана там больше нет, но в гонке всего около 14 FPS (Lenovo TB128FU).
- **Выбор драйвера.** Системный Vulkan, встроенный Turnip или свой пакет с Turnip.
- **Другие GPU.** Без Adreno приложение теперь берёт системный драйвер, а не Turnip, который там работать не может. **На Mali не проверено.**
- **Проверено на** Retroid Pocket 5 и Lenovo TB128FU. На RMX6699 версия 0.7.0 повторно не проверялась.

**Известная проблема.** На Retroid Pocket 5 GPU изредка зависает. Консоль восстанавливается сама, и вы видите короткий рывок. Если картинка застынет полностью, перезапустите игру.

## Стартовый экран

| Раздел | Что настраивается |
|---|---|
| **Игра** | Папка игры. Для другой папки нужен доступ ко всем файлам, Android его запросит |
| **Графика** | Разрешение игры, разрешение экрана и увеличение GSR, FSR или CAS |
| **Драйвер** | Авто, системный Vulkan, Turnip или драйвер из .zip (только для Adreno) |

«Авто» берёт системный драйвер на Snapdragon 8 Elite (SM8750) и на GPU других марок, на остальных устройствах — Turnip. Если драйверу не хватает чего-то нужного игре, приложение закроется и при следующем открытии скажет, чего именно. Так ведёт себя системный драйвер Retroid Pocket 5, поэтому оставьте там «Авто».

## Сенсорное управление

| В гонке | Действие |
|---|---|
| Кнопки со стрелками | Руль. В настройках можно выбрать джойстик с плавным поворотом |
| Правая педаль | Газ. Баллон в её верхней части — нитро |
| Широкая педаль | Тормоз и задний ход. С неё можно соскользнуть на газ |
| Рычаг над тормозом | Ручник |
| Зеркало внизу | Вид назад |
| Слева сверху вниз | Настройки, пауза, камера, возврат на трассу |

В меню на экране крестовина, A, B, X, Y, LB, RB и START.

**Шестерёнка** открывает настройки: тип руля, видимость кнопок (50, 75 или 100%), счётчик FPS и миникарта. Карту можно переключить только во время гонки.

Нажатие на физическом геймпаде убирает панель, касание экрана возвращает её.

### Панель на Snapdragon 8 Elite (RMX6699)

<p align="center">
  <a href="docs/media/rmx-race.png"><img src="docs/media/rmx-race.png" width="100%" alt="Гонка в Чикаго: руль, педали, спидометр и миникарта"></a><br>
  <a href="docs/media/rmx-menu.png"><img src="docs/media/rmx-menu.png" width="70%" alt="Кнопки меню на экране результатов дрэга"></a>
</p>

## Производительность

| Устройство | Чикаго | Портленд |
|---|---|---|
| Snapdragon 8 Elite (RMX6699) | около 57 FPS | — |
| Retroid Pocket 5 | около 45 FPS | 48–50 FPS |
| Adreno 610, 4 ГБ памяти (Lenovo TB128FU) | 10–16 FPS | — |

Замеры сделаны в версии 0.5.0 в разных заездах, поэтому они приблизительные. Adreno 610 измерен в 0.7.0 на стартовой решётке. Снижение разрешения игры там почти не помогает.

Разрешение игры на Retroid Pocket 5, версия 0.7.0, одна и та же сцена в паддоке Уиллоу-Спрингс:

| Разрешение | FPS |
|---|---|
| 1280×720 | 48–50 |
| 960×540, в том числе с GSR | 60 |
| 960×540 с FSR | 48–54 |

Гонка в 640×360 тоже шла с 60 FPS, в 1920×1080 — с 38–44 FPS.

## Скриншоты с Retroid Pocket 5

<p align="center">
  <a href="docs/media/menu.png"><img src="docs/media/menu.png" width="49%" alt="Главное меню карьеры"></a>
  <a href="docs/media/pack.png"><img src="docs/media/pack.png" width="49%" alt="Борьба за позицию в первом повороте"></a><br>
  <a href="docs/media/hood.png"><img src="docs/media/hood.png" width="49%" alt="Вид с капота на трассе в Чикаго"></a>
  <a href="docs/media/finish.png"><img src="docs/media/finish.png" width="49%" alt="Финишная прямая третьего круга"></a>
</p>

## Установка

**Обновление с релизных версий 0.3.0–0.6.0.** Установите APK поверх текущей версии. Удалять приложение и заново копировать папку `game` не нужно.

**Первая установка**

Понадобятся Android 10 или новее, около 8 ГБ свободного места и своя распакованная русская копия игры для Xbox 360 с Media ID `711A72AA` и обновлением TU2.

1. Установите APK и один раз откройте **ProStreet RU TU2**.
2. Скопируйте папку `game` целиком в `Android/data/dev.ash.prostreet.personal/files/ProStreet/` во внутренней памяти устройства или в любую другую папку и укажите её кнопкой **Выбрать папку**.
3. Вернитесь в приложение и нажмите **ИГРАТЬ**. Приложение само применит TU2 и установит поддерживаемые DLC.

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

## Благодарности

Проект опирается на [ProStreet NX](https://github.com/Wivi2013/prostreet-nx), [NFSMW Recompiled Mobile](https://github.com/victorgbd/NFSMW-Recompiled-Mobile), [prostreet-ios](https://github.com/DogFoxX/prostreet-ios) (раскладка сенсорного управления), [ReXGlue](https://github.com/rexglue/rexglue-sdk) и [libadrenotools](https://github.com/bylaws/libadrenotools). Неофициальный проект, не связан с Electronic Arts.

[Сведения о лицензиях](docs/RELEASE.md)
