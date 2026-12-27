package io.github.fate_grand_automata.football

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import dagger.hilt.android.AndroidEntryPoint
import io.github.fate_grand_automata.R
import io.github.fate_grand_automata.accessibility.TapperService
import io.github.fate_grand_automata.imaging.FootballHudScanner
import io.github.fate_grand_automata.imaging.RfDetrNanoLiteRt
import io.github.fate_grand_automata.imaging.FootballObjectTemplateDetector
import io.github.fate_grand_automata.imaging.FootballScreenSignalDetector
import io.github.fate_grand_automata.imaging.FootballTemplateDetector
import io.github.fate_grand_automata.runner.ScriptRunnerService
import io.github.fate_grand_automata.runner.ScreenshotServiceHolder
import io.github.fate_grand_automata.util.DisplayHelper
import io.github.fate_grand_automata.util.makeLandscape
import io.github.lib_automata.ColorManager
import io.github.lib_automata.ScreenshotService
import timber.log.Timber
import java.util.concurrent.atomic.AtomicBoolean
import javax.inject.Inject

/**
 * Foreground runtime for FC Mobile. It waits for the game package to become foreground,
 * then runs the calibrated vision/decision/gesture loop. Leaving the game pauses input
 * while keeping MediaProjection alive until the user explicitly stops the assistant.
 */
@AndroidEntryPoint
class FcMobileAutopilotService : Service() {
    @Inject lateinit var screenshotServiceHolder: ScreenshotServiceHolder
    @Inject lateinit var displayHelper: DisplayHelper
    @Inject lateinit var colorManager: ColorManager

    private val lifecycleLock = Any()
    @Volatile private var stopping = false
    private var modelLoadingThread: Thread? = null
    private var profile: LoadedFootballProfile? = null
    private var neuralVision: RfDetrNanoLiteRt? = null
    private var loop: FootballAutopilotLoop? = null
    private var lastStatusUpdate = 0L
    private val joystickTestRunning = AtomicBoolean(false)

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopSelf()
            return START_NOT_STICKY
        }
        if (intent?.action == ACTION_TEST_JOYSTICK) {
            requestJoystickTest()
            return START_NOT_STICKY
        }
        if (loop != null || modelLoadingThread?.isAlive == true) return START_NOT_STICKY

        try {
            getSharedPreferences(PREFERENCES, MODE_PRIVATE).edit()
                .putBoolean(KEY_CAPTURE_READY, false)
                .putBoolean(KEY_RUNTIME_READY, false)
                .apply()
            startForegroundNotification()
            val projectionData = intent?.projectionData()
                ?: error("Android screen-capture permission is missing")
            ScriptRunnerService.mediaProjectionToken = projectionData
            screenshotServiceHolder.prepareScreenshotService(useFgoScale = false)
            ScriptRunnerService.mediaProjectionToken = null

            val capture = requireNotNull(screenshotServiceHolder.screenshotService) {
                "Android screenshot service could not be initialized"
            }
            check(capture.isReady) {
                "Android could not create the screen-capture virtual display"
            }
            check(TapperService.instance != null) {
                "Enable the FC Mobile Assistant accessibility service in Android settings"
            }
            val selectedMode = intent?.getStringExtra(EXTRA_MODE)?.let { value ->
                runCatching { enumValueOf<FootballMode>(value) }.getOrNull()
            }?.takeIf { it == FootballMode.HEAD_TO_HEAD || it == FootballMode.VS_ATTACK }
            profile = FootballAutopilotProfileRepository.load(
                this,
                colorManager,
                modeOverride = selectedMode
            )
            setStatus("Проверка первого видеокадра и загрузка локальной нейросети…")
            val loadedProfile = requireNotNull(profile)
            modelLoadingThread = Thread({
                var createdModel: RfDetrNanoLiteRt? = null
                try {
                    // A created VirtualDisplay is not proof that frames are arriving.
                    // Confirm one real frame before advertising capture readiness.
                    val firstFrame = capture.takeScreenshot()
                    try {
                        check(firstFrame.width > 0 && firstFrame.height > 0) {
                            "MediaProjection returned an empty first frame"
                        }
                    } finally {
                        firstFrame.close()
                    }
                    getSharedPreferences(PREFERENCES, MODE_PRIVATE).edit()
                        .putBoolean(KEY_CAPTURE_READY, true)
                        .apply()
                    setStatus("Первый кадр экрана получен. Загружается локальная нейросеть…")

                    // GPU graph compilation can take several seconds; never block Android's main thread.
                    val loadedModel = RfDetrNanoLiteRt(this)
                    createdModel = loadedModel
                    synchronized(lifecycleLock) {
                        if (stopping) {
                            loadedModel.close()
                            return@synchronized
                        }
                        neuralVision = loadedModel
                        startLoop(capture, loadedProfile)
                    }
                    if (!stopping) {
                        getSharedPreferences(PREFERENCES, MODE_PRIVATE).edit()
                            .putBoolean(KEY_RUNTIME_READY, true)
                            .apply()
                        setStatus(
                            "Автопилот готов: RF-DETR ${loadedModel.activeAccelerator}. " +
                                "Теперь запустите FC Mobile."
                        )
                    }
                } catch (error: Throwable) {
                    createdModel?.close()
                    Timber.e(error, "RF-DETR LiteRT model initialization failed")
                    if (!stopping) {
                        setStatus("Ошибка подготовки автопилота: ${error.message}")
                        stopSelf()
                    }
                }
            }, "fc-mobile-model-loader").apply {
                isDaemon = true
                start()
            }
        } catch (error: Throwable) {
            Timber.e(error, "FC Mobile autopilot could not start")
            setStatus("Не удалось запустить: ${error.message ?: error.javaClass.simpleName}")
            stopSelf()
        }
        return START_NOT_STICKY
    }

    private fun startLoop(capture: ScreenshotService, loaded: LoadedFootballProfile) {
        val screen = displayHelper.metrics.makeLandscape()
        val executor = FootballGestureExecutor(
            gestures = FcMobileAccessibilityGestures(),
            screenWidth = screen.widthPixels,
            screenHeight = screen.heightPixels,
            joystickMoveDurationMs = loaded.virtualJoystick.moveDurationMs
        )
        val scanner = FootballHudScanner(
            screenshots = capture,
            detector = FootballTemplateDetector(),
            templates = loaded.controls,
            objectDetector = FootballObjectTemplateDetector(),
            objectTemplates = loaded.objects,
            signalDetector = FootballScreenSignalDetector(),
            signalTemplates = loaded.signals,
            virtualJoystick = loaded.virtualJoystick,
            neuralDetector = requireNotNull(neuralVision)
        )
        val observer = FootballMatchObserver(
            scanner = scanner,
            observationBuilder = io.github.fate_grand_automata.football.FootballObservationBuilder()
        )
        val cornerController = FootballCornerKickController(gestureExecutor = executor)
        val controller = FootballMatchController(
            observer = observer,
            cornerKickController = cornerController,
            cornerPenaltyArea = loaded.penaltyArea,
            cornerPreferredGoalZone = loaded.preferredGoalZone
        )
        loop = FootballAutopilotLoop(
            controller = controller,
            executor = executor,
            mode = loaded.mode,
            pitch = loaded.pitch,
            attackDirection = loaded.attackDirection,
            isGameForeground = { TapperService.instance?.detectedFcMobile == true },
            onDecision = { decision, submitted ->
                val now = System.currentTimeMillis()
                if (now - lastStatusUpdate >= STATUS_UPDATE_INTERVAL_MS) {
                    lastStatusUpdate = now
                    val scan = decision.frame.scan
                    val phase = decision.frame.phase.name
                    val possession = decision.frame.match.possession.name
                    val controlNames = scan.controls
                        .map { it.target.name }
                        .distinct()
                        .joinToString(",")
                        .ifBlank { "нет" }
                    val counts = scan.objects.groupingBy { it.kind.name }.eachCount()
                    val objectSummary = listOf(
                        "BALL=${counts["BALL"] ?: 0}",
                        "SELECTED=${counts["CONTROLLED_PLAYER"] ?: 0}",
                        "TEAM=${counts["TEAMMATE"] ?: 0}",
                        "OPP=${counts["OPPONENT"] ?: 0}"
                    ).joinToString(" ")
                    val neuralSummary = "RF-DETR=${scan.neuralBackend} " +
                        "PERSON=${scan.neuralPersonCount} BALL=${scan.neuralBallCount} " +
                        "TILES=${scan.neuralTileCount} TIME=${scan.neuralInferenceMs}ms" +
                        (scan.neuralError?.let { " ERROR=$it" } ?: "")
                    val command = decision.command
                    val direction = command.direction?.name ?: "-"
                    val diagnostic = "FCM ${scan.frameWidth}x${scan.frameHeight} | " +
                        "phase=$phase | possession=$possession | " +
                        "controls=[$controlNames] | $objectSummary | $neuralSummary | " +
                        "intent=${decision.intent.action} | " +
                        "command=${command.target}/${command.gesture}/$direction | " +
                        "confidence=${"%.2f".format(java.util.Locale.US, command.confidence)} | " +
                        "androidGestureCompleted=$submitted | reason=${command.reason}"
                    getSharedPreferences(PREFERENCES, MODE_PRIVATE)
                        .edit()
                        .putString(KEY_DIAGNOSTICS, diagnostic)
                        .apply()
                    setStatus(diagnostic)
                }
            },
            onError = { error ->
                Timber.e(error, "FC Mobile frame processing failed; current frame skipped")
                val message = "Ошибка кадра: ${error.message ?: error.javaClass.simpleName}"
                getSharedPreferences(PREFERENCES, MODE_PRIVATE)
                    .edit()
                    .putString(KEY_DIAGNOSTICS, message)
                    .apply()
                val now = System.currentTimeMillis()
                if (now - lastStatusUpdate >= STATUS_UPDATE_INTERVAL_MS) {
                    lastStatusUpdate = now
                    setStatus(message)
                }
            }
        ).also { check(it.start()) { "Autopilot loop is already running" } }
    }

    /**
     * Sends one short joystick drag through the same Accessibility path used by the
     * autopilot. The analysis loop is paused exclusively so the test cannot be cancelled
     * by a simultaneous gameplay gesture.
     */
    private fun requestJoystickTest() {
        val activeProfile = profile
        val activeLoop = loop
        val runtimeReady = getSharedPreferences(PREFERENCES, MODE_PRIVATE)
            .getBoolean(KEY_RUNTIME_READY, false)

        if (!runtimeReady || activeProfile == null || activeLoop == null || !activeLoop.isRunning()) {
            setStatus("Тест стика недоступен: дождитесь полной готовности автопилота.")
            return
        }
        if (TapperService.instance?.detectedFcMobile != true) {
            setStatus("Тест стика не выполнен: сначала откройте FC Mobile.")
            return
        }
        if (!joystickTestRunning.compareAndSet(false, true)) {
            setStatus("Тест стика уже выполняется.")
            return
        }

        Thread({
            try {
                val screen = displayHelper.metrics.makeLandscape()
                val executor = FootballGestureExecutor(
                    gestures = FcMobileAccessibilityGestures(),
                    screenWidth = screen.widthPixels,
                    screenHeight = screen.heightPixels,
                    joystickMoveDurationMs = activeProfile.virtualJoystick.moveDurationMs
                )
                val joystick = activeProfile.virtualJoystick
                val control = DetectedControl(
                    target = ControlTarget.VIRTUAL_JOYSTICK,
                    centerX = joystick.anchorX,
                    centerY = joystick.anchorY,
                    width = joystick.radiusX * 2.0,
                    height = joystick.radiusY * 2.0
                )
                val command = TouchCommand(
                    target = ControlTarget.VIRTUAL_JOYSTICK,
                    gesture = GestureType.JOYSTICK_MOVE,
                    direction = SwipeDirection.RIGHT,
                    confidence = 0.9,
                    reason = "Manual joystick diagnostic"
                )
                val executed = activeLoop.runExclusiveInput {
                    check(TapperService.instance?.detectedFcMobile == true) {
                        "FC Mobile left the foreground before the joystick test"
                    }
                    executor.execute(command, control)
                }
                check(executed) { "Autopilot loop stopped before the joystick test" }

                val message = "Тест стика: Android завершил жест вправо. " +
                    "Это подтверждает доставку Accessibility-жеста, но не движение игрока. " +
                    "Если игрок не сдвинулся, проверьте точку и радиус стика в профиле."
                getSharedPreferences(PREFERENCES, MODE_PRIVATE).edit()
                    .putString(KEY_DIAGNOSTICS, message)
                    .apply()
                setStatus(message)
            } catch (error: Throwable) {
                val message = "Тест стика не выполнен: ${error.message ?: error.javaClass.simpleName}"
                getSharedPreferences(PREFERENCES, MODE_PRIVATE).edit()
                    .putString(KEY_DIAGNOSTICS, message)
                    .apply()
                setStatus(message)
            } finally {
                joystickTestRunning.set(false)
            }
        }, "fc-mobile-joystick-test").apply {
            isDaemon = true
            start()
        }
    }

    private fun joystickTestPendingIntent(): PendingIntent {
        val intent = Intent(this, FcMobileAutopilotService::class.java).setAction(ACTION_TEST_JOYSTICK)
        return PendingIntent.getService(
            this,
            2,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun startForegroundNotification() {
        val manager = getSystemService(NotificationManager::class.java)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            manager.createNotificationChannel(
                NotificationChannel(
                    CHANNEL_ID,
                    "FC Mobile Autopilot",
                    NotificationManager.IMPORTANCE_LOW
                ).apply {
                    description = "FC Mobile automation status"
                    setShowBadge(false)
                }
            )
        }

        val stopIntent = Intent(this, FcMobileAutopilotService::class.java).setAction(ACTION_STOP)
        val stopPendingIntent = PendingIntent.getService(
            this,
            1,
            stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification: Notification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.mipmap.notification_icon)
            .setContentTitle("FC Mobile Assistant")
            .setContentText("Подготовка автопилота")
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .addAction(android.R.drawable.ic_media_play, "Тест стика", joystickTestPendingIntent())
            .addAction(R.drawable.ic_close, "Остановить", stopPendingIntent)
            .build()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun setStatus(message: String) {
        getSharedPreferences(PREFERENCES, MODE_PRIVATE)
            .edit()
            .putString(KEY_STATUS, message)
            .apply()

        val manager = getSystemService(NotificationManager::class.java)
        val stopIntent = Intent(this, FcMobileAutopilotService::class.java).setAction(ACTION_STOP)
        val stopPendingIntent = PendingIntent.getService(
            this,
            1,
            stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.mipmap.notification_icon)
            .setContentTitle("FC Mobile Assistant")
            .setContentText(message.take(NOTIFICATION_TEXT_MAX_CHARS))
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .addAction(android.R.drawable.ic_media_play, "Тест стика", joystickTestPendingIntent())
            .addAction(R.drawable.ic_close, "Остановить", stopPendingIntent)
            .build()
        manager.notify(NOTIFICATION_ID, notification)
    }

    override fun onDestroy() {
        synchronized(lifecycleLock) {
            stopping = true
            modelLoadingThread?.interrupt()
            modelLoadingThread = null
            loop?.close()
            loop = null
            profile?.close()
            profile = null
            neuralVision?.close()
            neuralVision = null
            screenshotServiceHolder.close()
            getSharedPreferences(PREFERENCES, MODE_PRIVATE).edit()
                .putBoolean(KEY_CAPTURE_READY, false)
                .putBoolean(KEY_RUNTIME_READY, false)
                .apply()
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            stopForeground(STOP_FOREGROUND_REMOVE)
        } else {
            @Suppress("DEPRECATION")
            stopForeground(true)
        }
        getSystemService(NotificationManager::class.java).cancel(NOTIFICATION_ID)
        super.onDestroy()
    }

    private fun Intent.projectionData(): Intent? {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            getParcelableExtra(EXTRA_PROJECTION_DATA, Intent::class.java)
        } else {
            @Suppress("DEPRECATION")
            getParcelableExtra(EXTRA_PROJECTION_DATA)
        }
    }

    companion object {
        const val ACTION_START = "io.github.fate_grand_automata.fc_mobile.START"
        const val ACTION_STOP = "io.github.fate_grand_automata.fc_mobile.STOP"
        const val ACTION_TEST_JOYSTICK = "io.github.fate_grand_automata.fc_mobile.TEST_JOYSTICK"
        const val EXTRA_PROJECTION_DATA = "projection_data"
        const val EXTRA_MODE = "football_mode"
        const val CHANNEL_ID = "fc_mobile_autopilot"
        const val NOTIFICATION_ID = 7732
        const val PREFERENCES = "fc_mobile_autopilot"
        const val KEY_STATUS = "status"
        const val KEY_CAPTURE_READY = "capture_ready"
        const val KEY_RUNTIME_READY = "runtime_ready"
        const val KEY_DIAGNOSTICS = "diagnostics"
        const val STATUS_UPDATE_INTERVAL_MS = 1_500L
        private const val NOTIFICATION_TEXT_MAX_CHARS = 180

        fun start(
            context: android.content.Context,
            projectionData: Intent,
            mode: FootballMode = FootballMode.HEAD_TO_HEAD
        ) {
            require(mode == FootballMode.HEAD_TO_HEAD || mode == FootballMode.VS_ATTACK) {
                "Manual joystick autopilot supports Head to Head and VS Attack"
            }
            val serviceIntent = Intent(context, FcMobileAutopilotService::class.java)
                .setAction(ACTION_START)
                .putExtra(EXTRA_PROJECTION_DATA, projectionData)
                .putExtra(EXTRA_MODE, mode.name)
            androidx.core.content.ContextCompat.startForegroundService(context, serviceIntent)
        }

        fun stop(context: android.content.Context) {
            context.startService(Intent(context, FcMobileAutopilotService::class.java).setAction(ACTION_STOP))
        }
    }
}
