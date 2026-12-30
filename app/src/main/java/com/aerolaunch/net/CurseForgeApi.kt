package com.aerolaunch.net

import com.aerolaunch.L10n
import com.aerolaunch.R
import org.json.JSONObject
import java.io.File
import java.util.zip.ZipFile

/**
 * Импорт сборок CurseForge: файл .zip с manifest.json и папкой overrides.
 *
 * Сами моды качаются через официальный API CurseForge — нужен бесплатный API-ключ
 * (console.curseforge.com → создать приложение), он задаётся в настройках лаунчера.
 */
object CurseForgeApi {

    private const val API = "https://api.curseforge.com/v1"

    /** Разобранный manifest.json сборки. */
    data class Manifest(
        val name: String,
        val minecraftVersion: String,
        val loader: String?,        // "forge" | "neoforge" | "fabric"
        val loaderVersion: String?,
        val files: List<Pair<Int, Int>>   // projectID to fileID
    )

    fun parseManifest(zip: File): Manifest {
        ZipFile(zip).use { archive ->
            val entry = archive.getEntry("manifest.json")
                ?: throw IllegalStateException(L10n.t(R.string.diag_not_cf))
            val json = JSONObject(archive.getInputStream(entry).readBytes().toString(Charsets.UTF_8))

            val minecraft = json.getJSONObject("minecraft")
            val minecraftVersion = minecraft.getString("version")

            var loader: String? = null
            var loaderVersion: String? = null
            minecraft.optJSONArray("modLoaders")?.let { loaders ->
                if (loaders.length() > 0) {
                    // id выглядит как "forge-47.2.0" / "neoforge-20.4.100" / "fabric-0.15.11"
                    val id = loaders.getJSONObject(0).optString("id")
                    loader = id.substringBefore('-')
                    loaderVersion = id.substringAfter('-', "").ifEmpty { null }
                }
            }

            val files = mutableListOf<Pair<Int, Int>>()
            json.optJSONArray("files")?.let { array ->
                for (i in 0 until array.length()) {
                    val file = array.getJSONObject(i)
                    files += file.getInt("projectID") to file.getInt("fileID")
                }
            }

            val name = json.optString("name").ifEmpty { zip.nameWithoutExtension }
            return Manifest(name, minecraftVersion, loader, loaderVersion, files)
        }
    }

    /** Прямая ссылка на файл мода по его ID. */
    fun downloadUrl(apiKey: String, projectId: Int, fileId: Int): String {
        val json = Http.json(
            "$API/mods/$projectId/files/$fileId/download-url",
            mapOf(
                "X-API-Key" to apiKey,
                "Accept" to "application/json",
                "User-Agent" to Http.USER_AGENT
            )
        )
        return json.optString("data").ifEmpty {
            throw IllegalStateException(L10n.t(R.string.diag_cf_no_url, projectId, fileId))
        }
    }

    /** Раскладывает overrides сборки поверх gameDir (mods, config, ...). */
    fun applyOverrides(zip: File, gameDir: File) {
        ZipFile(zip).use { archive ->
            val entries = archive.entries()
            while (entries.hasMoreElements()) {
                val entry = entries.nextElement()
                if (entry.isDirectory) continue
                val name = entry.name
                val relative = when {
                    name.startsWith("overrides/") -> name.removePrefix("overrides/")
                    name.startsWith("client-overrides/") -> name.removePrefix("client-overrides/")
                    else -> continue
                }
                if (relative.isEmpty()) continue
                val out = File(gameDir, relative)
                if (!out.canonicalPath.startsWith(gameDir.canonicalPath + File.separator)) continue
                out.parentFile?.mkdirs()
                archive.getInputStream(entry).use { input ->
                    out.outputStream().use { input.copyTo(it) }
                }
            }
        }
    }
}
