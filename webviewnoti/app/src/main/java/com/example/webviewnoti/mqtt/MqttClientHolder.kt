package com.example.webviewnoti.mqtt

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkRequest
import android.util.Log
import com.example.webviewnoti.Config
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.launch
import org.eclipse.paho.client.mqttv3.IMqttActionListener
import org.eclipse.paho.client.mqttv3.IMqttDeliveryToken
import org.eclipse.paho.client.mqttv3.IMqttToken
import org.eclipse.paho.client.mqttv3.MqttAsyncClient
import org.eclipse.paho.client.mqttv3.MqttCallbackExtended
import org.eclipse.paho.client.mqttv3.MqttConnectOptions
import org.eclipse.paho.client.mqttv3.MqttMessage
import org.eclipse.paho.client.mqttv3.MqttPersistenceException
import org.eclipse.paho.client.mqttv3.persist.MqttDefaultFilePersistence
import org.eclipse.paho.client.mqttv3.persist.MemoryPersistence
import java.io.File
import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean

/**
 * MQTT holder for Eclipse Paho client.
 * - Uses safe persistence (file if available, memory fallback)
 * - Auto reconnect
 * - Re-subscribe on every connection
 * - Network-aware reconnect trigger
 */
class MqttClientHolder {

    data class Packet(val topic: String, val payload: String)

    val messages = MutableSharedFlow<Packet>(
        extraBufferCapacity = 64,
        onBufferOverflow = BufferOverflow.DROP_OLDEST
    )

    private val scope = CoroutineScope(Dispatchers.IO + Job())
    private var client: MqttAsyncClient? = null
    private val connected = AtomicBoolean(false)
    private var cm: ConnectivityManager? = null
    private var netCb: ConnectivityManager.NetworkCallback? = null

    fun start(ctx: Context) {
        if (client?.isConnected == true) return

        val serverUri = "tcp://${Config.MQTT_HOST}:${Config.MQTT_PORT}"
        val clientId = "android-" + UUID.randomUUID().toString().takeLast(8)

        // ---- Safe persistence selection ----
        val persistence = try {
            val dir = File(ctx.cacheDir, "mqtt_cache")
            if (!dir.exists()) dir.mkdirs()
            MqttDefaultFilePersistence(dir.absolutePath)
        } catch (e: MqttPersistenceException) {
            Log.w(TAG, "File persistence unavailable, using memory persistence", e)
            MemoryPersistence()
        } catch (e: Exception) {
            Log.w(TAG, "Fallback to memory persistence", e)
            MemoryPersistence()
        }

        val c = MqttAsyncClient(serverUri, clientId, persistence)
        client = c

        // ---- MQTT Callbacks ----
        c.setCallback(object : MqttCallbackExtended {
            override fun connectComplete(reconnect: Boolean, serverURI: String?) {
                connected.set(true)
                Log.i(TAG, "connectComplete(reconnect=$reconnect) → subscribe ${Config.MQTT_SUB_FILTER}")

                c.subscribe(
                    Config.MQTT_SUB_FILTER,
                    1,
                    null,
                    object : IMqttActionListener {
                        override fun onSuccess(asyncActionToken: IMqttToken?) {
                            Log.i(TAG, "Subscribed to ${Config.MQTT_SUB_FILTER}")
                        }

                        override fun onFailure(asyncActionToken: IMqttToken?, exception: Throwable?) {
                            Log.e(TAG, "Subscribe failed: ${exception?.message}", exception)
                        }
                    }
                )
            }

            override fun connectionLost(cause: Throwable?) {
                connected.set(false)
                Log.w(TAG, "Connection lost: ${cause?.message}", cause)
            }

            override fun messageArrived(topic: String?, message: MqttMessage?) {
                if (topic == null || message == null) return
                scope.launch { messages.emit(Packet(topic, message.payload.decodeToString())) }
            }

            override fun deliveryComplete(token: IMqttDeliveryToken?) {
                // No-op for subscriptions only
            }
        })

        // ---- Connection options ----
        val opts = MqttConnectOptions().apply {
            isAutomaticReconnect = true
            isCleanSession = false
            connectionTimeout = 10
            keepAliveInterval = 20
            if (Config.MQTT_USERNAME.isNotEmpty()) {
                userName = Config.MQTT_USERNAME
                password = Config.MQTT_PASSWORD.toCharArray()
            }
        }

        // ---- Connect ----
        c.connect(opts, null, object : IMqttActionListener {
            override fun onSuccess(asyncActionToken: IMqttToken?) {
                Log.i(TAG, "Connected to $serverUri")
            }

            override fun onFailure(asyncActionToken: IMqttToken?, exception: Throwable?) {
                connected.set(false)
                Log.e(TAG, "Connect failed: ${exception?.message}", exception)
            }
        })

        // ---- Network monitoring ----
        cm = ctx.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        netCb = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                try {
                    if (!connected.get()) c.reconnect()
                } catch (_: Exception) {
                }
            }
        }
        cm!!.registerNetworkCallback(NetworkRequest.Builder().build(), netCb!!)
    }

    fun stop(ctx: Context) {
        try {
            cm?.unregisterNetworkCallback(netCb!!)
        } catch (_: Exception) {
        }
        netCb = null
        cm = null

        connected.set(false)
        runCatching { client?.disconnect() }
        runCatching { client?.close() }
        client = null
    }

    companion object {
        private const val TAG = "MQTT"
    }
}
