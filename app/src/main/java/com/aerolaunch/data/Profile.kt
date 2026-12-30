package com.aerolaunch.data

import androidx.annotation.StringRes
import com.aerolaunch.R
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

/** Тип запускаемого приложения. */
enum class GameKind(@StringRes val titleRes: Int) {
    JAR(R.string.kind_java),
    MINECRAFT(R.string.kind_minecraft)
}

/** Режим трансляции OpenGL — нужен только для 3D-приложений. */
enum class Renderer(@StringRes val titleRes: Int, @StringRes val hintRes: Int) {
    GL4ES(R.string.renderer_gl4es, R.string.renderer_hint_gl4es),
    ZINK(R.string.renderer_zink, R.string.renderer_hint_zink),
    VIRGL(R.string.renderer_virgl, R.string.renderer_hint_virgl)
}

/** Пресет параметров JVM. */
enum class Preset(@StringRes val titleRes: Int, @StringRes val hintRes: Int) {
    BALANCED(R.string.preset_balanced, R.string.preset_hint_balanced),
    AERONAUTICS(R.string.preset_aeronautics, R.string.preset_hint_aeronautics),
    LOWEND(R.string.preset_lowend, R.string.preset_hint_lowend)
}

/**
 * Профиль запуска. Всё неизменяемое — редактирование идёт через copy(),
 * поэтому частично изменённый профиль никогда не попадёт в список.
 */
data class Profile(
    val id: String = UUID.randomUUID().toString(),
    val name: String = "Profile",
    val kind: GameKind = GameKind.JAR,

    // Общее
    val mainClass: String = "",
    val jarPath: String = "",
    val extraClasspath: String = "",
    val gameDir: String = "",
    val username: String = "Player",
    val maxRamMb: Int = 4096,
    val renderer: Renderer = Renderer.ZINK,
    val preset: Preset = Preset.BALANCED,
    val jvmArgs: List<String> = emptyList(),
    val programArgs: List<String> = emptyList(),
    val env: Map<String, String> = emptyMap(),

    // Только для Minecraft
    val versionJson: String = "",
    val librariesDir: String = "",
    val nativesDir: String = "",
    val nativesClassifier: String = "",
    val assetsDir: String = "",

    // Аккаунт (пусто = оффлайн-имя username)
    val accountId: String = "",

    // Игровой режим: запуск в SurfaceView с сенсорным управлением (нужен мост)
    val gameMode: Boolean = false
)

/** Разбивает строку аргументов по пробелам/табам. */
fun splitArgs(text: String): List<String> =
    text.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }

/** Разбивает строку classpath по ':' или ';' (поддерживаются оба формата). */
fun splitClasspath(text: String): List<String> =
    text.split(Regex("[;:]")).map { it.trim() }.filter { it.isNotEmpty() }

fun Profile.toJson(): JSONObject = JSONObject().apply {
    put("id", id)
    put("name", name)
    put("kind", kind.name)
    put("mainClass", mainClass)
    put("jarPath", jarPath)
    put("extraClasspath", extraClasspath)
    put("gameDir", gameDir)
    put("username", username)
    put("maxRamMb", maxRamMb)
    put("renderer", renderer.name)
    put("preset", preset.name)
    put("jvmArgs", JSONArray(jvmArgs))
    put("programArgs", JSONArray(programArgs))
    put("env", JSONObject().also { obj -> env.forEach { (k, v) -> obj.put(k, v) } })
    put("versionJson", versionJson)
    put("librariesDir", librariesDir)
    put("nativesDir", nativesDir)
    put("nativesClassifier", nativesClassifier)
    put("assetsDir", assetsDir)
    put("accountId", accountId)
    put("gameMode", gameMode)
}

fun profileFromJson(o: JSONObject): Profile = Profile(
    id = o.optString("id").ifEmpty { UUID.randomUUID().toString() },
    name = o.optString("name").ifEmpty { "Profile" },
    kind = enumOr(GameKind.JAR, o.optString("kind")),
    mainClass = o.optString("mainClass"),
    jarPath = o.optString("jarPath"),
    extraClasspath = o.optString("extraClasspath"),
    gameDir = o.optString("gameDir"),
    username = o.optString("username").ifEmpty { "Player" },
    maxRamMb = o.optInt("maxRamMb", 4096),
    renderer = enumOr(Renderer.ZINK, o.optString("renderer")),
    preset = enumOr(Preset.BALANCED, o.optString("preset")),
    jvmArgs = o.optJSONArray("jvmArgs").toStringList(),
    programArgs = o.optJSONArray("programArgs").toStringList(),
    env = o.optJSONObject("env").toStringMap(),
    versionJson = o.optString("versionJson"),
    librariesDir = o.optString("librariesDir"),
    nativesDir = o.optString("nativesDir"),
    nativesClassifier = o.optString("nativesClassifier"),
    assetsDir = o.optString("assetsDir"),
    accountId = o.optString("accountId"),
    gameMode = o.optBoolean("gameMode")
)

private inline fun <reified T : Enum<T>> enumOr(default: T, raw: String): T =
    runCatching { enumValueOf<T>(raw) }.getOrDefault(default)

private fun JSONArray?.toStringList(): List<String> {
    if (this == null) return emptyList()
    return (0 until length()).map { optString(it) }.filter { it.isNotEmpty() }
}

private fun JSONObject?.toStringMap(): Map<String, String> {
    if (this == null) return emptyMap()
    val result = mutableMapOf<String, String>()
    val keys = keys()
    while (keys.hasNext()) {
        val key = keys.next()
        result[key] = optString(key)
    }
    return result
}
