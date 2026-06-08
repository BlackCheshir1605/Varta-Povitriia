package com.example.data

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "region_settings")
data class RegionSetting(
    @PrimaryKey val regionId: String,
    val regionName: String,
    val isNotificationEnabled: Boolean = false,
    val isAlertActive: Boolean = false,
    val alertStartTime: Long? = null,
    val currentThreatType: String? = null // e.g. "Shahed", "Missile", "Ballistic", "Aviation"
)

@Entity(tableName = "alert_history")
data class AlertHistory(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val regionId: String,
    val startTime: Long,
    val endTime: Long,
    val durationMinutes: Long,
    val threatType: String
)
