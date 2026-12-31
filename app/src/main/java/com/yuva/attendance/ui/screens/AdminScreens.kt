package com.yuva.attendance.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Badge
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.HourglassTop
import androidx.compose.material.icons.filled.Percent
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.yuva.attendance.data.model.AccountStatus
import com.yuva.attendance.data.model.AttendanceRecord
import com.yuva.attendance.data.model.AttendanceStatus
import com.yuva.attendance.data.model.AuditLog
import com.yuva.attendance.data.model.Holiday
import com.yuva.attendance.data.model.OrgSettings
import com.yuva.attendance.data.model.RegistrationRequest
import com.yuva.attendance.data.model.Shift
import com.yuva.attendance.data.model.StaffPermission
import com.yuva.attendance.data.model.UserProfile
import com.yuva.attendance.data.model.UserRole
import com.yuva.attendance.ui.components.EmptyStateCard
import com.yuva.attendance.ui.components.MetricCard
import com.yuva.attendance.ui.components.StatusPill
import com.yuva.attendance.ui.components.UserAvatar
import com.yuva.attendance.ui.components.YuvaCard
import com.yuva.attendance.ui.i18n.AppStrings
import com.yuva.attendance.ui.theme.BrandAmber
import com.yuva.attendance.ui.theme.BrandCrimson
import com.yuva.attendance.ui.theme.BrandEmerald
import com.yuva.attendance.ui.theme.BrandIndigo
import com.yuva.attendance.ui.theme.BrandSky

@Composable
fun AdminDashboardScreen(
    strings: AppStrings,
    users: List<UserProfile>,
    requests: List<RegistrationRequest>,
    attendance: List<AttendanceRecord>,
    auditLogs: List<AuditLog>,
    pendingSyncCount: Int,
    todayKey: String,
    onSyncNow: () -> Unit,
    onNavigate: (String) -> Unit
) {
    val activeEmployees = users.filter { it.parsedRole == UserRole.EMPLOYEE && it.parsedStatus == AccountStatus.ACTIVE }
    val staffCount = users.count { it.parsedRole == UserRole.STAFF && it.parsedStatus == AccountStatus.ACTIVE }
    val todayLogs = attendance.filter { it.dateKey == todayKey }
    val presentCount = todayLogs.count { it.status == "PRESENT" || it.status == "LATE" || it.status == "HALF_DAY" }
    val lateCount = todayLogs.count { it.status == "LATE" }
    val absentCount = (activeEmployees.size - presentCount).coerceAtLeast(0)
    val pendingCount = requests.count { it.status == "PENDING" }
    val pct = if (activeEmployees.isEmpty()) 0 else (presentCount * 100) / activeEmployees.size

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (pendingSyncCount > 0) {
            YuvaCard(Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.CloudSync, contentDescription = null, tint = BrandAmber)
                    Spacer(Modifier.width(10.dp))
                    Text("${strings.offlineQueue}: $pendingSyncCount", modifier = Modifier.weight(1f), style = MaterialTheme.typography.labelLarge)
                    TextButton(onClick = onSyncNow) { Text(strings.syncNow) }
                }
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            MetricCard(strings.totalEmployees, activeEmployees.size.toString(), Icons.Default.Groups, BrandIndigo, Modifier.weight(1f)) { onNavigate("People") }
            MetricCard(strings.totalStaff, staffCount.toString(), Icons.Default.Badge, BrandSky, Modifier.weight(1f)) { onNavigate("People") }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            MetricCard(strings.presentToday, presentCount.toString(), Icons.Default.CheckCircle, BrandEmerald, Modifier.weight(1f)) { onNavigate("Reports") }
            MetricCard(strings.absentToday, absentCount.toString(), Icons.Default.Cancel, BrandCrimson, Modifier.weight(1f)) { onNavigate("Reports") }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            MetricCard(strings.lateToday, lateCount.toString(), Icons.Default.Schedule, BrandAmber, Modifier.weight(1f)) { onNavigate("Reports") }
            MetricCard(strings.pendingRequests, pendingCount.toString(), Icons.Default.HourglassTop, BrandAmber, Modifier.weight(1f)) { onNavigate("People") }
        }
        MetricCard(strings.attendanceRate, "$pct%", Icons.Default.Percent, BrandIndigo, Modifier.fillMaxWidth())

        // Monthly Attendance Bar Graph (last 7 days / active dates)
        YuvaCard(Modifier.fillMaxWidth()) {
            Text(strings.monthlyGraphTitle, style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(10.dp))
            val grouped = attendance.groupBy { it.dateKey }.entries.sortedBy { it.key }.takeLast(7)
            val maxVal = (grouped.maxOfOrNull { it.value.size } ?: 1).coerceAtLeast(1)
            val barColor = MaterialTheme.colorScheme.primary
            val trackColor = MaterialTheme.colorScheme.surfaceVariant
            if (grouped.isEmpty()) {
                Text(strings.noRecordsYet, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else {
                Canvas(Modifier.fillMaxWidth().height(130.dp)) {
                    val slotW = size.width / grouped.size
                    val barW = slotW * 0.56f
                    grouped.forEachIndexed { idx, entry ->
                        val left = idx * slotW + (slotW - barW) / 2f
                        drawRoundRect(
                            color = trackColor,
                            topLeft = Offset(left, 0f),
                            size = Size(barW, size.height),
                            cornerRadius = CornerRadius(12f, 12f)
                        )
                        val ratio = entry.value.size.toFloat() / maxVal.toFloat()
                        val h = size.height * ratio.coerceIn(0.08f, 1f)
                        drawRoundRect(
                            color = barColor,
                            topLeft = Offset(left, size.height - h),
                            size = Size(barW, h),
                            cornerRadius = CornerRadius(12f, 12f)
                        )
                    }
                }
                Spacer(Modifier.height(6.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    grouped.forEach {
                        Text(it.key.takeLast(5), fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }

        Text(strings.recentActivities, style = MaterialTheme.typography.titleMedium)
        if (auditLogs.isEmpty() && todayLogs.isEmpty()) {
            EmptyStateCard(strings.noRecordsYet, icon = Icons.Default.History)
        } else {
            auditLogs.take(5).forEach { log ->
                YuvaCard(Modifier.fillMaxWidth()) {
                    Text(log.action.replace("_", " "), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                    Text(log.details, style = MaterialTheme.typography.bodyMedium)
                    Text("by ${log.actorName} (${log.actorRole})", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        Spacer(Modifier.height(8.dp))
    }
}

@Composable
fun PeopleAndApprovalsScreen(
    strings: AppStrings,
    isAdmin: Boolean,
    canApprove: Boolean,
    canViewEmployees: Boolean,
    users: List<UserProfile>,
    staffPermsMap: Map<String, StaffPermission>,
    requests: List<RegistrationRequest>,
    todayKey: String,
    onReviewRequest: (RegistrationRequest, Boolean, String) -> Unit,
    onCreateStaff: (String, String, String, String, StaffPermission) -> Unit,
    onUpdateStaffPerms: (String, StaffPermission) -> Unit,
    onSetUserStatus: (UserProfile, AccountStatus) -> Unit,
    onResetPin: (UserProfile, String) -> Unit,
    onManualCorrection: (UserProfile, String, String, String, AttendanceStatus, String) -> Unit
) {
    var section by remember { mutableStateOf(if (canApprove) "REQUESTS" else "EMPLOYEES") }
    var showCreateStaff by remember { mutableStateOf(false) }
    var selectedUser by remember { mutableStateOf<UserProfile?>(null) }
    var confirmReq by remember { mutableStateOf<Triple<RegistrationRequest, Boolean, String>?>(null) }
    var reviewNote by remember { mutableStateOf("") }

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (canApprove) {
                FilterChip(
                    selected = section == "REQUESTS",
                    onClick = { section = "REQUESTS" },
                    label = { Text("${strings.pendingRequests} (${requests.count { it.status == "PENDING" }})") },
                    modifier = Modifier.testTag("people_requests_tab")
                )
            }
            if (canViewEmployees || isAdmin) {
                FilterChip(
                    selected = section == "EMPLOYEES",
                    onClick = { section = "EMPLOYEES" },
                    label = { Text(strings.totalEmployees) },
                    modifier = Modifier.testTag("people_employees_tab")
                )
            }
            if (isAdmin) {
                FilterChip(
                    selected = section == "STAFF",
                    onClick = { section = "STAFF" },
                    label = { Text(strings.totalStaff) },
                    modifier = Modifier.testTag("people_staff_tab")
                )
            }
        }

        if (isAdmin && section == "STAFF") {
            Button(
                onClick = { showCreateStaff = true },
                modifier = Modifier.fillMaxWidth().height(48.dp).testTag("create_staff_button")
            ) {
                Icon(Icons.Default.PersonAdd, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text(strings.createStaff)
            }
        }

        when (section) {
            "REQUESTS" -> {
                if (requests.isEmpty()) {
                    EmptyStateCard(strings.noRecordsYet)
                } else {
                    requests.forEach { req ->
                        YuvaCard(Modifier.fillMaxWidth()) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                UserAvatar(req.name)
                                Spacer(Modifier.width(10.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(req.name, style = MaterialTheme.typography.titleMedium)
                                    Text("${req.mobile} • ${req.department}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    if (req.approverName.isNotBlank()) {
                                        Text("Reviewed by ${req.approverName}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                                    }
                                }
                                StatusPill(req.status, req.status)
                            }
                            if (req.status == "PENDING" && canApprove) {
                                Spacer(Modifier.height(10.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Button(
                                        onClick = { confirmReq = Triple(req, true, "") },
                                        modifier = Modifier.weight(1f).height(48.dp).testTag("approve_${req.id}")
                                    ) { Text(strings.approve) }
                                    OutlinedButton(
                                        onClick = { confirmReq = Triple(req, false, "") },
                                        modifier = Modifier.weight(1f).height(48.dp).testTag("reject_${req.id}")
                                    ) { Text(strings.reject) }
                                }
                            }
                        }
                    }
                }
            }
            "EMPLOYEES" -> {
                val employees = users.filter { it.parsedRole == UserRole.EMPLOYEE }
                if (employees.isEmpty()) EmptyStateCard(strings.noRecordsYet)
                else employees.forEach { emp ->
                    YuvaCard(Modifier.fillMaxWidth().clickable { if (isAdmin) selectedUser = emp }) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            UserAvatar(emp.name)
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(emp.name, style = MaterialTheme.typography.titleMedium)
                                Text("${emp.employeeCode} • ${emp.mobile} • ${emp.department}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            StatusPill(emp.status, emp.status)
                        }
                    }
                }
            }
            "STAFF" -> {
                val staffList = users.filter { it.parsedRole == UserRole.STAFF }
                if (staffList.isEmpty()) EmptyStateCard(strings.noRecordsYet)
                else staffList.forEach { st ->
                    YuvaCard(Modifier.fillMaxWidth().clickable { selectedUser = st }) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            UserAvatar(st.name)
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(st.name, style = MaterialTheme.typography.titleMedium)
                                Text("${st.employeeCode} • ${st.mobile}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            StatusPill(st.status, st.status)
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(8.dp))
    }

    confirmReq?.let { (req, approve, _) ->
        AlertDialog(
            onDismissRequest = { confirmReq = null; reviewNote = "" },
            title = { Text(if (approve) strings.approve else strings.reject) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("${req.name} (${req.mobile})")
                    OutlinedTextField(
                        value = reviewNote,
                        onValueChange = { reviewNote = it },
                        label = { Text("Note (optional)") },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    onReviewRequest(req, approve, reviewNote)
                    confirmReq = null
                    reviewNote = ""
                }) { Text(if (approve) strings.approve else strings.reject) }
            },
            dismissButton = { TextButton(onClick = { confirmReq = null; reviewNote = "" }) { Text(strings.cancel) } }
        )
    }

    if (showCreateStaff) {
        var name by remember { mutableStateOf("") }
        var mobile by remember { mutableStateOf("") }
        var dept by remember { mutableStateOf("Operations") }
        var tempPin by remember { mutableStateOf("") }
        var canScan by remember { mutableStateOf(true) }
        var canMark by remember { mutableStateOf(true) }
        var canView by remember { mutableStateOf(true) }
        var canApp by remember { mutableStateOf(false) }
        var canRep by remember { mutableStateOf(true) }

        AlertDialog(
            onDismissRequest = { showCreateStaff = false },
            title = { Text(strings.createStaff) },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(name, { name = it }, label = { Text(strings.fullName) }, singleLine = true)
                    OutlinedTextField(mobile, { if (it.length <= 15 && it.all(Char::isDigit)) mobile = it }, label = { Text(strings.mobileNumber) }, singleLine = true)
                    OutlinedTextField(dept, { dept = it }, label = { Text(strings.department) }, singleLine = true)
                    OutlinedTextField(tempPin, { tempPin = it }, label = { Text("Temp PIN (min 6)") }, visualTransformation = PasswordVisualTransformation(), singleLine = true)
                    PermToggleRow(strings.permScanQr, canScan) { canScan = it }
                    PermToggleRow(strings.permMarkAttendance, canMark) { canMark = it }
                    PermToggleRow(strings.permViewEmployees, canView) { canView = it }
                    PermToggleRow(strings.permApproveRequests, canApp) { canApp = it }
                    PermToggleRow(strings.permViewReports, canRep) { canRep = it }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    onCreateStaff(
                        name, mobile, dept, tempPin,
                        StaffPermission(
                            canScanQr = canScan, canMarkAttendance = canMark,
                            canViewEmployees = canView, canApproveRequests = canApp, canViewReports = canRep
                        )
                    )
                    showCreateStaff = false
                }) { Text(strings.save) }
            },
            dismissButton = { TextButton(onClick = { showCreateStaff = false }) { Text(strings.cancel) } }
        )
    }

    selectedUser?.let { user ->
        var perms by remember(user.id) { mutableStateOf(staffPermsMap[user.id] ?: StaffPermission(staffUid = user.id)) }
        var resetPinText by remember(user.id) { mutableStateOf("") }
        var corrNote by remember(user.id) { mutableStateOf("") }
        var corrIn by remember(user.id) { mutableStateOf("09:15") }
        var corrOut by remember(user.id) { mutableStateOf("18:00") }
        var corrStatus by remember(user.id) { mutableStateOf(AttendanceStatus.PRESENT) }

        AlertDialog(
            onDismissRequest = { selectedUser = null },
            title = { Text("${user.name} (${user.role})") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("${user.employeeCode} • ${user.mobile}", style = MaterialTheme.typography.bodyMedium)
                    StatusPill(user.status, user.status)

                    if (user.parsedRole == UserRole.STAFF) {
                        Text(strings.permissions, style = MaterialTheme.typography.titleMedium)
                        PermToggleRow(strings.permScanQr, perms.canScanQr) { perms = perms.copy(canScanQr = it) }
                        PermToggleRow(strings.permMarkAttendance, perms.canMarkAttendance) { perms = perms.copy(canMarkAttendance = it) }
                        PermToggleRow(strings.permViewEmployees, perms.canViewEmployees) { perms = perms.copy(canViewEmployees = it) }
                        PermToggleRow(strings.permApproveRequests, perms.canApproveRequests) { perms = perms.copy(canApproveRequests = it) }
                        PermToggleRow(strings.permViewReports, perms.canViewReports) { perms = perms.copy(canViewReports = it) }
                        Button(onClick = { onUpdateStaffPerms(user.id, perms) }, Modifier.fillMaxWidth()) {
                            Text("Save Permissions")
                        }
                    }

                    if (user.parsedRole == UserRole.EMPLOYEE) {
                        Text("Manual Correction ($todayKey)", style = MaterialTheme.typography.titleMedium)
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            OutlinedTextField(corrIn, { corrIn = it }, label = { Text("In") }, modifier = Modifier.weight(1f), singleLine = true)
                            OutlinedTextField(corrOut, { corrOut = it }, label = { Text("Out") }, modifier = Modifier.weight(1f), singleLine = true)
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            listOf(AttendanceStatus.PRESENT, AttendanceStatus.LATE, AttendanceStatus.HALF_DAY, AttendanceStatus.ABSENT).forEach { st ->
                                FilterChip(selected = corrStatus == st, onClick = { corrStatus = st }, label = { Text(st.name.take(3), fontSize = 10.sp) })
                            }
                        }
                        OutlinedTextField(corrNote, { corrNote = it }, label = { Text("Correction reason") }, singleLine = true)
                        Button(onClick = {
                            onManualCorrection(user, todayKey, corrIn, corrOut, corrStatus, corrNote)
                            selectedUser = null
                        }, Modifier.fillMaxWidth()) { Text("Apply Correction") }
                    }

                    OutlinedTextField(resetPinText, { resetPinText = it }, label = { Text("New temp PIN (reset)") }, singleLine = true, visualTransformation = PasswordVisualTransformation())
                    OutlinedButton(onClick = {
                        if (resetPinText.length >= 6) {
                            onResetPin(user, resetPinText)
                            selectedUser = null
                        }
                    }, Modifier.fillMaxWidth()) { Text("Force PIN Reset") }

                    val toggleStatus = if (user.parsedStatus == AccountStatus.ACTIVE) AccountStatus.DEACTIVATED else AccountStatus.ACTIVE
                    TextButton(onClick = {
                        onSetUserStatus(user, toggleStatus)
                        selectedUser = null
                    }) {
                        Text(if (toggleStatus == AccountStatus.DEACTIVATED) "Deactivate Account" else "Reactivate Account")
                    }
                }
            },
            confirmButton = { TextButton(onClick = { selectedUser = null }) { Text(strings.close) } }
        )
    }
}

@Composable
private fun PermToggleRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

@Composable
fun AdminSettingsScreen(
    strings: AppStrings,
    settings: OrgSettings,
    shifts: List<Shift>,
    holidays: List<Holiday>,
    auditLogs: List<AuditLog>,
    onSaveSettings: (OrgSettings) -> Unit,
    onAddShift: (Shift) -> Unit,
    onDeleteShift: (String) -> Unit,
    onAddHoliday: (String, String) -> Unit,
    onDeleteHoliday: (String) -> Unit,
    onSendAnnouncement: (String, String) -> Unit
) {
    var orgName by remember(settings.orgName) { mutableStateOf(settings.orgName) }
    var startTime by remember(settings.defaultStartTime) { mutableStateOf(settings.defaultStartTime) }
    var lateAfter by remember(settings.lateAfterTime) { mutableStateOf(settings.lateAfterTime) }
    var halfDayAfter by remember(settings.halfDayAfterTime) { mutableStateOf(settings.halfDayAfterTime) }
    var qrSec by remember(settings.qrRotationSeconds) { mutableStateOf(settings.qrRotationSeconds.toString()) }
    var locationsText by remember(settings.locations) { mutableStateOf(settings.locations.joinToString(", ")) }
    var reminderOn by remember(settings.dailyReminderEnabled) { mutableStateOf(settings.dailyReminderEnabled) }

    var newShiftName by remember { mutableStateOf("") }
    var newShiftStart by remember { mutableStateOf("09:30") }
    var newShiftEnd by remember { mutableStateOf("18:00") }
    var newHolidayTitle by remember { mutableStateOf("") }
    var newHolidayDate by remember { mutableStateOf("") }
    var annTitle by remember { mutableStateOf("") }
    var annBody by remember { mutableStateOf("") }

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        YuvaCard(Modifier.fillMaxWidth()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Settings, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(8.dp))
                Text(strings.settingsTitle, style = MaterialTheme.typography.titleMedium)
            }
            Spacer(Modifier.height(10.dp))
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(orgName, { orgName = it }, label = { Text("Organization Name") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(startTime, { startTime = it }, label = { Text("Start (HH:mm)") }, modifier = Modifier.weight(1f), singleLine = true)
                    OutlinedTextField(lateAfter, { lateAfter = it }, label = { Text("Late (HH:mm)") }, modifier = Modifier.weight(1f), singleLine = true)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(halfDayAfter, { halfDayAfter = it }, label = { Text("Half-Day") }, modifier = Modifier.weight(1f), singleLine = true)
                    OutlinedTextField(qrSec, { qrSec = it.filter(Char::isDigit) }, label = { Text("QR Sec (5-60)") }, modifier = Modifier.weight(1f), singleLine = true)
                }
                OutlinedTextField(locationsText, { locationsText = it }, label = { Text("Locations (comma separated)") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                PermToggleRow("Daily Attendance Reminder", reminderOn) { reminderOn = it }
                Button(
                    onClick = {
                        onSaveSettings(
                            settings.copy(
                                orgName = orgName,
                                defaultStartTime = startTime,
                                lateAfterTime = lateAfter,
                                halfDayAfterTime = halfDayAfter,
                                qrRotationSeconds = (qrSec.toLongOrNull() ?: 5L).coerceIn(5L, 60L),
                                locations = locationsText.split(",").map { it.trim() }.filter { it.isNotBlank() }.ifEmpty { listOf("Main Office") },
                                dailyReminderEnabled = reminderOn
                            )
                        )
                    },
                    modifier = Modifier.fillMaxWidth().height(48.dp)
                ) { Text(strings.save) }
            }
        }

        YuvaCard(Modifier.fillMaxWidth()) {
            Text(strings.shiftsTitle, style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(6.dp))
            shifts.forEach { sh ->
                Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(sh.name, fontWeight = FontWeight.SemiBold)
                        Text("${sh.startTime}–${sh.endTime} • Late > ${sh.lateAfterTime}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    if (sh.id != "default_shift") {
                        IconButton(onClick = { onDeleteShift(sh.id) }) { Icon(Icons.Default.Delete, contentDescription = "Delete shift") }
                    }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedTextField(newShiftName, { newShiftName = it }, label = { Text("Shift name") }, modifier = Modifier.weight(1.4f), singleLine = true)
                OutlinedTextField(newShiftStart, { newShiftStart = it }, label = { Text("Start") }, modifier = Modifier.weight(1f), singleLine = true)
                OutlinedTextField(newShiftEnd, { newShiftEnd = it }, label = { Text("End") }, modifier = Modifier.weight(1f), singleLine = true)
            }
            Spacer(Modifier.height(6.dp))
            OutlinedButton(onClick = {
                if (newShiftName.isNotBlank()) {
                    onAddShift(Shift(name = newShiftName, startTime = newShiftStart, lateAfterTime = newShiftStart, endTime = newShiftEnd))
                    newShiftName = ""
                }
            }, modifier = Modifier.fillMaxWidth().height(48.dp)) {
                Icon(Icons.Default.Add, contentDescription = null); Spacer(Modifier.width(4.dp)); Text("Add Shift")
            }
        }

        YuvaCard(Modifier.fillMaxWidth()) {
            Text(strings.holidaysTitle, style = MaterialTheme.typography.titleMedium)
            Text("Weekly Off: ${settings.weeklyOffDays.joinToString()}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(6.dp))
            holidays.forEach { h ->
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("${h.title} (${h.dateKey})", modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                    IconButton(onClick = { onDeleteHoliday(h.id) }) { Icon(Icons.Default.Delete, contentDescription = "Delete holiday") }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedTextField(newHolidayTitle, { newHolidayTitle = it }, label = { Text("Holiday") }, modifier = Modifier.weight(1f), singleLine = true)
                OutlinedTextField(newHolidayDate, { newHolidayDate = it }, label = { Text("YYYY-MM-DD") }, modifier = Modifier.weight(1f), singleLine = true)
            }
            Spacer(Modifier.height(6.dp))
            OutlinedButton(onClick = {
                if (newHolidayTitle.isNotBlank() && newHolidayDate.matches(Regex("^[0-9]{4}-[0-9]{2}-[0-9]{2}$"))) {
                    onAddHoliday(newHolidayTitle, newHolidayDate)
                    newHolidayTitle = ""
                    newHolidayDate = ""
                }
            }, modifier = Modifier.fillMaxWidth().height(48.dp)) { Text("Add Holiday") }
        }

        YuvaCard(Modifier.fillMaxWidth()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Campaign, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(8.dp))
                Text(strings.announcementsTitle, style = MaterialTheme.typography.titleMedium)
            }
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(annTitle, { annTitle = it }, label = { Text("Title") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
            Spacer(Modifier.height(6.dp))
            OutlinedTextField(annBody, { annBody = it }, label = { Text("Message") }, modifier = Modifier.fillMaxWidth())
            Spacer(Modifier.height(8.dp))
            Button(onClick = {
                if (annTitle.isNotBlank() && annBody.isNotBlank()) {
                    onSendAnnouncement(annTitle, annBody)
                    annTitle = ""; annBody = ""
                }
            }, modifier = Modifier.fillMaxWidth().height(48.dp)) { Text(strings.announcementsTitle) }
        }

        YuvaCard(Modifier.fillMaxWidth()) {
            Text(strings.auditLogsTitle, style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(6.dp))
            if (auditLogs.isEmpty()) Text(strings.noRecordsYet, style = MaterialTheme.typography.bodyMedium)
            else auditLogs.take(20).forEach { log ->
                Column(Modifier.padding(vertical = 4.dp)) {
                    Text("${log.action} • ${log.actorName}", style = MaterialTheme.typography.labelLarge)
                    Text(log.details, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        Spacer(Modifier.height(8.dp))
    }
}
