# Локальная сборка для Retroid Pocket 5

[Вернуться к установке](../README.md#установка)

Скрипты рассчитаны на macOS Apple Silicon и Bash. Запускайте команды из корня проекта. Понадобятся Git, Python 3.10+, Ninja, make, rsync, xxd и Android Build Support из Unity с OpenJDK, NDK r27c, Android SDK Platform 34, Build Tools 36.0.0 и Platform Tools. В Android SDK установите CMake 3.22.1.

```sh
export UNITY_ANDROID="/Applications/Unity/Hub/Editor/6000.5.1f1/PlaybackEngines/AndroidPlayer"
export PATH="$UNITY_ANDROID/SDK/platform-tools:$UNITY_ANDROID/OpenJDK/bin:$PATH"
mkdir -p build private/711A72AA/{game_root,update,shaders}
python3 -m venv build/venv
source build/venv/bin/activate
python3 -m pip install xxhash cmake==3.31.10
```

Если Unity установлена в другом месте, поправьте UNITY_ANDROID. Укажите путь без пробелов для каталога проекта.

## 1. Подготовьте личную копию

Используйте распакованную русскую Xbox 360 версию с Media ID `711A72AA`. Эта сборка ожидает уже обновлённый исполняемый файл. Подготовка образа диска и применение TU2 выполняются отдельно. Сохраните оригинал. Повторно применять TU2 к обновлённому XEX нельзя.

| Путь под `private/711A72AA/` | Содержимое |
|---|---|
| `game_root/default.xex` | Исполняемый файл после TU2, версия 0.0.2.16 |
| `game_root/NFS/` и `game_root/Movies/` | Полное содержимое двух папок с диска |
| `update/` | Три файла TU2 из [схемы установки](../README.md#вручную) |
| `shaders/nfsps_shaders.nfsp` | Исходная совместимая библиотека [ProStreet NX Release1](https://github.com/Wivi2013/prostreet-nx/releases/tag/Release1) |

Сверьте SHA-256 через `shasum -a 256`. Скрипты также проверяют их до генерации.

```text
c9bb23b0a26205321f2b060da59d051d657924373f7d4e9118708ca31a361e4b  default.xex
8bdf6372517c2a62fd149342c1fc9f5b10d34d0ae6b2d8ff4d484aa5d6bbc8f6  nfsps_shaders.nfsp
```

## 2. Зависимости

Распакуйте mac-arm64 из [ReXGlue SDK v0.10.0](https://github.com/rexglue/rexglue-sdk/releases/tag/v0.10.0) в `build/rex`. Проверьте наличие `build/rex/mac-arm64/bin/rexglue` и `build/rex/mac-arm64/include`. Используйте отдельные рабочие копии зависимостей. Скрипты адаптируют файлы внутри build.

```sh
git clone https://github.com/Wivi2013/prostreet-nx build/prostreet-nx
git -C build/prostreet-nx checkout 9d6a21346266ba0536e2e423977eb6b433a27e00
git clone https://github.com/victorgbd/NFSMW-Recompiled-Mobile build/mw-android
git -C build/mw-android checkout 248aff9c58b1435dd23332bcf3d1b9ee46e6a9b8
git clone --depth 1 -b v0.10.0 https://github.com/rexglue/rexglue-sdk build/upstream
git -C build/upstream submodule update --init --depth 1 --jobs 6
bash src/android/build.sh
```

Последняя команда готовит Turnip, вспомогательные библиотеки и локальный тестовый ключ. Храните ключ вне Git. Эта конфигурация предназначена для отладки.

## 3. Шейдеры, ARM64 и APK

```sh
VAL="$UNITY_ANDROID/NDK/shader-tools/darwin-x86_64/spirv-val"
python3 tools/prepare_probe.py private/711A72AA/shaders/nfsps_shaders.nfsp "$VAL" build/probe.bin
python3 tools/ru_shaders.py
bash tools/ru_codegen.sh
bash tools/ru_android.sh all
bash tools/ru_link.sh
bash tools/ru_module.sh
bash tools/ru_apk.sh --launcher-only
python3 tools/ru_install.py --check
```

`ru_module.sh` создаёт приватный файл `private/711A72AA/modules/libprostreet_ru.so` и индекс `build/ru-index/GameFiles.java`. В модуль входят игровой код ARM64, JNI, обработчики и рендерер. При запуске загрузчик копирует модуль в закрытый каталог приложения и проверяет SHA-256 копии перед загрузкой. APK принимает только модуль с хешем из индекса. Воспроизводимость хеша на другом компьютере пока не проверена.

`ru_apk.sh --launcher-only` использует готовый индекс, Java и библиотеки рантайма. Скрипт проверяет подпись, состав архива и экспортируемые символы. Команда `bash tools/ru_apk.sh` без флага выполняет оба этапа.

Для локального теста используется ключ lab-debug. Перед публикацией задайте `RU_KEYSTORE` и `RU_PASSWORD_FILE` с абсолютными путями к собственному ключу и файлу пароля вне Git, проверьте лицензии и уведомления зависимостей. При смене подписи Android не обновит тестовую установку поверх старой. Сохраните данные до удаления приложения. Не публикуйте модуль, данные игры, ключи или каталог сборки целиком.

Проверьте, что `build/ProStreetRU.apk` создан. Скрипт сборки записывает в APK список имён и размеров из локального набора и контрольные суммы XEX и мобильных шейдеров. Не добавляйте другие файлы в NFS или Movies. Для ручной установки скопируйте `private/711A72AA/shaders/ru-compact.nfsp` на устройство под именем `shaders/nfsps_shaders.nfsp`. Скрипт установки делает это автоматически.

[Установить на устройство](../README.md#установка)
