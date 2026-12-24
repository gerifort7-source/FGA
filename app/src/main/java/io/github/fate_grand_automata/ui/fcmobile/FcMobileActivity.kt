package io.github.fate_grand_automata.ui.fcmobile

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.media.projection.MediaProjectionManager
import android.os.Bundle
import android.provider.Settings
import android.text.TextUtils
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.fate_grand_automata.accessibility.TapperService
import io.github.fate_grand_automata.runner.ScriptRunnerService

/**
 * Standalone FC Mobile setup and diagnostics screen.
 *
 * It requests Android's explicit screen-capture consent and reuses FGA's existing
 * foreground capture service. It deliberately does not enable automatic gestures:
 * visual templates and on-device calibration are required before dispatch is safe.
 */
class FcMobileActivity : ComponentActivity() {
    private var captureReady by mutableStateOf(false)
    private var accessibilityReady by mutableStateOf(false)
    private var gameInstalled by mutableStateOf(false)
    private var statusMessage by mutableStateOf("Проверьте разрешения перед запуском автопилота.")

    private val projectionConsent = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val data = result.data
        if (result.resultCode == RESULT_OK && data != null) {
            ScriptRunnerService.mediaProjectionToken = data
            ScriptRunnerService.startService(this)
            captureReady = true
            statusMessage = "Разрешение на захват экрана получено. Служба захвата запущена."
        } else {
            captureReady = false
            statusMessage = "Разрешение на захват экрана не предоставлено."
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        refreshStatus()
        setContent {
            MaterialTheme {
                Surface(modifier = Modifier.fillMaxSize()) {
                    FcMobileHome(
                        gameInstalled = gameInstalled,
                        accessibilityReady = accessibilityReady,
                        captureReady = captureReady,
                        statusMessage = statusMessage,
                        onOpenAccessibilitySettings = {
                            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                        },
                        onConnectCapture = ::requestScreenCapture,
                        onLaunchGame = ::launchGame,
                        onRefresh = ::refreshStatus,
                    )
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        refreshStatus()
    }

    private fun refreshStatus() {
        gameInstalled = packageManager.getLaunchIntentForPackage(FC_MOBILE_PACKAGE) != null
        accessibilityReady = isAccessibilityServiceEnabled(this, TapperService::class.java)
    }

    private fun requestScreenCapture() {
        val manager = getSystemService(MediaProjectionManager::class.java)
        projectionConsent.launch(manager.createScreenCaptureIntent())
    }

    private fun launchGame() {
        val intent = packageManager.getLaunchIntentForPackage(FC_MOBILE_PACKAGE) ?: return
        startActivity(intent)
    }

    companion object {
        private const val FC_MOBILE_PACKAGE = "com.ea.gp.fifamobile"

        private fun isAccessibilityServiceEnabled(context: Context, service: Class<*>): Boolean {
            val expected = ComponentName(context, service).flattenToString()
            val enabled = Settings.Secure.getString(
                context.contentResolver,
                Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
            ) ?: return false
            val splitter = TextUtils.SimpleStringSplitter(':')
            splitter.setString(enabled)
            return splitter.any { it.equals(expected, ignoreCase = true) }
        }
    }
}

@androidx.compose.runtime.Composable
private fun FcMobileHome(
    gameInstalled: Boolean,
    accessibilityReady: Boolean,
    captureReady: Boolean,
    statusMessage: String,
    onOpenAccessibilitySettings: () -> Unit,
    onConnectCapture: () -> Unit,
    onLaunchGame: () -> Unit,
    onRefresh: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 28.dp, vertical = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text("FC MOBILE AUTOPILOT", style = MaterialTheme.typography.headlineMedium)
        Spacer(modifier = Modifier.height(12.dp))
        Text(
            "Подготовка подключения",
            style = MaterialTheme.typography.titleMedium,
        )
        Spacer(modifier = Modifier.height(20.dp))
        Text(if (gameInstalled) "✓ FC Mobile установлена" else "✕ FC Mobile не найдена")
        Spacer(modifier = Modifier.height(8.dp))
        Text(if (accessibilityReady) "✓ Служба специальных возможностей включена" else "○ Требуется служба специальных возможностей")
        Spacer(modifier = Modifier.height(8.dp))
        Text(if (captureReady) "✓ Разрешение захвата экрана получено" else "○ Требуется разрешение захвата экрана")
        Spacer(modifier = Modifier.height(20.dp))
        Button(
            onClick = onOpenAccessibilitySettings,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text("Настроить управление Android")
        }
        Spacer(modifier = Modifier.height(10.dp))
        Button(
            onClick = onConnectCapture,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text("Подключить захват экрана")
        }
        Spacer(modifier = Modifier.height(10.dp))
        Button(
            onClick = onLaunchGame,
            enabled = gameInstalled,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text("Открыть FC Mobile")
        }
        Spacer(modifier = Modifier.height(10.dp))
        Button(onClick = onRefresh, modifier = Modifier.fillMaxWidth()) {
            Text("Обновить статус")
        }
        Spacer(modifier = Modifier.height(18.dp))
        Text(statusMessage, style = MaterialTheme.typography.bodyMedium)
        Spacer(modifier = Modifier.height(12.dp))
        Text(
            "Автоматические действия пока заблокированы до калибровки HUD и проверки распознавания на реальном экране. Это защищает от случайных нажатий.",
            style = MaterialTheme.typography.bodySmall,
        )
    }
}
