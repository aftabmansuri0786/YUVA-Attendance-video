package com.yuva.attendance.ui.screens

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.TableView
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.yuva.attendance.data.model.AccountStatus
import com.yuva.attendance.data.model.AppNotification
import com.yuva.attendance.data.model.AttendanceRecord
import com.yuva.attendance.data.model.ReportFilter
import com.yuva.attendance.data.model.UserProfile
import com.yuva.attendance.data.model.UserRole
import com.yuva.attendance.ui.components.EmptyStateCard
import com.yuva.attendance.ui.components.StatusPill
import com.yuva.attendance.ui.components.YuvaCard
import com.yuva.attendance.ui.i18n.AppStrings
import com.yuva.attendance.util.ReportExporter
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

@Composable
fun ReportsScreen(
    strings: AppStrings,
    records: List<AttendanceRecord>,
    users: List<UserProfile>,
    todayKey: String,
    onExportMessage: (String) -> Unit
) {
    val context = LocalContext.current
    var filter by remember { mutableStateOf(ReportFilter.DAILY) }
    val monthPrefix = todayKey.take(7)
    val weekStart = remember(todayKey) {
        val cal = Calendar.getInstance()
        cal.add(Calendar.DAY_OF_YEAR, -6)
        SimpleDateFormat("yyyy-MM-dd", Locale.US).format(cal.time)
    }

    val activeEmployees = users.filter { it.parsedRole == UserRole.EMPLOYEE && it.parsedStatus == AccountStatus.ACTIVE }
    val presentTodayIds = records.filter { it.dateKey == todayKey }.map { it.userId }.toSet()

    val filteredRecords = when (filter) {
        ReportFilter.DAILY -> records.filter { it.dateKey == todayKey }
        ReportFilter.WEEKLY -> records.filter { it.dateKey >= weekStart }
        ReportFilter.MONTHLY -> records.filter { it.dateKey.startsWith(monthPrefix) }
        ReportFilter.EMPLOYEE -> records.sortedBy { it.employeeName }
        ReportFilter.LATE -> records.filter { it.status == "LATE" }
        ReportFilter.ABSENT -> activeEmployees.filter { it.id !in presentTodayIds }.map { emp ->
            AttendanceRecord(
                userId = emp.id,
                employeeCode = emp.employeeCode,
                employeeName = emp.name,
                dateKey = todayKey,
                checkInTime = "--:--",
                status = "ABSENT",
                location = emp.location
            )
        }
    }

    val pct = if (activeEmployees.isEmpty()) 0 else (presentTodayIds.size * 100) / activeEmployees.size

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(strings.reportsTitle, style = MaterialTheme.typography.headlineMedium)

        Row(
            Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            ReportFilter.entries.forEach { f ->
                FilterChip(
                    selected = filter == f,
                    onClick = { filter = f },
                    label = { Text(f.name.lowercase().replaceFirstChar { it.uppercase() }) }
                )
            }
        }

        YuvaCard(Modifier.fillMaxWidth()) {
            Text("${filter.name} Summary", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(6.dp))
            Text("${filteredRecords.size} records • Today ${strings.attendanceRate}: $pct%", style = MaterialTheme.typography.bodyLarge)
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = { onExportMessage(ReportExporter.exportCsv(context, filter.name, filteredRecords)) },
                    modifier = Modifier.weight(1f).height(48.dp).testTag("export_csv_button")
                ) {
                    Icon(Icons.Default.FileDownload, contentDescription = null)
                    Spacer(Modifier.width(4.dp))
                    Text(strings.exportCsv)
                }
                OutlinedButton(
                    onClick = { onExportMessage(ReportExporter.exportXlsx(context, filter.name, filteredRecords)) },
                    modifier = Modifier.weight(1f).height(48.dp).testTag("export_xlsx_button")
                ) {
                    Icon(Icons.Default.TableView, contentDescription = null)
                    Spacer(Modifier.width(4.dp))
                    Text(strings.exportXlsx)
                }
                OutlinedButton(
                    onClick = { onExportMessage(ReportExporter.exportPdf(context, filter.name, filteredRecords)) },
                    modifier = Modifier.weight(1f).height(48.dp).testTag("export_pdf_button")
                ) {
                    Icon(Icons.Default.PictureAsPdf, contentDescription = null)
                    Spacer(Modifier.width(4.dp))
                    Text(strings.exportPdf)
                }
            }
        }

        if (filteredRecords.isEmpty()) {
            EmptyStateCard(strings.noRecordsYet)
        } else {
            filteredRecords.take(50).forEach { r -> AttendanceHistoryRow(r) }
        }
        Spacer(Modifier.height(8.dp))
    }
}

@Composable
fun NotificationsScreen(
    strings: AppStrings,
    notifications: List<AppNotification>,
    onMarkRead: (String) -> Unit
) {
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(strings.navAlerts, style = MaterialTheme.typography.headlineMedium)
        if (notifications.isEmpty()) {
            EmptyStateCard(strings.noRecordsYet, icon = Icons.Default.Notifications)
        } else {
            notifications.forEach { n ->
                YuvaCard(Modifier.fillMaxWidth()) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(n.title, style = MaterialTheme.typography.titleMedium)
                            Text(n.body, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        StatusPill(n.type.take(10), if (n.read) "PRESENT" else "PENDING")
                    }
                    if (!n.read && n.targetUserId.isNotBlank()) {
                        OutlinedButton(
                            onClick = { onMarkRead(n.id) },
                            modifier = Modifier.height(48.dp)
                        ) { Text("Mark Read") }
                    }
                }
            }
        }
        Spacer(Modifier.height(8.dp))
    }
}
