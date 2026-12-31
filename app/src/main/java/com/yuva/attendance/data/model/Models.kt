package com.yuva.attendance.data.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

const val DEFAULT_ORG_ID = "default"
const val BOOTSTRAP_ADMIN_EMAIL = "aftabmansuri0786986@gmail.com"

enum class UserRole { ADMIN, STAFF, EMPLOYEE;
    companion object {
        fun fromRaw(raw: String?): UserRole = entries.firstOrNull { it.name == raw } ?: EMPLOYEE
    }
}

enum class AccountStatus { PENDING, ACTIVE, REJECTED, DEACTIVATED;
    companion object {
        fun fromRaw(raw: String?): AccountStatus = entries.firstOrNull { it.name == raw } ?: PENDING
    }
}

enum class AttendanceStatus { PRESENT, LATE, HALF_DAY, ABSENT;
    companion object {
        fun fromRaw(raw: String?): AttendanceStatus = entries.firstOrNull { it.name == raw } ?: PRESENT
    }
}

enum class ReportFilter { DAILY, WEEKLY, MONTHLY, EMPLOYEE, LATE, ABSENT }

sealed class UiState<out T> {
    data object Loading : UiState<Nothing>()
    data class Success<T>(val data: T) : UiState<T>()
    data class Error(val message: String) : UiState<Nothing>()
}

@Keep
@IgnoreExtraProperties
data class Organization(
    @DocumentId val id: String = "",
    val name: String = "YUVA Attendance",
    val adminUid: String = "",
    val adminEmail: String = "",
    val qrSecret: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val orgId: String = DEFAULT_ORG_ID,
    val employeeCode: String = "",
    val name: String = "",
    val mobile: String = "",
    val email: String = "",
    val role: String = UserRole.EMPLOYEE.name,
    val status: String = AccountStatus.PENDING.name,
    val department: String = "Office",
    val shiftId: String = "default_shift",
    val location: String = "Main Office",
    val mustChangePin: Boolean = false,
    val pinHash: String = "",
    val pinSalt: String = "",
    val qrKey: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val parsedRole: UserRole get() = UserRole.fromRaw(role)
    val parsedStatus: AccountStatus get() = AccountStatus.fromRaw(status)
}

@Keep
@IgnoreExtraProperties
data class RegistrationRequest(
    @DocumentId val id: String = "",
    val orgId: String = DEFAULT_ORG_ID,
    val userId: String = "",
    val name: String = "",
    val mobile: String = "",
    val department: String = "Office",
    val shiftId: String = "default_shift",
    val status: String = "PENDING",
    val approverId: String = "",
    val approverName: String = "",
    val reviewNote: String = "",
    @ServerTimestamp val reviewedAt: Timestamp? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class AttendanceRecord(
    @DocumentId val id: String = "",
    val orgId: String = DEFAULT_ORG_ID,
    val userId: String = "",
    val employeeCode: String = "",
    val employeeName: String = "",
    val dateKey: String = "",
    val checkInTime: String = "",
    val checkOutTime: String = "",
    val status: String = AttendanceStatus.PRESENT.name,
    val shiftId: String = "default_shift",
    val location: String = "Main Office",
    val markedByUid: String = "",
    val markedByName: String = "",
    val tokenId: String = "",
    val workingMinutes: Long = 0L,
    val correctionNote: String = "",
    val correctedByUid: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val parsedStatus: AttendanceStatus get() = AttendanceStatus.fromRaw(status)
}

@Keep
@IgnoreExtraProperties
data class StaffPermission(
    @DocumentId val id: String = "",
    val orgId: String = DEFAULT_ORG_ID,
    val staffUid: String = "",
    val canScanQr: Boolean = true,
    val canMarkAttendance: Boolean = true,
    val canViewEmployees: Boolean = true,
    val canApproveRequests: Boolean = false,
    val canViewReports: Boolean = true,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class AppNotification(
    @DocumentId val id: String = "",
    val orgId: String = DEFAULT_ORG_ID,
    val targetUserId: String = "",
    val targetRole: String = "ALL",
    val title: String = "",
    val body: String = "",
    val type: String = "ANNOUNCEMENT",
    val read: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class OrgSettings(
    @DocumentId val id: String = "",
    val orgId: String = DEFAULT_ORG_ID,
    val orgName: String = "YUVA Attendance",
    val defaultStartTime: String = "09:30",
    val lateAfterTime: String = "09:30",
    val halfDayAfterTime: String = "12:30",
    val qrRotationSeconds: Long = 5L,
    val weeklyOffDays: List<String> = listOf("SUNDAY"),
    val locations: List<String> = listOf("Main Office"),
    val dailyReminderEnabled: Boolean = true,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class AuditLog(
    @DocumentId val id: String = "",
    val orgId: String = DEFAULT_ORG_ID,
    val actorUid: String = "",
    val actorName: String = "",
    val actorRole: String = "ADMIN",
    val action: String = "",
    val target: String = "",
    val details: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class Holiday(
    @DocumentId val id: String = "",
    val orgId: String = DEFAULT_ORG_ID,
    val title: String = "",
    val dateKey: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class Shift(
    @DocumentId val id: String = "",
    val orgId: String = DEFAULT_ORG_ID,
    val name: String = "General Shift",
    val startTime: String = "09:30",
    val lateAfterTime: String = "09:30",
    val halfDayAfterTime: String = "12:30",
    val endTime: String = "18:00",
    val location: String = "Main Office",
    @ServerTimestamp val createdAt: Timestamp? = null
)
