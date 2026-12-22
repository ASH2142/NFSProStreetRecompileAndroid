<p align="center">
  <img src="docs/media/icon.svg" width="112" alt="Иконка ProStreet RU TU2">
</p>

<h1 align="center">Need for Speed: ProStreet</h1>

<p align="center">Android ARM64 · Русская версия TU2 · Геймпад и сенсорное управление</p>

<p align="center">
  <a href="https://github.com/ASH2142/NFSProStreetRecompileAndroid/releases/download/v0.5.0/ProStreet-RU-TU2-0.5.0-arm64.apk"><img src="docs/media/download.svg" width="420" alt="Скачать APK 0.5.0 для Android ARM64 (87,4 МБ)"></a>
</p>

<p align="center">
  <a href="#установка">Установка</a> ·
  <a href="https://github.com/ASH2142/NFSProStreetRecompileAndroid/releases/download/v0.5.0/ProStreet-RU-TU2-0.5.0-arm64.apk.sha256">SHA-256</a> ·
  <a href="https://github.com/ASH2142/NFSProStreetRecompileAndroid/releases/tag/v0.5.0">Страница релиза</a>
</p>

## Что нового в 0.5.0

- **Выше FPS на Retroid Pocket 5.** В Чикаго около 45 FPS вместо 36, в Портленде 48–50 вместо 43. Качество графики не снижено.
- **Счётчик FPS и времени кадра.** Показывает частоту кадров самой игры. Касание сворачивает его в метку «FPS», повторное возвращает.
- **Защита от застывшей картинки на устройствах с Turnip.** Раньше после сбоя GPU изображение могло остановиться до перезапуска игры. Исправление проверено на имитации сбоя. Короткие рывки при сбоях остаются возможны.
- **Порядок работы Vulkan.** Добавлены зависимости между проходами и копиями, очистка буферов перенесена внутрь прохода.

На Snapdragon 8 Elite (RMX6699) в Чикаго около 57 FPS, как и в 0.4.0. Замеры сделаны в разных заездах, поэтому сравнение приблизительное.

## Сенсорное управление

Нажмите **ПАД** в левом верхнем углу. Удерживайте газ правым пальцем и отклоняйте стик левым. Чем дальше стик от центра, тем сильнее поворот. Третьим пальцем можно включить нитро или сменить камеру, продолжая рулить.

| Элемент | Действие |
|---|---|
| Левый стик | Плавное руление с мёртвой зоной 8% |
| Крестовина | Навигация в меню |
| RT · LT | Газ · тормоз и задний ход |
| A · B · X в гонке | Ручник · нитро · камера |
| START | Пауза |

Каждое касание закрепляется за своей кнопкой до отпускания. Если палец соскользнёт с газа на тормоз, машина продолжит разгоняться.

Кнопка с процентами переключает видимость панели между 50%, 75% и 100%. Настройка сохраняется. Кнопка **СКРЫТЬ** убирает панель. При использовании физического геймпада панель скрывается автоматически, если вы не удерживаете экранные кнопки.

### Сенсорная панель на RMX6699

<p align="center">
  <a href="docs/media/rmx-panel.png"><img src="docs/media/rmx-panel.png" width="100%" alt="Панель 0.4.0 на RMX6699 с прозрачными педалями и аналоговым стиком"></a><br>
  <a href="docs/media/rmx-nitro.png"><img src="docs/media/rmx-nitro.png" width="49%" alt="Поворот с нитро в Чикаго"></a>
  <a href="docs/media/rmx-camera.png"><img src="docs/media/rmx-camera.png" width="49%" alt="Одновременно нажаты стик, газ и смена камеры"></a>
</p>

Слева — поворот с нитро, справа — смена камеры с удержанием газа и стика. Кадры сняты в 0.4.0, счётчика FPS на них ещё нет. В релизе заливка педалей и стика стала прозрачнее, чтобы лучше видеть спидометр и карту.

## Скриншоты с Retroid Pocket 5

<p align="center">
  <a href="docs/media/menu.png"><img src="docs/media/menu.png" width="49%" alt="Главное меню карьеры"></a>
  <a href="docs/media/pack.png"><img src="docs/media/pack.png" width="49%" alt="Борьба за позицию в первом повороте"></a><br>
  <a href="docs/media/hood.png"><img src="docs/media/hood.png" width="49%" alt="Вид с капота на трассе в Чикаго"></a>
  <a href="docs/media/finish.png"><img src="docs/media/finish.png" width="49%" alt="Финишная прямая третьего круга"></a>
</p>

## Установка

**Обновление с релизных версий 0.3.0–0.4.0.** Установите APK поверх текущей версии. Удалять приложение и заново копировать папку `game` не нужно.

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

На Snapdragon 8 Elite (SM8750) приложение автоматически выбирает системный Vulkan. На остальных устройствах, включая Retroid Pocket 5, используется Turnip.

## Благодарности

Проект опирается на [ProStreet NX](https://github.com/Wivi2013/prostreet-nx), [NFSMW Recompiled Mobile](https://github.com/victorgbd/NFSMW-Recompiled-Mobile), [ReXGlue](https://github.com/rexglue/rexglue-sdk) и [libadrenotools](https://github.com/bylaws/libadrenotools). Неофициальный проект, не связан с Electronic Arts.

[Сведения о лицензиях](docs/RELEASE.md)
