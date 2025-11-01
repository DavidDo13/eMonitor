package com.example.webviewnoti

object Config {
    // Toggle which network to use
    const val USE_TAILSCALE = true

    private const val TAILSCALE_IP = "100.64.0.113"
    private const val LAN_IP       = "192.168.40.113"

    val MQTT_HOST: String get() = if (USE_TAILSCALE) TAILSCALE_IP else LAN_IP
    val DASHBOARD_URL: String get() = "http://${MQTT_HOST}:1880/ui"

    const val MQTT_PORT = 1883
    const val MQTT_USERNAME = ""   // fill if you enable auth
    const val MQTT_PASSWORD = ""
    const val MQTT_SUB_FILTER = "esp32/#"
}
