package com.example.ui

import android.content.Context
import android.content.Intent
import android.media.ToneGenerator
import android.media.AudioManager
import android.os.Build
import android.os.Vibrator
import android.os.VibrationEffect
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.Region
import com.example.data.AirTarget
import com.example.data.ThreatType
import com.example.data.VartaAlertNotification
import com.example.ui.theme.*
import kotlinx.coroutines.flow.collectLatest
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.max
import kotlin.math.min

@Composable
fun VartaDashboard(
    viewModel: VartaViewModel,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val regions by viewModel.regions.collectAsState()
    val targets by viewModel.targets.collectAsState()
    val stats by viewModel.defenseStats.collectAsState()
    val activeScenario by viewModel.currentScenario.collectAsState()

    var searchQuery by remember { mutableStateOf("") }
    var selectedFilterAlertOnly by remember { mutableStateOf(false) }

    val snackbarHostState = remember { SnackbarHostState() }
    var activeOverlayNotification by remember { mutableStateOf<VartaAlertNotification?>(null) }

    val neighborEdges = remember {
        listOf(
            "volyn" to "rivne", "volyn" to "lviv",
            "rivne" to "zhytomyr", "rivne" to "khmelnytskyi", "rivne" to "ternopil",
            "lviv" to "ternopil", "lviv" to "ivano_frankivsk", "lviv" to "zakarpattia",
            "zakarpattia" to "ivano_frankivsk",
            "ivano_frankivsk" to "ternopil", "ivano_frankivsk" to "chernivtsi",
            "chernivtsi" to "khmelnytskyi", "ternopil" to "khmelnytskyi",
            "khmelnytskyi" to "vinnytsia", "khmelnytskyi" to "zhytomyr",
            "zhytomyr" to "kyiv_obl", "zhytomyr" to "vinnytsia",
            "vinnytsia" to "kirovohrad", "vinnytsia" to "odesa",
            "kyiv_obl" to "kyiv_city", "kyiv_obl" to "chernihiv", "kyiv_obl" to "cherkasy", "kyiv_obl" to "poltava",
            "chernihiv" to "sumy", "chernihiv" to "poltava",
            "sumy" to "kharkiv", "sumy" to "poltava",
            "poltava" to "kharkiv", "poltava" to "dnipro", "poltava" to "kirovohrad",
            "cherkasy" to "kirovohrad", "kirovohrad" to "dnipro", "kirovohrad" to "mykolaiv",
            "odesa" to "mykolaiv", "mykolaiv" to "kherson",
            "dnipro" to "kharkiv", "dnipro" to "donetsk", "dnipro" to "zaporizhzhia",
            "kherson" to "zaporizhzhia", "kherson" to "crimea",
            "zaporizhzhia" to "donetsk", "donetsk" to "luhansk",
            "kharkiv" to "luhansk", "kharkiv" to "donetsk"
        )
    }

    fun playNotificationTone(isStart: Boolean) {
        try {
            val type = if (isStart) ToneGenerator.TONE_CDMA_EMERGENCY_RINGBACK else ToneGenerator.TONE_CDMA_CONFIRM
            val toneGen = ToneGenerator(AudioManager.STREAM_ALARM, 85)
            toneGen.startTone(type, 700)
            
            val vibrator = context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            if (vibrator != null && vibrator.hasVibrator()) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    val effect = if (isStart) {
                        VibrationEffect.createWaveform(longArrayOf(0, 300, 200, 300), intArrayOf(0, 255, 0, 255), -1)
                    } else {
                        VibrationEffect.createOneShot(200, VibrationEffect.DEFAULT_AMPLITUDE)
                    }
                    vibrator.vibrate(effect)
                } else {
                    @Suppress("DEPRECATION")
                    vibrator.vibrate(400)
                }
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    LaunchedEffect(key1 = true) {
        viewModel.notificationEvents.collectLatest { event ->
            activeOverlayNotification = event
            playNotificationTone(event.isAlertStart)
            try {
                val intent = Intent("com.example.UPDATE_WIDGET").apply {
                    setPackage(context.packageName)
                }
                context.sendBroadcast(intent)
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }

    LaunchedEffect(key1 = activeOverlayNotification) {
        if (activeOverlayNotification != null) {
            kotlinx.coroutines.delay(4500)
            activeOverlayNotification = null
        }
    }

    Scaffold(
        modifier = modifier
            .fillMaxSize()
            .background(SolidBlack),
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .background(SolidBlack)
                .verticalScroll(rememberScrollState())
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(130.dp)
            ) {
                Image(
                    painter = painterResource(id = R.drawable.img_tactical_radar_hud),
                    contentDescription = "Radar HUD Display",
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(Color.Transparent, SolidBlack.copy(alpha = 0.95f))
                            )
                        )
                )

                Column(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(horizontal = 16.dp, vertical = 8.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val infiniteTransition = rememberInfiniteTransition(label = "Blink")
                        val blinkAlpha by infiniteTransition.animateFloat(
                            initialValue = 0.2f,
                            targetValue = 1.0f,
                            animationSpec = infiniteRepeatable(
                                animation = tween(1000, easing = LinearEasing),
                                repeatMode = RepeatMode.Reverse
                            ),
                            label = "Alpha"
                        )

                        Box(
                            modifier = Modifier
                                .size(10.dp)
                                .clip(RoundedCornerShape(5.dp))
                                .background(AlertRed.copy(alpha = blinkAlpha))
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "СИСТЕМА МИТТЄВОГО ОПОВІЩЕННЯ • LIVE",
                            color = AlertRed,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace,
                            letterSpacing = 1.sp
                        )
                    }
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = "ВАРТА ПОВІТРЯ",
                        color = Color.White,
                        fontSize = 28.sp,
                        fontWeight = FontWeight.Black,
                        fontFamily = FontFamily.SansSerif
                    )
                }

                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(16.dp)
                        .background(PanelDark.copy(alpha = 0.85f), RoundedCornerShape(8.dp))
                        .border(1.dp, SonarCyan.copy(alpha = 0.3f), RoundedCornerShape(8.dp))
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                ) {
                    Text(
                        text = stats.airDefenseStatusUk,
                        color = if (stats.regionsWithAlertCount > 0) AlertRed else RadarGreen,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace
                    )
                }
            }

            AnimatedVisibility(
                visible = activeOverlayNotification != null,
                enter = fadeIn() + slideInVertically(),
                exit = fadeOut() + slideOutVertically(),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp)
            ) {
                activeOverlayNotification?.let { notif ->
                    val isIntercept = notif.regionId == "intercept"
                    val bannerBgColor = when {
                        isIntercept -> RadarGreen.copy(alpha = 0.15f)
                        notif.isAlertStart -> AlertRed.copy(alpha = 0.15f)
                        else -> SonarCyan.copy(alpha = 0.15f)
                    }
                    val bannerBorderColor = when {
                        isIntercept -> RadarGreen
                        notif.isAlertStart -> AlertRed
                        else -> SonarCyan
                    }
                    val badgeLabel = when {
                        isIntercept -> "ЗБИТО ЦІЛЬ 🛡️"
                        notif.isAlertStart -> "ПОЧАТОК ТРИВОГИ 🚨"
                        else -> "ВІДБІЙ ТРИВОГИ 🟢"
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(bannerBgColor, RoundedCornerShape(12.dp))
                            .border(1.5.dp, bannerBorderColor.copy(alpha = 0.8f), RoundedCornerShape(12.dp))
                            .padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (notif.isAlertStart) "🚨" else "🛡️",
                            fontSize = 28.sp,
                            modifier = Modifier.padding(end = 12.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = badgeLabel,
                                color = bannerBorderColor,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = FontFamily.Monospace,
                                letterSpacing = 1.sp
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = if (isIntercept) notif.regionName else "${notif.regionName}: ${if (notif.isAlertStart) "Негайно пройдіть в укриття!" else "Загрозу ліквідовано. Безпечне небо."}",
                                color = Color.White,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            if (notif.isAlertStart && notif.threatType != null) {
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = "Тип загрози: ${notif.threatType.labelUk} (${notif.threatType.ukDef})",
                                    color = WarningOrange,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
            }

            var isSettingsExpanded by remember { mutableStateOf(false) }
            val realApiStatus by viewModel.realApiStatus.collectAsState()
            val initialToken = remember { viewModel.getAlertsToken() }
            var apiTokenInput by remember { mutableStateOf(initialToken) }
            var isUsingRealApi by remember { mutableStateOf(viewModel.isUsingRealApi()) }

            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                colors = CardDefaults.cardColors(containerColor = PanelDark),
                border = BorderStroke(1.dp, GlassWhite)
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = "ДЖЕРЕЛО ТАКТИЧНИХ ДАНИХ",
                                color = Color.White,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = FontFamily.Monospace,
                                letterSpacing = 0.5.sp
                            )
                            Text(
                                text = if (isUsingRealApi) "Live API: alerts.in.ua" else "Режим симуляції (Автономний)",
                                color = if (isUsingRealApi) RadarGreen else WarningOrange,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }
                        
                        Button(
                            onClick = { isSettingsExpanded = !isSettingsExpanded },
                            colors = ButtonDefaults.buttonColors(containerColor = SonarCyan.copy(alpha = 0.15f)),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                            modifier = Modifier.height(32.dp)
                        ) {
                            Text(
                                text = if (isSettingsExpanded) "Згорнути 🔼" else "Налаштувати ⚙️",
                                color = SonarCyan,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    if (isSettingsExpanded) {
                        Spacer(modifier = Modifier.height(12.dp))
                        
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "Отримувати тривоги в реальному часі",
                                color = Color.LightGray,
                                fontSize = 12.sp
                            )
                            Switch(
                                checked = isUsingRealApi,
                                onCheckedChange = { checked ->
                                    isUsingRealApi = checked
                                    viewModel.setUseRealApi(checked)
                                },
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = RadarGreen,
                                    checkedTrackColor = RadarGreen.copy(alpha = 0.3f),
                                    uncheckedThumbColor = Color.Gray,
                                    uncheckedTrackColor = Color.DarkGray
                                )
                            )
                        }

                        if (isUsingRealApi) {
                            Spacer(modifier = Modifier.height(10.dp))
                            Text(
                                text = "API Token з alerts.in.ua:",
                                color = Color.LightGray,
                                fontSize = 11.sp,
                                fontFamily = FontFamily.Monospace
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                TextField(
                                    value = apiTokenInput,
                                    onValueChange = { apiTokenInput = it },
                                    modifier = Modifier.weight(1f),
                                    placeholder = { 
                                        Text("Вставте ваш API токен тут...", color = Color.Gray, fontSize = 11.sp) 
                                    },
                                    singleLine = true,
                                    textStyle = TextStyle(color = Color.White, fontSize = 12.sp, fontFamily = FontFamily.Monospace),
                                    colors = TextFieldDefaults.colors(
                                        focusedContainerColor = Color.Black.copy(alpha = 0.5f),
                                        unfocusedContainerColor = Color.Black.copy(alpha = 0.3f),
                                        focusedIndicatorColor = SonarCyan,
                                        unfocusedIndicatorColor = Color.Gray
                                    )
                                )
                                Button(
                                    onClick = {
                                        viewModel.saveAlertsToken(apiTokenInput)
                                        viewModel.setUseRealApi(true)
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = RadarGreen.copy(alpha = 0.3f))
                                ) {
                                    Text("Зберегти", color = RadarGreen, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                            
                            realApiStatus?.let { status ->
                                Spacer(modifier = Modifier.height(8.dp))
                                Text(
                                    text = status,
                                    color = if (status.contains("ПОМИЛКА") || status.contains("ПОМИЛКОЮ")) AlertRed else RadarGreen,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    fontFamily = FontFamily.Monospace
                                )
                            }
                            
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = "Отримати безкоштовний токен можна на сайті alerts.in.ua для розробників та IoT пристроїв.",
                                color = Color.Gray,
                                fontSize = 9.sp,
                                lineHeight = 12.sp
                            )
                        }
                    }
                }
            }

            Text(
                text = "СТАТИСТИКА ПОВІТРЯНИХ ЦІЛЕЙ У ПРОСТОРІ",
                color = MutedSlate,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace,
                modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 4.dp),
                letterSpacing = 1.sp
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ThreatStatCard(
                    title = "UAV «Shahed»",
                    count = stats.activeShahedsCount,
                    accentColor = WarningOrange,
                    descr = "Рій дронів",
                    symbol = "🛸",
                    modifier = Modifier.weight(1f)
                )

                ThreatStatCard(
                    title = "Крилаті ракети",
                    count = stats.activeMissilesCount,
                    accentColor = AlertRed,
                    descr = "Калібр / Х-101",
                    symbol = "🚀",
                    modifier = Modifier.weight(1f)
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ThreatStatCard(
                    title = "Балістика",
                    count = stats.activeBallisticsCount,
                    accentColor = Color(0xFFE040FB),
                    descr = "Іскандер / Кнжл",
                    symbol = "⚡",
                    modifier = Modifier.weight(1f)
                )

                ThreatStatCard(
                    title = "Загроза МіГ/Ту",
                    count = stats.activeAviationCount,
                    accentColor = SonarCyan,
                    descr = "Страт. авіація",
                    symbol = "✈️",
                    modifier = Modifier.weight(1f)
                )
            }

            Spacer(modifier = Modifier.height(16.dp))
            Text(
                text = "ІНТЕРАКТИВНИЙ ТАКТИЧНИЙ ЕКРАН СПОСТЕРЕЖЕННЯ",
                color = MutedSlate,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace,
                modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 4.dp),
                letterSpacing = 0.5.sp
            )

            Text(
                text = "Натисніть на область для ручного оголошення або відбою сирени. Процедура тестується в реальному часі.",
                color = MutedSlate.copy(alpha = 0.7f),
                fontSize = 11.sp,
                modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 12.dp)
            )

            VartaRadarMapCanvas(
                regions = regions,
                targets = targets,
                neighborEdges = neighborEdges,
                onTapRegion = { regId ->
                    viewModel.tapRegionAlert(regId)
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(300.dp)
                    .padding(horizontal = 16.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .border(1.5.dp, SonarCyan.copy(alpha = 0.3f), RoundedCornerShape(16.dp))
            )

            if (targets.isNotEmpty()) {
                Spacer(modifier = Modifier.height(16.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "ТАБЛО АКТИВНИХ ЦІЛЕЙ (dimap.live style)",
                        color = MutedSlate,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace,
                        letterSpacing = 0.5.sp
                    )
                    
                    Box(
                        modifier = Modifier
                            .background(WarningOrange.copy(alpha = 0.12f), RoundedCornerShape(4.dp))
                            .border(1.dp, WarningOrange.copy(alpha = 0.3f), RoundedCornerShape(4.dp))
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = "АКТИВНО: ${targets.size}",
                            color = WarningOrange,
                            fontSize = 8.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace
                        )
                    }
                }

                LazyRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp),
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(targets) { target ->
                        Card(
                            modifier = Modifier
                                .width(190.dp)
                                .border(1.dp, target.type.accentColorState().copy(alpha = 0.35f), RoundedCornerShape(10.dp)),
                            colors = CardDefaults.cardColors(containerColor = PanelDark),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Column(modifier = Modifier.padding(10.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    val badgeLabel = when (target.type) {
                                        ThreatType.SHAHED -> "BPL-SH"
                                        ThreatType.CRUISE_MISSILE -> "MS-CR"
                                        ThreatType.BALLISTIC -> "MS-BL"
                                        ThreatType.FIGHTER -> "AV-ST"
                                    }
                                    
                                    Box(
                                        modifier = Modifier
                                            .background(target.type.accentColorState().copy(alpha = 0.15f), RoundedCornerShape(4.dp))
                                            .padding(horizontal = 4.dp, vertical = 2.dp)
                                    ) {
                                        Text(
                                            text = badgeLabel,
                                            color = target.type.accentColorState(),
                                            fontSize = 9.sp,
                                            fontWeight = FontWeight.Bold,
                                            fontFamily = FontFamily.Monospace
                                        )
                                    }
                                    
                                    Text(
                                        text = "Ціль #${target.id.take(4).uppercase()}",
                                        color = Color.LightGray,
                                        fontSize = 10.sp,
                                        fontFamily = FontFamily.Monospace
                                    )
                                }
                                
                                Spacer(modifier = Modifier.height(8.dp))
                                Text(
                                    text = target.type.labelUk,
                                    color = Color.White,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = target.type.ukDef,
                                    color = Color.Gray,
                                    fontSize = 10.sp
                                )
                                
                                Divider(
                                    modifier = Modifier.padding(vertical = 8.dp),
                                    color = Color.White.copy(alpha = 0.08f)
                                )
                                
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column {
                                        Text("ШВИДКІСТЬ", color = MutedSlate, fontSize = 8.sp, fontFamily = FontFamily.Monospace)
                                        Text("${target.currentSpeedKmh} км/г", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                    }
                                    Column(horizontalAlignment = Alignment.End) {
                                        Text("ВИСОТА", color = MutedSlate, fontSize = 8.sp, fontFamily = FontFamily.Monospace)
                                        Text("${target.altitudeMeters} м", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                    }
                                }
                                
                                Spacer(modifier = Modifier.height(4.dp))
                                val progressPercent = (target.progress * 100).toInt()
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text("ПРОГРЕС ПОЛЬОТУ", color = MutedSlate, fontSize = 8.sp, fontFamily = FontFamily.Monospace)
                                    Text("$progressPercent%", color = target.type.accentColorState(), fontSize = 10.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace)
                                }
                                LinearProgressIndicator(
                                    progress = { target.progress },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(3.dp)
                                        .padding(top = 2.dp),
                                    color = target.type.accentColorState(),
                                    trackColor = Color.White.copy(alpha = 0.05f)
                                )
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
            Text(
                text = "КЕРУВАННЯ СЦЕНАРІЯМИ МОДЕЛЮВАННЯ НАПАДУ",
                color = MutedSlate,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                letterSpacing = 0.5.sp
            )

            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                colors = CardDefaults.cardColors(containerColor = PanelDark),
                border = BorderStroke(1.dp, GlassWhite)
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Text(
                        text = "Активна симуляція бою: $activeScenario",
                        color = WarningOrange,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace
                    )
                    Spacer(modifier = Modifier.height(10.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        ScenarioButton(
                            label = "Чисте небо",
                            isActive = activeScenario == "Все спокійно",
                            icon = "🛡️",
                            onClick = { viewModel.triggerScenario("SCENARIO_CLEAR") },
                            modifier = Modifier.weight(1f)
                        )
                        ScenarioButton(
                            label = "Удар БпЛА",
                            isActive = activeScenario == "Рій Шахедів БпЛА",
                            icon = "🛸",
                            onClick = { viewModel.triggerScenario("SCENARIO_SHAHED_ATTACK") },
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        ScenarioButton(
                            label = "Ракетний удар",
                            isActive = activeScenario == "Ракетна загроза",
                            icon = "🚀",
                            onClick = { viewModel.triggerScenario("SCENARIO_MISSILE_STRIKE") },
                            modifier = Modifier.weight(1f)
                        )
                        ScenarioButton(
                            label = "Зліт МіГ-31К",
                            isActive = activeScenario == "Зліт носіїв МіГ-31К",
                            icon = "✈️",
                            onClick = { viewModel.triggerScenario("SCENARIO_MIG_TAKEOFF") },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
            Text(
                text = "ПРЕВ'Ю ВІДЖЕТА ДОМАШНЬОГО ЕКРАНУ",
                color = MutedSlate,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                letterSpacing = 0.5.sp
            )

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color(0xFF1E2129))
                    .border(1.dp, Color.White.copy(alpha = 0.1f), RoundedCornerShape(12.dp))
                    .padding(14.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.img_app_icon),
                        contentDescription = "Widget preview brand icon",
                        modifier = Modifier
                            .size(38.dp)
                            .clip(RoundedCornerShape(8.dp)),
                        contentScale = ContentScale.Crop
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "ВАРТА ПОДРОБИЦІ",
                                color = AlertRed,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = FontFamily.Monospace
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Box(
                                modifier = Modifier
                                    .size(6.dp)
                                    .clip(RoundedCornerShape(3.dp))
                                    .background(if (stats.regionsWithAlertCount > 0) AlertRed else RadarGreen)
                            )
                        }
                        Text(
                            text = if (stats.regionsWithAlertCount > 0) "ПОВІТРЯНА ТРИВОГА 🚨" else "НЕБО ЧИСТЕ 🛡️",
                            color = if (stats.regionsWithAlertCount > 0) Color.White else RadarGreen,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = if (stats.regionsWithAlertCount > 0) "Активно тривог: ${stats.regionsWithAlertCount} областей" else "Усі області в безпеці",
                            color = MutedSlate,
                            fontSize = 11.sp
                        )
                    }

                    Box(
                        modifier = Modifier
                            .background(Color.White.copy(alpha = 0.05f), RoundedCornerShape(4.dp))
                            .border(1.dp, Color.White.copy(alpha = 0.15f), RoundedCornerShape(4.dp))
                            .padding(horizontal = 6.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = "2x1 WIDGET",
                            color = Color.LightGray,
                            fontSize = 8.sp,
                            fontFamily = FontFamily.Monospace
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "РЕГІОНИ УКРАЇНИ ТА ПІДПИСКИ",
                    color = MutedSlate,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace,
                    letterSpacing = 0.5.sp
                )

                Row(
                    modifier = Modifier.clickable {
                        selectedFilterAlertOnly = !selectedFilterAlertOnly
                    },
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(if (selectedFilterAlertOnly) AlertRed else MutedSlate)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = "Тільки тривоги",
                        color = if (selectedFilterAlertOnly) Color.White else MutedSlate,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp)
                    .testTag("search_regions_field"),
                placeholder = { Text("Пошук області...", color = MutedSlate.copy(alpha = 0.6f)) },
                textStyle = LocalTextStyle.current.copy(color = Color.White, fontSize = 14.sp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = SonarCyan,
                    unfocusedBorderColor = Color.White.copy(alpha = 0.15f),
                    focusedContainerColor = PanelDark,
                    unfocusedContainerColor = PanelDark
                ),
                singleLine = true,
                shape = RoundedCornerShape(10.dp)
            )

            val filteredRegions = remember(regions, searchQuery, selectedFilterAlertOnly) {
                regions.filter { reg ->
                    val matchesSearch = reg.name.contains(searchQuery, ignoreCase = true)
                    val matchesFilter = !selectedFilterAlertOnly || reg.isActiveAlert
                    matchesSearch && matchesFilter
                }.sortedWith(
                    compareByDescending<Region> { it.isActiveAlert }.thenBy { it.name }
                )
            }

            if (filteredRegions.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(32.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("🛸", fontSize = 28.sp)
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Областей за фільтрами не знайдено",
                            color = MutedSlate,
                            fontSize = 13.sp
                        )
                    }
                }
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    filteredRegions.forEach { region ->
                        RegionListTile(
                            region = region,
                            onToggleSub = { viewModel.toggleNotificationPreference(region.id) },
                            onToggleAlertStub = { viewModel.tapRegionAlert(region.id) }
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(24.dp))
        }
    }
}

@Composable
fun VartaRadarMapCanvas(
    regions: List<Region>,
    targets: List<AirTarget>,
    neighborEdges: List<Pair<String, String>>,
    onTapRegion: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val radarSweepAngle = rememberInfiniteTransition(label = "RadarSweep").animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(5000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "radarSweepAngle"
    )

    val pulsarSignal = rememberInfiniteTransition(label = "Pulse").animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(2200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "pulsarSignal"
    )

    BoxWithConstraints(
        modifier = modifier
            .background(SolidBlack)
    ) {
        val width = constraints.maxWidth.toFloat()
        val height = constraints.maxHeight.toFloat()

        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(regions) {
                    detectTapGestures { offset ->
                        val tapX = offset.x / width
                        val tapY = offset.y / height

                        val clickedRegion = regions.minByOrNull {
                            val dx = it.mapX - tapX
                            val dy = it.mapY - tapY
                            dx * dx + dy * dy
                        }

                        if (clickedRegion != null) {
                            val dist = sqrt(
                                (clickedRegion.mapX - tapX)
                                    .toDouble()
                                    .pow(2) + (clickedRegion.mapY - tapY)
                                    .toDouble()
                                    .pow(2)
                            )
                            if (dist < 0.09) {
                                onTapRegion(clickedRegion.id)
                            }
                        }
                    }
                }
        ) {
            val columns = 12
            val rows = 8
            val dx = size.width / columns
            val dy = size.height / rows

            for (i in 1 until columns) {
                drawLine(
                    color = SonarCyan.copy(alpha = 0.03f),
                    start = Offset(i * dx, 0f),
                    end = Offset(i * dx, size.height),
                    strokeWidth = 1f
                )
            }
            for (j in 1 until rows) {
                drawLine(
                    color = SonarCyan.copy(alpha = 0.03f),
                    start = Offset(0f, j * dy),
                    end = Offset(size.width, j * dy),
                    strokeWidth = 1f
                )
            }

            val centerX = size.width / 2f
            val centerY = size.height / 2f
            drawCircle(
                color = SonarCyan.copy(alpha = 0.02f),
                center = Offset(centerX, centerY),
                radius = size.width * 0.15f,
                style = Stroke(width = 1f)
            )
            drawCircle(
                color = SonarCyan.copy(alpha = 0.02f),
                center = Offset(centerX, centerY),
                radius = size.width * 0.30f,
                style = Stroke(width = 1f)
            )
            drawCircle(
                color = SonarCyan.copy(alpha = 0.02f),
                center = Offset(centerX, centerY),
                radius = size.width * 0.45f,
                style = Stroke(width = 1f)
            )

            val regionsMap = regions.associateBy { it.id }
            neighborEdges.forEach { (aId, bId) ->
                val regA = regionsMap[aId]
                val regC = regionsMap[bId]
                
                if (regA != null && regC != null) {
                    val posA = Offset(regA.mapX * size.width, regA.mapY * size.height)
                    val posC = Offset(regC.mapX * size.width, regC.mapY * size.height)

                    val linkColor = when {
                        regA.isActiveAlert && regC.isActiveAlert -> AlertRed.copy(alpha = 0.35f)
                        regA.isActiveAlert || regC.isActiveAlert -> WarningOrange.copy(alpha = 0.25f)
                        else -> SonarCyan.copy(alpha = 0.08f)
                    }
                    val linkWidth = if (regA.isActiveAlert || regC.isActiveAlert) 2.5f else 1.2f

                    drawLine(
                        color = linkColor,
                        start = posA,
                        end = posC,
                        strokeWidth = linkWidth
                    )
                }
            }

            regions.forEach { reg ->
                val nodeX = reg.mapX * size.width
                val nodeY = reg.mapY * size.height

                if (reg.isActiveAlert) {
                    val outerRadius = 25.dp.toPx() * pulsarSignal.value
                    val alertAlpha = 0.5f * (1f - pulsarSignal.value)
                    
                    drawCircle(
                        color = AlertRed.copy(alpha = alertAlpha),
                        center = Offset(nodeX, nodeY),
                        radius = outerRadius,
                        style = Stroke(width = 2.dp.toPx())
                    )

                    drawCircle(
                        color = AlertRed.copy(alpha = 0.10f),
                        center = Offset(nodeX, nodeY),
                        radius = 12.dp.toPx()
                    )
                }
            }

            val rad = max(size.width, size.height)
            val angleRad = Math.toRadians(radarSweepAngle.value.toDouble())
            val targetSweepX = centerX + rad * cos(angleRad).toFloat()
            val targetSweepY = centerY + rad * sin(angleRad).toFloat()

            drawLine(
                color = SonarCyan.copy(alpha = 0.12f),
                start = Offset(centerX, centerY),
                end = Offset(targetSweepX, targetSweepY),
                strokeWidth = 2.dp.toPx()
            )

            regions.forEach { reg ->
                val nodeX = reg.mapX * size.width
                val nodeY = reg.mapY * size.height

                val nodeBaseColor = when {
                    reg.isActiveAlert && reg.isCritical -> AlertRed
                    reg.isActiveAlert -> WarningOrange
                    else -> RadarGreen.copy(alpha = 0.8f)
                }

                drawCircle(
                    color = nodeBaseColor,
                    center = Offset(nodeX, nodeY),
                    radius = if (reg.isActiveAlert) 5.dp.toPx() else 3.5f.dp.toPx()
                )

                if (reg.isActiveAlert) {
                    drawCircle(
                        color = Color.White.copy(alpha = 0.4f),
                        center = Offset(nodeX, nodeY),
                        radius = 2.dp.toPx()
                    )
                }
            }

            targets.forEach { target ->
                val tx = target.x * size.width
                val ty = target.y * size.height
                val tSize = 7.dp.toPx()

                val dx = cos(target.angle).toFloat()
                val dy = sin(target.angle).toFloat()

                // Draw historic flight trajectory trail lines (dimap.live style)
                if (target.pathHistory.isNotEmpty()) {
                    val pathPoints = target.pathHistory
                    for (idx in 0 until pathPoints.size - 1) {
                        val p1 = pathPoints[idx]
                        val p2 = pathPoints[idx + 1]
                        val alpha = (idx.toFloat() / pathPoints.size) * 0.45f
                        drawLine(
                            color = target.type.accentColorState().copy(alpha = alpha),
                            start = Offset(p1.first * size.width, p1.second * size.height),
                            end = Offset(p2.first * size.width, p2.second * size.height),
                            strokeWidth = 2.dp.toPx()
                        )
                    }
                    val lastPoint = pathPoints.last()
                    drawLine(
                        color = target.type.accentColorState().copy(alpha = 0.5f),
                        start = Offset(lastPoint.first * size.width, lastPoint.second * size.height),
                        end = Offset(tx, ty),
                        strokeWidth = 2.dp.toPx()
                    )
                }

                drawLine(
                    color = target.type.accentColorState().copy(alpha = 0.35f),
                    start = Offset(tx, ty),
                    end = Offset(tx - dx * 28.dp.toPx(), ty - dy * 28.dp.toPx()),
                    strokeWidth = 2.dp.toPx()
                )

                val path = Path().apply {
                    moveTo(tx + dx * tSize, ty + dy * tSize)
                    lineTo(tx - dy * (tSize * 0.6f) - dx * (tSize * 0.8f), ty + dx * (tSize * 0.6f) - dy * (tSize * 0.8f))
                    lineTo(tx + dy * (tSize * 0.6f) - dx * (tSize * 0.8f), ty - dx * (tSize * 0.6f) - dy * (tSize * 0.8f))
                    close()
                }

                drawPath(
                    path = path,
                    color = target.type.accentColorState()
                )

                drawCircle(
                    color = target.type.accentColorState().copy(alpha = 0.4f),
                    center = Offset(tx, ty),
                    radius = (tSize * 1.5f),
                    style = Stroke(width = 1f)
                )
            }
        }

        regions.forEach { reg ->
            val matchesFilter = reg.isActiveAlert || reg.id in listOf("kyiv_city", "lviv", "kharkiv", "odesa", "dnipro")
            if (matchesFilter) {
                val nodeX = reg.mapX * width
                val nodeY = reg.mapY * height

                Box(
                    modifier = Modifier
                        .offset(
                            x = (nodeX / LocalContext.current.resources.displayMetrics.density).dp - 30.dp,
                            y = (nodeY / LocalContext.current.resources.displayMetrics.density).dp - 24.dp
                        )
                        .background(SolidBlack.copy(alpha = 0.75f), RoundedCornerShape(4.dp))
                        .padding(horizontal = 4.dp, vertical = 2.dp)
                ) {
                    val labelColor = if (reg.isActiveAlert) WarningOrange else Color.LightGray
                    val boldWeight = if (reg.isActiveAlert) FontWeight.Bold else FontWeight.Normal
                    val alertText = if (reg.isActiveAlert && reg.estimatedMinutesRemaining != null) {
                        " ~${reg.estimatedMinutesRemaining}хв"
                    } else ""

                    Text(
                        text = "${reg.name.substringBefore(" область")}$alertText",
                        color = labelColor,
                        fontSize = 8.sp,
                        fontWeight = boldWeight,
                        fontFamily = FontFamily.Monospace,
                        textAlign = TextAlign.Center,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

private fun ThreatType.accentColorState(): Color = when (this) {
    ThreatType.SHAHED -> WarningOrange
    ThreatType.CRUISE_MISSILE -> AlertRed
    ThreatType.BALLISTIC -> Color(0xFFE040FB)
    ThreatType.FIGHTER -> SonarCyan
}

@Composable
fun RegionListTile(
    region: Region,
    onToggleSub: () -> Unit,
    onToggleAlertStub: () -> Unit
) {
    val tileBg = if (region.isActiveAlert) {
        AlertRed.copy(alpha = 0.08f)
    } else {
        PanelDark
    }
    val tileBorder = if (region.isActiveAlert) {
        BorderStroke(1.dp, AlertRed.copy(alpha = 0.4f))
    } else {
        BorderStroke(1.dp, Color.White.copy(alpha = 0.05f))
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("region_item_${region.id}"),
        colors = CardDefaults.cardColors(containerColor = tileBg),
        border = tileBorder
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(10.dp)
                    .clip(RoundedCornerShape(5.dp))
                    .background(if (region.isActiveAlert) AlertRed else RadarGreen)
            )
            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = region.name,
                    color = Color.White,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.height(2.dp))
                if (region.isActiveAlert) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = "🔴 ТРИВОГА • ${region.threatType?.labelUk ?: "Невідоме"}",
                            color = AlertRed,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        if (region.estimatedMinutesRemaining != null) {
                            Text(
                                text = "⏱️ Залишилось: ~${region.estimatedMinutesRemaining} хв",
                                color = WarningOrange,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                } else {
                    Text(
                        text = "🟢 БЕЗПЕЧНО • Середня тривалість: ${region.estimatedDurationMinutes} хв",
                        color = RadarGreen,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Normal
                    )
                }
            }

            OutlinedButton(
                onClick = onToggleAlertStub,
                modifier = Modifier
                    .padding(end = 8.dp)
                    .height(34.dp),
                shape = RoundedCornerShape(8.dp),
                contentPadding = PaddingValues(horizontal = 10.dp),
                colors = ButtonDefaults.outlinedButtonColors(
                    contentColor = if (region.isActiveAlert) RadarGreen else AlertRed
                ),
                border = BorderStroke(1.dp, if (region.isActiveAlert) RadarGreen.copy(alpha = 0.3f) else AlertRed.copy(alpha = 0.3f))
            ) {
                Text(
                    text = if (region.isActiveAlert) "Відбій" else "Сирена",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold
                )
            }

            IconButton(
                onClick = onToggleSub,
                modifier = Modifier.size(38.dp)
            ) {
                Text(
                    text = if (region.isNotificationEnabled) "🔔" else "🔕",
                    fontSize = 18.sp
                )
            }
        }
    }
}

@Composable
fun ThreatStatCard(
    title: String,
    count: Int,
    accentColor: Color,
    descr: String,
    symbol: String,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier,
        colors = CardDefaults.cardColors(containerColor = PanelDark),
        border = BorderStroke(1.dp, if (count > 0) accentColor.copy(alpha = 0.5f) else Color.White.copy(alpha = 0.05f))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column {
                Text(
                    text = title,
                    color = MutedSlate,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = count.toString(),
                    color = if (count > 0) accentColor else Color.White,
                    fontSize = 26.sp,
                    fontWeight = FontWeight.Black
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = descr,
                    color = MutedSlate.copy(alpha = 0.6f),
                    fontSize = 9.sp
                )
            }

            Text(
                text = symbol,
                fontSize = 28.sp,
                modifier = Modifier.drawBehind {
                    if (count > 0) {
                        drawCircle(
                            color = accentColor.copy(alpha = 0.15f),
                            radius = size.width * 0.75f
                        )
                    }
                }
            )
        }
    }
}

@Composable
fun ScenarioButton(
    label: String,
    isActive: Boolean,
    icon: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val bg = if (isActive) SonarCyan.copy(alpha = 0.15f) else PanelDark
    val border = if (isActive) {
        BorderStroke(1.5.dp, SonarCyan)
    } else {
        BorderStroke(1.dp, Color.White.copy(alpha = 0.08f))
    }

    OutlinedButton(
        onClick = onClick,
        modifier = modifier.height(44.dp),
        shape = RoundedCornerShape(8.dp),
        colors = ButtonDefaults.outlinedButtonColors(
            containerColor = bg,
            contentColor = if (isActive) SonarCyan else Color.White
        ),
        border = border,
        contentPadding = PaddingValues(horizontal = 8.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(text = icon, fontSize = 14.sp)
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = label,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1
            )
        }
    }
}
