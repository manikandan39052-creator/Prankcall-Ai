package com.prankcallai.app.data.local

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "characters")
data class CharacterEntity(
    @PrimaryKey val id: String,
    val name: String,
    val personality: String,
    val language: String
)

@Entity(tableName = "calls")
data class CallEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val remoteCallId: String = "",
    val mode: String = "DEV_MODE",
    val characterName: String,
    val friendNickname: String,
    val recipientNumber: String = "",
    val callerId: String = "DEV-LOCAL-AI",
    val scenario: String = "Friendly Comedy Surprise",
    val startTime: Long,
    val duration: Long,
    val language: String,
    val status: String,
    val consentToTranscribe: Boolean = true,
    val estimatedCostInr: Double? = null
)

@Entity(
    tableName = "messages",
    foreignKeys = [
        ForeignKey(
            entity = CallEntity::class,
            parentColumns = ["id"],
            childColumns = ["callId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["callId"])]
)
data class MessageEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val callId: Long,
    val sender: String,
    val message: String,
    val timestamp: Long
)
