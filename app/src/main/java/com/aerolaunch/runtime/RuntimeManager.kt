package com.aerolaunch.runtime

import android.content.Context
import androidx.annotation.StringRes
import com.aerolaunch.R
import java.io.File

/**
 * Игровой рантайм: набор компонентов, без которых игра не выведет картинку.
 *
 * Пакет рантайма — zip/tar с папками:
 *   jre/      -> <filesDir>/jre      (bin/java, lib/server/libjvm.so, lib/libawt_xawt.so)
 *   gl/       -> <filesDir>/gl       (Mesa/Zink или GL4ES: libGL.so, libgallium*, zink_dri.so)
 *   natives/  -> <filesDir>/natives  (arm64-сборки LWJGL: liblwjgl*.so)
 *
 * Файлы распознаются и без папок — по именам (libjvm.so, libawt_xawt.so,
 * libGL.so, liblwjgl*.so).
 */
class RuntimeManager(private val context: Context) {

    data class Component(
        @StringRes val nameRes: Int,
        val present: Boolean,
        @StringRes val hintRes: Int
    )

    private val jre = JreManager(context)

    /** Проверка готовности к запуску игры в игровом окне. */
    fun readiness(): List<Component> {
        val glFiles = jre.glLibDir.listFiles().orEmpty()
        val glReady = glFiles.any {
            it.name.startsWith("libGL") || it.name.startsWith("libgallium") ||
                it.name.contains("zink") || it.name.startsWith("libEGL")
        }
        val nativesReady = jre.nativesDir.walkTopDown()
            .any { it.isFile && it.name.contains("lwjgl") }

        return listOf(
            Component(
                R.string.runtime_java,
                jre.isInstalled(),
                R.string.runtime_java_hint
            ),
            Component(
                R.string.runtime_jvm,
                jvmLib() != null,
                R.string.runtime_jvm_hint
            ),
            Component(
                R.string.runtime_awt,
                File(jre.jreRoot, "lib/libawt_xawt.so").isFile,
                R.string.runtime_awt_hint
            ),
            Component(
                R.string.runtime_gl,
                glReady,
                R.string.runtime_gl_hint
            ),
            Component(
                R.string.runtime_lwjgl,
                nativesReady,
                R.string.runtime_lwjgl_hint
            )
        )
    }

    /** Путь к libjvm.so (или null). */
    fun jvmLib(): File? = listOf(
        File(jre.jreRoot, "lib/server/libjvm.so"),
        File(jre.jreRoot, "lib/libjvm.so")
    ).firstOrNull { it.isFile }

    /**
     * Устанавливает пакет рантайма: распаковывает архив и раскладывает файлы
     * по каталогам jre/ / gl/ / natives (по папкам в архиве или по именам файлов).
     */
    fun installPackage(archive: File, onStep: (String) -> Unit) {
        val staging = File(context.cacheDir, "runtime-extract")
        staging.deleteRecursively()
        staging.mkdirs()

        onStep(context.getString(R.string.runtime_unpack))
        Archives.extract(archive, staging)

        var placed = 0
        staging.walkTopDown().filter { it.isFile }.forEach { file ->
            val name = file.name
            val relative = file.relativeTo(staging).path.replace('\\', '/')

            val target: File? = when {
                relative.startsWith("jre/") ->
                    File(jre.jreRoot, relative.removePrefix("jre/"))

                relative.startsWith("gl/") ->
                    File(jre.glLibDir, relative.removePrefix("gl/"))

                relative.startsWith("natives/") ->
                    File(jre.nativesDir, relative.removePrefix("natives/"))

                name == "libjvm.so" ->
                    File(jre.jreRoot, if (relative.contains("server")) "lib/server/libjvm.so" else "lib/libjvm.so")

                name == "libawt_xawt.so" || name == "libawt.so" ->
                    File(File(jre.jreRoot, "lib"), name)

                name.startsWith("libGL") || name.startsWith("libgallium") ||
                    name.startsWith("libEGL") || name.contains("zink") ->
                    File(jre.glLibDir, name)

                name.contains("lwjgl") && name.endsWith(".so") ->
                    File(jre.nativesDir, name)

                else -> null
            }

            if (target != null) {
                target.parentFile?.mkdirs()
                file.copyTo(target, overwrite = true)
                target.setExecutable(true, false)
                placed++
            }
        }

        staging.deleteRecursively()
        jre.lockPermissions()
        onStep(context.getString(R.string.runtime_placed, placed))
    }
}
