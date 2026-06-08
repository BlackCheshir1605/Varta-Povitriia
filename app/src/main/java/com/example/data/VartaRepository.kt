package com.example.data

import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import java.util.UUID
import kotlin.math.atan2
import kotlin.math.max
import kotlin.math.min
import kotlin.random.Random

class VartaRepository(
    private val context: Context,
    private val db: VartaDatabase
) {
    private val repositoryScope = CoroutineScope(Dispatchers.Default + Job())
    
    // Static definition of geographic regions for Ukraine layout mapping
    private val regionDefinitions = listOf(
        // id, Ukrainian name, mapX (0..1), mapY (0..1)
        Triple("kyiv_city", "м. Київ", Pair(0.49f, 0.28f)),
        Triple("kyiv_obl", "Київська область", Pair(0.48f, 0.35f)),
        Triple("chernihiv", "Чернігівська область", Pair(0.54f, 0.16f)),
        Triple("sumy", "Сумська область", Pair(0.68f, 0.21f)),
        Triple("kharkiv", "Харківська область", Pair(0.77f, 0.34f)),
        Triple("luhansk", "Луганська область", Pair(0.90f, 0.43f)),
        Triple("donetsk", "Донецька область", Pair(0.84f, 0.56f)),
        Triple("zaporizhzhia", "Запорізька область", Pair(0.73f, 0.63f)),
        Triple("kherson", "Херсонська область", Pair(0.65f, 0.73f)),
        Triple("crimea", "АР Крим", Pair(0.68f, 0.88f)),
        Triple("mykolaiv", "Миколаївська область", Pair(0.56f, 0.68f)),
        Triple("odesa", "Одеська область", Pair(0.44f, 0.72f)),
        Triple("kirovohrad", "Кіровоградська область", Pair(0.54f, 0.51f)),
        Triple("poltava", "Полтавська область", Pair(0.65f, 0.35f)),
        Triple("dnipro", "Дніпропетровська область", Pair(0.70f, 0.49f)),
        Triple("cherkasy", "Черкаська область", Pair(0.49f, 0.44f)),
        Triple("vinnytsia", "Вінницька область", Pair(0.38f, 0.50f)),
        Triple("zhytomyr", "Житомирська область", Pair(0.38f, 0.29f)),
        Triple("rivne", "Рівненська область", Pair(0.29f, 0.22f)),
        Triple("volyn", "Волинська область", Pair(0.17f, 0.19f)),
        Triple("lviv", "Львівська область", Pair(0.11f, 0.35f)),
        Triple("zakarpattia", "Закарпатська область", Pair(0.05f, 0.46f)),
        Triple("ivano_frankivsk", "Івано-Франківська область", Pair(0.14f, 0.46f)),
        Triple("chernivtsi", "Чернівецька область", Pair(0.22f, 0.52f)),
        Triple("ternopil", "Тернопільська область", Pair(0.21f, 0.37f)),
        Triple("khmelnytskyi", "Хмельницька область", Pair(0.29f, 0.38f))
    )

    // Flow exposed to UI, joins db settings with in-memory simulation states
    private val _regions = MutableStateFlow<List<Region>>(emptyList())
    val regionsFlow: StateFlow<List<Region>> = _regions.asStateFlow()

    private val _targets = MutableStateFlow<List<AirTarget>>(emptyList())
    val targetsFlow: StateFlow<List<AirTarget>> = _targets.asStateFlow()

    private val _notifications = MutableSharedFlow<VartaAlertNotification>(extraBufferCapacity = 64)
    val notificationsFlow: SharedFlow<VartaAlertNotification> = _notifications.asSharedFlow()

    private val _currentScenarioName = MutableStateFlow("Все спокійно")
    val currentScenarioName: StateFlow<String> = _currentScenarioName.asStateFlow()

    private val _defenseStats = MutableStateFlow(DefenseStats())
    val defenseStats: StateFlow<DefenseStats> = _defenseStats.asStateFlow()

    // Simulation simulation variables
    private var simulationJob: Job? = null
    private var activeScenario = "SCENARIO_CLEAR"

    // Maps loaded settings from database
    private var dbSettingsMap = emptyMap<String, RegionSetting>()
    private val simulatedAlertStartMap = mutableMapOf<String, Long>()
    private val simulatedAlertThreatMap = mutableMapOf<String, ThreatType>()
    private val avgDurationsMap = mutableMapOf<String, Int>()

    private val _realApiStatus = MutableStateFlow<String?>(null)
    val realApiStatus: StateFlow<String?> = _realApiStatus.asStateFlow()

    private var realApiJob: Job? = null

    init {
        repositoryScope.launch {
            seedDatabaseIfNeeded()
            avgDurationsMap.putAll(calculateAverageDurations())
            startDatabaseObserver()
            if (isUsingRealApi()) {
                startRealApiLoop()
            } else {
                setScenario("SCENARIO_SHAHED_ATTACK") // start with a nice active simulation so the user sees a dynamic, visual map immediately!
                startSimulationLoop()
            }
        }
    }

    private suspend fun seedDatabaseIfNeeded() {
        val count = db.regionSettingDao().getAllSettings().size
        if (count == 0) {
            // Seed default settings for regions
            val defaultSettings = regionDefinitions.map { (id, name, _) ->
                // Enable notification defaults for a couple of key oblasts
                val isDefaultNotif = id in listOf("kyiv_city", "lviv_obl", "kharkiv_obl", "dnipro")
                RegionSetting(
                    regionId = id,
                    regionName = name,
                    isNotificationEnabled = isDefaultNotif,
                    isAlertActive = false
                )
            }
            db.regionSettingDao().insertSettings(defaultSettings)

            // Seed historical alerts
            val r = Random(42)
            val historySeeds = mutableListOf<AlertHistory>()
            for ((id, _, _) in regionDefinitions) {
                // Determine a median duration for the region to make it realistic
                val median = when {
                    id.contains("kyiv") -> 100
                    id.contains("kharkiv") || id.contains("donetsk") || id.contains("luhansk") -> 130
                    id.contains("lviv") || id.contains("zakarpattia") -> 50
                    else -> 80
                }
                
                // Add 10 realistic past alerts for each region (helps estimate remaining times)
                repeat(10) {
                    val duration = median + r.nextInt(-30, 45)
                    val threat = when (r.nextInt(4)) {
                        0 -> "SHAHED"
                        1 -> "CRUISE_MISSILE"
                        2 -> "BALLISTIC"
                        else -> "FIGHTER"
                    }
                    val endTime = System.currentTimeMillis() - r.nextLong(1000L * 60 * 60 * 24 * 30) // last month
                    val startTime = endTime - (duration * 60 * 1000L)
                    historySeeds.add(
                        AlertHistory(
                            regionId = id,
                            startTime = startTime,
                            endTime = endTime,
                            durationMinutes = duration.toLong(),
                            threatType = threat
                        )
                    )
                }
            }
            db.alertHistoryDao().clearHistory()
            historySeeds.forEach { db.alertHistoryDao().insertHistory(it) }
        }
    }

    private suspend fun calculateAverageDurations(): Map<String, Int> {
        val map = mutableMapOf<String, Int>()
        for ((id, _, _) in regionDefinitions) {
            val history = db.alertHistoryDao().getHistoryForRegion(id)
            if (history.isNotEmpty()) {
                val avg = history.map { it.durationMinutes.toInt() }.average().toInt()
                map[id] = max(15, avg)
            } else {
                map[id] = 90 // fallback
            }
        }
        return map
    }

    private fun startDatabaseObserver() {
        repositoryScope.launch {
            db.regionSettingDao().getAllSettingsFlow().collect { settings ->
                dbSettingsMap = settings.associateBy { it.regionId }
                updateMergedRegionsState()
            }
        }
    }

    private fun updateMergedRegionsState() {
        val now = System.currentTimeMillis()
        val list = regionDefinitions.map { (id, name, coords) ->
            val dbSet = dbSettingsMap[id]
            val isAlertActive = simulatedAlertStartMap.containsKey(id)
            val threat = simulatedAlertThreatMap[id]
            val alertStart = simulatedAlertStartMap[id]
            val isNotificationE = dbSet?.isNotificationEnabled ?: false
            
            val avgDur = avgDurationsMap[id] ?: 90
            var elapsed = 0
            var rem: Int? = null

            if (isAlertActive && alertStart != null) {
                elapsed = ((now - alertStart) / 1000 / 6).toInt() // fast simulated minute rate (e.g. 10s of real time = 1 minute simulated)
                rem = max(1, avgDur - elapsed)
            }

            // A region is critical if it has a missile/ballistic threat moving in
            val isCrit = isAlertActive && (threat == ThreatType.BALLISTIC || threat == ThreatType.CRUISE_MISSILE)

            Region(
                id = id,
                name = name,
                mapX = coords.first,
                mapY = coords.second,
                isActiveAlert = isAlertActive,
                threatType = threat,
                alertStartTime = alertStart,
                estimatedDurationMinutes = avgDur,
                isNotificationEnabled = isNotificationE,
                elapsedMinutes = elapsed,
                estimatedMinutesRemaining = rem,
                isCritical = isCrit
            )
        }
        _regions.value = list
        updateDefenseStatsAndWidgets(list)
    }

    private fun updateDefenseStatsAndWidgets(regions: List<Region>) {
        val activeTargets = _targets.value
        val shaheds = activeTargets.count { it.type == ThreatType.SHAHED }
        val missiles = activeTargets.count { it.type == ThreatType.CRUISE_MISSILE }
        val ballistics = activeTargets.count { it.type == ThreatType.BALLISTIC }
        val aviation = activeTargets.count { it.type == ThreatType.FIGHTER }
        val totalTargets = activeTargets.sumOf { it.count }
        
        val alertsCount = regions.count { it.isActiveAlert }

        val statusUk = when {
            ballistics > 0 -> "БАЛІСТИЧНА ЗАГРОЗА"
            missiles > 0 -> "КРИЛАТІ РАКЕТИ В ПОВІТРІ"
            aviation > 0 -> "АРТОБСТРІЛ / АВІАЦІЯ"
            shaheds > 0 -> "ВІДБИТТЯ АТАКИ БпЛА"
            alertsCount > 0 -> "ПОВІТРЯНА ТРИВОГА"
            else -> "СИТУАЦІЯ СТАБІЛЬНА"
        }

        _defenseStats.value = DefenseStats(
            activeShahedsCount = shaheds,
            activeMissilesCount = missiles,
            activeBallisticsCount = ballistics,
            activeAviationCount = aviation,
            totalTargetsCount = totalTargets,
            regionsWithAlertCount = alertsCount,
            airDefenseStatusUk = statusUk
        )
    }

    // Toggle real-time notifications for a region (User Preference)
    suspend fun toggleNotification(regionId: String) {
        val currentSetting = db.regionSettingDao().getSettingById(regionId)
        if (currentSetting != null) {
            val updated = currentSetting.copy(isNotificationEnabled = !currentSetting.isNotificationEnabled)
            db.regionSettingDao().updateSetting(updated)
        } else {
            val defName = regionDefinitions.firstOrNull { it.first == regionId }?.second ?: regionId
            val newSetting = RegionSetting(
                regionId = regionId,
                regionName = defName,
                isNotificationEnabled = true
            )
            db.regionSettingDao().insertSettings(listOf(newSetting))
        }
    }

    // Direct interface to simulate/force an alert in any region
    fun manualToggleAlert(regionId: String) {
        if (simulatedAlertStartMap.containsKey(regionId)) {
            // Cancel alert, save to historical DB for time calculations
            val startTime = simulatedAlertStartMap.remove(regionId) ?: System.currentTimeMillis()
            simulatedAlertThreatMap.remove(regionId)
            val endTime = System.currentTimeMillis()
            val simulatedDuration = ((endTime - startTime) / 1000 / 6).toLong() // fast clock
            val durationMinutes = max(15, min(360, simulatedDuration))
            
            val name = regionDefinitions.firstOrNull { it.first == regionId }?.second ?: regionId
            
            // Post notification
            repositoryScope.launch {
                _notifications.emit(
                    VartaAlertNotification(
                        regionId = regionId,
                        regionName = name,
                        isAlertStart = false
                    )
                )
                
                // Write to SQLite history
                db.alertHistoryDao().insertHistory(
                    AlertHistory(
                        regionId = regionId,
                        startTime = startTime,
                        endTime = endTime,
                        durationMinutes = durationMinutes,
                        threatType = "MANUAL_CLEAR"
                    )
                )
                
                // Recalculate average stats
                avgDurationsMap.putAll(calculateAverageDurations())
                updateMergedRegionsState()
            }
        } else {
            // Start alert
            val now = System.currentTimeMillis()
            simulatedAlertStartMap[regionId] = now
            val randomThreat = ThreatType.values().random()
            simulatedAlertThreatMap[regionId] = randomThreat
            
            val name = regionDefinitions.firstOrNull { it.first == regionId }?.second ?: regionId
            repositoryScope.launch {
                _notifications.emit(
                    VartaAlertNotification(
                        regionId = regionId,
                        regionName = name,
                        isAlertStart = true,
                        threatType = randomThreat
                    )
                )
                updateMergedRegionsState()
            }
        }
    }

    // Updates scenarios of battle management
    fun setScenario(scenario: String) {
        activeScenario = scenario
        val name = when (scenario) {
            "SCENARIO_CLEAR" -> "Все спокійно"
            "SCENARIO_SHAHED_ATTACK" -> "Рій Шахедів БпЛА"
            "SCENARIO_MISSILE_STRIKE" -> "Ракетна загроза"
            "SCENARIO_MIG_TAKEOFF" -> "Зліт носіїв МіГ-31К"
            else -> "Користувацька загроза"
        }
        _currentScenarioName.value = name
        
        // Reset states
        simulatedAlertStartMap.clear()
        simulatedAlertThreatMap.clear()
        _targets.value = emptyList()

        if (scenario == "SCENARIO_CLEAR") {
            updateMergedRegionsState()
            return
        }

        val now = System.currentTimeMillis()
        val r = Random(System.currentTimeMillis())

        when (scenario) {
            "SCENARIO_SHAHED_ATTACK" -> {
                // Red alerts in South and East (Sumy, Kharkiv, Dnipro, Donetsk, Luhansk, Kherson, Zaporizhzhia)
                val alertIds = listOf("sumy", "kharkiv", "luhansk", "donetsk", "zaporizhzhia", "kherson", "crimea", "dnipro", "mykolaiv")
                alertIds.forEach {
                    simulatedAlertStartMap[it] = now - r.nextInt(1000 * 60 * 10)
                    simulatedAlertThreatMap[it] = ThreatType.SHAHED
                }

                // Spawns 5 shahed target groups flying from borders
                val spawnedTargets = mutableListOf<AirTarget>()
                repeat(6) { i ->
                    val startX = 0.95f - (i * 0.05f)
                    val startY = 0.70f + r.nextFloat() * 0.20f
                    val destId = listOf("kyiv_city", "dnipro", "mykolaiv").random()
                    val dest = regionDefinitions.first { it.first == destId }
                    
                    val angle = atan2(dest.third.second - startY, dest.third.first - startX).toDouble()
                    spawnedTargets.add(
                        AirTarget(
                            id = UUID.randomUUID().toString(),
                            type = ThreatType.SHAHED,
                            x = startX,
                            y = startY,
                            speed = 0.007f + r.nextFloat() * 0.004f,
                            progress = 0f,
                            count = r.nextInt(3, 12),
                            angle = angle,
                            startX = startX,
                            startY = startY,
                            endX = dest.third.first,
                            endY = dest.third.second
                        )
                    )
                }
                _targets.value = spawnedTargets
            }
            "SCENARIO_MISSILE_STRIKE" -> {
                // Almost half country is red (East, Center, North)
                val alertIds = listOf(
                    "chernihiv", "sumy", "kyiv_city", "kyiv_obl", "poltava",
                    "dnipro", "kharkiv", "cherkasy", "kirovohrad", "odesa", "mykolaiv"
                )
                alertIds.forEach {
                    simulatedAlertStartMap[it] = now - r.nextInt(1000 * 60 * 5)
                    simulatedAlertThreatMap[it] = ThreatType.CRUISE_MISSILE
                }

                // Spawns supersonic cruise missiles flying fast from North-East / South-East
                val spawnedTargets = mutableListOf<AirTarget>()
                repeat(5) { i ->
                    val startX = 0.85f + r.nextFloat() * 0.15f
                    val startY = 0.10f + (i * 0.15f)
                    val destId = listOf("kyiv_city", "lviv", "vinnytsia").random()
                    val dest = regionDefinitions.first { it.first == destId }
                    val angle = atan2(dest.third.second - startY, dest.third.first - startX).toDouble()
                    spawnedTargets.add(
                        AirTarget(
                            id = UUID.randomUUID().toString(),
                            type = ThreatType.CRUISE_MISSILE,
                            x = startX,
                            y = startY,
                            speed = 0.018f + r.nextFloat() * 0.010f,
                            progress = 0f,
                            count = r.nextInt(1, 4),
                            angle = angle,
                            startX = startX,
                            startY = startY,
                            endX = dest.third.first,
                            endY = dest.third.second
                        )
                    )
                }
                _targets.value = spawnedTargets
            }
            "SCENARIO_MIG_TAKEOFF" -> {
                // ALL regions turn red immediately!
                regionDefinitions.forEach { (id, _, _) ->
                    simulatedAlertStartMap[id] = now
                    simulatedAlertThreatMap[id] = ThreatType.FIGHTER
                }

                // High speed kinetic threat indicators
                val spawnedTargets = mutableListOf<AirTarget>()
                repeat(4) { i ->
                    val startX = 0.60f + (i * 0.08f)
                    val startY = 0.05f
                    val destId = listOf("kyiv_city", "dnipro", "lviv", "kherson").random()
                    val dest = regionDefinitions.first { it.first == destId }
                    val angle = atan2(dest.third.second - startY, dest.third.first - startX).toDouble()
                    spawnedTargets.add(
                        AirTarget(
                            id = UUID.randomUUID().toString(),
                            type = ThreatType.BALLISTIC,
                            x = startX,
                            y = startY,
                            speed = 0.035f,
                            progress = 0f,
                            count = 1,
                            angle = angle,
                            startX = startX,
                            startY = startY,
                            endX = dest.third.first,
                            endY = dest.third.second
                        )
                    )
                }
                _targets.value = spawnedTargets
            }
        }

        // Send notifications for users whose favorited regions became alert
        simulatedAlertStartMap.keys.forEach { favId ->
            val set = dbSettingsMap[favId]
            if (set != null && set.isNotificationEnabled) {
                repositoryScope.launch {
                    _notifications.emit(
                        VartaAlertNotification(
                            regionId = favId,
                            regionName = set.regionName,
                            isAlertStart = true,
                            threatType = simulatedAlertThreatMap[favId]
                        )
                    )
                }
            }
        }

        updateMergedRegionsState()
    }

    // Persistence options for API customization
    fun getAlertsToken(): String {
        return context.getSharedPreferences("varta_prefs", Context.MODE_PRIVATE)
            .getString("api_token", "") ?: ""
    }

    fun setAlertsToken(token: String) {
        context.getSharedPreferences("varta_prefs", Context.MODE_PRIVATE)
            .edit()
            .putString("api_token", token)
            .apply()
    }

    fun isUsingRealApi(): Boolean {
        return context.getSharedPreferences("varta_prefs", Context.MODE_PRIVATE)
            .getBoolean("use_real_api", false)
    }

    fun setUseRealApi(use: Boolean) {
        context.getSharedPreferences("varta_prefs", Context.MODE_PRIVATE)
            .edit()
            .putBoolean("use_real_api", use)
            .apply()
        
        simulationJob?.cancel()
        realApiJob?.cancel()
        
        repositoryScope.launch {
            if (use) {
                startRealApiLoop()
            } else {
                setScenario("SCENARIO_SHAHED_ATTACK")
                startSimulationLoop()
            }
        }
    }

    fun startRealApiLoop() {
        simulationJob?.cancel()
        realApiJob?.cancel()
        realApiJob = repositoryScope.launch {
            while (true) {
                if (isUsingRealApi()) {
                    fetchRealAlerts()
                }
                delay(12000) // Poll alerts.in.ua every 12 seconds
            }
        }
    }

    private suspend fun fetchRealAlerts() {
        val token = getAlertsToken()
        if (token.isEmpty()) {
            _realApiStatus.value = "ПОМИЛКА: Токен не вказано! Вкажіть його у налаштуваннях"
            return
        }

        try {
            val response = com.example.api.RetrofitClient.alertsService.getActiveAlerts("Bearer $token")
            val activeAlertItems = response.alerts ?: emptyList()
            
            val incomingAlertIds = activeAlertItems.mapNotNull { alert ->
                alert.locationTitle?.let { title ->
                    val matchedId = findRegionIdByTitle(title)
                    matchedId?.let { id ->
                        Pair(id, alert)
                    }
                }
            }.toMap()

            val previousActive = simulatedAlertStartMap.keys.toSet()
            simulatedAlertStartMap.clear()
            simulatedAlertThreatMap.clear()

            incomingAlertIds.forEach { (id, alert) ->
                val startedAtMillis = alert.startedAt?.let { parseIsoDateTime(it) } ?: System.currentTimeMillis()
                simulatedAlertStartMap[id] = startedAtMillis
                
                val type = when (alert.alertType) {
                    "air_raid" -> ThreatType.SHAHED
                    "artillery_shelling" -> ThreatType.FIGHTER
                    "missile_threat" -> ThreatType.CRUISE_MISSILE
                    "ballistic_threat" -> ThreatType.BALLISTIC
                    else -> ThreatType.SHAHED
                }
                simulatedAlertThreatMap[id] = type
                
                if (id !in previousActive) {
                    val name = regionDefinitions.firstOrNull { it.first == id }?.second ?: id
                    _notifications.emit(
                        VartaAlertNotification(
                            regionId = id,
                            regionName = name,
                            isAlertStart = true,
                            threatType = type
                        )
                    )
                }
            }

            previousActive.forEach { id ->
                if (id !in incomingAlertIds.keys) {
                    val name = regionDefinitions.firstOrNull { it.first == id }?.second ?: id
                    _notifications.emit(
                        VartaAlertNotification(
                            regionId = id,
                            regionName = name,
                            isAlertStart = false
                        )
                    )
                }
            }

            // Real-world air alerts might not have coordinates, so spawn matching decorative target vectors
            // on active alert zones to maintain the dimap.live visual tracking feel!
            if (incomingAlertIds.isNotEmpty() && _targets.value.isEmpty()) {
                val r = Random(System.currentTimeMillis())
                val spawned = mutableListOf<AirTarget>()
                incomingAlertIds.keys.take(4).forEach { dstId ->
                    val dest = regionDefinitions.first { it.first == dstId }
                    val startX = 0.95f
                    val startY = 0.20f + r.nextFloat() * 0.60f
                    val angle = atan2(dest.third.second - startY, dest.third.first - startX).toDouble()
                    val threat = simulatedAlertThreatMap[dstId] ?: ThreatType.SHAHED
                    spawned.add(
                        AirTarget(
                            id = UUID.randomUUID().toString(),
                            type = threat,
                            x = startX,
                            y = startY,
                            speed = 0.012f,
                            progress = 0f,
                            count = r.nextInt(1, 3),
                            angle = angle,
                            startX = startX,
                            startY = startY,
                            endX = dest.third.first,
                            endY = dest.third.second
                        )
                    )
                }
                _targets.value = spawned
            }

            // Move targets decorate layer to active alert sources
            val currentTargets = _targets.value
            val updatedDecoTargets = currentTargets.mapNotNull { target ->
                val nextProgress = target.progress + 0.02f
                if (nextProgress >= 1.0f) {
                    null
                } else {
                    val currentX = target.startX + (target.endX - target.startX) * nextProgress
                    val currentY = target.startY + (target.endY - target.startY) * nextProgress
                    val history = target.pathHistory.toMutableList().apply {
                        add(Pair(target.x, target.y))
                        if (size > 15) removeAt(0)
                    }
                    target.copy(
                        x = currentX,
                        y = currentY,
                        progress = nextProgress,
                        pathHistory = history
                    )
                }
            }
            _targets.value = updatedDecoTargets

            updateMergedRegionsState()
            _realApiStatus.value = "АКТИВНО ТРИВОГ (Live): ${incomingAlertIds.size}"
        } catch (e: Exception) {
            e.printStackTrace()
            _realApiStatus.value = "ПОМИЛКА З'ЄДНАННЯ: ${e.localizedMessage ?: "Перевірте мережу або токен"}"
        }
    }

    private fun parseIsoDateTime(isoStr: String): Long {
        return try {
            java.text.SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", java.util.Locale.US).apply {
                timeZone = java.util.TimeZone.getTimeZone("UTC")
            }.parse(isoStr.replace("Z", ""))?.time ?: System.currentTimeMillis()
        } catch (e: Exception) {
            System.currentTimeMillis()
        }
    }

    private fun findRegionIdByTitle(title: String): String? {
        val cleanTitle = title.lowercase()
            .replace("область", "")
            .replace("м.", "")
            .trim()
        
        return when {
            cleanTitle.contains("київ") && !cleanTitle.contains("область") && cleanTitle.trim() == "київ" -> "kyiv_city"
            cleanTitle.contains("київська") -> "kyiv_obl"
            cleanTitle.contains("чернігів") -> "chernihiv"
            cleanTitle.contains("суми") || cleanTitle.contains("сумська") -> "sumy"
            cleanTitle.contains("харків") -> "kharkiv"
            cleanTitle.contains("луганськ") -> "luhansk"
            cleanTitle.contains("донецьк") -> "donetsk"
            cleanTitle.contains("запоріж") -> "zaporizhzhia"
            cleanTitle.contains("херсон") -> "kherson"
            cleanTitle.contains("крим") -> "crimea"
            cleanTitle.contains("миколаїв") -> "mykolaiv"
            cleanTitle.contains("одес") -> "odesa"
            cleanTitle.contains("кіровоград") || cleanTitle.contains("кропивницьк") -> "kirovohrad"
            cleanTitle.contains("полтав") -> "poltava"
            cleanTitle.contains("дніпро") -> "dnipro"
            cleanTitle.contains("черкас") -> "cherkasy"
            cleanTitle.contains("вінниц") -> "vinnytsia"
            cleanTitle.contains("житомир") -> "zhytomyr"
            cleanTitle.contains("рівнен") || cleanTitle.contains("рівне") -> "rivne"
            cleanTitle.contains("волин") || cleanTitle.contains("луцьк") -> "volyn"
            cleanTitle.contains("львів") -> "lviv"
            cleanTitle.contains("закарпат") || cleanTitle.contains("ужгород") -> "zakarpattia"
            cleanTitle.contains("івано-франків") -> "ivano_frankivsk"
            cleanTitle.contains("чернівец") || cleanTitle.contains("чернівці") -> "chernivtsi"
            cleanTitle.contains("терноп") -> "ternopil"
            cleanTitle.contains("хмельницьк") -> "khmelnytskyi"
            else -> null
        }
    }

    private fun startSimulationLoop() {
        simulationJob?.cancel()
        simulationJob = repositoryScope.launch {
            while (true) {
                delay(1200) // Ticks to move targets and simulate flight patterns
                if (activeScenario == "SCENARIO_CLEAR") continue

                val currentTargets = _targets.value
                if (currentTargets.isEmpty() && activeScenario != "SCENARIO_CLEAR") {
                    if (Random.nextFloat() < 0.25f) {
                        spawnRandomMinorThreat()
                    }
                    continue
                }

                val updatedTargets = currentTargets.mapNotNull { target ->
                    val nextProgress = target.progress + 0.02f // slightly slower vectors progression for high-fidelity rendering
                    if (nextProgress >= 1.0f) {
                        val destRegion = regionDefinitions.firstOrNull { it.third.first == target.endX && it.third.second == target.endY }
                        if (destRegion != null) {
                            if (!simulatedAlertStartMap.containsKey(destRegion.first)) {
                                simulatedAlertStartMap[destRegion.first] = System.currentTimeMillis()
                                simulatedAlertThreatMap[destRegion.first] = target.type
                                
                                val set = dbSettingsMap[destRegion.first]
                                if (set != null && set.isNotificationEnabled) {
                                    _notifications.emit(
                                        VartaAlertNotification(
                                            regionId = destRegion.first,
                                            regionName = destRegion.second,
                                            isAlertStart = true,
                                            threatType = target.type
                                        )
                                    )
                                }
                            }
                        }
                        null
                    } else {
                        val currentX = target.startX + (target.endX - target.startX) * nextProgress
                        val currentY = target.startY + (target.endY - target.startY) * nextProgress
                        val history = target.pathHistory.toMutableList().apply {
                            add(Pair(target.x, target.y))
                            if (size > 15) removeAt(0)
                        }
                        target.copy(
                            x = currentX,
                            y = currentY,
                            progress = nextProgress,
                            pathHistory = history
                        )
                    }
                }

                val filteredFinalTargets = updatedTargets.filter { target ->
                    if (Random.nextFloat() < 0.15f) {
                        repositoryScope.launch {
                            val rName = regionDefinitions.minByOrNull {
                                val dx = it.third.first - target.x
                                val dy = it.third.second - target.y
                                dx * dx + dy * dy
                            }?.second ?: "Перехоплення"
                            _notifications.emit(
                                VartaAlertNotification(
                                    regionId = "intercept",
                                    regionName = "$rName: Збито ціль! Air Defense Active 🛡️",
                                    isAlertStart = false,
                                    threatType = target.type
                                )
                            )
                        }
                        false
                    } else {
                        true
                    }
                }

                _targets.value = filteredFinalTargets
                updateMergedRegionsState()
            }
        }
    }

    private suspend fun spawnRandomMinorThreat() {
        val r = Random(System.currentTimeMillis())
        val startX = if (r.nextBoolean()) 0.98f else 0.50f + r.nextFloat() * 0.40f
        val startY = if (r.nextBoolean()) 0.05f else 0.60f + r.nextFloat() * 0.30f
        val destId = regionDefinitions.random().first
        val dest = regionDefinitions.first { it.first == destId }
        val threat = ThreatType.values().random()
        val angle = atan2(dest.third.second - startY, dest.third.first - startX).toDouble()

        val newTarget = AirTarget(
            id = UUID.randomUUID().toString(),
            type = threat,
            x = startX,
            y = startY,
            speed = 0.015f + r.nextFloat() * 0.015f,
            progress = 0f,
            count = r.nextInt(1, 5),
            angle = angle,
            startX = startX,
            startY = startY,
            endX = dest.third.first,
            endY = dest.third.second
        )
        
        _targets.value = listOf(newTarget)
        
        // Activate warning in that starting sector region right away
        val closestSector = regionDefinitions.minByOrNull {
            val dx = it.third.first - startX
            val dy = it.third.second - startY
            dx * dx + dy * dy
        }
        if (closestSector != null && !simulatedAlertStartMap.containsKey(closestSector.first)) {
            simulatedAlertStartMap[closestSector.first] = System.currentTimeMillis()
            simulatedAlertThreatMap[closestSector.first] = threat
            
            val set = dbSettingsMap[closestSector.first]
            if (set != null && set.isNotificationEnabled) {
                _notifications.emit(
                    VartaAlertNotification(
                        regionId = closestSector.first,
                        regionName = set.regionName,
                        isAlertStart = true,
                        threatType = threat
                    )
                )
            }
        }
        
        updateMergedRegionsState()
    }
}
