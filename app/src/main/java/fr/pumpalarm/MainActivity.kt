package fr.pumpalarm

import android.Manifest
import android.app.AlarmManager
import android.app.PendingIntent
import android.app.TimePickerDialog
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.media.Ringtone
import android.media.RingtoneManager
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.util.Log
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import java.util.Calendar

private val Orange = Color(0xFFFF7139)
private val Dark = Color(0xFF111318)

class MainActivity : ComponentActivity() {
    private var previewRingtone: Ringtone? = null

    private fun toggleAlarmPreview(): Boolean {
        if (previewRingtone?.isPlaying == true) {
            previewRingtone?.stop()
            previewRingtone = null
            return false
        }
        val uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
        val sound = uri?.let { RingtoneManager.getRingtone(this, it) } ?: return false
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) sound.isLooping = true
        sound.play()
        previewRingtone = sound
        return true
    }

    override fun onDestroy() {
        previewRingtone?.stop()
        previewRingtone = null
        super.onDestroy()
    }

    private val notificationPermission = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        Toast.makeText(
            this,
            if (granted) "Notifications autorisées" else "Autorise les notifications pour entendre le réveil",
            Toast.LENGTH_LONG
        ).show()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        AlarmReceiver.createAlarmChannel(this)

        val prefs = getSharedPreferences("pump_alarm", Context.MODE_PRIVATE)

        setContent {
            var hour by remember { mutableIntStateOf(prefs.getInt("hour", 7)) }
            var minute by remember { mutableIntStateOf(prefs.getInt("minute", 0)) }
            var reps by remember { mutableIntStateOf(prefs.getInt("reps", 5)) }
            var status by remember { mutableStateOf("Aucun réveil programmé") }
            var previewPlaying by remember { mutableStateOf(false) }

            MaterialTheme(colorScheme = darkColorScheme(primary = Orange, background = Dark, surface = Color(0xFF20232B))) {
                Surface(Modifier.fillMaxSize(), color = Dark) {
                    Column(
                        Modifier.fillMaxSize().padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Text("PUMP", color = Color.White, fontSize = 42.sp)
                        Text("ALARM", color = Orange, fontSize = 42.sp)
                        Spacer(Modifier.height(24.dp))

                        Card(
                            colors = CardDefaults.cardColors(containerColor = Color(0xFF20232B)),
                            shape = RoundedCornerShape(20.dp)
                        ) {
                            Column(
                                Modifier.fillMaxWidth().padding(20.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text("HEURE DU RÉVEIL", color = Color.LightGray)
                                Text("%02d:%02d".format(hour, minute), color = Color.White, fontSize = 48.sp)
                                Button(onClick = {
                                    TimePickerDialog(
                                        this@MainActivity,
                                        { _, h, m -> hour = h; minute = m },
                                        hour,
                                        minute,
                                        true
                                    ).show()
                                }) {
                                    Text("Choisir l'heure")
                                }

                                Spacer(Modifier.height(20.dp))
                                Text("OBJECTIF : $reps POMPES", color = Orange, fontSize = 20.sp)
                                Slider(
                                    value = reps.toFloat(),
                                    onValueChange = { reps = it.toInt().coerceIn(1, 20) },
                                    valueRange = 1f..20f,
                                    steps = 18
                                )
                                Text(
                                    "Commence doucement et règle un objectif adapté.",
                                    color = Color.LightGray,
                                    fontSize = 12.sp
                                )
                            }
                        }

                        Spacer(Modifier.height(18.dp))
                        OutlinedButton(
                            onClick = {
                                previewPlaying = toggleAlarmPreview()
                                status = if (previewPlaying) "Test de sonnerie en cours…" else "Test de sonnerie arrêté"
                                if (!previewPlaying && previewRingtone == null && status == "Test de sonnerie arrêté") {
                                    // The preview may have stopped normally or no ringtone may be available.
                                }
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(if (previewPlaying) "ARRÊTER LA SONNERIE" else "TESTER LA SONNERIE")
                        }

                        Spacer(Modifier.height(12.dp))
                        Button(
                            onClick = {
                                if (Build.VERSION.SDK_INT >= 33 &&
                                    ContextCompat.checkSelfPermission(
                                        this@MainActivity,
                                        Manifest.permission.POST_NOTIFICATIONS
                                    ) != PackageManager.PERMISSION_GRANTED
                                ) {
                                    status = "Autorise les notifications, puis appuie encore."
                                    notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
                                    return@Button
                                }

                                val alarmManager = getSystemService(ALARM_SERVICE) as AlarmManager
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                                    !alarmManager.canScheduleExactAlarms()
                                ) {
                                    status = "Autorise les alarmes exactes, puis appuie encore."
                                    try {
                                        startActivity(
                                            Intent(
                                                Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,
                                                Uri.parse("package:$packageName")
                                            )
                                        )
                                    } catch (e: Exception) {
                                        Log.e("PumpAlarm", "Impossible d'ouvrir les réglages d'alarme", e)
                                    }
                                    return@Button
                                }

                                status = "Activation en cours…"
                                prefs.edit()
                                    .putInt("hour", hour)
                                    .putInt("minute", minute)
                                    .putInt("reps", reps)
                                    .apply()

                                try {
                                    scheduleAlarm(hour, minute, reps)
                                    status = "Réveil activé pour %02d:%02d".format(hour, minute)
                                    if (Build.VERSION.SDK_INT >= 34 &&
                                        !getSystemService(android.app.NotificationManager::class.java).canUseFullScreenIntent()
                                    ) {
                                        status += " (autorise l'affichage plein écran dans les réglages)"
                                    }
                                } catch (e: Exception) {
                                    Log.e("PumpAlarm", "Impossible de programmer le réveil", e)
                                    status = "Erreur : ${e.message ?: e.javaClass.simpleName}"
                                }
                            },
                            modifier = Modifier.fillMaxWidth().height(54.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = Orange)
                        ) {
                            Text("ACTIVER LE RÉVEIL", color = Color.Black)
                        }

                        Spacer(Modifier.height(10.dp))
                        OutlinedButton(
                            onClick = {
                                try {
                                    cancelAlarm()
                                    status = "Réveil désactivé"
                                } catch (e: Exception) {
                                    Log.e("PumpAlarm", "Impossible d'annuler le réveil", e)
                                    status = "Erreur : ${e.message ?: e.javaClass.simpleName}"
                                }
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("DÉSACTIVER")
                        }

                        Spacer(Modifier.height(16.dp))
                        Text(status, color = Color.LightGray)
                        Spacer(Modifier.height(18.dp))
                        Text(
                            "Pendant le défi, la caméra compte les répétitions. Tu peux arrêter à tout moment.",
                            color = Color.Gray,
                            fontSize = 12.sp
                        )
                    }
                }
            }
        }
    }

    private fun scheduleAlarm(h: Int, m: Int, count: Int) {
        val intent = Intent(this, AlarmReceiver::class.java).putExtra("target", count)
        val pi = PendingIntent.getBroadcast(
            this,
            21,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val cal = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, h)
            set(Calendar.MINUTE, m)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
            if (timeInMillis <= System.currentTimeMillis()) add(Calendar.DAY_OF_YEAR, 1)
        }

        val alarmManager = getSystemService(ALARM_SERVICE) as AlarmManager
        alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, cal.timeInMillis, pi)
    }

    private fun cancelAlarm() {
        val pi = PendingIntent.getBroadcast(
            this,
            21,
            Intent(this, AlarmReceiver::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        (getSystemService(ALARM_SERVICE) as AlarmManager).cancel(pi)
    }
}
