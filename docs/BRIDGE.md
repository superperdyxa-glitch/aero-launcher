# Графический мост: что это и как его подключить

Этот документ — техническая записка для того, кто доведёт вывод картинки игры
на экран телефона до ума. Всё остальное в лаунчере (установка, аккаунты,
профили, запуск процесса) уже работает.

## 1. Проблема

Обычная Java-программа рисует окно через AWT/Swing или GLFW+OpenGL. В Android:

- нет X11/Wayland и десктопного OpenGL — есть OpenGL ES и `android.view.Surface`;
- `java` запускается как дочерний процесс, а картинку нужно выводить в SurfaceView
  нашего приложения;
- тач-управление должно превращаться в нажатия клавиш GLFW.

## 2. Как это решают существующие лаунчеры (PojavLauncher, FCL)

Ключевой момент: там JVM запускается **внутри процесса приложения** через
`JNI_CreateJavaVM` (нативная обёртка грузит `libjvm.so` из специального JDK для
Android), а картинка идёт так:

1. `SurfaceView` приложения отдаёт `android.view.Surface`.
2. Нативный код (`ANativeWindow_fromSurface`) превращает её в `ANativeWindow`.
3. Пропатченный **AWT** (своим бэкендом вместо X11) рисует в этот `ANativeWindow`;
   GLFW тоже пропатчен и работает поверх него.
4. Слой трансляции OpenGL — **Mesa/Zink** (OpenGL 4.6 поверх Vulkan) или GL4ES —
   превращает вызовы GL в Vulkan/OpenGL ES.
5. Тач-кнопки оверлея шлют GLFW-коды клавиш (W/A/S/D, Space, Shift...).

Всё это — нативный код + специальная сборка JDK: готовыми библиотеками это не
покрывается, поэтому в AeroLauncher мост вынесен в отдельный контракт
(`app/src/main/java/com/aerolaunch/bridge/GameBridge.kt`).

## 3. Что уже готово в AeroLauncher

| Компонент | Статус |
|---|---|
| Профили, JVM-флаги, память, окружение | готово |
| Сборка команды java (`LaunchPlanner`), classpath, нативки, `${...}` | готово |
| Каталоги под графику: `files/gl` (libGL, Zink), `files/natives` (arm64 LWJGL) | готово |
| Переменные окружения Zink/GL4ES (`Presets.rendererEnv`) | готово |
| Запуск и остановка процесса, логи (`ProcessRunner`) | готово |
| Контракт моста (`GameBridge.kt`, `cpp/aero_bridge.h`) | готово |
| Нативный модуль `cpp/aero_bridge.c`: JVM в процессе, Surface, ввод | готово |
| Игровое окно `ui/GameActivity.kt` (SurfaceView, fullscreen, landscape) | готово |
| Сенсорное управление `ui/ControlOverlay.kt` (джойстик, кнопки, камера) | готово |
| Менеджер рантайма `runtime/RuntimeManager.kt`: пакет jre/ + gl/ + natives/, чек-лист | готово |
| Игровой рантайм: пропатченный AWT/LWJGL, рисует в ANativeWindow | **нужен рантайм** |

**Установка рантайма.** Пакет ставится из Настроек (блок «Игровой рантайм»):
архив с папками `jre/`, `gl/`, `natives/` — либо файлы, распознаваемые по именам
(`libjvm.so`, `libawt_xawt.so`, `libGL.so`, `liblwjgl*.so`). Чек-лист в том же
блоке показывает, каких компонентов не хватает.

Точки интеграции в коде:

- `JreManager.glLibDir` — сюда кладутся библиотеки Mesa/Zink/GL4ES;
- `Profile.nativesDir` — arm64-нативки LWJGL;
- `LaunchPlanner.buildEnv()` — `LD_LIBRARY_PATH`, `LIBGL_DRIVERS_PATH`, переменные рендерера;
- `GameBridge` / `GameBridgeHolder` — контракт Surface + ввод;
- `LaunchPlanner.plan()` — команда запуска; для моста потребуется вариант
  «запустить JVM внутри процесса» вместо `ProcessBuilder`.

## 4. План переноса (по шагам)

1. **JDK для Android (aarch64)** — взять сборку, которую использует PojavLauncher
   (проект `android-openjdk-build-multiarch`, там же лежат патчи AWT). Это
   `libjvm.so` + пропатченная `libawt_xawt.so`.
2. **Нативный модуль (NDK)** — **готово**: `app/src/main/cpp/aero_bridge.c`
   (загружает `libjvm.so`, создаёт JVM, передаёт Surface, прокидывает ввод);
   заголовок `aero_bridge.h` — C ABI для бэкенда рантайма.
3. **Mesa/Zink для Android** — библиотеки из того же рантайма, кладутся в `files/gl`.
4. **Оверлей управления** — **готово**: `ui/ControlOverlay.kt` (джойстик, кнопки,
   камера перетаскиванием), события идут в `GameBridge` → `NativeBridge`.
5. **Запуск** — **частично готово**: `ui/GameActivity.kt` уже запускает JVM в
   процессе и передаёт Surface; осталось положить рядом пропатченный AWT,
   который будет рисовать в `aero_bridge_window()`.

## 5. Чего ждать по производительности

Create: Aeronautics — тяжёлый мод (физика и анимация огромных контрапшенов).
Реалистично для топового телефона (Snapdragon 8 Gen 2/3, 12 ГБ ОЗУ, Vulkan):
**10–25 FPS** на минимальных настройках с набором оптимизаций. На среднем
устройстве — 5–12 FPS. Это предел железа и слоя трансляции, а не лаунчера.

## 6. Пока моста нет

Используй **PojavLauncher** или **Fold Craft Launcher** — у них мост уже собран.
Аккаунты, сборки и профили, которые ты накатил через AeroLauncher, переносятся:
каталоги `games/<сборка>` (versions, libraries, assets, mods) совместимы с
форматом обычных лаунчеров.
