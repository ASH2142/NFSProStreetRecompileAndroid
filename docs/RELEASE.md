# Сведения о лицензиях

[Установка APK](../README.ru.md#установка)

## Открытые вопросы распространения

- В [архиве Turnip R8](https://github.com/K11MCH1/AdrenoToolsDrivers/releases/tag/v26.0.0-rc08) есть драйвер и meta.json. Базовый коммит Mesa e9a83d530cce. Состав патчей и полный набор [уведомлений Mesa](https://docs.mesa3d.org/license.html) для конкретного бинарника ещё не подтверждены.
- В [мобильном Most Wanted](https://github.com/victorgbd/NFSMW-Recompiled-Mobile/tree/248aff9c58b1435dd23332bcf3d1b9ee46e6a9b8) корневая лицензия GPLv3, у SDK отдельные условия BSD. Нужна проверка происхождения изменений SDK и состава распространяемых исходников.
- В librexruntime.so входят статические библиотеки FFmpeg и libmspack. Проверить [условия FFmpeg](https://ffmpeg.org/legal.html) и [LGPL 2.1, раздел 6](https://www.gnu.org/licenses/old-licenses/lgpl-2.1.html#section6), собрать соответствующие исходники, изменения и материалы для повторной линковки. Одних текстов лицензий недостаточно.
- В APK включены доступные локальные уведомления SDK, SDL, libadrenotools, linkernsbypass и ряда зависимостей. Проверка лицензий не завершена.
