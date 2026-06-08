package com.example.data

enum class ThreatType(val labelUk: String, val ukDef: String, val speedKmh: Int) {
    SHAHED("БпЛА «Shahed»", "Ударний дрон-камікадзе", 180),
    CRUISE_MISSILE("Крилатий калібр", "Крилаті ракети", 850),
    BALLISTIC("Балістика", "Балістичні ракети надшвидкі", 3000),
    FIGHTER("МіГ-31К / Ту-95", "Носій «Кинджал» / Ракетоносець", 1200)
}

enum class AirAlertStatus {
    CLEAR,
    ALERT
}

data class Region(
    val id: String,
    val name: String,
    val mapX: Float, // Normalized X center of region on canvas
    val mapY: Float, // Normalized Y center of region on canvas
    val isActiveAlert: Boolean = false,
    val threatType: ThreatType? = null,
    val alertStartTime: Long? = null,
    val estimatedDurationMinutes: Int = 90, // Average based on historical data
    val isNotificationEnabled: Boolean = false,
    // Calculated fields
    val elapsedMinutes: Int = 0,
    val estimatedMinutesRemaining: Int? = null,
    val isCritical: Boolean = false
)

data class AirTarget(
    val id: String,
    val type: ThreatType,
    val x: Float, // Normalized X coordinate (0.0 to 1.0)
    val y: Float, // Normalized Y coordinate (0.0 to 1.0)
    val speed: Float,
    val progress: Float, // 0.0 to 1.0
    val count: Int,
    val angle: Double,
    val startX: Float,
    val startY: Float,
    val endX: Float,
    val endY: Float,
    val pathHistory: List<Pair<Float, Float>> = emptyList(),
    val altitudeMeters: Int = when (type) {
        ThreatType.SHAHED -> 150
        ThreatType.CRUISE_MISSILE -> 80
        ThreatType.BALLISTIC -> 25000
        ThreatType.FIGHTER -> 11000
    },
    val currentSpeedKmh: Int = type.speedKmh
)

data class VartaAlertNotification(
    val id: String = System.currentTimeMillis().toString(),
    val regionId: String,
    val regionName: String,
    val isAlertStart: Boolean,
    val threatType: ThreatType? = null,
    val timestamp: Long = System.currentTimeMillis()
)

data class DefenseStats(
    val activeShahedsCount: Int = 0,
    val activeMissilesCount: Int = 0,
    val activeBallisticsCount: Int = 0,
    val activeAviationCount: Int = 0,
    val totalTargetsCount: Int = 0,
    val regionsWithAlertCount: Int = 0,
    val airDefenseStatusUk: String = "Чергування" // "Авіація в небі", "Відбиття атаки", "Спокійно"
)
