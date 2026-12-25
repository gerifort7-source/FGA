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
    }

    override fun onServiceConnected() {
        Timber.i("Accessibility Service bound to system")

        // Listen for window changes from every package so the FC Mobile foreground
        // flag is cleared immediately when the user switches to the launcher or another app.
        // The XML limits events to TYPE_WINDOW_STATE_CHANGED; no screen content is inspected here.
        serviceInfo = serviceInfo.apply {
            packageNames = null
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
    var detectedFcMobile: Boolean = false
        private set

    /**
     * This method is called on any subscribed [AccessibilityEvent] in tapper_service.xml.
     *
     * When the app in the foreground changes, this method updates the supported game detection state.
     */
    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        when (event?.eventType) {
            AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED -> {
                val foregroundAppName = event.packageName?.toString()
                    ?: return

                detectedFcMobile = foregroundAppName == FC_MOBILE_PACKAGE
                if (detectedFcMobile) {
                    Timber.d("Detected FC Mobile foreground")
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
