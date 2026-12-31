package com.yuva.attendance.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.yuva.attendance.data.model.AttendanceRecord
import com.yuva.attendance.data.model.Holiday
import com.yuva.attendance.data.model.OrgSettings
import com.yuva.attendance.data.model.UserProfile
import com.yuva.attendance.ui.components.EmptyStateCard
import com.yuva.attendance.ui.components.MetricCard
import com.yuva.attendance.ui.components.StatusPill
import com.yuva.attendance.ui.components.UserAvatar
import com.yuva.attendance.ui.components.YuvaCard
import com.yuva.attendance.ui.i18n.AppStrings
import com.yuva.attendance.ui.theme.BrandAmber
import com.yuva.attendance.ui.theme.BrandCrimson
import com.yuva.attendance.ui.theme.BrandEmerald
import com.yuva.attendance.ui.theme.BrandSky
import com.yuva.attendance.util.GeneratedQrToken
import com.yuva.attendance.util.QrTokenManager
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

@Composable
fun EmployeeHomeScreen(
    strings: AppStrings,
    profile: UserProfile,
    records: List<AttendanceRecord>,
    holidays: List<Holiday>,
    settings: OrgSettings,
    todayKey: String
) {
    val todayRecord = records.firstOrNull { it.dateKey == todayKey }
    val monthPrefix = todayKey.take(7)
    val monthRecords = records.filter { it.dateKey.startsWith(monthPrefix) }
    val presentDays = monthRecords.count { it.status == "PRESENT" || it.status == "LATE" || it.status == "HALF_DAY" }
    val lateDays = monthRecords.count { it.status == "LATE" }
    val absentDays = monthRecords.count { it.status == "ABSENT" }

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        YuvaCard(Modifier.fillMaxWidth()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                UserAvatar(profile.name, sizeDp = 50)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(profile.name, style = MaterialTheme.typography.titleLarge)
                    Text(
                        "${profile.employeeCode.ifBlank { "EMP" }} • ${profile.department}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(profile.mobile, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                StatusPill(profile.status, profile.status)
            }
        }

        YuvaCard(Modifier.fillMaxWidth()) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text(strings.todayStatus, style = MaterialTheme.typography.titleMedium)
                StatusPill(
                    text = todayRecord?.status ?: strings.statusAbsent,
                    status = todayRecord?.status ?: "ABSENT"
                )
            }
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Column(Modifier.weight(1f)) {
                    Text(strings.checkIn, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(todayRecord?.checkInTime?.ifBlank { "--:--" } ?: "--:--", style = MaterialTheme.typography.titleLarge)
                }
                Column(Modifier.weight(1f)) {
                    Text(strings.checkOut, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(todayRecord?.checkOutTime?.ifBlank { "--:--" } ?: "--:--", style = MaterialTheme.typography.titleLarge)
                }
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            MetricCard(strings.presentToday, presentDays.toString(), Icons.Default.CheckCircle, BrandEmerald, Modifier.weight(1f))
            MetricCard(strings.lateToday, lateDays.toString(), Icons.Default.Schedule, BrandAmber, Modifier.weight(1f))
            MetricCard(strings.absentToday, absentDays.toString(), Icons.Default.Cancel, BrandCrimson, Modifier.weight(1f))
        }

        MonthlyCalendarCard(strings.monthlyCalendar, monthRecords, holidays, settings)

        Text(strings.attendanceHistory, style = MaterialTheme.typography.titleMedium)
        if (records.isEmpty()) {
            EmptyStateCard(strings.noRecordsYet, icon = Icons.Default.CalendarMonth)
        } else {
            records.take(15).forEach { r -> AttendanceHistoryRow(r) }
        }
        Spacer(Modifier.height(8.dp))
    }
}

@Composable
fun EmployeeQrScreen(
    strings: AppStrings,
    profile: UserProfile,
    rotationSeconds: Long,
    onRegisterToken: (GeneratedQrToken) -> Unit
) {
    val interval = rotationSeconds.coerceIn(5L, 60L)
    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var currentToken by remember {
        mutableStateOf(
            QrTokenManager.generateToken(
                userId = profile.id,
                employeeCode = profile.employeeCode.ifBlank { profile.id.take(8) },
                qrKey = profile.qrKey,
                rotationSeconds = interval,
                nowMs = nowMs
            )
        )
    }
    var lastWindow by remember { mutableLongStateOf(currentToken.window) }

    LaunchedEffect(profile.id, profile.qrKey, interval) {
        onRegisterToken(currentToken)
        while (true) {
            delay(250L)
            val tick = System.currentTimeMillis()
            nowMs = tick
            val win = (tick / 1000L) / interval
            if (win != lastWindow) {
                lastWindow = win
                val next = QrTokenManager.generateToken(
                    userId = profile.id,
                    employeeCode = profile.employeeCode.ifBlank { profile.id.take(8) },
                    qrKey = profile.qrKey,
                    rotationSeconds = interval,
                    nowMs = tick
                )
                currentToken = next
                onRegisterToken(next)
            }
        }
    }

    val bmp = remember(currentToken.qrPayload) {
        QrTokenManager.renderQrBitmap(currentToken.qrPayload, 560)
    }
    val remainingSec = interval - ((nowMs / 1000L) % interval)
    val progress = remainingSec.toFloat() / interval.toFloat()

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text(strings.personalQrTitle, style = MaterialTheme.typography.headlineMedium, modifier = Modifier.fillMaxWidth())
        YuvaCard(Modifier.fillMaxWidth()) {
            Column(
                Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Surface(color = MaterialTheme.colorScheme.primaryContainer, shape = RoundedCornerShape(50.dp)) {
                    Row(Modifier.padding(horizontal = 12.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Shield, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Refreshing in ${remainingSec}s", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                    }
                }
                Box(
                    Modifier
                        .size(260.dp)
                        .clip(RoundedCornerShape(20.dp))
                        .background(Color.White)
                        .border(2.dp, MaterialTheme.colorScheme.primaryContainer, RoundedCornerShape(20.dp))
                        .padding(14.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Image(
                        bitmap = bmp.asImageBitmap(),
                        contentDescription = "Rotating personal attendance QR code",
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Fit
                    )
                }
                LinearProgressIndicator(
                    progress = { progress },
                    modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp))
                )
                Text(profile.name, style = MaterialTheme.typography.titleLarge)
                Text(
                    "${profile.employeeCode.ifBlank { profile.id.take(8) }} • ${profile.department}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    strings.rotatingNote,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}

@Composable
private fun MonthlyCalendarCard(
    title: String,
    monthRecords: List<AttendanceRecord>,
    holidays: List<Holiday>,
    settings: OrgSettings
) {
    val cal = remember { Calendar.getInstance() }
    val monthLabel = remember { SimpleDateFormat("MMMM yyyy", Locale.getDefault()).format(Date()) }
    val daysInMonth = cal.getActualMaximum(Calendar.DAY_OF_MONTH)
    val yearMonth = remember { SimpleDateFormat("yyyy-MM", Locale.US).format(Date()) }
    val holidaySet = holidays.map { it.dateKey }.toSet()
    val byDate = monthRecords.associateBy { it.dateKey }
    val weeklyOff = settings.weeklyOffDays.map { it.uppercase() }.toSet()

    YuvaCard(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(monthLabel, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
        }
        Spacer(Modifier.height(10.dp))
        val rows = (1..daysInMonth).chunked(7)
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            rows.forEach { week ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    week.forEach { day ->
                        val dateKey = "$yearMonth-${day.toString().padStart(2, '0')}"
                        val dayCal = Calendar.getInstance().apply { set(Calendar.DAY_OF_MONTH, day) }
                        val dayName = SimpleDateFormat("EEEE", Locale.US).format(dayCal.time).uppercase()
                        val rec = byDate[dateKey]
                        val bg = when {
                            rec?.status == "PRESENT" -> BrandEmerald
                            rec?.status == "LATE" -> BrandAmber
                            rec?.status == "HALF_DAY" -> BrandSky
                            rec?.status == "ABSENT" -> BrandCrimson
                            dateKey in holidaySet -> BrandSky.copy(alpha = 0.45f)
                            dayName in weeklyOff -> MaterialTheme.colorScheme.surfaceVariant
                            else -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
                        }
                        val fg = if (rec != null) Color.White else MaterialTheme.colorScheme.onSurface
                        Box(
                            Modifier
                                .weight(1f)
                                .aspectRatio(1f)
                                .clip(RoundedCornerShape(10.dp))
                                .background(bg),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(day.toString(), color = fg, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                    repeat(7 - week.size) {
                        Spacer(Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

@Composable
fun AttendanceHistoryRow(record: AttendanceRecord) {
    YuvaCard(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(record.employeeName.ifBlank { record.employeeCode }, style = MaterialTheme.typography.titleMedium)
                Text(
                    "${record.dateKey} • In ${record.checkInTime}${if (record.checkOutTime.isNotBlank()) " • Out ${record.checkOutTime}" else ""}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            StatusPill(record.status, record.status)
        }
    }
}
