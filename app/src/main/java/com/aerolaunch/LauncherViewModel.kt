package com.aerolaunch

import android.app.Application
import android.net.Uri
import android.provider.OpenableColumns
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.aerolaunch.auth.DeviceCode
import com.aerolaunch.auth.MicrosoftAuth
import com.aerolaunch.R
import com.aerolaunch.data.Account
import com.aerolaunch.data.AccountType
import com.aerolaunch.data.AppSettings
import com.aerolaunch.data.GameKind
import com.aerolaunch.data.Preset
import com.aerolaunch.data.Profile
import com.aerolaunch.data.ProfileStore
import com.aerolaunch.data.Renderer
import com.aerolaunch.data.accountFromJson
import com.aerolaunch.data.profileFromJson
import com.aerolaunch.data.toJson
import com.aerolaunch.launch.LaunchPlanner
import com.aerolaunch.net.CurseForgeApi
import com.aerolaunch.net.Http
import com.aerolaunch.net.Installers
import com.aerolaunch.net.ModrinthApi
import com.aerolaunch.net.MojangApi
import com.aerolaunch.runtime.JreInstaller
import com.aerolaunch.runtime.JreManager
import com.aerolaunch.runtime.ProcessRunner
import com.aerolaunch.runtime.RuntimeManager
import com.aerolaunch.service.InstallService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID
import kotlin.coroutines.resume

sealed interface InstallState {
    object Idle : InstallState
    data class Working(val done: Long, val total: Long) : InstallState
    data class Done(val message: String) : InstallState
    data class Error(val message: String) : InstallState
}

class LauncherViewModel(private val app: Application) : AndroidViewModel(app) {

    private val store = ProfileStore(app)
    private val installer = JreInstaller(app)
    private val runtimeManager = RuntimeManager(app)
    private val runner = ProcessRunner()
    private val installRunner = ProcessRunner()

    val jreManager = JreManager(app)

    val profiles = mutableStateListOf<Profile>()
    val accounts = mutableStateListOf<Account>()
    val logs = mutableStateListOf<String>()
    val taskLog = mutableStateListOf<String>()

    val activeAccountId = mutableStateOf<String?>(null)
    val runningProfileId = mutableStateOf<String?>(null)
    val jreInstalled = mutableStateOf(false)
    val jreVersion = mutableStateOf<String?>(null)

    /** Состояние установки Java-рантайма. */
    val installState = mutableStateOf<InstallState>(InstallState.Idle)

    /** Состояние фоновых задач: версии, сборки, модлоадеры, оптимизации. */
    val taskState = mutableStateOf<InstallState>(InstallState.Idle)

    /** Вход Microsoft: показываем код пользователю. */
    val deviceCode = mutableStateOf<DeviceCode?>(null)
    val authError = mutableStateOf<String?>(null)

    val settings = mutableStateOf(AppSettings())

    init {
        settings.value = store.loadSettings()
        profiles.addAll(store.loadProfiles())
        accounts.addAll(store.loadAccounts())
        activeAccountId.value = store.loadActiveAccountId()
        viewModelScope.launch { refreshJre() }
    }

    // ============================================================ профили

    fun profile(id: String?): Profile? = profiles.firstOrNull { it.id == id }

    fun createProfile(kind: GameKind): String {
        val profile = Profile(
            name = app.getString(kind.titleRes),
            kind = kind,
            renderer = settings.value.defaultRenderer,
            preset = if (kind == GameKind.MINECRAFT) Preset.AERONAUTICS else Preset.BALANCED,
            accountId = activeAccountId.value ?: ""
        )
        profiles.add(profile)
        save()
        return profile.id
    }

    fun updateProfile(profile: Profile) {
        val index = profiles.indexOfFirst { it.id == profile.id }
        if (index >= 0) profiles[index] = profile else profiles.add(profile)
        save()
    }

    fun deleteProfile(profile: Profile) {
        if (runningProfileId.value == profile.id) stop()
        profiles.removeAll { it.id == profile.id }
        save()
    }

    private fun save() {
        store.saveProfiles(profiles)
    }

    /** Экспорт профиля в JSON (для переноса на другое устройство). */
    fun exportProfile(profile: Profile): String = profile.toJson().toString(2)

    /** Импорт профиля из JSON-файла. */
    fun importProfile(uri: Uri) {
        viewModelScope.launch {
            try {
                val text = withContext(Dispatchers.IO) {
                    app.contentResolver.openInputStream(uri)
                        ?.use { it.readBytes().toString(Charsets.UTF_8) }
                        ?: throw IllegalStateException(app.getString(R.string.vm_read_file_error))
                }
                val profile = profileFromJson(JSONObject(text))
                    .copy(id = UUID.randomUUID().toString())
                profiles.add(profile)
                save()
                task(app.getString(R.string.vm_imported, profile.name))
            } catch (t: Throwable) {
                task(app.getString(R.string.vm_import_error, t.message ?: ""))
            }
        }
    }

    fun updateSettings(new: AppSettings) {
        settings.value = new
        store.saveSettings(new)
    }

    // ============================================================ аккаунты

    fun account(id: String?): Account? = accounts.firstOrNull { it.id == id }

    fun accountFor(profile: Profile): Account? =
        account(profile.accountId) ?: account(activeAccountId.value)

    /**
     * Аккаунт для запуска: если токен Microsoft истёк — продлевает его.
     * Сетевой вызов, поэтому звать из фонового потока.
     */
    fun accountForLaunch(profile: Profile): Account? {
        val current = accountFor(profile) ?: return null
        if (current.type != AccountType.MICROSOFT || current.accessToken.isEmpty()) return current
        if (current.expiresAt > System.currentTimeMillis() + 60_000) return current

        return runCatching {
            val clientId = settings.value.clientId.trim()
            require(clientId.isNotEmpty()) { app.getString(R.string.vm_token_client_needed) }
            val tokens = MicrosoftAuth.refreshMsTokens(clientId, current.refreshToken)
            val session = MicrosoftAuth.session(tokens.access)
            val updated = current.copy(
                name = session.name,
                uuid = session.uuid,
                accessToken = session.accessToken,
                refreshToken = tokens.refresh,
                expiresAt = tokens.expiresAt,
                skinUrl = session.skinUrl,
                capeUrl = session.capeUrl
            )
            viewModelScope.launch {
                val index = accounts.indexOfFirst { it.id == updated.id }
                if (index >= 0) accounts[index] = updated
                saveAccounts()
            }
            updated
        }.getOrElse {
            task(app.getString(R.string.vm_token_error, it.message ?: ""))
            current
        }
    }

    fun addOfflineAccount(name: String) {
        val account = Account(type = AccountType.OFFLINE, name = name.trim().ifEmpty { "Player" })
        accounts.add(account)
        if (activeAccountId.value == null) activeAccountId.value = account.id
        saveAccounts()
    }

    fun setActiveAccount(id: String) {
        activeAccountId.value = id
        saveAccounts()
    }

    fun deleteAccount(id: String) {
        accounts.removeAll { it.id == id }
        if (activeAccountId.value == id) activeAccountId.value = accounts.firstOrNull()?.id
        saveAccounts()
    }

    private fun saveAccounts() {
        store.saveAccounts(accounts, activeAccountId.value)
    }

    // ------------------------------------------------ Microsoft (device-code)

    fun beginMicrosoftLogin() {
        val clientId = settings.value.clientId.trim()
        authError.value = null
        if (clientId.isEmpty()) {
            authError.value = app.getString(R.string.vm_auth_client_needed)
            return
        }
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val code = MicrosoftAuth.deviceCode(clientId)
                withContext(Dispatchers.Main) { deviceCode.value = code }
            } catch (t: Throwable) {
                withContext(Dispatchers.Main) {
                    authError.value = t.message ?: app.getString(R.string.vm_auth_code_error)
                }
            }
        }
    }

    fun pollMicrosoftLogin() {
        val clientId = settings.value.clientId.trim()
        val code = deviceCode.value ?: return
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val tokens = MicrosoftAuth.pollMsTokens(clientId, code.deviceCode)
                if (tokens == null) return@launch // пользователь ещё не подтвердил вход
                val session = MicrosoftAuth.session(tokens.access)
                val account = Account(
                    type = AccountType.MICROSOFT,
                    name = session.name,
                    uuid = session.uuid,
                    accessToken = session.accessToken,
                    refreshToken = tokens.refresh,
                    expiresAt = tokens.expiresAt,
                    skinUrl = session.skinUrl,
                    capeUrl = session.capeUrl
                )
                withContext(Dispatchers.Main) {
                    accounts.add(account)
                    activeAccountId.value = account.id
                    saveAccounts()
                    deviceCode.value = null
                }
            } catch (t: Throwable) {
                withContext(Dispatchers.Main) {
                    authError.value = t.message ?: app.getString(R.string.vm_auth_error)
                }
            }
        }
    }

    fun cancelMicrosoftLogin() {
        deviceCode.value = null
        authError.value = null
    }

    // ============================================================ запуск

    fun start(profile: Profile) {
        if (runner.isRunning) runner.stop()
        clearLogs()
        log(L10n.t(R.string.diag_launch_start, profile.name))

        viewModelScope.launch(Dispatchers.IO) {
            try {
                if (!jreManager.isInstalled()) {
                    log(L10n.t(R.string.diag_no_java))
                    return@launch
                }
                jreManager.lockPermissions()

                val plan = LaunchPlanner.plan(app, profile, jreManager.javaBin, accountForLaunch(profile))
                log(L10n.t(R.string.diag_workdir, plan.workDir.absolutePath))
                log(L10n.t(R.string.diag_logfile, plan.logFile.absolutePath))
                log(L10n.t(R.string.diag_command))
                log(plan.command.joinToString(" "))
                log(L10n.t(R.string.diag_process_output))

                withContext(Dispatchers.Main) { runningProfileId.value = profile.id }

                runner.start(
                    command = plan.command,
                    workDir = plan.workDir,
                    env = plan.env,
                    logFile = plan.logFile,
                    onLine = { line -> log(line) },
                    onExit = { code ->
                        log(L10n.t(R.string.diag_process_exit, code))
                        viewModelScope.launch { runningProfileId.value = null }
                    }
                )
            } catch (t: Throwable) {
                log(L10n.t(R.string.diag_launch_error, t.message ?: ""))
                log(t.stackTraceToString())
                withContext(Dispatchers.Main) { runningProfileId.value = null }
            }
        }
    }

    fun stop() {
        runner.stop()
    }

    fun clearLogs() {
        logs.clear()
    }

    fun logsForShare(): String = logs.takeLast(400).joinToString("\n")

    private fun log(line: String) {
        viewModelScope.launch {
            logs.add(line)
            if (logs.size > 6000) {
                val keep = logs.takeLast(4000)
                logs.clear()
                logs.addAll(keep)
            }
        }
    }

    // ============================================================ Java-рантайм

    suspend fun refreshJre() {
        val installed = jreManager.isInstalled()
        val version = if (installed) {
            withContext(Dispatchers.IO) { jreManager.javaVersionLine() }
        } else {
            null
        }
        jreInstalled.value = installed
        jreVersion.value = version
    }

    fun installJre(url: String) {
        updateSettings(settings.value.copy(jreUrl = url))
        viewModelScope.launch {
            installState.value = InstallState.Working(0, -1)
            try {
                installer.install(url) { done, total ->
                    installState.value = InstallState.Working(done, total)
                }
                installState.value = InstallState.Done(app.getString(R.string.vm_jre_installed))
            } catch (t: Throwable) {
                installState.value =
                    InstallState.Error(t.message ?: app.getString(R.string.vm_jre_error))
            }
            refreshJre()
        }
    }

    fun recheckJre() {
        viewModelScope.launch { refreshJre() }
    }

    // ============================================================ игровой рантайм

    /** Проверка компонентов игрового рантайма: libjvm, AWT, Mesa/Zink, LWJGL. */
    fun runtimeReadiness(): List<RuntimeManager.Component> = runtimeManager.readiness()

    /** Установка пакета игрового рантайма по ссылке (zip/tar). */
    fun installRuntimeUrl(url: String) {
        viewModelScope.launch {
            setTaskState(InstallState.Working(0, -1))
            try {
                val archive = File(app.cacheDir, "runtime-package.bin")
                task(L10n.t(R.string.diag_download_runtime))
                withContext(Dispatchers.IO) {
                    Http.download(url.trim(), archive) { done, total ->
                        setTaskState(InstallState.Working(done, total))
                    }
                    runtimeManager.installPackage(archive) { task(it) }
                    archive.delete()
                }
                setTaskState(InstallState.Done(app.getString(R.string.vm_runtime_installed)))
            } catch (t: Throwable) {
                setTaskState(
                    InstallState.Error(t.message ?: app.getString(R.string.vm_runtime_error))
                )
            }
        }
    }

    /** Установка пакета игрового рантайма из файла. */
    fun installRuntimeFile(uri: Uri) {
        viewModelScope.launch {
            setTaskState(InstallState.Working(0, -1))
            try {
                val path = withContext(Dispatchers.IO) { importUri(uri) }
                withContext(Dispatchers.IO) {
                    runtimeManager.installPackage(File(path)) { task(it) }
                }
                setTaskState(InstallState.Done(app.getString(R.string.vm_runtime_installed)))
            } catch (t: Throwable) {
                setTaskState(
                    InstallState.Error(t.message ?: app.getString(R.string.vm_runtime_error))
                )
            }
        }
    }

    // ============================================================ задачи

    private fun task(message: String) {
        viewModelScope.launch {
            taskLog.add(message)
            if (taskLog.size > 2000) {
                val keep = taskLog.takeLast(1500)
                taskLog.clear()
                taskLog.addAll(keep)
            }
        }
    }

    private fun setTaskState(state: InstallState) {
        viewModelScope.launch {
            taskState.value = state
            when (state) {
                is InstallState.Working -> InstallService.notifyProgress(
                    app,
                    taskLog.lastOrNull() ?: L10n.t(R.string.service_default_text),
                    state.done,
                    state.total
                )

                is InstallState.Done -> {
                    InstallService.stop(app)
                    InstallService.notifyDone(app, state.message)
                }

                is InstallState.Error -> InstallService.stop(app)

                InstallState.Idle -> InstallService.stop(app)
            }
        }
    }

    fun clearTaskLog() {
        taskLog.clear()
        taskState.value = InstallState.Idle
    }

    /** Текст диагностики для поддержки: устройство, рантайм, профили, последние задачи. */
    fun diagnostics(): String = buildString {
        appendLine("AeroLauncher diagnostics")
        appendLine("Android: ${android.os.Build.VERSION.RELEASE} (API ${android.os.Build.VERSION.SDK_INT})")
        appendLine("ABIs: ${android.os.Build.SUPPORTED_ABIS.joinToString()}")
        appendLine(
            L10n.t(
                R.string.diag_report_java,
                jreVersion.value ?: L10n.t(
                    if (jreInstalled.value) R.string.diag_java_yes else R.string.diag_java_no
                )
            )
        )
        appendLine(L10n.t(R.string.diag_report_components))
        runtimeReadiness().forEach {
            appendLine("  ${if (it.present) "[OK]" else "[--]"} ${L10n.t(it.nameRes)}")
        }
        appendLine(L10n.t(R.string.diag_report_counts, profiles.size, accounts.size))
        appendLine(L10n.t(R.string.diag_report_tasks))
        taskLog.takeLast(40).forEach { appendLine(it) }
        appendLine(L10n.t(R.string.diag_report_logs))
        logs.takeLast(40).forEach { appendLine(it) }
    }

    /**
     * Сухая проверка профиля: собирает план запуска и проверяет наличие файлов
     * (version.json, библиотеки, client.jar, моды) — удобно для отладки.
     */
    fun checkProfile(profile: Profile): List<String> {
        val issues = mutableListOf<String>()
        if (!jreManager.isInstalled()) {
            issues += L10n.t(R.string.diag_check_no_java)
        }

        val prepared = try {
            LaunchPlanner.prepare(app, profile, accountFor(profile))
        } catch (t: Throwable) {
            issues += L10n.t(R.string.diag_check_plan_error, t.message ?: "")
            return issues
        }

        issues += L10n.t(R.string.diag_workdir, prepared.workDir.absolutePath)
        issues += "Main class: " + prepared.args.mainClass.ifEmpty {
            L10n.t(R.string.diag_jar_mode)
        }

        val classpath = prepared.args.classpath
            .split(File.pathSeparatorChar)
            .filter { it.isNotBlank() }
        val missing = classpath.filter { !File(it).isFile }
        issues += L10n.t(R.string.diag_check_cp, classpath.size, missing.size)
        missing.take(5).forEach { issues += L10n.t(R.string.diag_check_missing, it) }

        if (profile.kind == GameKind.MINECRAFT) {
            if (!File(profile.versionJson).isFile) {
                issues += L10n.t(R.string.diag_check_no_version, profile.versionJson)
            }
            if (!File(prepared.workDir, "mods").isDirectory) {
                issues += L10n.t(R.string.diag_check_no_mods)
            }
            if (classpath.isNotEmpty() && missing.size == classpath.size) {
                issues += L10n.t(R.string.diag_check_no_cp_files)
            }
        }

        if (missing.isEmpty() && File(profile.versionJson).isFile) {
            issues += L10n.t(R.string.diag_check_ok)
        }
        return issues
    }

    /** Полная резервная копия: профили, аккаунты, настройки. */
    fun backupAll(): String = JSONObject().apply {
        put("format", "aerolaunch-backup-1")
        put("profiles", JSONArray().apply { profiles.forEach { put(it.toJson()) } })
        put("accounts", JSONArray().apply { accounts.forEach { put(it.toJson()) } })
        put("settings", JSONObject().apply {
            put("defaultRenderer", settings.value.defaultRenderer.name)
            put("clientId", settings.value.clientId)
            put("curseforgeKey", settings.value.curseforgeKey)
            put("defaultGameVersion", settings.value.defaultGameVersion)
            put("defaultProfileId", settings.value.defaultProfileId)
        })
    }.toString(2)

    /** Восстановление из резервной копии (профили добавляются с новыми id). */
    fun restoreAll(uri: Uri) {
        viewModelScope.launch {
            try {
                val text = withContext(Dispatchers.IO) {
                    app.contentResolver.openInputStream(uri)
                        ?.use { it.readBytes().toString(Charsets.UTF_8) }
                        ?: throw IllegalStateException(app.getString(R.string.vm_read_file_error))
                }
                val root = JSONObject(text)

                root.optJSONArray("profiles")?.let { array ->
                    for (i in 0 until array.length()) {
                        profiles.add(
                            profileFromJson(array.getJSONObject(i))
                                .copy(id = UUID.randomUUID().toString())
                        )
                    }
                }
                root.optJSONArray("accounts")?.let { array ->
                    for (i in 0 until array.length()) {
                        accounts.add(accountFromJson(array.getJSONObject(i)))
                    }
                }
                root.optJSONObject("settings")?.let { json ->
                    updateSettings(
                        settings.value.copy(
                            defaultRenderer = runCatching {
                                Renderer.valueOf(json.optString("defaultRenderer"))
                            }.getOrDefault(settings.value.defaultRenderer),
                            clientId = json.optString("clientId", settings.value.clientId),
                            curseforgeKey = json.optString("curseforgeKey", settings.value.curseforgeKey),
                            defaultGameVersion = json.optString(
                                "defaultGameVersion",
                                settings.value.defaultGameVersion
                            ),
                            defaultProfileId = json.optString(
                                "defaultProfileId",
                                settings.value.defaultProfileId
                            )
                        )
                    )
                }

                save()
                saveAccounts()
                task(
                    app.getString(
                        R.string.vm_restore_ok,
                        profiles.size,
                        accounts.size
                    )
                )
            } catch (t: Throwable) {
                task(app.getString(R.string.vm_restore_error, t.message ?: ""))
            }
        }
    }

    /** Список версий Minecraft из манифеста Mojang (с кэшем для офлайна). */
    suspend fun minecraftVersions(): List<MojangApi.VersionEntry> =
        withContext(Dispatchers.IO) { MojangApi.manifestCached(app.cacheDir) }

    /** Поиск по Modrinth (вызывать из корутины экрана). */
    suspend fun searchModrinth(query: String, type: String): List<ModrinthApi.Hit> =
        withContext(Dispatchers.IO) { ModrinthApi.search(query, type) }

    /** Установка ванильной версии Minecraft. */
    fun installMinecraftVersion(entry: MojangApi.VersionEntry, gameDir: File) {
        viewModelScope.launch {
            setTaskState(InstallState.Working(0, -1))
            try {
                MojangApi.installVersion(
                    gameDir,
                    entry,
                    onStep = { task(it) },
                    onProgress = { done, total -> setTaskState(InstallState.Working(done, total)) }
                )
                setTaskState(InstallState.Done(app.getString(R.string.vm_minecraft_done, entry.id)))
            } catch (t: Throwable) {
                setTaskState(
                    InstallState.Error(t.message ?: app.getString(R.string.vm_version_error))
                )
            }
        }
    }

    /** Установка Fabric для указанной версии игры. */
    fun installFabric(gameVersion: String, gameDir: File) {
        viewModelScope.launch {
            setTaskState(InstallState.Working(0, -1))
            try {
                val id = withContext(Dispatchers.IO) {
                    Installers.installFabric(
                        gameDir,
                        gameVersion,
                        onStep = { task(it) },
                        onProgress = { done, total -> setTaskState(InstallState.Working(done, total)) }
                    )
                }
                setTaskState(InstallState.Done(app.getString(R.string.vm_fabric_done, id)))
            } catch (t: Throwable) {
                setTaskState(
                    InstallState.Error(t.message ?: app.getString(R.string.vm_fabric_error))
                )
            }
        }
    }

    /** Установка Forge / NeoForge через официальный installer.jar. */
    fun installForgeFamily(family: String, version: String, gameDir: File) {
        viewModelScope.launch {
            setTaskState(InstallState.Working(0, -1))
            try {
                require(jreManager.isInstalled()) {
                    L10n.t(R.string.diag_no_java_for_installer)
                }
                val url = Installers.installerUrl(family, version)
                val jar = File(app.cacheDir, "installer-$family-$version.jar")
                task(L10n.t(R.string.diag_download_installer, url))
                withContext(Dispatchers.IO) {
                    Http.download(url, jar) { done, total ->
                        setTaskState(InstallState.Working(done, total))
                    }
                }
                task(L10n.t(R.string.diag_run_installer))
                val code = runInstallerJar(jar, gameDir)
                if (code == 0) {
                    setTaskState(
                        InstallState.Done(app.getString(R.string.vm_loader_done, family, version))
                    )
                } else {
                    setTaskState(
                        InstallState.Error(L10n.t(R.string.diag_installer_exit, code))
                    )
                }
            } catch (t: Throwable) {
                setTaskState(
                    InstallState.Error(t.message ?: app.getString(R.string.vm_loader_error))
                )
            }
        }
    }

    /** Установка модов-оптимизаций под конкретную версию и лоадер. */
    fun installOptimizations(gameVersion: String, loader: String, gameDir: File) {
        viewModelScope.launch {
            setTaskState(InstallState.Working(0, -1))
            try {
                val installed = withContext(Dispatchers.IO) {
                    ModrinthApi.installOptimizations(
                        gameDir,
                        gameVersion,
                        loader,
                        onStep = { task(it) },
                        onProgress = { done, total -> setTaskState(InstallState.Working(done, total)) }
                    )
                }
                setTaskState(
                    InstallState.Done(app.getString(R.string.vm_opt_done, installed.size))
                )
            } catch (t: Throwable) {
                setTaskState(
                    InstallState.Error(t.message ?: app.getString(R.string.vm_opt_error))
                )
            }
        }
    }

    /** Create + Create: Aeronautics + набор оптимизаций — всё в один клик. */
    fun installCreateAeronautics(gameVersion: String, loader: String, gameDir: File) {
        viewModelScope.launch {
            setTaskState(InstallState.Working(0, -1))
            try {
                val mods = withContext(Dispatchers.IO) {
                    ModrinthApi.installMods(
                        gameDir,
                        listOf("create", "flywheel", "create-aeronautics"),
                        gameVersion,
                        loader,
                        onStep = { task(it) },
                        onProgress = { d, t -> setTaskState(InstallState.Working(d, t)) }
                    )
                }
                val optimized = withContext(Dispatchers.IO) {
                    ModrinthApi.installOptimizations(
                        gameDir,
                        gameVersion,
                        loader,
                        onStep = { task(it) },
                        onProgress = { d, t -> setTaskState(InstallState.Working(d, t)) }
                    )
                }
                setTaskState(
                    InstallState.Done(
                        app.getString(R.string.vm_aero_done, mods.size + optimized.size)
                    )
                )
            } catch (t: Throwable) {
                setTaskState(
                    InstallState.Error(t.message ?: app.getString(R.string.vm_mods_error))
                )
            }
        }
    }

    /**
     * Быстрый старт «с нуля»: Minecraft + модлоадер + оптимизации + готовый профиль.
     * Версия Forge определяется автоматически (promotions_slim.json).
     */
    fun quickSetup(gameVersion: String, loader: String, gameDir: File) {
        viewModelScope.launch {
            setTaskState(InstallState.Working(0, -1))
            try {
                task(L10n.t(R.string.diag_install_minecraft, gameVersion))
                installMinecraftInternal(gameDir, gameVersion)

                when (loader) {
                    "fabric" -> {
                        task(L10n.t(R.string.diag_install_fabric))
                        withContext(Dispatchers.IO) {
                            Installers.installFabric(
                                gameDir,
                                gameVersion,
                                onStep = { task(it) },
                                onProgress = { d, t -> setTaskState(InstallState.Working(d, t)) }
                            )
                        }
                    }

                    "forge" -> {
                        val forge = withContext(Dispatchers.IO) {
                            Installers.latestForge(gameVersion)
                        } ?: throw IllegalStateException(
                            L10n.t(R.string.diag_forge_version_unknown, gameVersion)
                        )
                        task(L10n.t(R.string.diag_install_forge, forge))
                        val jar = downloadInstaller("forge", "$gameVersion-$forge")
                        val code = runInstallerJar(jar, gameDir)
                        if (code != 0) {
                            throw IllegalStateException(L10n.t(R.string.diag_installer_failed, code))
                        }
                    }
                }

                task(L10n.t(R.string.diag_install_optimizations))
                withContext(Dispatchers.IO) {
                    ModrinthApi.installOptimizations(
                        gameDir,
                        gameVersion,
                        loader,
                        onStep = { task(it) },
                        onProgress = { d, t -> setTaskState(InstallState.Working(d, t)) }
                    )
                }

                val versionJson = findVersionJson(gameDir, loader)
                val profile = Profile(
                    name = "Minecraft $gameVersion ($loader)",
                    kind = GameKind.MINECRAFT,
                    versionJson = versionJson ?: "",
                    gameDir = gameDir.absolutePath,
                    preset = Preset.AERONAUTICS,
                    renderer = settings.value.defaultRenderer,
                    accountId = activeAccountId.value ?: "",
                    maxRamMb = 4096
                )
                profiles.add(profile)
                save()
                setTaskState(
                    InstallState.Done(
                        app.getString(
                            if (versionJson == null) R.string.vm_profile_ready_manual
                            else R.string.vm_profile_ready,
                            profile.name
                        )
                    )
                )
            } catch (t: Throwable) {
                setTaskState(
                    InstallState.Error(t.message ?: app.getString(R.string.vm_quick_error))
                )
            }
        }
    }

    /**
     * Обновляет моды, поставленные лаунчером (индекс mods/.aerolaunch-managed.json),
     * до свежих версий. Версия игры и лоадер определяются по имени профиля версии.
     */
    fun updateManagedMods(profile: Profile) {
        viewModelScope.launch {
            setTaskState(InstallState.Working(0, -1))
            try {
                val gameDir = File(profile.gameDir)
                val slugs = withContext(Dispatchers.IO) {
                    val index = File(File(gameDir, "mods"), ".aerolaunch-managed.json")
                    if (!index.isFile) return@withContext emptyList<String>()
                    runCatching {
                        val json = JSONObject(index.readText())
                        json.keys().asSequence().toList()
                    }.getOrElse { emptyList() }
                }

                if (slugs.isEmpty()) {
                    setTaskState(
                        InstallState.Done(app.getString(R.string.vm_no_managed_mods))
                    )
                    return@launch
                }

                val (gameVersion, loader) = detectVersionAndLoader(profile)
                task(
                    L10n.t(
                        R.string.diag_update_mods,
                        gameVersion,
                        loader,
                        slugs.joinToString()
                    )
                )
                val updated = withContext(Dispatchers.IO) {
                    ModrinthApi.installMods(
                        gameDir,
                        slugs,
                        gameVersion,
                        loader,
                        onStep = { task(it) },
                        onProgress = { d, t -> setTaskState(InstallState.Working(d, t)) }
                    )
                }
                setTaskState(InstallState.Done(app.getString(R.string.vm_mods_updated, updated.size)))
            } catch (t: Throwable) {
                setTaskState(
                    InstallState.Error(t.message ?: app.getString(R.string.vm_mods_update_error))
                )
            }
        }
    }

    /** Определяет версию игры и модлоадер по имени профиля версии ("1.20.1-forge-47.2.0"). */
    private fun detectVersionAndLoader(profile: Profile): Pair<String, String> {
        val id = File(profile.versionJson).parentFile?.name ?: ""
        val loader = when {
            id.contains("neoforge") -> "neoforge"
            id.contains("forge") -> "forge"
            id.contains("fabric") -> "fabric"
            else -> "forge"
        }
        val version = Regex("\\d+\\.\\d+(\\.\\d+)?").find(id)?.value
            ?: settings.value.defaultGameVersion
        return version to loader
    }

    /** Установка сборки Modrinth «в один клик». */
    fun installModpack(hit: ModrinthApi.Hit) {
        viewModelScope.launch {
            setTaskState(InstallState.Working(0, -1))
            try {
                val packFile = File(app.cacheDir, "${hit.slug}.mrpack")
                task(L10n.t(R.string.diag_download_pack, hit.title))
                withContext(Dispatchers.IO) {
                    val version = ModrinthApi.versions(hit.projectId).firstOrNull()
                        ?: throw IllegalStateException(L10n.t(R.string.diag_no_pack_versions))
                    val file = version.optJSONArray("files")?.optJSONObject(0)
                        ?: throw IllegalStateException(L10n.t(R.string.diag_no_pack_files))
                    Http.download(file.getString("url"), packFile) { done, total ->
                        setTaskState(InstallState.Working(done, total))
                    }
                }
                installPack(packFile, hit.title, hit.slug)
            } catch (t: Throwable) {
                setTaskState(
                    InstallState.Error(t.message ?: app.getString(R.string.vm_pack_error))
                )
            }
        }
    }

    /**
     * Установка сборки по ссылке:
     * - modrinth.com/modpack/<slug> (или /mod/, /plugin/) — ставится через API Modrinth;
     * - прямая ссылка на .mrpack — как сборка Modrinth;
     * - прямая ссылка на .zip — как сборка CurseForge (manifest.json).
     */
    fun installPackFromUrl(url: String) {
        viewModelScope.launch {
            setTaskState(InstallState.Working(0, -1))
            try {
                val trimmed = url.trim()

                ModrinthApi.slugFromUrl(trimmed)?.let { slug ->
                    task(L10n.t(R.string.diag_modrinth_pack, slug))
                    val hit = withContext(Dispatchers.IO) {
                        ModrinthApi.hitFromProject(ModrinthApi.project(slug))
                    }
                    installModpack(hit)
                    return@launch
                }

                val fileName = trimmed.substringAfterLast('/').substringBefore('?')
                val file = File(app.cacheDir, fileName.ifEmpty { "pack-download.bin" })
                task(L10n.t(R.string.diag_download_link))
                withContext(Dispatchers.IO) {
                    Http.download(trimmed, file) { done, total ->
                        setTaskState(InstallState.Working(done, total))
                    }
                }

                val isMrpack = withContext(Dispatchers.IO) {
                    runCatching {
                        java.util.zip.ZipFile(file).use { it.getEntry("modrinth.index.json") != null }
                    }.getOrDefault(false)
                }
                if (isMrpack) {
                    val title = fileName.substringBeforeLast('.')
                    installPack(file, title, title.lowercase().replace(Regex("[^a-z0-9-]"), "-"))
                } else {
                    installCurseForgeZip(file)
                }
            } catch (t: Throwable) {
                setTaskState(
                    InstallState.Error(t.message ?: app.getString(R.string.vm_pack_link_error))
                )
            }
        }
    }
    fun installMrpackFile(uri: Uri) {
        viewModelScope.launch {
            setTaskState(InstallState.Working(0, -1))
            try {
                val path = withContext(Dispatchers.IO) { importUri(uri) }
                val file = File(path)
                val name = file.nameWithoutExtension
                installPack(file, name, name.lowercase().replace(Regex("[^a-z0-9-]"), "-"))
            } catch (t: Throwable) {
                setTaskState(
                    InstallState.Error(t.message ?: app.getString(R.string.vm_pack_error))
                )
            }
        }
    }

    /**
     * Полная цепочка: файлы сборки -> ванильная версия -> модлоадер ->
     * создание профиля, готового к запуску.
     */
    private suspend fun installPack(packFile: File, title: String, slug: String) {
        val gameDir = File(app.filesDir, "games/$slug").apply { mkdirs() }
        task(L10n.t(R.string.diag_game_dir, gameDir.absolutePath))

        val deps = withContext(Dispatchers.IO) {
            ModrinthApi.installMrpack(
                packFile,
                gameDir,
                onStep = { task(it) },
                onProgress = { done, total -> setTaskState(InstallState.Working(done, total)) }
            )
        }
        finishPack(deps, title, slug, gameDir)
    }

    /** Установка сборки CurseForge (.zip с manifest.json и overrides) из файла. */
    fun installCurseForgeFile(uri: Uri) {
        viewModelScope.launch {
            setTaskState(InstallState.Working(0, -1))
            try {
                val path = withContext(Dispatchers.IO) { importUri(uri) }
                installCurseForgeZip(File(path))
            } catch (t: Throwable) {
                setTaskState(
                    InstallState.Error(t.message ?: app.getString(R.string.vm_cf_error))
                )
            }
        }
    }

    /** Установка сборки CurseForge по прямой ссылке на .zip. */
    fun installCurseForgeUrl(url: String) {
        viewModelScope.launch {
            setTaskState(InstallState.Working(0, -1))
            try {
                val zip = File(app.cacheDir, "curseforge-pack.zip")
                task(L10n.t(R.string.diag_download_link))
                withContext(Dispatchers.IO) {
                    Http.download(url.trim(), zip) { done, total ->
                        setTaskState(InstallState.Working(done, total))
                    }
                }
                installCurseForgeZip(zip)
            } catch (t: Throwable) {
                setTaskState(
                    InstallState.Error(t.message ?: app.getString(R.string.vm_cf_link_error))
                )
            }
        }
    }

    /** Общий конвейер: манифест -> файлы -> overrides -> Minecraft/лоадер -> профиль. */
    private suspend fun installCurseForgeZip(zip: File) {
        setTaskState(InstallState.Working(0, -1))
        val manifest = withContext(Dispatchers.IO) { CurseForgeApi.parseManifest(zip) }

                val slug = "cf-" + manifest.name.lowercase()
                    .replace(Regex("[^a-z0-9]+"), "-").trim('-')
                val gameDir = File(app.filesDir, "games/$slug").apply { mkdirs() }
                task(L10n.t(R.string.diag_cf_pack, manifest.name))
                task(
                    L10n.t(
                        R.string.diag_cf_info,
                        manifest.minecraftVersion,
                        manifest.loader ?: L10n.t(R.string.settings_runtime_absent)
                    )
                )

                val apiKey = settings.value.curseforgeKey.trim()
                require(apiKey.isNotEmpty()) {
                    L10n.t(R.string.diag_cf_key_needed)
                }

                withContext(Dispatchers.IO) {
                    manifest.files.forEachIndexed { index, (projectId, fileId) ->
                        task(L10n.t(R.string.diag_cf_file, projectId, fileId))
                        val url = CurseForgeApi.downloadUrl(apiKey, projectId, fileId)
                        val dest = File(File(gameDir, "mods"), url.substringAfterLast('/'))
                        if (!dest.isFile) {
                            Http.download(url, dest) { done, total ->
                                setTaskState(InstallState.Working(done, total))
                            }
                        }
                        setTaskState(
                            InstallState.Working((index + 1).toLong(), manifest.files.size.toLong())
                        )
                    }
                    CurseForgeApi.applyOverrides(zip, gameDir)
                }

                val deps = JSONObject().apply {
                    put("minecraft", manifest.minecraftVersion)
                    when (manifest.loader) {
                        "forge" -> put("forge", manifest.loaderVersion ?: "")
                        "neoforge" -> put("neoforge", manifest.loaderVersion ?: "")
                        "fabric" -> put("fabric-loader", manifest.loaderVersion ?: "")
                    }
                }
        finishPack(deps, manifest.name, slug, gameDir)
    }

    /** Докачка Minecraft + модлоадера + создание профиля для раскладенной сборки. */
    private suspend fun finishPack(
        deps: JSONObject,
        title: String,
        slug: String,
        gameDir: File
    ) {
        val minecraft = deps.optString("minecraft")
        val loader = when {
            deps.has("fabric-loader") -> "fabric" to deps.optString("fabric-loader")
            deps.has("forge") -> "forge" to deps.optString("forge")
            deps.has("neoforge") -> "neoforge" to deps.optString("neoforge")
            else -> null
        }

        if (minecraft.isNotEmpty()) {
            task(L10n.t(R.string.diag_install_minecraft, minecraft))
            installMinecraftInternal(gameDir, minecraft)
        }

        if (loader != null) {
            when (loader.first) {
                "fabric" -> {
                    task(L10n.t(R.string.diag_install_fabric))
                    withContext(Dispatchers.IO) {
                        Installers.installFabric(
                            gameDir,
                            minecraft,
                            onStep = { task(it) },
                            onProgress = { d, t -> setTaskState(InstallState.Working(d, t)) }
                        )
                    }
                }

                "forge" -> {
                    task(L10n.t(R.string.diag_install_forge, loader.second))
                    val jar = downloadInstaller("forge", "$minecraft-${loader.second}")
                    val code = runInstallerJar(jar, gameDir)
                    if (code != 0) throw IllegalStateException(L10n.t(R.string.diag_installer_failed, code))
                }

                "neoforge" -> {
                    task(L10n.t(R.string.diag_install_neoforge, loader.second))
                    val jar = downloadInstaller("neoforge", loader.second)
                    val code = runInstallerJar(jar, gameDir)
                    if (code != 0) throw IllegalStateException(L10n.t(R.string.diag_installer_failed, code))
                }
            }
        }

        val versionJson = findVersionJson(gameDir, loader?.first)
        val profile = Profile(
            name = title,
            kind = GameKind.MINECRAFT,
            versionJson = versionJson ?: "",
            gameDir = gameDir.absolutePath,
            preset = Preset.AERONAUTICS,
            renderer = settings.value.defaultRenderer,
            accountId = activeAccountId.value ?: "",
            maxRamMb = 4096
        )
        profiles.add(profile)
        save()
        setTaskState(
            InstallState.Done(
                app.getString(
                    if (versionJson == null) R.string.vm_pack_ready_manual
                    else R.string.vm_pack_ready,
                    title
                )
            )
        )
    }

    private suspend fun installMinecraftInternal(gameDir: File, versionId: String) {
        // мягкая проверка свободного места: сборке нужно ~2 ГБ
        val freeGb = withContext(Dispatchers.IO) {
            runCatching {
                android.os.StatFs(gameDir.absolutePath).availableBytes / (1024L * 1024 * 1024)
            }.getOrDefault(Long.MAX_VALUE)
        }
        if (freeGb < 2) {
            task(L10n.t(R.string.diag_low_space, freeGb))
        }

        val entry = withContext(Dispatchers.IO) {
            MojangApi.manifestCached(app.cacheDir).firstOrNull { it.id == versionId }
        } ?: throw IllegalStateException(L10n.t(R.string.diag_version_not_found, versionId))
        MojangApi.installVersion(
            gameDir,
            entry,
            onStep = { task(it) },
            onProgress = { done, total -> setTaskState(InstallState.Working(done, total)) }
        )
    }

    private suspend fun downloadInstaller(family: String, version: String): File {
        require(jreManager.isInstalled()) {
            L10n.t(R.string.diag_no_java_for_installer)
        }
        val url = Installers.installerUrl(family, version)
        val jar = File(app.cacheDir, "installer-$family-$version.jar")
        task(L10n.t(R.string.diag_download_installer, url))
        withContext(Dispatchers.IO) {
            Http.download(url, jar) { done, total -> setTaskState(InstallState.Working(done, total)) }
        }
        return jar
    }

    /** Запуск installer.jar и ожидание его завершения. */
    private suspend fun runInstallerJar(jar: File, gameDir: File): Int =
        suspendCancellableCoroutine { continuation ->
            jreManager.lockPermissions()
            installRunner.start(
                command = listOf(
                    jreManager.javaBin.absolutePath,
                    "-jar",
                    jar.absolutePath,
                    "--installClient"
                ),
                workDir = gameDir,
                env = mapOf(
                    "HOME" to gameDir.absolutePath,
                    "TMPDIR" to app.cacheDir.absolutePath
                ),
                logFile = File(File(app.filesDir, "logs").also { it.mkdirs() }, "installer.log"),
                onLine = { line -> task(line) },
                onExit = { code -> continuation.resume(code) }
            )
        }

    /** Ищет свежесозданный профиль версии в gameDir/versions. */
    private fun findVersionJson(gameDir: File, loader: String?): String? {
        val versionsDir = File(gameDir, "versions")
        val dirs = versionsDir.listFiles()?.filter { it.isDirectory } ?: return null
        val preferred = dirs
            .sortedByDescending { it.lastModified() }
            .firstOrNull { dir ->
                when (loader) {
                    "fabric" -> dir.name.contains("fabric")
                    "forge" -> dir.name.contains("forge") && !dir.name.contains("neoforge")
                    "neoforge" -> dir.name.contains("neoforge")
                    else -> true
                }
            } ?: dirs.maxByOrNull { it.lastModified() }
        val id = preferred?.name ?: return null
        val json = File(versionsDir, "$id/$id.json")
        return if (json.isFile) json.absolutePath else null
    }

    // ============================================================ импорт файлов

    /** Копирует выбранный файл (JAR, version.json, .mrpack) во внутреннее хранилище. */
    fun importUri(uri: Uri): String {
        val name = queryDisplayName(uri) ?: "file_${System.currentTimeMillis()}"
        val inbox = File(app.filesDir, "inbox").also { it.mkdirs() }
        val dest = File(inbox, name)
        val input = app.contentResolver.openInputStream(uri)
            ?: throw IllegalStateException(app.getString(R.string.vm_read_file_error))
        input.use { source ->
            dest.outputStream().use { output -> source.copyTo(output) }
        }
        return dest.absolutePath
    }

    private fun queryDisplayName(uri: Uri): String? = runCatching {
        app.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
            val index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (index >= 0 && cursor.moveToFirst()) cursor.getString(index) else null
        }
    }.getOrNull()
}
