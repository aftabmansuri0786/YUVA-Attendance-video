package com.yuva.attendance.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestoreException
import com.yuva.attendance.data.local.PendingSyncEntity
import com.yuva.attendance.data.model.AccountStatus
import com.yuva.attendance.data.model.AppNotification
import com.yuva.attendance.data.model.AttendanceRecord
import com.yuva.attendance.data.model.AttendanceStatus
import com.yuva.attendance.data.model.AuditLog
import com.yuva.attendance.data.model.BOOTSTRAP_ADMIN_EMAIL
import com.yuva.attendance.data.model.Holiday
import com.yuva.attendance.data.model.OrgSettings
import com.yuva.attendance.data.model.RegistrationRequest
import com.yuva.attendance.data.model.Shift
import com.yuva.attendance.data.model.StaffPermission
import com.yuva.attendance.data.model.UiState
import com.yuva.attendance.data.model.UserProfile
import com.yuva.attendance.data.model.UserRole
import com.yuva.attendance.data.remote.YuvaRepository
import com.yuva.attendance.util.GeneratedQrToken
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

data class YuvaBannerMessage(val text: String, val isError: Boolean = false)

class YuvaViewModel(
    private val uid: String,
    private val repository: YuvaRepository
) : ViewModel() {

    private val _profileState = MutableStateFlow<UiState<UserProfile?>>(UiState.Loading)
    val profileState: StateFlow<UiState<UserProfile?>> = _profileState.asStateFlow()

    private val _staffPermission = MutableStateFlow(StaffPermission(staffUid = uid))
    val staffPermission: StateFlow<StaffPermission> = _staffPermission.asStateFlow()

    private val _allUsers = MutableStateFlow<List<UserProfile>>(emptyList())
    val allUsers: StateFlow<List<UserProfile>> = _allUsers.asStateFlow()

    private val _allStaffPerms = MutableStateFlow<Map<String, StaffPermission>>(emptyMap())
    val allStaffPerms: StateFlow<Map<String, StaffPermission>> = _allStaffPerms.asStateFlow()

    private val _registrationRequests = MutableStateFlow<List<RegistrationRequest>>(emptyList())
    val registrationRequests: StateFlow<List<RegistrationRequest>> = _registrationRequests.asStateFlow()

    private val _attendance = MutableStateFlow<List<AttendanceRecord>>(emptyList())
    val attendance: StateFlow<List<AttendanceRecord>> = _attendance.asStateFlow()

    private val _settings = MutableStateFlow(OrgSettings())
    val settings: StateFlow<OrgSettings> = _settings.asStateFlow()

    private val _shifts = MutableStateFlow<List<Shift>>(emptyList())
    val shifts: StateFlow<List<Shift>> = _shifts.asStateFlow()

    private val _holidays = MutableStateFlow<List<Holiday>>(emptyList())
    val holidays: StateFlow<List<Holiday>> = _holidays.asStateFlow()

    private val _notifications = MutableStateFlow<List<AppNotification>>(emptyList())
    val notifications: StateFlow<List<AppNotification>> = _notifications.asStateFlow()

    private val _auditLogs = MutableStateFlow<List<AuditLog>>(emptyList())
    val auditLogs: StateFlow<List<AuditLog>> = _auditLogs.asStateFlow()

    private val _pendingSync = MutableStateFlow<List<PendingSyncEntity>>(emptyList())
    val pendingSync: StateFlow<List<PendingSyncEntity>> = _pendingSync.asStateFlow()

    private val _busy = MutableStateFlow(false)
    val busy: StateFlow<Boolean> = _busy.asStateFlow()

    private val _banner = MutableStateFlow<YuvaBannerMessage?>(null)
    val banner: StateFlow<YuvaBannerMessage?> = _banner.asStateFlow()

    private var dataJobs: MutableList<Job> = mutableListOf()
    private var loadedRoleKey: String = ""

    val isBootstrapAdminEmail: Boolean
        get() = Firebase.auth.currentUser?.let {
            it.isEmailVerified && it.email.equals(BOOTSTRAP_ADMIN_EMAIL, ignoreCase = true)
        } ?: false

    init {
        viewModelScope.launch {
            repository.observePendingSync().collectLatest { _pendingSync.value = it }
        }
        viewModelScope.launch {
            repository.observeCurrentUserProfile(uid)
                .catch { error ->
                    val fsErr = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                    if (fsErr == null && error is CancellationException) throw error
                    _profileState.value = UiState.Error((fsErr ?: error).message ?: "Failed to load profile")
                }
                .collectLatest { profile ->
                    _profileState.value = UiState.Success(profile)
                    if (profile != null && profile.parsedStatus == AccountStatus.ACTIVE) {
                        val key = "${profile.role}_${profile.status}"
                        if (key != loadedRoleKey) {
                            loadedRoleKey = key
                            startRoleListeners(profile)
                        }
                    } else if (profile?.parsedStatus == AccountStatus.PENDING || profile?.parsedStatus == AccountStatus.REJECTED) {
                        startPendingListener()
                    } else {
                        cancelDataJobs()
                    }
                }
        }
    }

    private fun cancelDataJobs() {
        dataJobs.forEach { it.cancel() }
        dataJobs.clear()
        loadedRoleKey = ""
    }

    private fun startPendingListener() {
        cancelDataJobs()
        dataJobs += viewModelScope.launch {
            repository.observeRegistrationRequests(forUserOnlyUid = uid)
                .catch { handleStreamError(it) }
                .collectLatest { _registrationRequests.value = it }
        }
    }

    private fun startRoleListeners(profile: UserProfile) {
        cancelDataJobs()
        loadedRoleKey = "${profile.role}_${profile.status}"

        dataJobs += viewModelScope.launch {
            repository.observeSettings().catch { handleStreamError(it) }.collectLatest { _settings.value = it }
        }
        dataJobs += viewModelScope.launch {
            repository.observeShifts().catch { handleStreamError(it) }.collectLatest { _shifts.value = it }
        }
        dataJobs += viewModelScope.launch {
            repository.observeHolidays().catch { handleStreamError(it) }.collectLatest { _holidays.value = it }
        }

        when (profile.parsedRole) {
            UserRole.ADMIN -> {
                dataJobs += viewModelScope.launch {
                    repository.observeAllUsers().catch { handleStreamError(it) }.collectLatest { _allUsers.value = it }
                }
                dataJobs += viewModelScope.launch {
                    repository.observeAllStaffPermissions().catch { handleStreamError(it) }.collectLatest { _allStaffPerms.value = it }
                }
                dataJobs += viewModelScope.launch {
                    repository.observeRegistrationRequests().catch { handleStreamError(it) }.collectLatest { _registrationRequests.value = it }
                }
                dataJobs += viewModelScope.launch {
                    repository.observeAttendance().catch { handleStreamError(it) }.collectLatest { _attendance.value = it }
                }
                dataJobs += viewModelScope.launch {
                    repository.observeNotifications(isAdmin = true, uid = uid).catch { handleStreamError(it) }.collectLatest { _notifications.value = it }
                }
                dataJobs += viewModelScope.launch {
                    repository.observeAuditLogs().catch { handleStreamError(it) }.collectLatest { _auditLogs.value = it }
                }
            }
            UserRole.STAFF -> {
                dataJobs += viewModelScope.launch {
                    repository.observeStaffPermissions(uid)
                        .catch { handleStreamError(it) }
                        .collectLatest { perm ->
                            val resolved = perm ?: StaffPermission(staffUid = uid)
                            _staffPermission.value = resolved
                            if (resolved.canViewEmployees || resolved.canApproveRequests || resolved.canScanQr) {
                                launch {
                                    repository.observeAllUsers().catch { handleStreamError(it) }.collectLatest { _allUsers.value = it }
                                }
                            }
                            if (resolved.canApproveRequests) {
                                launch {
                                    repository.observeRegistrationRequests().catch { handleStreamError(it) }.collectLatest { _registrationRequests.value = it }
                                }
                            }
                            if (resolved.canViewReports || resolved.canMarkAttendance || resolved.canScanQr) {
                                launch {
                                    repository.observeAttendance().catch { handleStreamError(it) }.collectLatest { _attendance.value = it }
                                }
                            }
                        }
                }
                observePersonalAndBroadcastNotifications()
            }
            UserRole.EMPLOYEE -> {
                dataJobs += viewModelScope.launch {
                    repository.observeAttendance(forUserOnlyUid = uid).catch { handleStreamError(it) }.collectLatest { _attendance.value = it }
                }
                observePersonalAndBroadcastNotifications()
            }
        }
    }

    private fun observePersonalAndBroadcastNotifications() {
        dataJobs += viewModelScope.launch {
            combine(
                repository.observeNotifications(isAdmin = false, uid = uid).catch { emit(emptyList()) },
                repository.observeBroadcastNotifications().catch { emit(emptyList()) }
            ) { mine, all ->
                (mine + all).distinctBy { it.id }.sortedByDescending { it.createdAt?.seconds ?: 0L }
            }.collectLatest { _notifications.value = it }
        }
    }

    private fun handleStreamError(error: Throwable) {
        val fsErr = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>().firstOrNull()
        if (fsErr == null && error is CancellationException) throw error
        // Non-fatal fallback; keep last cached data visible
    }

    fun clearBanner() {
        _banner.value = null
    }

    fun showMessage(text: String, isError: Boolean = false) {
        _banner.value = YuvaBannerMessage(text, isError)
    }

    fun todayDateKey(): String = repository.todayDateKey()

    private fun currentProfile(): UserProfile? = (profileState.value as? UiState.Success)?.data

    // ---- Actions ----

    fun initializeAdmin(name: String, mobile: String, pin: String) = runAction {
        repository.initializeBootstrapAdmin(name, mobile, pin).map { "Workspace initialized successfully." }
    }

    fun registerEmployee(name: String, mobile: String, department: String, pin: String, shiftId: String) = runAction {
        repository.submitEmployeeRegistration(name, mobile, department, pin, shiftId)
            .map { "Registration submitted. Waiting for approval." }
    }

    fun updateOwnPin(newPin: String) = runAction {
        repository.updateOwnPin(newPin).map { "PIN/Password updated successfully." }
    }

    fun reviewRequest(req: RegistrationRequest, approve: Boolean, note: String) {
        val actor = currentProfile() ?: return
        runAction { repository.reviewRegistrationRequest(req, approve, note, actor) }
    }

    fun createStaff(name: String, mobile: String, dept: String, tempPin: String, perms: StaffPermission) {
        val actor = currentProfile() ?: return
        runAction { repository.createStaffAccount(name, mobile, dept, tempPin, perms, actor) }
    }

    fun updateStaffPerms(staffUid: String, perms: StaffPermission) {
        val actor = currentProfile() ?: return
        runAction { repository.updateStaffPermissions(staffUid, perms, actor).map { "Permissions saved." } }
    }

    fun setUserStatus(target: UserProfile, status: AccountStatus) {
        val actor = currentProfile() ?: return
        runAction { repository.setUserStatus(target, status, actor).map { "${target.name} marked as ${status.name}." } }
    }

    fun resetUserPin(target: UserProfile, tempPin: String) {
        val actor = currentProfile() ?: return
        runAction { repository.resetUserPin(target, tempPin, actor).map { "PIN reset required for ${target.name} on next login." } }
    }

    fun registerRotatingToken(token: GeneratedQrToken) {
        viewModelScope.launch {
            repository.registerRotatingToken(token)
        }
    }

    fun scanQr(rawPayload: String, onComplete: (Result<String>) -> Unit) {
        val actor = currentProfile() ?: return
        viewModelScope.launch {
            _busy.value = true
            val result = repository.scanAndMarkAttendance(rawPayload, actor, _settings.value, _shifts.value)
            _busy.value = false
            result.onSuccess { showMessage(it, false) }
                .onFailure { showMessage(it.message ?: "Scan failed", true) }
            onComplete(result)
        }
    }

    fun manualCorrection(
        employee: UserProfile,
        dateKey: String,
        checkIn: String,
        checkOut: String,
        status: AttendanceStatus,
        note: String
    ) {
        val actor = currentProfile() ?: return
        runAction {
            repository.manualCorrection(employee, dateKey, checkIn, checkOut, status, note, actor)
                .map { "Attendance corrected for ${employee.name}." }
        }
    }

    fun syncOfflineQueue() {
        val actor = currentProfile() ?: return
        runAction {
            repository.syncPendingQueue(actor).map { count ->
                if (count == 0) "Everything is synced." else "Synced $count queued scan(s)."
            }
        }
    }

    fun saveSettings(updated: OrgSettings) {
        val actor = currentProfile() ?: return
        runAction { repository.saveSettings(updated, actor).map { "Organization settings saved." } }
    }

    fun addShift(shift: Shift) {
        val actor = currentProfile() ?: return
        runAction { repository.addShift(shift, actor).map { "Shift added." } }
    }

    fun deleteShift(shiftId: String) {
        val actor = currentProfile() ?: return
        runAction { repository.deleteShift(shiftId, actor).map { "Shift removed." } }
    }

    fun addHoliday(title: String, dateKey: String) {
        val actor = currentProfile() ?: return
        runAction { repository.addHoliday(title, dateKey, actor).map { "Holiday added." } }
    }

    fun deleteHoliday(holidayId: String) {
        val actor = currentProfile() ?: return
        runAction { repository.deleteHoliday(holidayId, actor).map { "Holiday removed." } }
    }

    fun sendAnnouncement(title: String, body: String) {
        val actor = currentProfile() ?: return
        runAction { repository.sendAnnouncement(title, body, actor).map { "Announcement sent." } }
    }

    fun markNotificationRead(id: String) {
        viewModelScope.launch { repository.markNotificationRead(id) }
    }

    private fun runAction(block: suspend () -> Result<String>) {
        viewModelScope.launch {
            _busy.value = true
            val res = block()
            _busy.value = false
            res.onSuccess { showMessage(it, false) }
                .onFailure { showMessage(it.message ?: "Action failed", true) }
        }
    }

    override fun onCleared() {
        cancelDataJobs()
        super.onCleared()
    }
}
