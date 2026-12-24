package io.github.fate_grand_automata.ui.fcmobile

import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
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
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

/**
 * Standalone launcher for the FC Mobile build.
 *
 * This screen intentionally does not start the experimental automation loop:
 * screen capture, live HUD recognition and calibrated controls must be connected
 * and validated on a real device before automatic input can be enabled.
 */
class FcMobileActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme {
                Surface(modifier = Modifier.fillMaxSize()) {
                    FcMobileHome(
                        gameInstalled = isGameInstalled(),
                        onLaunchGame = ::launchGame,
                    )
                }
            }
        }
    }

    private fun isGameInstalled(): Boolean =
        packageManager.getLaunchIntentForPackage(FC_MOBILE_PACKAGE) != null

    private fun launchGame() {
        val intent = packageManager.getLaunchIntentForPackage(FC_MOBILE_PACKAGE) ?: return
        startActivity(intent)
    }

    companion object {
        private const val FC_MOBILE_PACKAGE = "com.ea.gp.fifamobile"
    }
}

@Composable
private fun FcMobileHome(
    gameInstalled: Boolean,
    onLaunchGame: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 28.dp, vertical = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(
            text = "FC MOBILE ASSISTANT",
            style = MaterialTheme.typography.headlineMedium,
        )
        Spacer(modifier = Modifier.height(12.dp))
        Text(
            text = "Отдельное приложение для FC Mobile",
            style = MaterialTheme.typography.titleMedium,
        )
        Spacer(modifier = Modifier.height(24.dp))
        Text(
            text = if (gameInstalled) {
                "FC Mobile установлена. Можно открыть игру."
            } else {
                "FC Mobile не найдена. Установите игру, затем вернитесь сюда."
            },
            style = MaterialTheme.typography.bodyLarge,
        )
        Spacer(modifier = Modifier.height(20.dp))
        Button(
            onClick = onLaunchGame,
            enabled = gameInstalled,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text("Открыть FC Mobile")
        }
        Spacer(modifier = Modifier.height(24.dp))
        Text(
            text = "Автоматическое распознавание экрана и управление матчем пока не активированы. " +
                "Они будут включены после подключения захвата экрана, проверки игрового HUD " +
                "и калибровки управления на устройстве.",
            style = MaterialTheme.typography.bodyMedium,
        )
    }
}
