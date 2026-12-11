package com.holidayalarm.ui

import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.foundation.layout.Spacer
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.holidayalarm.alarm.AlarmRingingService

/** Full-screen "wake up" screen, shown over the lock screen. */
class RingingActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON)
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        setContent {
            AppTheme {
                val alarm by AlarmRingingService.ringing.collectAsState()
                var seen by remember { mutableStateOf(false) }
                LaunchedEffect(alarm) {
                    if (alarm != null) seen = true
                    else if (seen) finish() // dismissed/snoozed from the notification
                }
                Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.primaryContainer) {
                    Column(
                        Modifier.fillMaxSize().padding(32.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Text("⏰", fontSize = 72.sp)
                        Text(alarm?.timeText ?: "", fontSize = 88.sp)
                        Text(alarm?.label?.ifBlank { "Time to wake up" } ?: "", style = MaterialTheme.typography.headlineSmall)
                        Spacer(Modifier.height(64.dp))
                        Row {
                            FilledTonalButton(onClick = { send(AlarmRingingService.ACTION_SNOOZE) }, modifier = Modifier.height(64.dp)) {
                                Text("Snooze ${alarm?.snoozeMinutes ?: 10} min")
                            }
                            Spacer(Modifier.width(16.dp))
                            Button(onClick = { send(AlarmRingingService.ACTION_DISMISS) }, modifier = Modifier.height(64.dp)) {
                                Text("Dismiss")
                            }
                        }
                    }
                }
            }
        }
    }

    private fun send(action: String) {
        AlarmRingingService.serviceIntent(this, action).send()
        finish()
    }
}
