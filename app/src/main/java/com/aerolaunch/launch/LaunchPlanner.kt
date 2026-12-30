package com.aerolaunch.launch

import android.content.Context
import com.aerolaunch.L10n
import com.aerolaunch.R
import com.aerolaunch.data.Account
import com.aerolaunch.data.Presets
import com.aerolaunch.data.Profile
import com.aerolaunch.data.dashedUuid
import com.aerolaunch.data.splitArgs
import com.aerolaunch.data.splitClasspath
import com.aerolaunch.runtime.JreManager
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID
import java.util.zip.ZipFile

/**
 * Аргументы запуска JVM, разложенные по частям: это нужно и для запуска
 * дочерним процессом (ProcessBuilder), и для запуска «внутри» приложения
 * через нативный мост (GameActivity).
 */
data class VmArguments(
    /** Аргументы самой JVM: память, GC, -D..., --add-modules. */
    val jvmArgs: List<String>,
    /** То, что идёт перед main-классом: "-cp", "<classpath>", "<mainClass>" или "-jar", "<path>". */
    val launcherArgs: List<String>,
    /** Аргументы программы (main args). */
    val mainArgs: List<String>
) {
    val mainClass: String
        get() = if (launcherArgs.size >= 2 && launcherArgs[0] == "-cp") launcherArgs.last() else ""

    val classpath: String
        get() = if (launcherArgs.size >= 3 && launcherArgs[0] == "-cp") launcherArgs[1] else ""
}

/** Полностью подготовленный запуск. */
data class PreparedLaunch(
    val args: VmArguments,
    val workDir: File,
    val env: Map<String, String>,
    val logFile: File
)

/** Полный план запуска дочерним процессом. */
data class LaunchPlan(
    val command: List<String>,
    val workDir: File,
    val env: Map<String, String>,
    val logFile: File
)

/**
 * Строит командную строку для java-процесса.
 *
 * Для Minecraft это полноценная логика лаунчера: classpath из библиотек и
 * client.jar, распаковка нативных библиотек, подстановка ${...}-переменных
 * Mojang/Forge, правила rules, аргументы из version.json + аргументы профиля.
 */
object LaunchPlanner {

    /** Запуск дочерним процессом (java отдельным процессом). */
    fun plan(
        context: Context,
        profile: Profile,
        javaBin: File,
        account: Account? = null
    ): LaunchPlan {
        val prepared = prepare(context, profile, account)
        val command = buildList {
            add(javaBin.absolutePath)
            addAll(prepared.args.jvmArgs)
            addAll(prepared.args.launcherArgs)
            addAll(prepared.args.mainArgs)
        }
        return LaunchPlan(command, prepared.workDir, prepared.env, prepared.logFile)
    }

    /** Подготовка запуска без привязки к способу запуска (процесс или мост). */
    fun prepare(
        context: Context,
        profile: Profile,
        account: Account? = null
    ): PreparedLaunch {
        val workDir = File(
            profile.gameDir.ifBlank { File(context.filesDir, "games/${profile.id}").absolutePath }
        )
        workDir.mkdirs()

        val logsDir = File(context.filesDir, "logs").also { it.mkdirs() }
        val stamp = SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(Date())
        val logFile = File(logsDir, "${sanitize(profile.name)}-$stamp.log")

        val env = buildEnv(context, profile)
        val args = when (profile.kind) {
            com.aerolaunch.data.GameKind.JAR -> jarArguments(profile)
            com.aerolaunch.data.GameKind.MINECRAFT ->
                minecraftArguments(context, profile, workDir, account)
        }
        return PreparedLaunch(args, workDir, env, logFile)
    }

    // ---------------------------------------------------------------- JAR / main

    private fun jarArguments(profile: Profile): VmArguments {
        val jvmArgs = Presets.jvmArgs(profile.preset, profile.maxRamMb) + profile.jvmArgs

        val launcherArgs = if (profile.mainClass.isBlank()) {
            require(profile.jarPath.isNotBlank()) { L10n.t(R.string.diag_no_jar) }
            listOf("-jar", profile.jarPath)
        } else {
            val classpath = (listOf(profile.jarPath) + splitClasspath(profile.extraClasspath))
                .filter { it.isNotBlank() }
            require(classpath.isNotEmpty()) { L10n.t(R.string.diag_empty_cp) }
            listOf("-cp", classpath.joinToString(File.pathSeparator), profile.mainClass)
        }
        return VmArguments(jvmArgs, launcherArgs, profile.programArgs)
    }

    // ---------------------------------------------------------------- Minecraft

    private fun minecraftArguments(
        context: Context,
        profile: Profile,
        workDir: File,
        account: Account?
    ): VmArguments {
        require(profile.versionJson.isNotBlank()) { L10n.t(R.string.diag_no_version_json) }
        val versionFile = File(profile.versionJson)
        require(versionFile.isFile) {
            L10n.t(R.string.diag_file_not_found, profile.versionJson)
        }

        val version = McVersionParser.parse(versionFile)
        val librariesDir = File(
            profile.librariesDir.ifBlank { File(workDir, "libraries").absolutePath }
        )
        val assetsDir = File(
            profile.assetsDir.ifBlank { File(workDir, "assets").absolutePath }
        )

        // Нативные библиотеки: готовый каталог пользователя (arm64-сборки LWJGL)
        // либо распаковка классификаторов из библиотек.
        val nativesDir = if (profile.nativesDir.isNotBlank()) {
            File(profile.nativesDir)
        } else {
            File(context.filesDir, "natives/${profile.id}").also {
                it.mkdirs()
                extractNatives(version, librariesDir, it, profile.nativesClassifier)
            }
        }

        val classpath = buildList {
            version.libraries.filter { it.allowed }.mapNotNull { it.artifact }.forEach {
                add(File(librariesDir, it.path).absolutePath)
            }
            // client.jar самой версии (для сборок с наследованием ищем по jarId)
            versionFile.parentFile?.parentFile?.let { versionsDir ->
                val clientJar = File(File(versionsDir, version.jarId), "${version.jarId}.jar")
                if (clientJar.isFile) add(clientJar.absolutePath)
            }
            splitClasspath(profile.extraClasspath).forEach { add(it) }
        }
        val classpathString = classpath.joinToString(File.pathSeparator)

        val vars = mapOf(
            "library_directory" to librariesDir.absolutePath,
            "classpath_separator" to File.pathSeparator,
            "classpath" to classpathString,
            "natives_directory" to nativesDir.absolutePath,
            "game_directory" to workDir.absolutePath,
            "assets_root" to assetsDir.absolutePath,
            "assets_index_name" to version.assetIndexId,
            "version_name" to version.id,
            "version_type" to "release",
            "launcher_name" to "AeroLauncher",
            "launcher_version" to "0.2.0",
            "auth_player_name" to (account?.name?.ifEmpty { profile.username } ?: profile.username),
            "auth_uuid" to (account?.uuid?.takeIf { it.isNotEmpty() }?.let { dashedUuid(it) }
                ?: offlineUuid(profile.username)),
            "auth_access_token" to (account?.accessToken?.takeIf { it.isNotEmpty() } ?: "0"),
            "auth_session" to (account?.accessToken?.takeIf { it.isNotEmpty() } ?: "0"),
            "user_type" to if (account?.accessToken?.isNotEmpty() == true) "msa" else "legacy",
            "user_properties" to "{}",
            "clientid" to "0",
            "auth_xuid" to "0",
            "resolution_width" to "1280",
            "resolution_height" to "720"
        )

        val jvmArgs = buildList {
            addAll(Presets.jvmArgs(profile.preset, profile.maxRamMb))
            addAll(profile.jvmArgs)
            version.jvmArgs.filter { it.allowed }.forEach { arg ->
                arg.value.forEach { add(substitute(it, vars)) }
            }
            add("-Djava.library.path=${nativesDir.absolutePath}")
            add("-Dorg.lwjgl.librarypath=${nativesDir.absolutePath}")
        }

        val mainArgs = buildList {
            if (version.gameArgs.isNotEmpty()) {
                version.gameArgs.filter { it.allowed }.forEach { arg ->
                    arg.value.forEach { add(substitute(it, vars)) }
                }
            } else {
                version.legacyGameArgs?.let { addAll(splitArgs(substitute(it, vars))) }
            }
            addAll(profile.programArgs)
        }

        val mainClass = version.mainClass.ifEmpty { profile.mainClass }
            .ifEmpty { throw IllegalStateException(L10n.t(R.string.diag_no_mainclass)) }

        return VmArguments(jvmArgs, listOf("-cp", classpathString, mainClass), mainArgs)
    }

    // ---------------------------------------------------------------- общее

    private fun buildEnv(context: Context, profile: Profile): Map<String, String> {
        val jre = JreManager(context)
        val home = File(context.filesDir, "home").also { it.mkdirs() }
        val tmp = File(context.cacheDir, "tmp").also { it.mkdirs() }
        val cache = File(home, ".cache").also { it.mkdirs() }

        val libraryPath = listOf(
            File(jre.jreRoot, "lib").absolutePath,
            File(jre.jreRoot, "lib/server").absolutePath,
            jre.nativesDir.absolutePath,
            jre.glLibDir.absolutePath,
            context.applicationInfo.nativeLibraryDir
        ).joinToString(File.pathSeparator)

        val env = mutableMapOf(
            "HOME" to home.absolutePath,
            "USER" to "player",
            "TMPDIR" to tmp.absolutePath,
            "TMP" to tmp.absolutePath,
            "TEMP" to tmp.absolutePath,
            "PATH" to "${File(jre.jreRoot, "bin").absolutePath}${File.pathSeparator}${System.getenv("PATH") ?: "/system/bin"}",
            "LD_LIBRARY_PATH" to libraryPath,
            "LIBGL_DRIVERS_PATH" to jre.glLibDir.absolutePath,
            "MESA_SHADER_CACHE_PATH" to cache.absolutePath,
            "MESA_GLSL_CACHE_DIR" to cache.absolutePath,
            "XDG_CACHE_HOME" to cache.absolutePath,
            "LANG" to "en_US.UTF-8"
        )
        env.putAll(Presets.rendererEnv(profile.renderer))
        env.putAll(profile.env) // собственные переменные профиля перекрывают всё
        return env
    }

    /** Распаковка нативных .so из классификаторов библиотек (natives-linux и т.п.). */
    private fun extractNatives(
        version: McVersion,
        librariesDir: File,
        outDir: File,
        classifierOverride: String
    ) {
        for (library in version.libraries.filter { it.allowed }) {
            val fallback = library.nativesMap["linux"] ?: library.nativesMap["linux-arm64"] ?: ""
            val classifier = classifierOverride.ifEmpty { fallback }
            if (classifier.isEmpty()) continue

            val artifact = library.classifiers[classifier]
                ?: library.classifiers[fallback]
                ?: continue
            val jar = File(librariesDir, artifact.path)
            if (!jar.isFile) continue

            runCatching {
                ZipFile(jar).use { zip ->
                    val entries = zip.entries()
                    while (entries.hasMoreElements()) {
                        val entry = entries.nextElement()
                        if (entry.isDirectory) continue
                        val name = entry.name
                        if (name.startsWith("META-INF")) continue
                        val isNative = name.endsWith(".so") || name.endsWith(".dll") ||
                            name.endsWith(".dylib") || name.endsWith(".jnilib")
                        if (!isNative) continue

                        val out = File(outDir, File(name).name)
                        zip.getInputStream(entry).use { input ->
                            out.outputStream().use { input.copyTo(it) }
                        }
                        out.setExecutable(true, false)
                    }
                }
            }
        }
    }

    /** Оффлайн-UUID, как у официального лаунчера: UUID.nameUUIDFromBytes("OfflinePlayer:<имя>"). */
    private fun offlineUuid(name: String): String =
        UUID.nameUUIDFromBytes("OfflinePlayer:$name".toByteArray(Charsets.UTF_8)).toString()

    private fun substitute(text: String, vars: Map<String, String>): String {
        var result = text
        vars.forEach { (key, value) -> result = result.replace("\${$key}", value) }
        return result
    }

    private fun sanitize(name: String): String =
        name.replace(Regex("[\\\\/:*?\"<>|]"), "_").ifEmpty { "profile" }
}
