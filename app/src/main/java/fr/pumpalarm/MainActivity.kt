package fr.pumpalarm

import android.app.AlarmManager
import android.app.PendingIntent
import android.app.TimePickerDialog
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.Calendar

private val Orange = Color(0xFFFF7139)
private val Dark = Color(0xFF111318)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val prefs = getSharedPreferences("pump_alarm", Context.MODE_PRIVATE)

        setContent {
            var hour by remember { mutableIntStateOf(prefs.getInt("hour", 7)) }
            var minute by remember { mutableIntStateOf(prefs.getInt("minute", 0)) }
            var reps by remember { mutableIntStateOf(prefs.getInt("reps", 5)) }
            var status by remember { mutableStateOf("Aucun réveil programmé") }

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

                        Spacer(Modifier.height(22.dp))
                        Button(
                            onClick = {
                                // Update the UI first so a scheduling error cannot look like a dead button.
                                status = "Activation en cours…"
                                prefs.edit()
                                    .putInt("hour", hour)
                                    .putInt("minute", minute)
                                    .putInt("reps", reps)
                                    .apply()

                                try {
                                    scheduleAlarm(hour, minute, reps)
                                    status = "Réveil activé pour %02d:%02d".format(hour, minute)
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
                            "Pendant le défi, la caméra compte les répétitions. Un bouton d'arrêt reste disponible.",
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
            if (timeInMillis <= System.currentTimeMillis()) {
                add(Calendar.DAY_OF_YEAR, 1)
            }
        }

        val alarmManager = getSystemService(ALARM_SERVICE) as AlarmManager
        try {
            alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, cal.timeInMillis, pi)
        } catch (e: SecurityException) {
            // Android may deny exact alarms; use an inexact alarm rather than silently failing.
            alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, cal.timeInMillis, pi)
        }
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
