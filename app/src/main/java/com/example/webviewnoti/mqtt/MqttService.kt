package com.example.webviewnoti.mqtt

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.IBinder
import android.util.Log
import androidx.core.app.NotificationCompat
import com.example.webviewnoti.MainActivity
import com.example.webviewnoti.R
import com.example.webviewnoti.history.AppDatabase
import com.example.webviewnoti.history.MessageEntity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import org.json.JSONObject

/**
 * MQTT monitor service:
 *  - Only triggers when state changes.
 *  - Shows which phase loses or regains power.
 *  - Ignores duplicate steady messages.
 */
class MqttService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val holder = MqttClientHolder()

    private val CHANNEL_STATUS = "status"
    private val CHANNEL_ALERTS = "alerts"
    private val NOTI_ID = 7

    // Track last known states
    private val lastPhaseState = mutableMapOf("L1" to "OK", "L2" to "OK", "L3" to "OK")
    private var lastVoltageState: String = "NORMAL"
    private var lastCurrentState: String = "NORMAL"

    override fun onCreate() {
        super.onCreate()
        createChannels()
        startForeground(NOTI_ID, buildStatus("Listening for power events…"))

        holder.start(this)
        scope.launch {
            holder.messages.collectLatest { pkt ->
                handleIncoming(pkt.topic, pkt.payload)
            }
        }
        Log.i(TAG, "MqttService started")
    }

    override fun onDestroy() {
        holder.stop(this)
        scope.cancel()
        stopForeground(STOP_FOREGROUND_REMOVE)
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    // ---------------- Notification Setup ----------------

    private fun createChannels() {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= 26) {
            nm.createNotificationChannel(
                NotificationChannel(CHANNEL_STATUS, "Service Status", NotificationManager.IMPORTANCE_MIN)
            )
            nm.createNotificationChannel(
                NotificationChannel(CHANNEL_ALERTS, "Alerts", NotificationManager.IMPORTANCE_HIGH)
            )
        }
    }

    private fun buildStatus(text: String): Notification {
        val pi = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(this, CHANNEL_STATUS)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(getString(R.string.app_name))
            .setContentText(text)
            .setOngoing(true)
            .setContentIntent(pi)
            .build()
    }

    private fun pushAlert(title: String, body: String) {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val pi = PendingIntent.getActivity(
            this, 1, Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE
        )
        val noti = NotificationCompat.Builder(this, CHANNEL_ALERTS)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setAutoCancel(true)
            .setContentIntent(pi)
            .build()
        nm.notify(System.currentTimeMillis().toInt(), noti)
    }

    // ---------------- MQTT Message Processing ----------------

    private suspend fun handleIncoming(topic: String, payload: String) {
        try {
            val json = JSONObject(payload)

            // ---------- POWER LINE MONITOR ----------
            if (topic.contains("line", ignoreCase = true)) {
                val lostPhases = mutableListOf<String>()
                val restoredPhases = mutableListOf<String>()

                // Check each known phase key
                for (key in lastPhaseState.keys) {
                    if (json.has(key)) {
                        val newVal = json.getString(key)
                        val oldVal = lastPhaseState[key]

                        // Detect changes only
                        if (newVal != oldVal) {
                            lastPhaseState[key] = newVal
                            if (newVal.equals("Error", true)) lostPhases.add(key)
                            if (newVal.equals("OK", true)) restoredPhases.add(key)
                        }
                    }
                }

                if (lostPhases.isNotEmpty()) {
                    val msg = "Power lost on ${lostPhases.joinToString(", ")}"
                    recordAndNotify("Power Loss", msg, type = "ALERT")
                }
                if (restoredPhases.isNotEmpty()) {
                    val msg = "Power restored on ${restoredPhases.joinToString(", ")}"
                    recordAndNotify("Power Restored", msg, type = "RECOVERY")
                }
                return
            }

            // ---------- VOLTAGE MONITOR ----------
            if (topic.contains("voltage", ignoreCase = true)) {
                val voltage = json.optDouble("UAN", Double.NaN)
                if (voltage.isFinite()) {
                    val newState = when {
                        voltage > 250 -> "OVER"
                        voltage < 180 -> "UNDER"
                        else -> "NORMAL"
                    }
                    if (newState != lastVoltageState) {
                        lastVoltageState = newState
                        when (newState) {
                            "OVER" -> recordAndNotify(
                                "Over Voltage",
                                "Voltage = %.1f V".format(voltage),
                                "ALERT"
                            )
                            "UNDER" -> recordAndNotify(
                                "Under Voltage",
                                "Voltage = %.1f V".format(voltage),
                                "ALERT"
                            )
                            "NORMAL" -> recordAndNotify(
                                "Voltage Normal",
                                "Voltage restored to %.1f V".format(voltage),
                                "RECOVERY"
                            )
                        }
                    }
                }
                return
            }

            // ---------- CURRENT MONITOR ----------
            if (topic.contains("current", ignoreCase = true)) {
                val current = json.optDouble("I", Double.NaN)
                if (current.isFinite()) {
                    val newState = if (current > 10.0) "OVER" else "NORMAL"
                    if (newState != lastCurrentState) {
                        lastCurrentState = newState
                        if (newState == "OVER") {
                            recordAndNotify(
                                "Over Current",
                                "Current = %.1f A".format(current),
                                "ALERT"
                            )
                        } else {
                            recordAndNotify(
                                "Current Normal",
                                "Current restored to %.1f A".format(current),
                                "RECOVERY"
                            )
                        }
                    }
                }
                return
            }

        } catch (e: Exception) {
            Log.w(TAG, "Non-JSON or invalid message ignored: $payload")
        }
    }

    // ---------------- Record + Notify ----------------

    private suspend fun recordAndNotify(
        title: String,
        message: String,
        type: String
    ) {
        try {
            val entity = MessageEntity(
                type = type,
                title = title,
                message = message,
                topic = null,
                payload = null
            )
            AppDatabase.get(this).historyDao().insert(entity)
        } catch (e: Exception) {
            Log.e(TAG, "DB insert failed: ${e.message}", e)
        }
        pushAlert(title, message)
    }

    companion object {
        private const val TAG = "MqttService"
    }
}
