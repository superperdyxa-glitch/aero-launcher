/*
 * aero_bridge.h — C ABI графического моста AeroLauncher.
 *
 * Этот заголовок — контракт между лаунчером и игровым рантаймом (пропатченный
 * AWT/LWJGL, как в PojavLauncher). Бэкенд рендера рантайма вызывает функции
 * отсюда, чтобы получить окно для рисования и отдавать события ввода.
 *
 * Порядок работы:
 *   1) лаунчер грузит libjvm.so рантайма и создаёт JVM (nativeStartVM);
 *   2) лаунчер передаёт Surface из SurfaceView (nativeSetSurface);
 *   3) бэкенд рантайма берёт окно через aero_bridge_window() и рисует в него;
 *   4) сенсорный оверлей шлёт события через nativeSend* -> aero_bridge_set_callbacks().
 */

#ifndef AERO_BRIDGE_H
#define AERO_BRIDGE_H

#include <android/native_window.h>
#include <stdbool.h>

#ifdef __cplusplus
extern "C" {
#endif

/** Колбэк клавиши: keyCode — код GLFW (W=87, A=65, Space=32...). */
typedef void (*AeroKeyCallback)(int keyCode, bool down, void *user);

/** Колбэк касания: координаты в пикселях поверхности. */
typedef void (*AeroTouchCallback)(int pointerId, float x, float y, bool down, void *user);

/** Колбэк движения мыши (для камеры): дельта в пикселях. */
typedef void (*AeroMouseCallback)(float dx, float dy, void *user);

/**
 * Текущее окно рендера (или NULL, если Surface ещё нет/уже нет).
 * Вызывающий обязан освободить окно через ANativeWindow_release().
 */
ANativeWindow *aero_bridge_window(void);

/** Рантайм регистрирует обработчики ввода. */
void aero_bridge_set_callbacks(AeroKeyCallback key,
                               AeroTouchCallback touch,
                               AeroMouseCallback mouse,
                               void *user);

/** Размеры текущей поверхности (0,0 если поверхности нет). */
void aero_bridge_window_size(int32_t *width, int32_t *height);

#ifdef __cplusplus
}
#endif

#endif /* AERO_BRIDGE_H */
