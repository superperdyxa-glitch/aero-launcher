package com.aerolaunch.net

import com.aerolaunch.L10n
import com.aerolaunch.R
import com.aerolaunch.launch.McVersionParser
import com.aerolaunch.runtime.ProcessRunner
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * Установка модлоадеров:
 * - Fabric — чисто через meta.fabricmc.net (скачивание библиотек);
 * - Forge / NeoForge — через официальный installer.jar, который запускается
 *   тем же JRE, что и игры (`java -jar installer.jar --installClient`).
 */
object Installers {

    private const val FABRIC_META = "https://meta.fabricmc.net/v2"
    private const val FORGEN_MAVEN = "https://maven.minecraftforge.net/net/minecraftforge/forge"
    private const val NEOFORGE_MAVEN = "https://maven.neoforged.net/releases/net/neoforged/neoforge"
    private const val FORGE_PROMOTIONS =
        "https://files.minecraftforge.net/net/minecraftforge/forge/promotions_slim.json"

    /** Последняя рекомендуемая версия Forge для версии игры (например "47.2.0"). */
    fun latestForge(gameVersion: String): String? {
        val json = Http.json(FORGE_PROMOTIONS)
        val promos = json.optJSONObject("promos") ?: return null
        return promos.optString("$gameVersion-recommended").ifEmpty {
            promos.optString("$gameVersion-latest")
        }.ifEmpty { null }
    }

    // ---------------------------------------------------------------- Fabric

    fun fabricLoaders(): List<String> =
        Http.array("$FABRIC_META/versions/loader").let { array ->
            (0 until array.length())
                .map { array.getJSONObject(it).getString("version") }
        }

    /** Ставит Fabric: создаёт versions/<id>/<id>.json и докачивает библиотеки. */
    fun installFabric(
        gameDir: File,
        gameVersion: String,
        onStep: (String) -> Unit,
        onProgress: (Long, Long) -> Unit
    ): String {
        val loaders = Http.array("$FABRIC_META/versions/loader")
        val loader = (0 until loaders.length())
            .map { loaders.getJSONObject(it) }
            .firstOrNull { it.optBoolean("stable") }
            ?: throw IllegalStateException(L10n.t(R.string.diag_fabric_loader_missing))
        val loaderVersion = loader.getString("version")
        onStep(L10n.t(R.string.diag_fabric_loader, loaderVersion, gameVersion))

        val profile = Http.json("$FABRIC_META/versions/loader/$gameVersion/$loaderVersion/profile/json")
        val id = profile.getString("id")
        val versionDir = File(gameDir, "versions/$id").apply { mkdirs() }
        File(versionDir, "$id.json").writeText(profile.toString(2))

        val librariesDir = File(gameDir, "libraries").apply { mkdirs() }
        val libraries = profile.optJSONArray("libraries") ?: JSONArray()
        for (i in 0 until libraries.length()) {
            val library = libraries.getJSONObject(i)
            val name = library.getString("name")
            val base = library.optString("url").ifEmpty { "https://maven.fabricmc.net/" }
                .let { if (it.endsWith("/")) it else "$it/" }
            val path = McVersionParser.pathFromName(name)
            val file = File(librariesDir, path)
            if (!file.isFile) {
                onStep(L10n.t(R.string.diag_library, file.name))
                Http.download(base + path, file) { done, total -> onProgress(done, total) }
            }
        }

        onStep(L10n.t(R.string.diag_fabric_done, id))
        return id
    }

    // ---------------------------------------------------------------- Forge / NeoForge

    /** URL официального установщика. family: "forge" | "neoforge". */
    fun installerUrl(family: String, version: String): String = when (family.lowercase()) {
        "neoforge", "neo" -> "$NEOFORGE_MAVEN/$version/neoforge-$version-installer.jar"
        else -> "$FORGEN_MAVEN/$version/forge-$version-installer.jar"
    }

    /**
     * Запускает installer.jar через JRE (`--installClient`) в каталоге игры:
     * он сам раскладывает libraries/ и versions/<id>/<id>.json.
     */
    fun runInstallerJar(
        runner: ProcessRunner,
        javaBin: File,
        installerJar: File,
        gameDir: File,
        args: List<String>,
        logFile: File,
        onLine: (String) -> Unit,
        onExit: (Int) -> Unit
    ) {
        val command = listOf(javaBin.absolutePath, "-jar", installerJar.absolutePath) + args
        onLine(L10n.t(R.string.diag_installer_command, command.joinToString(" ")))
        runner.start(
            command = command,
            workDir = gameDir,
            env = mapOf(
                "HOME" to gameDir.absolutePath,
                "TMPDIR" to gameDir.absolutePath
            ),
            logFile = logFile,
            onLine = onLine,
            onExit = onExit
        )
    }
}
