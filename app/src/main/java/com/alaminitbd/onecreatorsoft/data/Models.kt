package com.alaminitbd.onecreatorsoft.data

import androidx.room.Entity
import androidx.room.PrimaryKey
import androidx.compose.ui.graphics.Color

data class UserProfile(
    val uid: String = "",
    val name: String = "",
    val email: String = "",
    val photoUrl: String = "",
    val createdAt: Long = System.currentTimeMillis(),
    val lastLogin: Long = System.currentTimeMillis(),
    val language: String = "bn",
    val role: String = "user",
    val blocked: Boolean = false
)

data class LicenseInfo(
    val plan: String = "trial",
    val status: String = "trial",
    val trialStart: Long = System.currentTimeMillis(),
    val expiresAt: Long = System.currentTimeMillis() + 7L * 24 * 3600 * 1000,
    val source: String = "trial",
    val lastVerifiedAt: Long = System.currentTimeMillis()
)

data class DeviceRecord(
    val deviceId: String = "",
    val uid: String = "",
    val model: String = "",
    val osVersion: String = "",
    val firstSeen: Long = System.currentTimeMillis(),
    val lastSeen: Long = System.currentTimeMillis()
)

@Entity(tableName = "scripts")
data class ScriptEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val content: String,
    val folder: String = "General",
    val platform: String = "YouTube",
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

data class Announcement(
    val id: String = "",
    val title: String = "",
    val body: String = "",
    val lang: String = "en",
    val createdAt: Long = System.currentTimeMillis()
)
