package com.aerolaunch.ui

import android.os.Bundle
import android.view.SurfaceHolder
import android.view.SurfaceView
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.ViewModelProvider
import com.aerolaunch.LauncherViewModel
import com.aerolaunch.R
import com.aerolaunch.bridge.GameBridge
import com.aerolaunch.bridge.GameBridgeHolder
import com.aerolaunch.bridge.NativeBridge
import com.aerolaunch.data.GameKind
import com.aerolaunch.launch.LaunchPlanner
import java.io.File

/**
 * Игровое окно: SurfaceView под рендер игры + сенсорное управление поверх.
 *
 * Запуск идёт «внутри» процесса через нативный мост (libaerobridge.so):
 * libjvm.so рантайма -> JNI_CreateJavaVM -> main(). Чтобы появилась картинка,
 * рантайм должен уметь рисовать в ANativeWindow из aero_bridge_window()
 * (см. docs/BRIDGE.md).
 */
class GameActivity : ComponentActivity(), SurfaceHolder.Callback, GameBridge {

    private val logLines = mutableStateListOf<String>()
    lateinit var viewModel: LauncherViewModel
    private var profileId: String = ""
    private var gameStarted = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        profileId = intent.getStringExtra("profileId") ?: ""
        viewModel = ViewModelProvider(this)[LauncherViewModel::class.java]

        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        WindowInsetsControllerCompat(window, window.decorView).apply {
            hide(WindowInsetsCompat.Type.systemBars())
            systemBarsBehavior =
                WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }

        GameBridgeHolder.bridge = this

        setContent {
            AeroTheme(dark = viewModel.settings.value.darkTheme) {
                GameScreen(
                    activity = this,
                    logLines = logLines,
                    onExit = { finish() }
                )
            }
        }
    }

    // ------------------------------------------------------- SurfaceHolder

    override fun surfaceCreated(holder: SurfaceHolder) {
        NativeBridge.setSurface(holder.surface)
        maybeStartGame()
    }

    override fun surfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) {
        NativeBridge.setSurface(holder.surface)
    }

    override fun surfaceDestroyed(holder: SurfaceHolder) {
        NativeBridge.setSurface(null)
    }

    // ------------------------------------------------------- GameBridge

    override fun onSurfaceCreated(surface: android.view.Surface) {
        NativeBridge.setSurface(surface)
    }

    override fun onSurfaceChanged(width: Int, height: Int) {
        // размеры рантайм читает сам через aero_bridge_window_size()
    }

    override fun onSurfaceDestroyed() {
        NativeBridge.setSurface(null)
    }

    override fun sendKey(keyCode: Int, down: Boolean): Boolean {
        NativeBridge.sendKey(keyCode, down)
        return true
    }

    override fun sendTouch(pointerId: Int, x: Float, y: Float, down: Boolean): Boolean {
        NativeBridge.sendTouch(pointerId, x, y, down)
        return true
    }

    override fun sendMouseMove(dx: Float, dy: Float): Boolean {
        NativeBridge.sendMouseDelta(dx, dy)
        return true
    }

    override fun stop() {
        runOnUiThread { finish() }
    }

    // ------------------------------------------------------- запуск

    private fun maybeStartGame() {
        if (gameStarted) return
        gameStarted = true

        val profile = viewModel.profile(profileId)
        if (profile == null) {
            log(getString(R.string.game_log_profile_missing))
            return
        }
        if (profile.kind != GameKind.MINECRAFT) {
            log(getString(R.string.game_log_java_only))
            return
        }

        Thread {
            log(getString(R.string.game_log_preparing, profile.name))
            val prepared = try {
                LaunchPlanner.prepare(this, profile, viewModel.accountForLaunch(profile))
            } catch (t: Throwable) {
                log(getString(R.string.game_log_error, t.message ?: ""))
                return@Thread
            }

            prepared.env.forEach { (key, value) -> NativeBridge.setEnv(key, value) }

            val jreRoot = viewModel.jreManager.jreRoot
            val jvmLib = listOf(
                File(jreRoot, "lib/server/libjvm.so"),
                File(jreRoot, "lib/libjvm.so")
            ).firstOrNull { it.isFile }
            if (jvmLib == null) {
                log(getString(R.string.game_log_no_jvm, jreRoot.absolutePath))
                return@Thread
            }
            if (!NativeBridge.loadJvm(jvmLib.absolutePath)) {
                log(getString(R.string.game_log_load_fail, jvmLib.absolutePath))
                return@Thread
            }

            // для JVM внутри процесса classpath подаётся как свойство
            val javaArgs = prepared.args.jvmArgs +
                "-Djava.class.path=${prepared.args.classpath}"

            log(getString(R.string.game_log_starting, prepared.args.mainClass))
            val code = NativeBridge.startVm(
                javaArgs,
                prepared.args.mainClass,
                prepared.args.mainArgs
            )
            log(getString(R.string.game_log_finished, code))
        }.apply {
            isDaemon = true
            name = "aerolaunch-vm"
            start()
        }
    }

    private fun log(line: String) {
        runOnUiThread {
            logLines.add(line)
            if (logLines.size > 400) logLines.removeAt(0)
        }
    }

    override fun onDestroy() {
        GameBridgeHolder.bridge = null
        NativeBridge.setSurface(null)
        NativeBridge.stop()
        super.onDestroy()
    }
}

// ================================================================ UI

@Composable
private fun GameScreen(
    activity: GameActivity,
    logLines: List<String>,
    onExit: () -> Unit
) {
    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black)
    ) {
        AndroidView(
            factory = { context ->
                SurfaceView(context).apply {
                    holder.addCallback(activity)
                }
            },
            modifier = Modifier.fillMaxSize()
        )

        ControlOverlay(
            opacity = activity.viewModel.settings.value.overlayOpacity,
            scale = activity.viewModel.settings.value.overlayScale,
            preset = activity.viewModel.settings.value.overlayPreset,
            lookSensitivity = activity.viewModel.settings.value.lookSensitivity,
            layout = ControlLayout.fromJson(activity.viewModel.settings.value.controlLayout),
            onKey = { code, down -> activity.sendKey(code, down) },
            onLook = { dx, dy -> activity.sendMouseMove(dx, dy) },
            modifier = Modifier.fillMaxSize()
        )

        Row(
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Button(onClick = {
                activity.sendKey(GameBridgeHolder.Keys.ESCAPE, true)
                activity.sendKey(GameBridgeHolder.Keys.ESCAPE, false)
            }) { Text(stringResource(R.string.game_menu)) }
            Button(onClick = onExit) { Text(stringResource(R.string.game_exit)) }
        }

        if (logLines.isNotEmpty()) {
            Column(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .padding(8.dp)
            ) {
                logLines.takeLast(3).forEach { line ->
                    Text(
                        line,
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White.copy(alpha = 0.75f)
                    )
                }
            }
        }
    }
}
