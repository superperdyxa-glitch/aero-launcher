package com.aerolaunch.net

import com.aerolaunch.L10n
import com.aerolaunch.R
import com.aerolaunch.launch.McVersionParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.concurrent.atomic.AtomicInteger

/**
 * Установка Minecraft: манифест версий Mojang, version.json, client.jar,
 * библиотеки и ассеты.
 */
object MojangApi {

    private const val MANIFEST_URL = "https://piston-meta.mojang.com/mc/game/version_manifest_v2.json"
    private const val RESOURCES_URL = "https://resources.download.minecraft.net/"

    data class VersionEntry(val id: String, val type: String, val url: String)

    /** Список всех версий Minecraft (release, snapshot, old_beta...). */
    fun manifest(): List<VersionEntry> {
        val json = Http.json(MANIFEST_URL)
        val array = json.getJSONArray("versions")
        return (0 until array.length()).map { index ->
            val version = array.getJSONObject(index)
            VersionEntry(
                id = version.getString("id"),
                type = version.optString("type", "release"),
                url = version.getString("url")
            )
        }
    }

    /**
     * Список версий с кэшем: сеть недоступна — отдаём последний сохранённый
     * манифест (офлайн-режим).
     */
    fun manifestCached(cacheDir: File): List<VersionEntry> {
        val cache = File(cacheDir, "versions-manifest.json")
        return try {
            val json = Http.json(MANIFEST_URL)
            runCatching { cache.writeText(json.toString()) }
            parseManifest(json)
        } catch (t: Throwable) {
            if (cache.isFile) {
                runCatching { parseManifest(JSONObject(cache.readText())) }.getOrDefault(emptyList())
            } else {
                emptyList()
            }
        }
    }

    private fun parseManifest(json: JSONObject): List<VersionEntry> {
        val array = json.getJSONArray("versions")
        return (0 until array.length()).map { index ->
            val version = array.getJSONObject(index)
            VersionEntry(
                id = version.getString("id"),
                type = version.optString("type", "release"),
                url = version.getString("url")
            )
        }
    }

    /**
     * Полная установка версии в gameDir:
     * versions/<id>/<id>.json + <id>.jar, libraries/, assets/.
     */
    suspend fun installVersion(
        gameDir: File,
        entry: VersionEntry,
        onStep: (String) -> Unit,
        onProgress: (Long, Long) -> Unit
    ) = withContext(Dispatchers.IO) {
        onStep(L10n.t(R.string.diag_manifest, entry.id))
        val json = Http.json(entry.url)
        val versionDir = File(gameDir, "versions/${entry.id}").apply { mkdirs() }
        File(versionDir, "${entry.id}.json").writeText(json.toString(2))

        // client.jar
        json.optJSONObject("downloads")?.optJSONObject("client")?.let { client ->
            val jar = File(versionDir, "${entry.id}.jar")
            if (!jar.isFile) {
                onStep(L10n.t(R.string.diag_client_jar, client.optLong("size") / 1024 / 1024))
                Http.download(client.getString("url"), jar) { done, total -> onProgress(done, total) }
            }
        }

        // библиотеки (артефакты + linux-нативки, их распакует лаунчер)
        val librariesDir = File(gameDir, "libraries").apply { mkdirs() }
        val libraries = json.optJSONArray("libraries") ?: JSONArray()
        for (index in 0 until libraries.length()) {
            val library = libraries.getJSONObject(index)
            if (!McVersionParser.rulesAllow(library.optJSONArray("rules"))) continue
            val downloads = library.optJSONObject("downloads") ?: continue

            downloads.optJSONObject("artifact")?.let { artifact ->
                val path = artifact.optString("path").ifEmpty {
                    McVersionParser.pathFromName(library.getString("name"))
                }
                val file = File(librariesDir, path)
                if (!file.isFile && artifact.has("url")) {
                    onStep(L10n.t(R.string.diag_library, file.name))
                    Http.download(join(artifact.getString("url"), path), file) { d, t -> onProgress(d, t) }
                }
            }

            val classifier = library.optJSONObject("natives")?.optString("linux") ?: "natives-linux"
            downloads.optJSONObject("classifiers")?.optJSONObject(classifier)?.let { native ->
                val path = native.optString("path").ifEmpty {
                    McVersionParser.pathFromName("${library.getString("name")}:$classifier")
                }
                val file = File(librariesDir, path)
                if (!file.isFile && native.has("url")) {
                    onStep(L10n.t(R.string.diag_natives, file.name))
                    Http.download(join(native.getString("url"), path), file) { d, t -> onProgress(d, t) }
                }
            }
        }

        // ассеты
        json.optJSONObject("assetIndex")?.let { index ->
            val indexId = index.getString("id")
            val indexesDir = File(gameDir, "assets/indexes").apply { mkdirs() }
            val objectsDir = File(gameDir, "assets/objects").apply { mkdirs() }
            val indexFile = File(indexesDir, "$indexId.json")
            if (!indexFile.isFile) {
                onStep(L10n.t(R.string.diag_assets_index, indexId))
                Http.download(index.getString("url"), indexFile) { d, t -> onProgress(d, t) }
            }

            val objects = JSONObject(indexFile.readText()).optJSONObject("objects") ?: JSONObject()
            val hashes = objects.keys().asSequence()
                .map { objects.getJSONObject(it).getString("hash") }
                .toSet()
            onStep(L10n.t(R.string.diag_assets_count, hashes.size))
            val done = AtomicInteger(0)
            coroutineScope {
                hashes.chunked(8).map { chunk ->
                    async {
                        chunk.forEach { hash ->
                            val file = File(objectsDir, "${hash.substring(0, 2)}/$hash")
                            if (!file.isFile) {
                                runCatching {
                                    Http.download(
                                        "$RESOURCES_URL${hash.substring(0, 2)}/$hash",
                                        file
                                    )
                                }
                            }
                            onProgress(done.incrementAndGet().toLong(), hashes.size.toLong())
                        }
                    }
                }.awaitAll()
            }
        }

        onStep(L10n.t(R.string.diag_minecraft_done, entry.id))
    }

    private fun join(base: String, path: String): String =
        if (base.endsWith("/")) base + path else "$base/$path"
}
