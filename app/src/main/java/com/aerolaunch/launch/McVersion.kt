package com.aerolaunch.launch

import com.aerolaunch.L10n
import com.aerolaunch.R
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/** Артефакт библиотеки: относительный путь внутри каталога libraries/. */
data class McArtifact(val path: String)

/** Библиотека Minecraft из version.json. */
data class McLibrary(
    val name: String,
    val artifact: McArtifact?,
    val classifiers: Map<String, McArtifact>,
    val nativesMap: Map<String, String>,
    val allowed: Boolean
) {
    /** Ключ дедупликации: group:artifact (без версии). */
    val key: String
        get() {
            val parts = name.split(":")
            return if (parts.size >= 2) "${parts[0]}:${parts[1]}" else name
        }
}

/** Элемент arguments.jvm / arguments.game: строка либо объект с rules. */
data class McArg(val value: List<String>, val allowed: Boolean)

/** Разобранный профиль версии Minecraft (включая наследование inheritsFrom). */
data class McVersion(
    val id: String,
    val jarId: String,
    val mainClass: String,
    val libraries: List<McLibrary>,
    val jvmArgs: List<McArg>,
    val gameArgs: List<McArg>,
    val legacyGameArgs: String?,
    val assetIndexId: String
)

/**
 * Парсер version.json — тот же формат, что у лаунчеров Minecraft
 * (Mojang, MultiMC/Prism, PojavLauncher): библиотеки с rules, нативные
 * классификаторы, наследование профилей через inheritsFrom.
 */
object McVersionParser {

    fun parse(file: File): McVersion {
        val json = JSONObject(file.readText())
        val parentId = json.optString("inheritsFrom")
        val parent = if (parentId.isEmpty()) null else parse(findParent(file, parentId))

        // Библиотеки: сначала родительские, затем свои (свои перезаписывают совпадения).
        val libraries = LinkedHashMap<String, McLibrary>()
        parent?.libraries?.forEach { libraries[it.key] = it }
        json.optJSONArray("libraries")?.let { array ->
            for (i in 0 until array.length()) {
                val library = parseLibrary(array.getJSONObject(i))
                libraries[library.key] = library
            }
        }

        val arguments = json.optJSONObject("arguments")
        val ownId = json.optString("id").ifEmpty { parent?.id ?: "unknown" }
        val hasClientJar = json.optJSONObject("downloads")?.has("client") == true
        return McVersion(
            id = ownId,
            jarId = if (hasClientJar) ownId else (parent?.jarId ?: ownId),
            mainClass = json.optString("mainClass").ifEmpty { parent?.mainClass ?: "" },
            libraries = libraries.values.toList(),
            jvmArgs = (parent?.jvmArgs ?: emptyList()) + readArgs(arguments?.optJSONArray("jvm")),
            gameArgs = (parent?.gameArgs ?: emptyList()) + readArgs(arguments?.optJSONArray("game")),
            legacyGameArgs = json.optString("minecraftArguments").ifEmpty { parent?.legacyGameArgs },
            assetIndexId = json.optJSONObject("assetIndex")?.optString("id")
                ?: parent?.assetIndexId ?: "legacy"
        )
    }

    /** Родительский профиль ищется как versions/<id>/<id>.json рядом с текущим. */
    private fun findParent(file: File, id: String): File {
        val versionsDir = file.parentFile?.parentFile
        val candidates = listOfNotNull(
            versionsDir?.let { File(File(it, id), "$id.json") },
            file.parentFile?.let { File(it, "$id.json") }
        )
        return candidates.firstOrNull { it.isFile }
            ?: throw IllegalStateException(L10n.t(R.string.diag_no_parent, id, file.name))
    }

    private fun parseLibrary(o: JSONObject): McLibrary {
        val name = o.optString("name")
        val downloads = o.optJSONObject("downloads")

        val artifactJson = downloads?.optJSONObject("artifact")
        val artifact = McArtifact(
            artifactJson?.optString("path").orEmpty().ifEmpty { pathFromName(name) }
        )

        val classifiers = mutableMapOf<String, McArtifact>()
        downloads?.optJSONObject("classifiers")?.let { container ->
            val keys = container.keys()
            while (keys.hasNext()) {
                val key = keys.next()
                val entry = container.getJSONObject(key)
                classifiers[key] = McArtifact(
                    entry.optString("path").orEmpty().ifEmpty { pathFromName("$name:$key") }
                )
            }
        }

        val natives = mutableMapOf<String, String>()
        o.optJSONObject("natives")?.let { container ->
            val keys = container.keys()
            while (keys.hasNext()) {
                val key = keys.next()
                natives[key] = container.getString(key)
            }
        }

        return McLibrary(
            name = name,
            artifact = if (downloads?.has("artifact") == true || downloads == null) artifact else null,
            classifiers = classifiers,
            nativesMap = natives,
            allowed = rulesAllow(o.optJSONArray("rules"))
        )
    }

    /** "group:artifact:version[:classifier][@ext]" -> относительный путь в libraries/. */
    fun pathFromName(name: String): String {
        val coords = name.substringBefore('@')
        val ext = if (name.contains('@')) name.substringAfter('@') else "jar"
        val parts = coords.split(":")
        val group = parts[0].replace('.', '/')
        val artifact = parts.getOrElse(1) { "" }
        val version = parts.getOrElse(2) { "" }
        val classifier = parts.getOrElse(3) { "" }
        val fileName = buildString {
            append(artifact)
            if (version.isNotEmpty()) append('-').append(version)
            if (classifier.isNotEmpty()) append('-').append(classifier)
            append('.').append(ext)
        }
        return "$group/$artifact/$version/$fileName"
    }

    /** Правила Mojang: allow/deny по ОС и фичам клиента. */
    fun rulesAllow(rules: JSONArray?): Boolean {
        if (rules == null || rules.length() == 0) return true
        var allowed = false
        for (i in 0 until rules.length()) {
            val rule = rules.optJSONObject(i) ?: continue
            val os = rule.optJSONObject("os")
            val osMatches = os == null || os.optString("name").let { it.isEmpty() || it == "linux" }
            val features = rule.optJSONObject("features")
            val featuresMatch = features == null || featuresMatch(features)
            if (osMatches && featuresMatch) {
                allowed = rule.optString("action") == "allow"
            }
        }
        return allowed
    }

    private fun featuresMatch(features: JSONObject): Boolean {
        val known = mapOf(
            "is_demo_user" to false,
            "has_custom_resolution" to false,
            "has_quick_plays_support" to false,
            "is_quick_play_singleplayer" to false,
            "is_quick_play_multiplayer" to false,
            "is_quick_play_realms" to false
        )
        val keys = features.keys()
        while (keys.hasNext()) {
            val key = keys.next()
            val expected = features.optBoolean(key, false)
            if (known[key] != expected) return false
        }
        return true
    }

    private fun readArgs(array: JSONArray?): List<McArg> {
        if (array == null) return emptyList()
        val result = mutableListOf<McArg>()
        for (i in 0 until array.length()) {
            when (val element = array.get(i)) {
                is String -> result += McArg(listOf(element), true)
                is JSONObject -> {
                    val allowed = rulesAllow(element.optJSONArray("rules"))
                    when (val value = element.opt("value")) {
                        is String -> result += McArg(listOf(value), allowed)
                        is JSONArray -> result += McArg(
                            (0 until value.length()).map { value.getString(it) },
                            allowed
                        )
                    }
                }
            }
        }
        return result
    }
}
