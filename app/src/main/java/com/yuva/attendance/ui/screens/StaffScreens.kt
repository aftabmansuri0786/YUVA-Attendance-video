package com.yuva.attendance.ui.screens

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
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.HourglassTop
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.yuva.attendance.data.model.AttendanceRecord
import com.yuva.attendance.data.model.RegistrationRequest
import com.yuva.attendance.data.model.StaffPermission
import com.yuva.attendance.data.model.UserProfile
import com.yuva.attendance.ui.components.EmptyStateCard
import com.yuva.attendance.ui.components.MetricCard
import com.yuva.attendance.ui.components.YuvaCard
import com.yuva.attendance.ui.i18n.AppStrings
import com.yuva.attendance.ui.theme.BrandAmber
import com.yuva.attendance.ui.theme.BrandEmerald
import com.yuva.attendance.ui.theme.BrandIndigo

@Composable
fun StaffDashboardScreen(
    strings: AppStrings,
    profile: UserProfile,
    perms: StaffPermission,
    employeesCount: Int,
    pendingCount: Int,
    todayAttendance: List<AttendanceRecord>,
    onNavigate: (String) -> Unit
) {
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("Welcome, ${profile.name}", style = MaterialTheme.typography.headlineMedium)
        Text("Authorized Staff Workspace • ${profile.department}", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)

        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            if (perms.canApproveRequests) {
                MetricCard(strings.pendingRequests, pendingCount.toString(), Icons.Default.HourglassTop, BrandAmber, Modifier.weight(1f)) { onNavigate("People") }
            }
            if (perms.canViewEmployees) {
                MetricCard(strings.totalEmployees, employeesCount.toString(), Icons.Default.Groups, BrandIndigo, Modifier.weight(1f)) { onNavigate("People") }
            }
            if (perms.canViewReports || perms.canMarkAttendance || perms.canScanQr) {
                MetricCard(strings.presentToday, todayAttendance.size.toString(), Icons.Default.CheckCircle, BrandEmerald, Modifier.weight(1f)) { onNavigate("Reports") }
            }
        }

        YuvaCard(Modifier.fillMaxWidth()) {
            Text("Authorized Actions", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(10.dp))
            if (perms.canScanQr) {
                Button(onClick = { onNavigate("Scan") }, Modifier.fillMaxWidth().height(48.dp)) {
                    Icon(Icons.Default.QrCodeScanner, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text(strings.scanTitle)
                }
                Spacer(Modifier.height(8.dp))
            }
            if (perms.canViewReports) {
                OutlinedButton(onClick = { onNavigate("Reports") }, Modifier.fillMaxWidth().height(48.dp)) {
                    Icon(Icons.Default.BarChart, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text(strings.reportsTitle)
                }
            }
            if (!perms.canScanQr && !perms.canViewReports && !perms.canApproveRequests && !perms.canViewEmployees) {
                Text("No permissions assigned yet. Please contact your manager.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }

        if (perms.canViewReports || perms.canMarkAttendance || perms.canScanQr) {
            Text(strings.todayStatus, style = MaterialTheme.typography.titleMedium)
            if (todayAttendance.isEmpty()) EmptyStateCard(strings.noRecordsYet)
            else todayAttendance.take(10).forEach { AttendanceHistoryRow(it) }
        }
        Spacer(Modifier.height(8.dp))
    }
}
