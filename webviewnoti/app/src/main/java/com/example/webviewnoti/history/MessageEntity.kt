package com.example.webviewnoti.history

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "messages")
data class MessageEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val createdAt: Long = System.currentTimeMillis(),
    val type: String,          // "ALERT", "RECOVERY", "INFO"
    val title: String,         // notification title
    val message: String,       // notification body
    val topic: String? = null, // MQTT topic
    val payload: String? = null // MQTT raw payload
)
