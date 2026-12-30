# АэроЛаунчер (AeroLauncher)

Полноценный лаунчер для Android: запускает **обычные Java-программы** (класс с
`main` или jar), **ставит Minecraft и модлоадеры прямо на телефон**, умеет
**аккаунты Microsoft**, **сборки Modrinth (.mrpack)** и собирает командную строку
для тяжёлых модовых сборок — включая **Create: Aeronautics**.

Kotlin + Jetpack Compose, собирается в Android Studio.

---

## 1. Честный вердикт — прочитай до сборки

> Локализация полная: русский и английский (переключается языком системы) —
> 502 строки в `values/strings.xml` и `values-en/strings.xml`. Переведено всё:
> интерфейс, мастер настройки, уведомления, панель задач, проверки профиля,
> отчёт диагностики и тексты ошибок (проверка паритета ключей — автоматическая).

| Возможность | Статус |
|---|---|
| Запуск любого класса с `main` / jar | **Работает** |
| Установка Minecraft из манифеста Mojang (client.jar, библиотеки, ассеты) | **Работает** |
| Установка Fabric (meta.fabricmc.net) | **Работает** |
| Установка Forge / NeoForge (официальный installer.jar через JRE) | **Работает** |
| Сборки Modrinth: поиск, установка .mrpack, авто-Minecraft + лоадер + профиль | **Работает** |
| Импорт сборок CurseForge (.zip с manifest.json) | **Работает** (нужен API-ключ) |
| «Create: Aeronautics + оптимизации» в один клик | **Работает** |
| Редактор options.txt (графика, FPS, дальность) прямо в лаунчере | **Работает** |
| Импорт сборок CurseForge по ссылке на .zip | **Работает** |
| Игровое окно (SurfaceView) + сенсорное управление (джойстик, кнопки, камера) | **Готово на стороне лаунчера** (нужен рантайм, см. `docs/BRIDGE.md`) |
| Менеджер игрового рантайма: пакет `jre/` + `gl/` + `natives/`, чек-лист готовности | **Работает** |
| Продление токена Microsoft перед запуском | **Работает** |
| Экспорт / импорт профилей (.json) | **Работает** |
| Мастер первого запуска + быстрая настройка сборки «с нуля» | **Работает** |
| Установка сборок по ссылке (Modrinth / .mrpack / CurseForge .zip) | **Работает** |
| Виджет быстрого запуска на домашнем экране | **Работает** |
| Автозамена старых версий модов при обновлении | **Работает** |
| Экспорт диагностики (отчёт для поддержки) | **Работает** |
| Уведомления о ходе установок (фоновый сервис) | **Работает** |
| Проверка профиля: сухая сборка команды + поиск недостающих файлов | **Работает** |
| Резервное копирование: профили, аккаунты, настройки | **Работает** |
| Раскладки сенсорного управления (minimal / minecraft / full), чувствительность камеры | **Работает** |
| Редактор раскладки: блоки кнопок перетаскиванием | **Работает** |
| Светлая и тёмная тема интерфейса | **Работает** |
| Обновление модов до свежих версий (одна кнопка) | **Работает** |
| Кэш манифеста версий (список работает и без сети) | **Работает** |
| Уведомление о завершении с кнопкой открытия, проверка свободного места | **Работает** |
| Моды-оптимизации в один клик (Embeddium, FerriteCore, ModernFix…) | **Работает** |
| Аккаунты: оффлайн + Microsoft (device-code, Xbox Live, скины) | **Работает** (нужен свой Client ID Azure) |
| Лаунчерная логика запуска: `version.json`, `inheritsFrom`, `rules`, нативки, `${...}` | **Работает** |
| Профили, пресеты JVM (Aikar), рендереры (Zink/GL4ES/VirGL), логи процесса | **Работает** |
| Вывод 3D-картинки игры на экран телефона | **Нужен графический мост** — раздел 10 |
| «Потянет Create: Aeronautics» | **Зависит от железа** — таблица ниже |

### Create: Aeronautics на телефоне: чего ждать

Create: Aeronautics — один из самых тяжёлых модов: физика и анимация огромных
воздушных кораблей, кастомный рендер. Даже на десктопе он требователен.

| Параметр | Минимум | Комфортно |
|---|---|---|
| ОЗУ | 8 ГБ (6 ГБ под JVM) | 12 ГБ (8 ГБ под JVM) |
| Процессор | Snapdragon 8 Gen 1 / Dimensity 9000 | Snapdragon 8 Gen 2/3 |
| GPU-мост | Vulkan (Zink) | Vulkan (Zink), драйвер Turnip |
| Android | 8.0+ | 12+ |
| Ожидаемый FPS | 5–12 | 10–25 |

Это **не** «60 FPS на максималках»: на телефоне такая сборка работает в режиме
«посмотреть и полетать». Лаунчер делает всё, что зависит от него (параметры,
память, оптимизации, аккаунт), чудес с железом он не делает.

---

## 2. Что нужно для сборки

1. **Android Studio** (Hedgehog или новее) — https://developer.android.com/studio
2. JDK 17 — идёт в комплекте с Android Studio.
3. Телефон с Android 8.0+ и разрешённой установкой из неизвестных источников.

## 3. Сборка APK

1. Android Studio → **Open** → выбери папку `AeroLauncher`.
2. Дождись синхронизации Gradle (первый раз качает зависимости).
   > В проекте лежит `gradle-wrapper.properties` (Gradle 8.2+). Скрипты `gradlew`
   > Studio создаёт при первой синхронизации; если их нет — `gradle wrapper --gradle-version 8.2`.
   > Также понадобятся **NDK** и **CMake**: SDK Manager → SDK Tools →
   > «NDK (Side by side)» и «CMake» — из них собирается нативный мост (игровое окно).
3. **Build → Build App Bundle(s) / APK(s) → Build APK(s)**.
4. Готовый файл: `app/build/outputs/apk/debug/app-debug.apk`
5. Скопируй APK на телефон и установи. При **первом запуске приложения** откроется
   **мастер настройки**: Java → игровой рантайм → сборка → аккаунт. Запустить его
   заново можно из Настроек.

Или из терминала: `gradle assembleDebug`.

## 4. Java-рантайм

Android не содержит JRE — ставится **OpenJDK для Android (aarch64)** (такие сборки
использует PojavLauncher, проект `android-openjdk-build-multiarch`).

**Настройки → Java-рантайм → вставить ссылку на архив (`.tar.xz`/`.tgz`/`.zip`) → «Скачать и установить».**
Лаунчер сам распакует архив, найдёт `bin/java` и снимет права на запись
(требование Android 10+).

## 5. Аккаунты

Экран **«Аккаунты»** (иконка человека на главном экране):

- **Оффлайн**: просто ник — для локальных миров и серверов без проверки лицензии.
- **Microsoft**: вход по коду (device-code flow).
  1. В **Настройках** впиши **Application (client) ID** приложения Azure:
     `portal.azure.com` → *App registrations* → *New registration* → в разделе
     *Authentication* включи **Allow public client flows**.
  2. Нажми «Войти через Microsoft» → откроется `microsoft.com/link` → введи код.
  3. Лаунчер сам пройдёт Xbox Live → XSTS → Minecraft Services, сохранит токены,
     подтянет **скин и плащ** и подставит UUID в запуск.
- Активный аккаунт подставляется в новые профили; для конкретного профиля аккаунт
  выбирается в редакторе профиля (раздел «Minecraft»).

## 6. Установка Minecraft и модлоадеров

Экран **«Установка Minecraft»** (иконка загрузки):

1. **Каталог игры** — папка, где появятся `versions/`, `libraries/`, `assets/`.
2. **Ванильные версии** — список из манифеста Mojang, кнопка «Установить» качает
   всё (client.jar, библиотеки, ассеты).
3. **Модлоадеры**:
   - **Fabric** — ставится сразу (meta.fabricmc.net);
   - **Forge** — поле версии вида `1.20.1-47.2.0`, качается официальный
     installer.jar и запускается тем же JRE (`--installClient`);
   - **NeoForge** — поле версии вида `20.4.100`, тот же механизм.
4. **Оптимизации** — один клик: Embeddium, FerriteCore, ModernFix, Saturn,
   EntityCulling, ImmediatelyFast, MemoryLeakFix (каждый ставится, только если
   есть подходящая версия под твой лоадер).

## 7. Сборки и моды (Modrinth)

Экран **«Сборки и моды»** (иконка коробки):

- **Поиск по Modrinth** — сборки и моды прямо на телефоне.
- Установка сборки «в один клик»: скачивается `.mrpack`, раскладывается
  `mods/`, `config/`, ставится Minecraft, нужный модлоадер и **создаётся готовый
  профиль** (пресет «Create: Aeronautics», Zink, 4 ГБ RAM).
- **«Установить .mrpack с устройства»** — если файл уже скачан.
- **«Установить сборку CurseForge (.zip)»** — формат `manifest.json` + `overrides`;
  моды качаются через API CurseForge (бесплатный ключ — в Настройках), дальше
  та же цепочка: Minecraft → модлоадер → готовый профиль.
- В поиске можно сразу найти `Create Aeronautics` и поставить сборку с ним.

### Create: Aeronautics в один клик

Экран «Установка Minecraft» → блок «Оптимизации» → кнопка
**«Create: Aeronautics + оптимизации»**: поставит в `mods/` Create, Flywheel,
Create: Aeronautics и набор оптимизаций (Embeddium, FerriteCore, ModernFix…)
под выбранную версию и лоадер. Проекты, которых нет под твою версию, просто
пропускаются — в логе видно, что именно встало.

## 8. Произвольная Java-программа

Главный экран → **+** → **«Java-программа (main / jar)»**:

1. Путь к JAR (кнопка «Выбрать файл» копирует его в приложение).
2. Главный класс — например `com.example.Main`; пусто = запуск через `java -jar`.
3. Память, пресет JVM, аргументы, переменные окружения — по желанию.

Вывод (stdout+stderr) идёт в консоль и в лог-файл, которым можно поделиться.

## 9. Minecraft + Create: Aeronautics — ручная настройка профиля

Если ставишь сборку руками (например, скопировал `.minecraft` с ПК):

| Поле | Значение |
|---|---|
| `version.json` | `versions/<версия>/<версия>.json` (Forge/NeoForge/Fabric) |
| Каталог игры | папка с `mods/`, `config/`, `saves/` |
| Каталог libraries | папка `libraries` (пусто = `<gameDir>/libraries`) |
| Каталог assets | папка `assets` (пусто = `<gameDir>/assets`) |
| Нативные библиотеки | папка arm64 `.so` из рантайма PojavLauncher / FCL |
| Аккаунт | Microsoft (для лицензионных серверов) или оффлайн |
| RAM | 6144–8192 МБ (устройство с 12 ГБ ОЗУ) |
| Пресет | **Create: Aeronautics** |
| Рендер | **Zink (Vulkan)** |

Пресет «Create: Aeronautics» содержит флаги Aikar:

```
-XX:+UseG1GC -XX:+ParallelRefProcEnabled -XX:MaxGCPauseMillis=200
-XX:+UnlockExperimentalVMOptions -XX:+DisableExplicitGC -XX:+AlwaysPreTouch
-XX:G1NewSizePercent=30 -XX:G1MaxNewSizePercent=40 -XX:G1HeapRegionSize=8M
-XX:G1ReservePercent=20 -XX:G1HeapWastePercent=5 -XX:G1MixedGCCountTarget=4
-XX:InitiatingHeapOccupancyPercent=15 -XX:G1MixedGCLiveThresholdPercent=90
-XX:G1RSetUpdatingPauseTimePercent=5 -XX:SurvivorRatio=32 -XX:MaxTenuringThreshold=1
```

Рендер Zink выставляет окружение:

```
GALLIUM_DRIVER=zink
MESA_GL_VERSION_OVERRIDE=4.6
MESA_GLSL_VERSION_OVERRIDE=460
ZINK_DESCRIPTORS=lazy
TU_DEBUG=noconform
```

Обязательные моды-оптимизации (или кнопка «Поставить моды-оптимизации» в разделе 6):
**Embeddium**, **FerriteCore**, **ModernFix**, **Saturn**, **EntityCulling**,
**ImmediatelyFast**. Настройки игры: дальность прорисовки 4–6 чанков, mipmap off,
симуляция 4–6, вертикальная синхронизация выкл., шейдеры не ставить.

Эти же настройки выставляются прямо в лаунчере: в редакторе профиля кнопка
**«Редактор options.txt»** — там дальность прорисовки, FOV, максимум FPS, частицы,
масштаб интерфейса, плавное освещение и пресет **«Create: Aeronautics»**
(дальность 5, mipmap 0, частицы minimal). Есть и «сырой» редактор всего файла.

## 10. Графический мост — почему 3D не появится «сам»

Главный технический подводный камень, обозначенный честно. Полная техзаписка —
`docs/BRIDGE.md`.

Обычная Java-программа рисует через AWT/Swing или GLFW+OpenGL. В Android нет ни
X11, ни десктопного OpenGL — есть OpenGL ES и `SurfaceView`. Для картинки игр
нужны три слоя:

1. **Трансляция OpenGL** — Mesa с драйвером Zink (OpenGL 4.6 поверх Vulkan) или
   GL4ES. Библиотеки кладутся в папку `gl` лаунчера (попадают в `LD_LIBRARY_PATH`
   и `LIBGL_DRIVERS_PATH`).
2. **Нативные сборки LWJGL под arm64** — в папку `natives` (или поле профиля
   «Каталог нативных библиотек»).
3. **Мост AWT ↔ SurfaceView** — пропатченный AWT и GLFW, рисующие в `Surface`
   лаунчера. Он есть в PojavLauncher и Fold Craft Launcher.

**Что уже сделано в лаунчере:**

- игровое окно `GameActivity` (SurfaceView, полноэкранный landscape-режим);
- **нативный модуль** `app/src/main/cpp/aero_bridge.c` (C ABI + JNI): запуск JVM
  внутри процесса (`dlopen libjvm.so` → `JNI_CreateJavaVM` → `main()`), передача
  Surface в рантайм, прокидывание ввода;
- **сенсорное управление** `ui/ControlOverlay.kt`: джойстик (W/A/S/D), кнопки
  (прыжок, Shift, Sprint, E, Q, ESC, F5), камера перетаскиванием пальцем;
- контракт для рантайма `aero_bridge.h` + `bridge/GameBridge.kt`.

**Чего не хватает:** самого игрового рантайма — сборки JDK для Android с
пропатченным AWT, которая рисует в `ANativeWindow` из `aero_bridge_window()`.
Её берут из PojavLauncher (проект `android-openjdk-build-multiarch`) — шаги
переноса расписаны в `docs/BRIDGE.md`.

**Установка рантайма.** В Настройках есть блок **«Игровой рантайм»**: чек-лист
компонентов (что есть, чего не хватает) и установка пакета по ссылке или из
файла. Пакет — архив с папками:

```
jre/      → bin/java, lib/server/libjvm.so, lib/libawt_xawt.so
gl/       → libGL.so, libgallium*, zink_dri.so  (Mesa/Zink или GL4ES)
natives/  → liblwjgl*.so  (arm64-сборки LWJGL)
```

Файлы распознаются и без папок — по именам (`libjvm.so`, `libawt_xawt.so`,
`libGL.so`, `liblwjgl*.so`). Лаунчер сам разложит их по своим каталогам.

**Практический вывод:** чтобы играть прямо сейчас — ставь PojavLauncher или
Fold Craft Launcher (в «Настройках» есть кнопка быстрого открытия). Установленные
через AeroLauncher сборки совместимы с обычными лаунчерами (стандартные
`versions/`, `libraries/`, `assets/`, `mods/`).

## 11. Структура проекта

```
AeroLauncher/
├── settings.gradle.kts / build.gradle.kts / gradle.properties
├── gradle/wrapper/gradle-wrapper.properties
└── app/
    ├── build.gradle.kts                 # minSdk 26, targetSdk 28 (см. FAQ), Compose
    └── src/main/
        ├── AndroidManifest.xml
        ├── res/                         # тема, иконка, строки
        └── java/com/aerolaunch/
            ├── MainActivity.kt          # навигация (Home/Accounts/Versions/Modpacks/...)
            ├── LauncherViewModel.kt     # состояние: профили, аккаунты, задачи, запуск
            ├── auth/Accounts.kt         # Microsoft device-code -> Xbox -> Minecraft
            ├── bridge/
            │   ├── GameBridge.kt        # контракт моста + коды клавиш оверлея
            │   └── NativeBridge.kt      # JNI-обёртка над libaerobridge.so
            ├── data/
            │   ├── Account.kt           # аккаунты + JSON
            │   ├── Profile.kt           # модель профиля + JSON
            │   ├── OptionsStore.kt      # options.txt: чтение/запись
            │   ├── Presets.kt           # JVM-флаги (Aikar) и переменные рендерера
            │   └── ProfileStore.kt      # profiles.json: профили, аккаунты, настройки
            ├── net/
            │   ├── Http.kt              # HTTP: JSON, формы, скачивание с прогрессом
            │   ├── MojangApi.kt         # манифест версий, client.jar, библиотеки, ассеты
            │   ├── Installers.kt        # Fabric (meta API), Forge/NeoForge (installer.jar)
            │   ├── ModrinthApi.kt       # поиск, .mrpack, моды по slug, автооптимизации
            │   └── CurseForgeApi.kt     # импорт сборок .zip (manifest.json + overrides)
            ├── runtime/
            │   ├── JreManager.kt        # поиск/запуск JRE, права доступа
            │   ├── JreInstaller.kt      # загрузка и распаковка JRE (tar.xz/tgz/zip)
            │   └── ProcessRunner.kt     # дочерний процесс, логи, остановка
            ├── launch/
            │   ├── McVersion.kt         # парсер version.json (inheritsFrom, rules, нативки)
            │   └── LaunchPlanner.kt     # аргументы JVM: classpath, client.jar, аккаунт
            └── ui/                      # Home, Accounts, Versions, Modpacks, Edit, Console, Options, Settings, GameActivity, ControlOverlay

        └── src/main/cpp/                # нативный графический мост (NDK)
            ├── CMakeLists.txt
            ├── aero_bridge.h            # C ABI для игрового рантайма
            └── aero_bridge.c            # JVM в процессе, Surface, ввод

docs/
└── BRIDGE.md                            # графический мост: устройство и план переноса
```

## 12. Проблемы и решения

**«Permission denied» / «cannot execute binary file» при запуске JRE**
Android 10+ запрещает исполнять файлы, доступные на запись. Поэтому стоит
`targetSdk = 28` (как у Termux), а после установки JRE с файлов снимаются права
на запись. Поднимешь targetSdk выше 28 — верни `28`.

**Чёрный экран / «Failed to create GLFW window»**
Не подключён графический мост (раздел 10). Консольные программы при этом работают.

**Вход Microsoft не проходит**
Проверь Client ID (нужен «Allow public client flows» = Yes) и что у аккаунта
есть лицензия Minecraft: Xbox Game Pass не подходит для Minecraft Services.

**`java.lang.OutOfMemoryError`**
Уменьши RAM (не больше ~60% ОЗУ устройства) или поставь пресет «Слабое устройство».

**Майнкрафт пишет «Could not reserve enough space»**
Куча больше, чем может выделить система — снизь RAM в профиле.

**Установщик Forge пишет ошибку сети**
Скачанный installer.jar должен сам достучаться до maven.minecraftforge.net —
проверь интернет; лог установщика виден в панели «Задачи».

**Долгая первая загрузка модов**
Нормально для телефона: 1.20.1 + Create может грузиться 5–10 минут, дальше быстрее.

## 13. Дорожная карта

- [x] Установка Minecraft (client.jar, библиотеки, ассеты)
- [x] Fabric / Forge / NeoForge прямо на телефоне
- [x] Сборки Modrinth (.mrpack) + авто-профиль
- [x] Импорт сборок CurseForge (файл .zip и ссылка)
- [x] Моды-оптимизации и «Create: Aeronautics» в один клик
- [x] Аккаунты Microsoft (device-code) со скинами
- [x] Редактор options.txt (графика, FPS, дальность)
- [x] Игровое окно GameActivity (SurfaceView) + нативный мост (C ABI + JNI)
- [x] Сенсорное управление: джойстик, кнопки, камера пальцем
- [x] Менеджер игрового рантайма: пакет jre/ + gl/ + natives/, чек-лист готовности
- [x] Продление токена Microsoft, экспорт/импорт профилей
- [x] Мастер первого запуска и быстрая настройка (Minecraft + Forge/Fabric + оптимизации + профиль)
- [x] Установка сборок по ссылке (Modrinth, .mrpack, CurseForge .zip)
- [x] Виджет быстрого запуска + профиль по умолчанию
- [x] Автозамена старых версий модов, экспорт диагностики
- [x] Фоновый сервис установок с прогрессом в шторке
- [x] Проверка профиля (сухая проверка), резервное копирование
- [x] Раскладки сенсорного управления, светлая тема, обновление модов
- [x] Редактор раскладки управления (перетаскивание блоков)
- [x] Полная локализация интерфейса: русский и английский
- [ ] Игровой рантайм: пропатченный AWT/LWJGL (порт из PojavLauncher, см. docs/BRIDGE.md)

---

Лицензия проекта: Apache License 2.0 (см. `LICENSE` в репозитории). Minecraft,
Create и Create: Aeronautics — собственность их правообладателей; лаунчер не
распространяет ни игру, ни моды, ни Java-рантайм.
