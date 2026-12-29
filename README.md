<p align="center">
  <img src="docs/media/icon.svg" width="112" alt="ProStreet RU TU2 icon">
</p>

<h1 align="center">Need for Speed: ProStreet</h1>

<p align="center"><b>English</b> · <a href="README.ru.md">Русский</a></p>

<p align="center">Android ARM64 · Russian version, TU2 · Gamepad and touch controls</p>

<p align="center">
  <a href="https://github.com/ASH2142/NFSProStreetRecompileAndroid/releases/download/v0.7.0/ProStreet-RU-TU2-0.7.0-arm64.apk"><img src="docs/media/download-en.svg" width="420" alt="Download APK 0.7.0 for Android ARM64 (87.4 MB)"></a>
</p>

<p align="center">
  <a href="#installation">Installation</a> ·
  <a href="https://github.com/ASH2142/NFSProStreetRecompileAndroid/releases/download/v0.7.0/ProStreet-RU-TU2-0.7.0-arm64.apk.sha256">SHA-256</a> ·
  <a href="https://github.com/ASH2142/NFSProStreetRecompileAndroid/releases/tag/v0.7.0">Release page</a>
</p>

> The app runs only the Russian Xbox 360 version of the game (Media ID `711A72AA`), so the game and the app's own screens are in Russian. Other versions are not supported.

## 0.8.0 in development

The download button above still installs **0.7.0**. The source branch includes these changes.

- **Two editions.** The launcher identifies Russian and US Xbox 360 copies from `default.xex` and selects the matching TU2. For the US edition, select the folder containing `default.xex`, `NFS`, `Movies` and `45410822`. Place the update in `45410822/000B0000`. Each edition has separate saves.
- **Launcher language.** Switch between English and Russian independently of the game edition.
- **Free DLC cars.** Uncheck this option under Game to disable vehicle packs while keeping your career and tracks. Some cars stay in the dealership with an unavailable price. Check the box and launch again to restore the packs.
- **Dealership.** Fixed missing function registrations in the Russian edition. Browsing cars on Retroid Pocket 5 no longer reproduced the reported crash.
- **Last error.** After a crash, reopen the launcher and select Last error → Copy report. Review the text before sharing. The app keeps one local report and never sends it automatically. Native crash details depend on available Android logs.

A two-lap race in Nevada was completed on Retroid Pocket 5 with the US edition. The vehicle pack toggle was tested with the Russian edition.

## What's new in 0.7.0

- **Start screen.** Choose the game folder, the resolution and the GPU driver, then press **ИГРАТЬ** (Play). It works by touch and with a gamepad.
- **Game resolution.** From 640×360 to 1920×1080, with 1280×720 as on Xbox 360 by default. Lower is faster, higher is sharper.
- **Any folder.** The game can now live in any folder on the device. Android does not let you pick the storage root itself. SD cards are untested.
- **Adreno 610 starts.** The game no longer shows a black screen there, but races run at only about 14 FPS (Lenovo TB128FU).
- **Driver choice.** System Vulkan, the built-in Turnip or your own Turnip package.
- **Other GPUs.** Devices without Adreno now use the system driver instead of Turnip, which cannot work there. **Mali is untested.**
- **Checked on** Retroid Pocket 5 and Lenovo TB128FU. RMX6699 has not been rechecked with 0.7.0.

**Known issue.** On Retroid Pocket 5 the GPU occasionally hangs. The console recovers by itself and you see a short stutter. If the picture ever freezes completely, restart the game.

## Start screen

| Section | What you can set |
|---|---|
| **Игра** (Game) | The game folder. Another folder needs access to all files, Android asks for it |
| **Графика** (Graphics) | Game resolution, screen resolution, and GSR, FSR or CAS upscaling |
| **Драйвер** (Driver) | Auto, system Vulkan, Turnip, or a driver from a .zip package (Adreno only) |

Auto uses the system driver on Snapdragon 8 Elite (SM8750) and on GPUs other than Adreno, and Turnip everywhere else. If a driver lacks something the game needs, the app closes and says what is missing the next time you open it. The system driver of Retroid Pocket 5 is one of those, so keep Auto there.

## Touch controls

| In a race | Action |
|---|---|
| Arrow buttons | Steering. A joystick with gradual steering can be chosen in the settings |
| Right pedal | Throttle. The bottle at its top is nitrous |
| Wide pedal | Brake and reverse. You can slide from it onto the throttle |
| Lever above the brake | Handbrake |
| Mirror at the bottom | Look back |
| Left column, top to bottom | Settings, pause, camera, reset to track |

Menus show a direction pad, A, B, X, Y, LB, RB and START.

The **gear icon** opens the settings: steering type (Руль), button visibility of 50, 75 or 100% (Видимость), FPS counter (FPS) and minimap (Карта). The minimap can only be switched during a race.

Pressing anything on a physical gamepad hides the panel, touching the screen brings it back.

### The panel on Snapdragon 8 Elite (RMX6699)

<p align="center">
  <a href="docs/media/rmx-race.png"><img src="docs/media/rmx-race.png" width="100%" alt="Race in Chicago: steering, pedals, speedometer and minimap"></a><br>
  <a href="docs/media/rmx-menu.png"><img src="docs/media/rmx-menu.png" width="70%" alt="Menu buttons on the drag results screen"></a>
</p>

## Performance

| Device | Chicago | Portland |
|---|---|---|
| Snapdragon 8 Elite (RMX6699) | about 57 FPS | — |
| Retroid Pocket 5 | about 45 FPS | 48–50 FPS |
| Adreno 610, 4 GB RAM (Lenovo TB128FU) | 10–16 FPS | — |

Measured in version 0.5.0 in different races, so the figures are approximate. Adreno 610 was measured in 0.7.0 on the starting grid. A lower game resolution hardly helps there.

Game resolution on Retroid Pocket 5, version 0.7.0, the same scene in the Willow Springs paddock:

| Resolution | FPS |
|---|---|
| 1280×720 | 48–50 |
| 960×540, also with GSR | 60 |
| 960×540 with FSR | 48–54 |

At 640×360 a race also ran at 60 FPS, at 1920×1080 at 38–44 FPS.

## Retroid Pocket 5 screenshots

<p align="center">
  <a href="docs/media/menu.png"><img src="docs/media/menu.png" width="49%" alt="Career main menu"></a>
  <a href="docs/media/pack.png"><img src="docs/media/pack.png" width="49%" alt="Fighting for position in the first corner"></a><br>
  <a href="docs/media/hood.png"><img src="docs/media/hood.png" width="49%" alt="Hood view in Chicago"></a>
  <a href="docs/media/finish.png"><img src="docs/media/finish.png" width="49%" alt="Finish straight on the third lap"></a>
</p>

## Installation

**Updating from release versions 0.3.0–0.6.0.** Install the APK over the current version. There is no need to uninstall the app or copy the `game` folder again.

**First installation**

You need Android 10 or newer, about 8 GB of free space and your own extracted Russian Xbox 360 copy of the game with Media ID `711A72AA` and title update TU2.

1. Install the APK and open **ProStreet RU TU2** once.
2. Copy the whole `game` folder to `Android/data/dev.ash.prostreet.personal/files/ProStreet/` in the device's internal storage, or to any other folder and pick it with **Выбрать папку** (Choose folder).
3. Return to the app and tap **ИГРАТЬ** (Play). The app applies TU2 and installs supported DLC by itself.

**Keep the `game` folder on the device.** The game reads its files directly from it.

### Contents of the game folder

Use the original `default.xex` from the disc, without TU2 applied beforehand. The `45410822` folder with DLC is optional.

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

If the app cannot find the game, check the path `ProStreet/game/NFSPS/default.xex`. A common mistake is an extra `game/game` folder.

<details>
<summary>If Android/data is not accessible, copy the game with ADB</summary>

Enable USB debugging, connect the device to a computer and run these commands from the directory that contains the `game` folder.

```sh
adb shell mkdir -p /sdcard/Android/data/dev.ash.prostreet.personal/files/ProStreet
adb push game /sdcard/Android/data/dev.ash.prostreet.personal/files/ProStreet/
```

</details>

## Credits

The project builds on [ProStreet NX](https://github.com/Wivi2013/prostreet-nx), [NFSMW Recompiled Mobile](https://github.com/victorgbd/NFSMW-Recompiled-Mobile), [prostreet-ios](https://github.com/DogFoxX/prostreet-ios) (touch control layout), [ReXGlue](https://github.com/rexglue/rexglue-sdk) and [libadrenotools](https://github.com/bylaws/libadrenotools). This is an unofficial project, not affiliated with Electronic Arts.

[License information](docs/RELEASE.md) (in Russian)
