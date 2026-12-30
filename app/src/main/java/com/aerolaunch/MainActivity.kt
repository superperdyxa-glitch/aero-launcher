package com.aerolaunch

import android.content.Intent
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.viewmodel.compose.viewModel
import com.aerolaunch.ui.AccountsScreen
import com.aerolaunch.ui.AeroTheme
import com.aerolaunch.ui.ConsoleScreen
import com.aerolaunch.ui.ControlEditorScreen
import com.aerolaunch.ui.GameActivity
import com.aerolaunch.ui.HomeScreen
import com.aerolaunch.ui.ModpacksScreen
import com.aerolaunch.ui.OptionsEditorScreen
import com.aerolaunch.ui.ProfileEditScreen
import com.aerolaunch.ui.SettingsScreen
import com.aerolaunch.ui.SetupWizardScreen
import com.aerolaunch.ui.VersionsScreen

sealed interface Screen {
    object Home : Screen
    object Accounts : Screen
    object Versions : Screen
    object Modpacks : Screen
    object Settings : Screen
    object Wizard : Screen
    object Controls : Screen
    data class Edit(val profileId: String?) : Screen
    data class Console(val profileId: String) : Screen
    data class Options(val gameDir: String) : Screen
}

class MainActivity : ComponentActivity() {

    companion object {
        const val ACTION_QUICK_LAUNCH = "com.aerolaunch.action.QUICK_LAUNCH"
        const val EXTRA_PROFILE_ID = "profileId"
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        L10n.init(this)
        // Игры и установки могут идти долго — не даём экрану гаснуть.
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        val quickProfileId = if (intent?.action == ACTION_QUICK_LAUNCH) {
            intent.getStringExtra(EXTRA_PROFILE_ID)?.takeIf { it.isNotEmpty() }
        } else {
            null
        }

        setContent {
            val viewModel: LauncherViewModel = viewModel()
            AeroTheme(dark = viewModel.settings.value.darkTheme) {
                AppRoot(viewModel, quickProfileId)
            }
        }
    }
}

@Composable
fun AppRoot(viewModel: LauncherViewModel, quickProfileId: String? = null) {
    var screen by remember { mutableStateOf<Screen>(Screen.Home) }
    val context = LocalContext.current

    // Быстрый запуск из виджета: сразу стартуем выбранный профиль.
    LaunchedEffect(quickProfileId) {
        val id = quickProfileId ?: return@LaunchedEffect
        val profile = viewModel.profile(id) ?: return@LaunchedEffect
        if (profile.gameMode) {
            context.startActivity(
                Intent(context, GameActivity::class.java).putExtra("profileId", profile.id)
            )
        } else {
            viewModel.start(profile)
            screen = Screen.Console(profile.id)
        }
    }

    // Мастер первого запуска — пока не отмечен флагом wizardDone.
    if ((!viewModel.settings.value.wizardDone && quickProfileId == null) || screen == Screen.Wizard) {
        SetupWizardScreen(
            viewModel = viewModel,
            onDone = {
                viewModel.updateSettings(viewModel.settings.value.copy(wizardDone = true))
                screen = Screen.Home
            }
        )
        return
    }

    BackHandler(enabled = screen != Screen.Home) {
        screen = Screen.Home
    }

    when (val current = screen) {
        Screen.Home -> HomeScreen(
            viewModel = viewModel,
            onEdit = { id -> screen = Screen.Edit(id) },
            onConsole = { id -> screen = Screen.Console(id) },
            onSettings = { screen = Screen.Settings },
            onAccounts = { screen = Screen.Accounts },
            onVersions = { screen = Screen.Versions },
            onModpacks = { screen = Screen.Modpacks },
            onRun = { profile ->
                if (profile.gameMode) {
                    context.startActivity(
                        Intent(context, GameActivity::class.java)
                            .putExtra("profileId", profile.id)
                    )
                } else {
                    viewModel.start(profile)
                    screen = Screen.Console(profile.id)
                }
            }
        )

        Screen.Accounts -> AccountsScreen(
            viewModel = viewModel,
            onBack = { screen = Screen.Home }
        )

        Screen.Versions -> VersionsScreen(
            viewModel = viewModel,
            onBack = { screen = Screen.Home }
        )

        Screen.Modpacks -> ModpacksScreen(
            viewModel = viewModel,
            onBack = { screen = Screen.Home }
        )

        Screen.Settings -> SettingsScreen(
            viewModel = viewModel,
            onBack = { screen = Screen.Home },
            onWizard = { screen = Screen.Wizard },
            onControls = { screen = Screen.Controls }
        )

        Screen.Controls -> ControlEditorScreen(
            viewModel = viewModel,
            onBack = { screen = Screen.Home }
        )

        Screen.Wizard -> SetupWizardScreen(
            viewModel = viewModel,
            onDone = {
                viewModel.updateSettings(viewModel.settings.value.copy(wizardDone = true))
                screen = Screen.Home
            }
        )

        is Screen.Edit -> ProfileEditScreen(
            viewModel = viewModel,
            profileId = current.profileId,
            onBack = { screen = Screen.Home },
            onOptions = { gameDir -> screen = Screen.Options(gameDir) }
        )

        is Screen.Options -> OptionsEditorScreen(
            viewModel = viewModel,
            gameDir = current.gameDir,
            onBack = { screen = Screen.Home }
        )

        is Screen.Console -> ConsoleScreen(
            viewModel = viewModel,
            profileId = current.profileId,
            onBack = { screen = Screen.Home }
        )
    }
}
