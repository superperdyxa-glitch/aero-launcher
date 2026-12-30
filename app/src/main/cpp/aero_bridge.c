/*
 * aero_bridge.c — реализация графического моста AeroLauncher.
 *
 * Делает две вещи:
 *  1) запускает JVM игрового рантайма ВНУТРИ процесса приложения
 *     (dlopen libjvm.so -> JNI_CreateJavaVM -> main());
 *  2) держит Surface из SurfaceView и отдаёт его бэкенду рендера,
 *     прокидывает события сенсорного оверлея.
 *
 * Внимание: чтобы игра нарисовала картинку, рантайм должен содержать
 * пропатченный AWT/LWJGL, который рисует в ANativeWindow из aero_bridge_window().
 * Подробности: docs/BRIDGE.md.
 */

#include <jni.h>
#include <dlfcn.h>
#include <pthread.h>
#include <stdlib.h>
#include <string.h>
#include <android/log.h>
#include <android/native_window.h>
#include <android/native_window_jni.h>

#include "aero_bridge.h"

#define LOG_TAG "AeroBridge"
#define LOGI(...) __android_log_print(ANDROID_LOG_INFO, LOG_TAG, __VA_ARGS__)
#define LOGE(...) __android_log_print(ANDROID_LOG_ERROR, LOG_TAG, __VA_ARGS__)

/* В некоторых версиях jni.h из NDK этот макрос отсутствует. */
#ifndef JNI_VERSION_1_8
#define JNI_VERSION_1_8 0x00010008
#endif

typedef jint (*JNI_CreateJavaVM_Fn)(JavaVM **pvm, void **penv, void *args);

static JavaVM *g_vm = NULL;
static void *g_jvm_lib = NULL;
static ANativeWindow *g_window = NULL;
static int32_t g_width = 0;
static int32_t g_height = 0;
static pthread_mutex_t g_lock = PTHREAD_MUTEX_INITIALIZER;

static AeroKeyCallback g_key_cb = NULL;
static AeroTouchCallback g_touch_cb = NULL;
static AeroMouseCallback g_mouse_cb = NULL;
static void *g_cb_user = NULL;

/* ------------------------------------------------- публичный C ABI */

ANativeWindow *aero_bridge_window(void) {
    pthread_mutex_lock(&g_lock);
    ANativeWindow *window = g_window;
    if (window) {
        ANativeWindow_acquire(window);
    }
    pthread_mutex_unlock(&g_lock);
    return window;
}

void aero_bridge_window_size(int32_t *width, int32_t *height) {
    pthread_mutex_lock(&g_lock);
    if (width) *width = g_width;
    if (height) *height = g_height;
    pthread_mutex_unlock(&g_lock);
}

void aero_bridge_set_callbacks(AeroKeyCallback key,
                               AeroTouchCallback touch,
                               AeroMouseCallback mouse,
                               void *user) {
    pthread_mutex_lock(&g_lock);
    g_key_cb = key;
    g_touch_cb = touch;
    g_mouse_cb = mouse;
    g_cb_user = user;
    pthread_mutex_unlock(&g_lock);
    LOGI("callbacks зарегистрированы рантаймом");
}

/* ------------------------------------------------- JNI: поверхность */

JNIEXPORT void JNICALL
Java_com_aerolaunch_bridge_NativeBridge_nativeSetSurface(JNIEnv *env, jclass clazz,
                                                         jobject surface) {
    pthread_mutex_lock(&g_lock);
    if (g_window) {
        ANativeWindow_release(g_window);
        g_window = NULL;
        g_width = g_height = 0;
    }
    if (surface != NULL) {
        g_window = ANativeWindow_fromSurface(env, surface);
        if (g_window) {
            ANativeWindow_setBuffersGeometry(g_window, 0, 0, WINDOW_FORMAT_RGBX_8888);
            g_width = ANativeWindow_getWidth(g_window);
            g_height = ANativeWindow_getHeight(g_window);
        }
    }
    pthread_mutex_unlock(&g_lock);
    LOGI("Surface %s (%dx%d)", surface ? "установлена" : "снята", g_width, g_height);
}

/* ------------------------------------------------- JNI: ввод */

JNIEXPORT void JNICALL
Java_com_aerolaunch_bridge_NativeBridge_nativeSendKey(JNIEnv *env, jclass clazz,
                                                      jint keyCode, jboolean down) {
    pthread_mutex_lock(&g_lock);
    AeroKeyCallback cb = g_key_cb;
    void *user = g_cb_user;
    pthread_mutex_unlock(&g_lock);
    if (cb) cb((int) keyCode, down == JNI_TRUE, user);
}

JNIEXPORT void JNICALL
Java_com_aerolaunch_bridge_NativeBridge_nativeSendTouch(JNIEnv *env, jclass clazz,
                                                        jint pointerId, jfloat x, jfloat y,
                                                        jboolean down) {
    pthread_mutex_lock(&g_lock);
    AeroTouchCallback cb = g_touch_cb;
    void *user = g_cb_user;
    pthread_mutex_unlock(&g_lock);
    if (cb) cb((int) pointerId, x, y, down == JNI_TRUE, user);
}

JNIEXPORT void JNICALL
Java_com_aerolaunch_bridge_NativeBridge_nativeSendMouseDelta(JNIEnv *env, jclass clazz,
                                                             jfloat dx, jfloat dy) {
    pthread_mutex_lock(&g_lock);
    AeroMouseCallback cb = g_mouse_cb;
    void *user = g_cb_user;
    pthread_mutex_unlock(&g_lock);
    if (cb) cb(dx, dy, user);
}

/* ------------------------------------------------- JNI: окружение */

JNIEXPORT void JNICALL
Java_com_aerolaunch_bridge_NativeBridge_nativeSetEnv(JNIEnv *env, jclass clazz,
                                                     jstring key, jstring value) {
    const char *keyUtf = (*env)->GetStringUTFChars(env, key, NULL);
    const char *valueUtf = (*env)->GetStringUTFChars(env, value, NULL);
    if (keyUtf && valueUtf) {
        setenv(keyUtf, valueUtf, 1);
    }
    if (keyUtf) (*env)->ReleaseStringUTFChars(env, key, keyUtf);
    if (valueUtf) (*env)->ReleaseStringUTFChars(env, value, valueUtf);
}

/* ------------------------------------------------- JNI: JVM */

JNIEXPORT jboolean JNICALL
Java_com_aerolaunch_bridge_NativeBridge_nativeLoadJvm(JNIEnv *env, jclass clazz,
                                                      jstring libPath) {
    const char *path = (*env)->GetStringUTFChars(env, libPath, NULL);
    pthread_mutex_lock(&g_lock);
    if (g_jvm_lib == NULL) {
        g_jvm_lib = dlopen(path, RTLD_NOW | RTLD_GLOBAL);
        if (g_jvm_lib == NULL) {
            LOGE("dlopen(%s) не удался: %s", path, dlerror());
        } else {
            LOGI("libjvm загружена: %s", path);
        }
    }
    pthread_mutex_unlock(&g_lock);
    (*env)->ReleaseStringUTFChars(env, libPath, path);
    return g_jvm_lib != NULL;
}

static char **copy_strings(JNIEnv *env, jobjectArray array, jsize *count) {
    *count = (*env)->GetArrayLength(env, array);
    char **result = calloc((size_t) (*count) + 1, sizeof(char *));
    for (jsize i = 0; i < *count; i++) {
        jstring item = (jstring) (*env)->GetObjectArrayElement(env, array, i);
        const char *utf = (*env)->GetStringUTFChars(env, item, NULL);
        result[i] = strdup(utf ? utf : "");
        (*env)->ReleaseStringUTFChars(env, item, utf);
    }
    result[*count] = NULL;
    return result;
}

JNIEXPORT jint JNICALL
Java_com_aerolaunch_bridge_NativeBridge_nativeStartVM(JNIEnv *env, jclass clazz,
                                                      jobjectArray javaArgs,
                                                      jstring mainClass,
                                                      jobjectArray mainArgs) {
    pthread_mutex_lock(&g_lock);
    void *lib = g_jvm_lib;
    pthread_mutex_unlock(&g_lock);
    if (lib == NULL) return -1;

    JNI_CreateJavaVM_Fn createVM = (JNI_CreateJavaVM_Fn) dlsym(lib, "JNI_CreateJavaVM");
    if (createVM == NULL) {
        LOGE("в libjvm.so нет JNI_CreateJavaVM");
        return -2;
    }

    jsize javaCount = 0;
    char **javaOptions = copy_strings(env, javaArgs, &javaCount);

    JavaVMOption *options = calloc((size_t) javaCount, sizeof(JavaVMOption));
    for (jsize i = 0; i < javaCount; i++) {
        options[i].optionString = javaOptions[i];
        options[i].extraInfo = NULL;
    }

    JavaVMInitArgs initArgs;
    initArgs.version = JNI_VERSION_1_8;
    initArgs.nOptions = javaCount;
    initArgs.options = options;
    initArgs.ignoreUnrecognized = JNI_TRUE;

    JNIEnv *vmEnv = NULL;
    jint status = createVM(&g_vm, (void **) &vmEnv, &initArgs);
    free(options);
    if (status != JNI_OK || vmEnv == NULL) {
        LOGE("JNI_CreateJavaVM вернул %d", (int) status);
        return (int) status;
    }
    LOGI("JVM создана, запускаем main");

    /* аргументы main() нужно пересоздать в окружении новой JVM */
    jsize mainCount = 0;
    char **mainOptions = copy_strings(env, mainArgs, &mainCount);

    const char *classUtf = (*env)->GetStringUTFChars(env, mainClass, NULL);
    jclass cls = (*vmEnv)->FindClass(vmEnv, classUtf);
    (*env)->ReleaseStringUTFChars(env, mainClass, classUtf);
    if (cls == NULL) {
        LOGE("класс %s не найден", "main");
        return -3;
    }

    jmethodID mainMethod = (*vmEnv)->GetStaticMethodID(vmEnv, cls, "main",
                                                      "([Ljava/lang/String;)V");
    if (mainMethod == NULL) {
        LOGE("метод main(String[]) не найден");
        return -4;
    }

    jclass stringCls = (*vmEnv)->FindClass(vmEnv, "java/lang/String");
    jobjectArray jMainArgs = (*vmEnv)->NewObjectArray(vmEnv, mainCount, stringCls, NULL);
    for (jsize i = 0; i < mainCount; i++) {
        jstring arg = (*vmEnv)->NewStringUTF(vmEnv, mainOptions[i]);
        (*vmEnv)->SetObjectArrayElement(vmEnv, jMainArgs, i, arg);
    }

    (*vmEnv)->CallStaticVoidMethod(vmEnv, mainMethod, jMainArgs);
    if ((*vmEnv)->ExceptionCheck(vmEnv)) {
        (*vmEnv)->ExceptionDescribe(vmEnv);
        (*vmEnv)->ExceptionClear(vmEnv);
        return -5;
    }
    LOGI("main() завершился");
    return 0;
}

JNIEXPORT void JNICALL
Java_com_aerolaunch_bridge_NativeBridge_nativeStop(JNIEnv *env, jclass clazz) {
    pthread_mutex_lock(&g_lock);
    JavaVM *vm = g_vm;
    g_vm = NULL;
    pthread_mutex_unlock(&g_lock);
    if (vm) {
        (*vm)->DetachCurrentThread(vm);
    }
    LOGI("мост остановлен");
}
