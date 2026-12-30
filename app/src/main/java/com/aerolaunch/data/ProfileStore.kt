package com.aerolaunch.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/** Глобальные настройки лаунчера. */
data class AppSettings(
    var jreUrl: String = "",
    var defaultRenderer: Renderer = Renderer.ZINK,
    /** Client ID приложения Azure для входа Microsoft. */
    var clientId: String = "",
    /** API-ключ CurseForge (console.curseforge.com) для импорта сборок. */
    var curseforgeKey: String = "",
    /** Версия Minecraft по умолчанию (для новых установок). */
    var defaultGameVersion: String = "1.20.1",
    /** Прозрачность сенсорного оверлея (0..1). */
    var overlayOpacity: Float = 0.55f,
    /** Размер сенсорного оверлея (0.7..1.5). */
    var overlayScale: Float = 1.0f,
    /** Раскладка кнопок: minimal | minecraft | full. */
    var overlayPreset: String = "minecraft",
    /** Позиции блоков управления (JSON, см. ControlLayout). */
    var controlLayout: String = "",
    /** Чувствительность камеры (0.3..3). */
    var lookSensitivity: Float = 1.0f,
    /** Тёмная тема интерфейса. */
    var darkTheme: Boolean = true,
    /** Мастер первого запуска пройден. */
    var wizardDone: Boolean = false,
    /** Профиль по умолчанию — для виджета быстрого запуска. */
    var defaultProfileId: String = ""
)

/** Хранилище профилей и настроек: <filesDir>/profiles.json */
class ProfileStore(context: Context) {

    private val file = File(context.filesDir, "profiles.json")

    fun loadProfiles(): MutableList<Profile> {
        val array = readRoot().optJSONArray("profiles") ?: JSONArray()
        return (0 until array.length()).mapTo(mutableListOf()) {
            profileFromJson(array.getJSONObject(it))
        }
    }

    fun saveProfiles(profiles: List<Profile>) {
        val root = readRoot()
        root.put("profiles", JSONArray().apply { profiles.forEach { put(it.toJson()) } })
        file.writeText(root.toString(2))
    }

    fun loadSettings(): AppSettings {
        val json = readRoot().optJSONObject("settings") ?: return AppSettings()
        return AppSettings(
            jreUrl = json.optString("jreUrl"),
            defaultRenderer = runCatching {
                Renderer.valueOf(json.optString("defaultRenderer"))
            }.getOrDefault(Renderer.ZINK),
            clientId = json.optString("clientId"),
            curseforgeKey = json.optString("curseforgeKey"),
            defaultGameVersion = json.optString("defaultGameVersion").ifEmpty { "1.20.1" },
            overlayOpacity = json.optDouble("overlayOpacity", 0.55).toFloat(),
            overlayScale = json.optDouble("overlayScale", 1.0).toFloat(),
            overlayPreset = json.optString("overlayPreset").ifEmpty { "minecraft" },
            controlLayout = json.optString("controlLayout"),
            lookSensitivity = json.optDouble("lookSensitivity", 1.0).toFloat(),
            darkTheme = json.optBoolean("darkTheme", true),
            wizardDone = json.optBoolean("wizardDone"),
            defaultProfileId = json.optString("defaultProfileId")
        )
    }

    fun saveSettings(settings: AppSettings) {
        val root = readRoot()
        root.put("settings", JSONObject().apply {
            put("jreUrl", settings.jreUrl)
            put("defaultRenderer", settings.defaultRenderer.name)
            put("clientId", settings.clientId)
            put("curseforgeKey", settings.curseforgeKey)
            put("defaultGameVersion", settings.defaultGameVersion)
            put("overlayOpacity", settings.overlayOpacity.toDouble())
            put("overlayScale", settings.overlayScale.toDouble())
            put("overlayPreset", settings.overlayPreset)
            put("controlLayout", settings.controlLayout)
            put("lookSensitivity", settings.lookSensitivity.toDouble())
            put("darkTheme", settings.darkTheme)
            put("wizardDone", settings.wizardDone)
            put("defaultProfileId", settings.defaultProfileId)
        })
        file.writeText(root.toString(2))
    }

    // ------------------------------------------------------------- аккаунты

    fun loadAccounts(): MutableList<Account> {
        val array = readRoot().optJSONArray("accounts") ?: JSONArray()
        return (0 until array.length()).mapTo(mutableListOf()) {
            accountFromJson(array.getJSONObject(it))
        }
    }

    fun saveAccounts(accounts: List<Account>, activeId: String?) {
        val root = readRoot()
        root.put("accounts", JSONArray().apply { accounts.forEach { put(it.toJson()) } })
        if (activeId == null) root.remove("activeAccountId") else root.put("activeAccountId", activeId)
        file.writeText(root.toString(2))
    }

    fun loadActiveAccountId(): String? =
        readRoot().optString("activeAccountId").ifEmpty { null }

    private fun readRoot(): JSONObject {
        if (!file.isFile) return JSONObject()
        return runCatching { JSONObject(file.readText()) }.getOrElse { JSONObject() }
    }
}
