package io.github.fate_grand_automata.accessibility

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.view.accessibility.AccessibilityEvent
import android.widget.Toast
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import io.github.fate_grand_automata.scripts.enums.GameServer
import io.github.fate_grand_automata.scripts.enums.GameServers
import timber.log.Timber

class TapperService : AccessibilityService() {
    companion object {
        const val FC_MOBILE_PACKAGE = "com.ea.gp.fifamobile"

        private val mServiceStarted = mutableStateOf(false)
        val serviceStarted: State<Boolean> = mServiceStarted

        var instance: TapperService? = null
            private set(value) {
                field = value
                mServiceStarted.value = value != null
            }

        const val FC_MOBILE_PREFERENCES = "fc_mobile_autopilot"
        const val KEY_LAST_FOREGROUND_PACKAGE = "last_foreground_package"
        const val KEY_GAME_FOREGROUND = "game_foreground"
        const val KEY_LAST_GAME_FOREGROUND_AT = "last_game_foreground_at"
    }

    override fun onServiceConnected() {
        Timber.i("Accessibility Service bound to system")

        // Listen for window changes from every package so the FC Mobile foreground
        // flag is cleared immediately when the user switches to the launcher or another app.
        // The XML subscribes to window-state and window-change events; no screen content is inspected here.
        serviceInfo = serviceInfo.apply {
            packageNames = null
            eventTypes = eventTypes or AccessibilityEvent.TYPE_WINDOWS_CHANGED
        }

        instance = this

        super.onServiceConnected()
    }

    override fun onUnbind(intent: Intent?): Boolean {
        Timber.i("Accessibility Service unbind")
        Toast.makeText(this, "FGA Accessibility stopped", Toast.LENGTH_SHORT).show()
        instance = null

        return super.onUnbind(intent)
    }

    /**
     * The server of the last FGO app seen in the foreground, or null if none has been seen yet.
     * Unlisted FGO versions and FGO running inside an app cloner leave this null.
     */
    var detectedFgoServer: GameServer? = null
        private set

    /** Whether the most recently received window event belonged to FC Mobile. */
    @Volatile
    var detectedFcMobile: Boolean = false
        private set

    @Volatile
    var lastForegroundPackage: String? = null
        private set

    /**
     * This method is called on any subscribed [AccessibilityEvent] in tapper_service.xml.
     *
     * When the app in the foreground changes, this method updates the supported game detection state.
     */
    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        when (event?.eventType) {
            AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED,
            AccessibilityEvent.TYPE_WINDOWS_CHANGED -> {
                val foregroundAppName = event.packageName?.toString()
                    ?: return

                val wasGameForeground = detectedFcMobile
                val previousPackage = lastForegroundPackage
                lastForegroundPackage = foregroundAppName
                detectedFcMobile = foregroundAppName == FC_MOBILE_PACKAGE

                // Persist the package transition so the Assistant can explain why input
                // is paused instead of leaving a stale “AI ready” status on screen.
                if (previousPackage != foregroundAppName || wasGameForeground != detectedFcMobile) {
                    val preferences = getSharedPreferences(FC_MOBILE_PREFERENCES, MODE_PRIVATE).edit()
                        .putString(KEY_LAST_FOREGROUND_PACKAGE, foregroundAppName)
                        .putBoolean(KEY_GAME_FOREGROUND, detectedFcMobile)
                    if (detectedFcMobile) {
                        preferences.putLong(KEY_LAST_GAME_FOREGROUND_AT, System.currentTimeMillis())
                    }
                    preferences.apply()
                    Timber.i(
                        "Foreground package changed: $foregroundAppName; FC Mobile foreground=$detectedFcMobile"
                    )
                }

                if (detectedFcMobile) {
                    detectedFgoServer = null
                } else {
                    detectedFgoServer = GameServers.fromPackageName(foregroundAppName)
                    detectedFgoServer?.let { server ->
                        Timber.d("Detected FGO: $server")
                    }
                }
            }

            else -> {}
        }
    }

    override fun onInterrupt() {}
}
