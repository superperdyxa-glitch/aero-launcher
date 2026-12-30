package com.aerolaunch.net

import com.aerolaunch.L10n
import com.aerolaunch.R
import com.aerolaunch.launch.McVersionParser
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.URLEncoder
import java.util.zip.ZipFile

/**
 * Modrinth API: поиск модов и сборок, установка .mrpack, автооптимизации.
 */
object ModrinthApi {

    private const val API = "https://api.modrinth.com/v2"

    data class Hit(
        val projectId: String,
        val slug: String,
        val title: String,
        val description: String,
        val downloads: Long,
        val iconUrl: String,
        val projectType: String
    )

    /** Проект по slug или id (например, из ссылки modrinth.com/modpack/...). */
    fun project(slugOrId: String): JSONObject =
        Http.json("$API/project/$slugOrId", mapOf("User-Agent" to Http.USER_AGENT))

    /** Достаёт slug из ссылки вида modrinth.com/modpack/<slug>. */
    fun slugFromUrl(url: String): String? {
        val regex = Regex("modrinth\\.com/(?:modpack|mod|plugin|shader|resourcepack)/([A-Za-z0-9_-]+)")
        return regex.find(url)?.groupValues?.get(1)
    }

    fun hitFromProject(json: JSONObject): Hit = Hit(
        projectId = json.getString("id"),
        slug = json.optString("slug"),
        title = json.optString("title"),
        description = json.optString("description"),
        downloads = json.optLong("downloads"),
        iconUrl = json.optString("icon_url"),
        projectType = json.optString("project_type", "modpack")
    )

    /** Поиск по Modrinth. type: "mod" | "modpack" | "mod" + фильтры. */
    fun search(query: String, type: String): List<Hit> {
        val url = "$API/search?query=${encode(query)}" +
            "&facets=${encode("""[["project_type:$type"]]""")}" +
            "&limit=25&index=relevance"
        val json = Http.json(url, mapOf("User-Agent" to Http.USER_AGENT))
        val hits = json.optJSONArray("hits") ?: return emptyList()
        return (0 until hits.length()).map { index ->
            val hit = hits.getJSONObject(index)
            Hit(
                projectId = hit.getString("project_id"),
                slug = hit.optString("slug"),
                title = hit.optString("title"),
                description = hit.optString("description"),
                downloads = hit.optLong("downloads"),
                iconUrl = hit.optString("icon_url"),
                projectType = hit.optString("project_type")
            )
        }
    }

    /** Версии проекта (новые сверху), опционально с фильтром по игре и лоадеру. */
    fun versions(projectId: String, gameVersion: String? = null, loader: String? = null): List<JSONObject> {
        val params = mutableListOf<String>()
        if (loader != null) params += "loaders=${encode("""["$loader"]""")}"
        if (gameVersion != null) params += "game_versions=${encode("""["$gameVersion"]""")}"
        val url = "$API/project/$projectId/version" +
            if (params.isEmpty()) "" else "?" + params.joinToString("&")
        val array = Http.array(url, mapOf("User-Agent" to Http.USER_AGENT))
        return (0 until array.length()).map { array.getJSONObject(it) }
    }

    /** Скачивает файл версии (первый в списке) в каталог mods. */
    fun installVersionFile(gameDir: File, version: JSONObject, onStep: (String) -> Unit) {
        val files = version.optJSONArray("files") ?: JSONArray()
        if (files.length() == 0) throw IllegalStateException(L10n.t(R.string.diag_no_version_files))
        val file = files.getJSONObject(0)
        val dest = File(File(gameDir, "mods"), file.getString("filename"))
        if (dest.isFile) {
            onStep(L10n.t(R.string.diag_already, dest.name))
            return
        }
        onStep(L10n.t(R.string.diag_downloading, file.getString("filename")))
        Http.download(file.getString("url"), dest)
    }

    /**
     * Установка сборки .mrpack: файлы из index + папка overrides.
     * Возвращает dependencies (minecraft, forge/fabric-loader) для автосоздания профиля.
     */
    fun installMrpack(
        pack: File,
        gameDir: File,
        onStep: (String) -> Unit,
        onProgress: (Long, Long) -> Unit
    ): JSONObject {
        ZipFile(pack).use { zip ->
            val indexEntry = zip.getEntry("modrinth.index.json")
                ?: throw IllegalStateException(L10n.t(R.string.diag_not_mrpack))
            val index = JSONObject(zip.getInputStream(indexEntry).readBytes().toString(Charsets.UTF_8))

            val files = index.optJSONArray("files") ?: JSONArray()
            for (i in 0 until files.length()) {
                val entry = files.getJSONObject(i)
                val path = entry.getString("path")
                val url = entry.optJSONArray("downloads")?.optString(0) ?: continue
                val dest = File(gameDir, path)
                if (dest.isFile) continue
                onStep(L10n.t(R.string.diag_pack_file, path))
                dest.parentFile?.mkdirs()
                Http.download(url, dest) { done, total -> onProgress(done, total) }
            }

            // overrides -> кладём поверх gameDir (mods, config, ...)
            val entries = zip.entries()
            while (entries.hasMoreElements()) {
                val entry = entries.nextElement()
                val name = entry.name
                if (entry.isDirectory) continue
                val relative = when {
                    name.startsWith("overrides/") -> name.removePrefix("overrides/")
                    name.startsWith("client-overrides/") -> name.removePrefix("client-overrides/")
                    else -> continue
                }
                if (relative.isEmpty()) continue
                val out = File(gameDir, relative)
                if (!out.canonicalPath.startsWith(gameDir.canonicalPath + File.separator)) continue
                out.parentFile?.mkdirs()
                zip.getInputStream(entry).use { input ->
                    out.outputStream().use { input.copyTo(it) }
                }
            }
            return index.optJSONObject("dependencies") ?: JSONObject()
        }
    }

    /**
     * Ставит набор модов по slug-ам Modrinth для конкретной версии и лоадера.
     * Проекты, у которых нет подходящей версии, просто пропускаются.
     *
     * Ранее поставленные версии тех же модов удаляются (ведётся индекс
     * mods/.aerolaunch-managed.json) — чтобы в mods/ не копились дубли.
     */
    fun installMods(
        gameDir: File,
        slugs: List<String>,
        gameVersion: String,
        loader: String,
        onStep: (String) -> Unit,
        onProgress: (Long, Long) -> Unit
    ): List<String> {
        val modsDir = File(gameDir, "mods").apply { mkdirs() }
        val managed = managedIndex(gameDir)
        val installed = mutableListOf<String>()
        slugs.forEachIndexed { index, slug ->
            onStep(L10n.t(R.string.diag_mod, slug))
            runCatching {
                val version = versions(slug, gameVersion, loader).firstOrNull()
                    ?: return@runCatching
                val file = version.optJSONArray("files")?.optJSONObject(0) ?: return@runCatching
                val fileName = file.getString("filename")
                val dest = File(modsDir, fileName)

                // убираем прошлую версию этого мода
                val previous = managed.optString(slug)
                if (previous.isNotEmpty() && previous != fileName) {
                    File(modsDir, previous).delete()
                }
                managed.put(slug, fileName)

                if (!dest.isFile) {
                    Http.download(file.getString("url"), dest) { done, total -> onProgress(done, total) }
                }
                installed += fileName
            }
            onProgress((index + 1).toLong(), slugs.size.toLong())
        }
        writeManaged(gameDir, managed)
        return installed
    }

    /** Индекс установленных нами модов (slug -> имя файла). */
    private fun managedIndex(gameDir: File): JSONObject {
        val file = File(File(gameDir, "mods"), ".aerolaunch-managed.json")
        return if (file.isFile) {
            runCatching { JSONObject(file.readText()) }.getOrElse { JSONObject() }
        } else {
            JSONObject()
        }
    }

    private fun writeManaged(gameDir: File, index: JSONObject) {
        val file = File(File(gameDir, "mods"), ".aerolaunch-managed.json")
        file.parentFile?.mkdirs()
        file.writeText(index.toString(2))
    }

    /**
     * Ставит набор модов-оптимизаций для конкретной версии и лоадера.
     * Проекты, у которых нет подходящей версии, просто пропускаются.
     */
    fun installOptimizations(
        gameDir: File,
        gameVersion: String,
        loader: String,
        onStep: (String) -> Unit,
        onProgress: (Long, Long) -> Unit
    ): List<String> = installMods(
        gameDir,
        listOf(
            "embeddium",      // рендер (форк Sodium для Forge)
            "ferritecore",    // память
            "modernfix",      // загрузка и память
            "saturn",         // память
            "entityculling",  // не рисовать скрытое
            "immediatelyfast",// UI и частицы
            "memoryleakfix"   // утечки памяти
        ),
        gameVersion,
        loader,
        onStep,
        onProgress
    )

    private fun encode(value: String): String = URLEncoder.encode(value, "UTF-8")
}
