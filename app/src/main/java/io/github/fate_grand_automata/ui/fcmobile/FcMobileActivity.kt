package io.github.fate_grand_automata.ui.fcmobile

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.media.projection.MediaProjectionManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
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
import io.github.fate_grand_automata.football.FcMobileAutopilotService
import io.github.fate_grand_automata.football.FootballAutopilotProfileRepository
import io.github.fate_grand_automata.football.FootballMode
import java.io.IOException

/** Standalone FC Mobile setup, profile import and autopilot controls. */
class FcMobileActivity : ComponentActivity() {
    private var captureReady by mutableStateOf(false)
    private var runtimeReady by mutableStateOf(false)
    private var accessibilityReady by mutableStateOf(false)
    private var gameInstalled by mutableStateOf(false)
    private var profileReady by mutableStateOf(false)
    private var selectedMode by mutableStateOf(FootballMode.HEAD_TO_HEAD)
    private var statusMessage by mutableStateOf(
        "Сначала подготовьте управление и профиль калибровки."
    )
    private var foregroundDiagnostic by mutableStateOf(
        "Ожидается подтверждение, что FC Mobile вышла на передний план."
    )
    private val captureStatusHandler = Handler(Looper.getMainLooper())
    private var captureWaitStartedAt = 0L
    private val captureStatusPoll = object : Runnable {
        override fun run() {
            val prefs = getSharedPreferences(FcMobileAutopilotService.PREFERENCES, MODE_PRIVATE)
            val ready = prefs.getBoolean(FcMobileAutopilotService.KEY_CAPTURE_READY, false)
            val autopilotReady = prefs.getBoolean(FcMobileAutopilotService.KEY_RUNTIME_READY, false)
            val serviceStatus = prefs.getString(FcMobileAutopilotService.KEY_STATUS, null)
            if (ready && autopilotReady) {
                captureReady = true
                runtimeReady = true
                statusMessage = "Захват и автопилот готовы. Теперь запустите FC Mobile."
                return
            }
            if (ready) {
                captureReady = true
                runtimeReady = false
                statusMessage = serviceStatus ?: "Захват работает. Загружается модель и управление…"
                if (System.currentTimeMillis() - captureWaitStartedAt >= RUNTIME_READY_TIMEOUT_MS) {
                    statusMessage = "Автопилот не завершил подготовку. Проверьте ошибку в статусе службы."
                    captureStatusHandler.removeCallbacks(this)
                    return
                }
                captureStatusHandler.postDelayed(this, CAPTURE_STATUS_POLL_MS)
                return
            }
            if (!serviceStatus.isNullOrBlank() &&
                (serviceStatus.startsWith("Не удалось") || serviceStatus.startsWith("Ошибка"))) {
                captureReady = false
                runtimeReady = false
                statusMessage = serviceStatus
                return
            }
            if (System.currentTimeMillis() - captureWaitStartedAt >= RUNTIME_READY_TIMEOUT_MS) {
                captureReady = false
                runtimeReady = false
                statusMessage = "Не удалось подтвердить подключение экрана. Нажмите «Обновить статус»."
                return
            }
            statusMessage = serviceStatus ?: "Подключаем захват экрана Android…"
            captureStatusHandler.postDelayed(this, CAPTURE_STATUS_POLL_MS)
        }
    }

    private val projectionConsent = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val data = result.data
        if (result.resultCode == RESULT_OK && data != null) {
            try {
                captureStatusHandler.removeCallbacks(captureStatusPoll)
                captureReady = false
                runtimeReady = false
                captureWaitStartedAt = System.currentTimeMillis()
                statusMessage = "Подключаем захват экрана Android…"
                FcMobileAutopilotService.start(this, data, selectedMode)
                captureStatusHandler.post(captureStatusPoll)
            } catch (error: RuntimeException) {
                captureReady = false
                runtimeReady = false
                statusMessage = "Не удалось запустить службу: ${error.message}"
            }
        } else {
            captureReady = false
            runtimeReady = false
            statusMessage = "Разрешение на захват экрана не предоставлено."
        }
    }

    private val profilePicker = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            statusMessage = "Проверка и установка профиля..."
            Thread {
                try {
                    contentResolver.openInputStream(uri)?.use { input ->
                        FootballAutopilotProfileRepository.install(this, input)
                    } ?: throw IOException("Не удалось открыть ZIP-файл")
                    runOnUiThread {
                        profileReady = FootballAutopilotProfileRepository.isInstalled(this)
                        statusMessage = "Профиль калибровки установлен."
                    }
                } catch (error: Exception) {
                    runOnUiThread {
                        profileReady = FootballAutopilotProfileRepository.isInstalled(this)
                        statusMessage = "Ошибка профиля: ${error.message}"
                    }
                }
            }.start()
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
                        runtimeReady = runtimeReady,
                        profileReady = profileReady,
                        selectedMode = selectedMode,
                        statusMessage = statusMessage,
                        foregroundDiagnostic = foregroundDiagnostic,
                        onSelectMode = ::selectMode,
                        onOpenAccessibilitySettings = {
                            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                        },
                        onImportProfile = {
                            profilePicker.launch(
                                arrayOf("application/zip", "application/x-zip-compressed")
                            )
                        },
                        onConnectCapture = ::requestScreenCapture,
                        onLaunchGame = ::launchGame,
                        onStopAutopilot = {
                            FcMobileAutopilotService.stop(this)
                            captureStatusHandler.removeCallbacks(captureStatusPoll)
                            captureReady = false
                            runtimeReady = false
                            statusMessage = "Автопилот остановлен."
                        },
                        onRefresh = ::refreshStatus
                    )
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        refreshStatus()
    }

    private fun selectMode(mode: FootballMode) {
        if (captureReady) return
        selectedMode = mode
        getSharedPreferences(MODE_PREFERENCES, MODE_PRIVATE)
            .edit()
            .putString(KEY_SELECTED_MODE, mode.name)
            .apply()
        statusMessage = if (mode == FootballMode.HEAD_TO_HEAD) {
            "Выбран Head to Head: ручное управление левым стиком."
        } else {
            "Выбран VS Attack: ручное управление во время собственной атаки."
        }
    }

    private fun refreshStatus() {
        selectedMode = getSharedPreferences(MODE_PREFERENCES, MODE_PRIVATE)
            .getString(KEY_SELECTED_MODE, FootballMode.HEAD_TO_HEAD.name)
            ?.let { runCatching { enumValueOf<FootballMode>(it) }.getOrNull() }
            ?.takeIf { it == FootballMode.HEAD_TO_HEAD || it == FootballMode.VS_ATTACK }
            ?: FootballMode.HEAD_TO_HEAD
        gameInstalled = packageManager.getLaunchIntentForPackage(FC_MOBILE_PACKAGE) != null
        accessibilityReady = isAccessibilityServiceEnabled(this, TapperService::class.java)
        profileReady = FootballAutopilotProfileRepository.isInstalled(this)
        val servicePrefs = getSharedPreferences(
            FcMobileAutopilotService.PREFERENCES,
            MODE_PRIVATE
        )
        captureReady = servicePrefs.getBoolean(FcMobileAutopilotService.KEY_CAPTURE_READY, false)
        runtimeReady = servicePrefs.getBoolean(FcMobileAutopilotService.KEY_RUNTIME_READY, false)
        val serviceStatus = servicePrefs.getString(FcMobileAutopilotService.KEY_STATUS, null)
        val lastGameForegroundAt = servicePrefs.getLong(
            TapperService.KEY_LAST_GAME_FOREGROUND_AT,
            0L
        )
        foregroundDiagnostic = if (lastGameForegroundAt > 0L) {
            val lastSeen = java.text.DateFormat.getDateTimeInstance(
                java.text.DateFormat.SHORT,
                java.text.DateFormat.MEDIUM
            ).format(java.util.Date(lastGameForegroundAt))
            "FC Mobile подтверждена Accessibility-службой: $lastSeen"
        } else {
            "Accessibility-служба ещё не зафиксировала FC Mobile на переднем плане."
        }
        if (!serviceStatus.isNullOrBlank()) {
            statusMessage = serviceStatus
            if (serviceStatus.startsWith("Не удалось") ||
                serviceStatus.startsWith("Ошибка") ||
                serviceStatus.startsWith("Автопилот остановлен") ||
                serviceStatus.startsWith("FC Mobile закрыта")
            ) {
                captureReady = false
                runtimeReady = false
            }
        }
    }

    private fun requestScreenCapture() {
        captureStatusHandler.removeCallbacks(captureStatusPoll)
        runtimeReady = false
        val manager = getSystemService(MediaProjectionManager::class.java)
        projectionConsent.launch(manager.createScreenCaptureIntent())
    }

    private fun launchGame() {
        val intent = packageManager.getLaunchIntentForPackage(FC_MOBILE_PACKAGE)
        if (intent == null) {
            statusMessage = "Не удалось найти установленную FC Mobile."
            return
        }
        runCatching { startActivity(intent) }
            .onSuccess { statusMessage = "FC Mobile запускается. Захват экрана остаётся активным." }
            .onFailure { statusMessage = "Не удалось открыть FC Mobile: ${it.message}" }
    }

    override fun onDestroy() {
        captureStatusHandler.removeCallbacks(captureStatusPoll)
        super.onDestroy()
    }

    companion object {
        private const val FC_MOBILE_PACKAGE = "com.ea.gp.fifamobile"
        private const val MODE_PREFERENCES = "fc_mobile_setup"
        private const val KEY_SELECTED_MODE = "selected_mode"
        private const val CAPTURE_STATUS_POLL_MS = 400L
        private const val RUNTIME_READY_TIMEOUT_MS = 120_000L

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
    runtimeReady: Boolean,
    profileReady: Boolean,
    selectedMode: FootballMode,
    statusMessage: String,
    foregroundDiagnostic: String,
    onSelectMode: (FootballMode) -> Unit,
    onOpenAccessibilitySettings: () -> Unit,
    onImportProfile: () -> Unit,
    onConnectCapture: () -> Unit,
    onLaunchGame: () -> Unit,
    onStopAutopilot: () -> Unit,
    onRefresh: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 28.dp, vertical = 24.dp)
            .verticalScroll(rememberScrollState()),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text("FC MOBILE AUTOPILOT", style = MaterialTheme.typography.headlineMedium)
        Spacer(modifier = Modifier.height(12.dp))
        Text("Подготовка подключения", style = MaterialTheme.typography.titleMedium)
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            "Нейросеть: RF-DETR Nano · LiteRT GPU/CPU · полностью локально, без платного API",
            style = MaterialTheme.typography.bodySmall
        )
        Spacer(modifier = Modifier.height(20.dp))
        Text(if (gameInstalled) "✓ FC Mobile установлена" else "✕ FC Mobile не найдена")
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            if (accessibilityReady) {
                "✓ Служба управления Android включена"
            } else {
                "○ Требуется служба управления Android"
            }
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            if (profileReady) {
                "✓ Профиль распознавания установлен"
            } else {
                "○ Требуется профиль калибровки ZIP"
            }
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(if (captureReady) "✓ Захват экрана подтверждён" else "○ Захват экрана не подключён")
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            if (runtimeReady) {
                "✓ Автопилот, нейросеть и управление готовы"
            } else {
                "○ Ожидается полная готовность автопилота"
            }
        )
        Spacer(modifier = Modifier.height(16.dp))
        Text("Режим ручного управления", style = MaterialTheme.typography.titleMedium)
        Spacer(modifier = Modifier.height(6.dp))
        Button(
            onClick = { onSelectMode(FootballMode.HEAD_TO_HEAD) },
            enabled = !captureReady,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(if (selectedMode == FootballMode.HEAD_TO_HEAD) "✓ Head to Head" else "Head to Head")
        }
        Spacer(modifier = Modifier.height(6.dp))
        Button(
            onClick = { onSelectMode(FootballMode.VS_ATTACK) },
            enabled = !captureReady,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(if (selectedMode == FootballMode.VS_ATTACK) "✓ VS Attack" else "VS Attack")
        }
        Spacer(modifier = Modifier.height(12.dp))
        Button(onClick = onOpenAccessibilitySettings, modifier = Modifier.fillMaxWidth()) {
            Text("Настроить управление Android")
        }
        Spacer(modifier = Modifier.height(10.dp))
        Button(onClick = onImportProfile, modifier = Modifier.fillMaxWidth()) {
            Text("Импортировать профиль калибровки")
        }
        Spacer(modifier = Modifier.height(10.dp))
        Button(
            onClick = onConnectCapture,
            enabled = accessibilityReady && profileReady && gameInstalled && !captureReady,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("Шаг 1. Подключить экран")
        }
        Spacer(modifier = Modifier.height(10.dp))
        Button(
            onClick = onLaunchGame,
            enabled = gameInstalled && captureReady && runtimeReady,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("Шаг 2. Запустить FC Mobile")
        }
        Spacer(modifier = Modifier.height(10.dp))
        Button(
            onClick = onStopAutopilot,
            enabled = captureReady,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("Остановить автопилот")
        }
        Spacer(modifier = Modifier.height(10.dp))
        Button(onClick = onRefresh, modifier = Modifier.fillMaxWidth()) {
            Text("Обновить статус")
        }
        Spacer(modifier = Modifier.height(18.dp))
        Text(statusMessage, style = MaterialTheme.typography.bodyMedium)
        Spacer(modifier = Modifier.height(8.dp))
        Text(foregroundDiagnostic, style = MaterialTheme.typography.bodySmall)
        Spacer(modifier = Modifier.height(12.dp))
        Text(
            "Автопилот работает только при открытой FC Mobile. " +
                "При выходе из игры управление автоматически прекращается. " +
                "Управление: левый виртуальный стик. Не требуется отдельная настройка " +
                "Floating Virtual Stick; Auto Play не является режимом нашего автопилота. " +
                "Для отдельной проверки управления используйте действие «Тест стика» в уведомлении Assistant. " +
                "Если игрок не двигается, обновите статус и проверьте диагностику.",
            style = MaterialTheme.typography.bodySmall
        )
    }
}
