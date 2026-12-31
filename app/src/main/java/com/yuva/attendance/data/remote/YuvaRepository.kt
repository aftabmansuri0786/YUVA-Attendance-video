package com.yuva.attendance.data.remote

import android.content.Context
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import com.yuva.attendance.R
import com.yuva.attendance.data.local.AppDatabase
import com.yuva.attendance.data.local.CachedAttendanceEntity
import com.yuva.attendance.data.local.CachedUserEntity
import com.yuva.attendance.data.local.PendingSyncEntity
import com.yuva.attendance.data.model.AccountStatus
import com.yuva.attendance.data.model.AppNotification
import com.yuva.attendance.data.model.AttendanceRecord
import com.yuva.attendance.data.model.AttendanceStatus
import com.yuva.attendance.data.model.AuditLog
import com.yuva.attendance.data.model.DEFAULT_ORG_ID
import com.yuva.attendance.data.model.Holiday
import com.yuva.attendance.data.model.OrgSettings
import com.yuva.attendance.data.model.RegistrationRequest
import com.yuva.attendance.data.model.Shift
import com.yuva.attendance.data.model.StaffPermission
import com.yuva.attendance.data.model.UserProfile
import com.yuva.attendance.data.model.UserRole
import com.yuva.attendance.util.CryptoUtils
import com.yuva.attendance.util.GeneratedQrToken
import com.yuva.attendance.util.QrTokenManager
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class YuvaRepository(
    private val db: FirebaseFirestore,
    private val localDb: AppDatabase
) {
    constructor(context: Context) : this(
        db = FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        ),
        localDb = AppDatabase.getInstance(context.applicationContext)
    )

    private val auth = Firebase.auth
    private val dao = localDb.yuvaDao()

    private fun requireUserId(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("Please sign in with Google first.")

    fun todayDateKey(): String = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
    fun currentTimeHm(): String = SimpleDateFormat("HH:mm", Locale.US).format(Date())

    private fun parseMinutes(hm: String): Int {
        val parts = hm.split(":")
        val h = parts.getOrNull(0)?.toIntOrNull() ?: 0
        val m = parts.getOrNull(1)?.toIntOrNull() ?: 0
        return h * 60 + m
    }

    private fun computeStatus(timeHm: String, lateAfter: String, halfDayAfter: String): AttendanceStatus {
        val nowMin = parseMinutes(timeHm)
        val lateMin = parseMinutes(lateAfter)
        val halfMin = parseMinutes(halfDayAfter)
        return when {
            nowMin > halfMin -> AttendanceStatus.HALF_DAY
            nowMin > lateMin -> AttendanceStatus.LATE
            else -> AttendanceStatus.PRESENT
        }
    }

    // ---- Realtime Streams ----

    fun observeCurrentUserProfile(uid: String): Flow<UserProfile?> = flow {
        val path = "users/$uid"
        emitAll(
            db.collection("users").document(uid)
                .snapshots()
                .map { it.toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .catch { error ->
                    val fsErr = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                    if (fsErr == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == uid) handleFirestoreError(fsErr ?: error, OperationType.GET, path)
                    throw error
                }
        )
    }

    fun observeStaffPermissions(uid: String): Flow<StaffPermission?> = flow {
        val path = "staff_permissions/$uid"
        emitAll(
            db.collection("staff_permissions").document(uid)
                .snapshots()
                .map { it.toObject(StaffPermission::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .catch { error ->
                    val fsErr = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                    if (fsErr == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == uid) handleFirestoreError(fsErr ?: error, OperationType.GET, path)
                    throw error
                }
        )
    }

    fun observeAllUsers(): Flow<List<UserProfile>> = flow {
        val uid = requireUserId()
        emitAll(
            db.collection("users").snapshots()
                .map { snap ->
                    val list = snap.toObjects(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedBy { it.name.lowercase(Locale.getDefault()) }
                    runCatching {
                        dao.upsertUsers(
                            list.map {
                                CachedUserEntity(it.id, it.employeeCode, it.name, it.mobile, it.role, it.status, it.department, it.shiftId, it.location)
                            }
                        )
                    }
                    list
                }
                .catch { error ->
                    val fsErr = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                    if (fsErr == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == uid) handleFirestoreError(fsErr ?: error, OperationType.LIST, "users")
                    throw error
                }
        )
    }

    fun observeAllStaffPermissions(): Flow<Map<String, StaffPermission>> = flow {
        val uid = requireUserId()
        emitAll(
            db.collection("staff_permissions").snapshots()
                .map { snap ->
                    snap.toObjects(StaffPermission::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .associateBy { it.staffUid.ifBlank { it.id } }
                }
                .catch { error ->
                    val fsErr = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                    if (fsErr == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == uid) handleFirestoreError(fsErr ?: error, OperationType.LIST, "staff_permissions")
                    throw error
                }
        )
    }

    fun observeRegistrationRequests(forUserOnlyUid: String? = null): Flow<List<RegistrationRequest>> = flow {
        val uid = requireUserId()
        val query: Query = if (forUserOnlyUid != null) {
            db.collection("registration_requests").whereEqualTo("userId", forUserOnlyUid)
        } else {
            db.collection("registration_requests")
        }
        emitAll(
            query.snapshots()
                .map { snap ->
                    snap.toObjects(RegistrationRequest::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt?.seconds ?: 0L }
                }
                .catch { error ->
                    val fsErr = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                    if (fsErr == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == uid) handleFirestoreError(fsErr ?: error, OperationType.LIST, "registration_requests")
                    throw error
                }
        )
    }

    fun observeAttendance(forUserOnlyUid: String? = null): Flow<List<AttendanceRecord>> = flow {
        val uid = requireUserId()
        val query: Query = if (forUserOnlyUid != null) {
            db.collection("attendance").whereEqualTo("userId", forUserOnlyUid)
        } else {
            db.collection("attendance")
        }
        emitAll(
            query.snapshots()
                .map { snap ->
                    val list = snap.toObjects(AttendanceRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedWith(compareByDescending<AttendanceRecord> { it.dateKey }.thenByDescending { it.checkInTime })
                    runCatching {
                        dao.upsertAttendance(
                            list.map {
                                CachedAttendanceEntity(
                                    it.id.ifBlank { "${it.dateKey}_${it.userId}" },
                                    it.userId, it.employeeCode, it.employeeName, it.dateKey,
                                    it.checkInTime, it.checkOutTime, it.status, it.shiftId, it.location, it.workingMinutes
                                )
                            }
                        )
                    }
                    list
                }
                .catch { error ->
                    val fsErr = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                    if (fsErr == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == uid) handleFirestoreError(fsErr ?: error, OperationType.LIST, "attendance")
                    throw error
                }
        )
    }

    fun observeSettings(): Flow<OrgSettings> = flow {
        val uid = requireUserId()
        emitAll(
            db.collection("settings").document(DEFAULT_ORG_ID).snapshots()
                .map { it.toObject(OrgSettings::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) ?: OrgSettings() }
                .catch { error ->
                    val fsErr = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                    if (fsErr == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == uid) handleFirestoreError(fsErr ?: error, OperationType.GET, "settings/$DEFAULT_ORG_ID")
                    throw error
                }
        )
    }

    fun observeShifts(): Flow<List<Shift>> = flow {
        val uid = requireUserId()
        emitAll(
            db.collection("shifts").snapshots()
                .map { it.toObjects(Shift::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .catch { error ->
                    val fsErr = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                    if (fsErr == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == uid) handleFirestoreError(fsErr ?: error, OperationType.LIST, "shifts")
                    throw error
                }
        )
    }

    fun observeHolidays(): Flow<List<Holiday>> = flow {
        val uid = requireUserId()
        emitAll(
            db.collection("holidays").snapshots()
                .map { snap ->
                    snap.toObjects(Holiday::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedBy { it.dateKey }
                }
                .catch { error ->
                    val fsErr = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                    if (fsErr == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == uid) handleFirestoreError(fsErr ?: error, OperationType.LIST, "holidays")
                    throw error
                }
        )
    }

    fun observeNotifications(isAdmin: Boolean, uid: String): Flow<List<AppNotification>> = flow {
        val query = if (isAdmin) {
            db.collection("notifications")
        } else {
            db.collection("notifications").whereEqualTo("targetUserId", uid)
        }
        emitAll(
            query.snapshots()
                .map { snap ->
                    snap.toObjects(AppNotification::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt?.seconds ?: 0L }
                }
                .catch { error ->
                    val fsErr = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                    if (fsErr == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == uid) handleFirestoreError(fsErr ?: error, OperationType.LIST, "notifications")
                    throw error
                }
        )
    }

    fun observeBroadcastNotifications(): Flow<List<AppNotification>> = flow {
        val uid = requireUserId()
        emitAll(
            db.collection("notifications").whereEqualTo("targetRole", "ALL").snapshots()
                .map { snap ->
                    snap.toObjects(AppNotification::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt?.seconds ?: 0L }
                }
                .catch { error ->
                    val fsErr = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                    if (fsErr == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == uid) handleFirestoreError(fsErr ?: error, OperationType.LIST, "notifications")
                    throw error
                }
        )
    }

    fun observeAuditLogs(): Flow<List<AuditLog>> = flow {
        val uid = requireUserId()
        emitAll(
            db.collection("audit_logs").snapshots()
                .map { snap ->
                    snap.toObjects(AuditLog::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt?.seconds ?: 0L }
                        .take(100)
                }
                .catch { error ->
                    val fsErr = generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                    if (fsErr == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == uid) handleFirestoreError(fsErr ?: error, OperationType.LIST, "audit_logs")
                    throw error
                }
        )
    }

    fun observePendingSync(): Flow<List<PendingSyncEntity>> = dao.observePendingSync()
    fun observeCachedUsers(): Flow<List<CachedUserEntity>> = dao.observeUsers()
    fun observeCachedAttendance(): Flow<List<CachedAttendanceEntity>> = dao.observeAttendance()

    // ---- Account Provisioning & Auth Profile ----

    suspend fun initializeBootstrapAdmin(name: String, mobile: String, pin: String): Result<Unit> {
        val currentUser = auth.currentUser ?: return Result.failure(IllegalStateException("Not signed in"))
        val uid = currentUser.uid
        val email = currentUser.email.orEmpty()
        if (!currentUser.isEmailVerified || !email.equals(com.yuva.attendance.data.model.BOOTSTRAP_ADMIN_EMAIL, ignoreCase = true)) {
            return Result.failure(IllegalStateException("This Google account is not authorized to initialize the workspace."))
        }
        return try {
            val salt = CryptoUtils.generateRandomHex(16)
            val hash = CryptoUtils.hashPin(pin, salt)
            val qrKey = CryptoUtils.generateRandomHex(24)

            val orgRef = db.collection("organizations").document(DEFAULT_ORG_ID)
            val userRef = db.collection("users").document(uid)
            val settingsRef = db.collection("settings").document(DEFAULT_ORG_ID)
            val shiftRef = db.collection("shifts").document("default_shift")

            val orgExists = orgRef.get().await().exists()
            val settingsExists = settingsRef.get().await().exists()
            val shiftExists = shiftRef.get().await().exists()
            val userExists = userRef.get().await().exists()

            val batch = db.batch()
            if (!orgExists) {
                val orgPayload = mapOf(
                    "name" to "YUVA Attendance",
                    "adminUid" to uid,
                    "adminEmail" to email,
                    "qrSecret" to CryptoUtils.generateRandomHex(24),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                batch.set(orgRef, orgPayload)
            }
            if (!userExists) {
                val userPayload = mapOf(
                    "orgId" to DEFAULT_ORG_ID,
                    "employeeCode" to "ADM-001",
                    "name" to name.trim(),
                    "mobile" to mobile.trim(),
                    "email" to email,
                    "role" to UserRole.ADMIN.name,
                    "status" to AccountStatus.ACTIVE.name,
                    "department" to "Management",
                    "shiftId" to "default_shift",
                    "location" to "Main Office",
                    "mustChangePin" to false,
                    "pinHash" to hash,
                    "pinSalt" to salt,
                    "qrKey" to qrKey,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                batch.set(userRef, userPayload)
            }
            if (!settingsExists) {
                val settingsPayload = mapOf(
                    "orgId" to DEFAULT_ORG_ID,
                    "orgName" to "YUVA Attendance",
                    "defaultStartTime" to "09:30",
                    "lateAfterTime" to "09:30",
                    "halfDayAfterTime" to "12:30",
                    "qrRotationSeconds" to 5L,
                    "weeklyOffDays" to listOf("SUNDAY"),
                    "locations" to listOf("Main Office"),
                    "dailyReminderEnabled" to true,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                batch.set(settingsRef, settingsPayload)
            }
            if (!shiftExists) {
                val shiftPayload = mapOf(
                    "orgId" to DEFAULT_ORG_ID,
                    "name" to "General Shift",
                    "startTime" to "09:30",
                    "lateAfterTime" to "09:30",
                    "halfDayAfterTime" to "12:30",
                    "endTime" to "18:00",
                    "location" to "Main Office",
                    "createdAt" to FieldValue.serverTimestamp()
                )
                batch.set(shiftRef, shiftPayload)
            }
            batch.commit().await()

            logAudit(uid, name.trim(), "ADMIN", "ADMIN_PROVISIONED", uid, "Initialized YUVA workspace")
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "organizations/$DEFAULT_ORG_ID")
            Result.failure(e)
        }
    }

    suspend fun submitEmployeeRegistration(
        name: String,
        mobile: String,
        department: String,
        pin: String,
        shiftId: String = "default_shift"
    ): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val email = auth.currentUser?.email ?: ""
        return try {
            require(name.trim().length >= 2) { "Name must be at least 2 characters." }
            require(mobile.trim().matches(Regex("^[0-9]{10,15}$"))) { "Enter a valid 10-digit mobile number." }
            require(pin.length >= 6) { "PIN/Password must be at least 6 characters." }

            // Duplicate mobile check (best effort; Admin & Staff can also verify before approval)
            val salt = CryptoUtils.generateRandomHex(16)
            val hash = CryptoUtils.hashPin(pin, salt)
            val code = "EMP-${(1000..9999).random()}"
            val qrKey = CryptoUtils.generateRandomHex(24)

            val userPayload = mapOf(
                "orgId" to DEFAULT_ORG_ID,
                "employeeCode" to code,
                "name" to name.trim(),
                "mobile" to mobile.trim(),
                "email" to email,
                "role" to UserRole.EMPLOYEE.name,
                "status" to AccountStatus.PENDING.name,
                "department" to department.trim().ifBlank { "Office" },
                "shiftId" to shiftId,
                "location" to "Main Office",
                "mustChangePin" to false,
                "pinHash" to hash,
                "pinSalt" to salt,
                "qrKey" to qrKey,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            val reqRef = db.collection("registration_requests").document("req_${uid}_${System.currentTimeMillis()}")
            val reqPayload = mapOf(
                "orgId" to DEFAULT_ORG_ID,
                "userId" to uid,
                "name" to name.trim(),
                "mobile" to mobile.trim(),
                "department" to department.trim().ifBlank { "Office" },
                "shiftId" to shiftId,
                "status" to "PENDING",
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            val batch = db.batch()
            batch.set(db.collection("users").document(uid), userPayload)
            batch.set(reqRef, reqPayload)
            batch.commit().await()

            pushNotification(
                targetUserId = null,
                targetRole = "ADMIN",
                title = "New Employee Registration",
                body = "${name.trim()} (${mobile.trim()}) requested access.",
                type = "REGISTRATION_NEW"
            )
            logAudit(uid, name.trim(), "EMPLOYEE", "REGISTER_REQUEST", reqRef.id, "Self-registration submitted for ${mobile.trim()}")
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "registration_requests")
            Result.failure(e)
        }
    }

    suspend fun updateOwnPin(newPin: String): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        return try {
            require(newPin.length >= 6) { "PIN/Password must be at least 6 characters." }
            val salt = CryptoUtils.generateRandomHex(16)
            val hash = CryptoUtils.hashPin(newPin, salt)
            db.collection("users").document(uid).update(
                mapOf(
                    "pinHash" to hash,
                    "pinSalt" to salt,
                    "mustChangePin" to false,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "users/$uid")
            Result.failure(e)
        }
    }

    // ---- Atomic Approval / Rejection ----

    suspend fun reviewRegistrationRequest(
        request: RegistrationRequest,
        approve: Boolean,
        reviewNote: String,
        actor: UserProfile
    ): Result<String> {
        val uid = requireUserId()
        return try {
            val newReqStatus = if (approve) "APPROVED" else "REJECTED"
            val newUserStatus = if (approve) AccountStatus.ACTIVE.name else AccountStatus.REJECTED.name
            val reqRef = db.collection("registration_requests").document(request.id)
            val userRef = db.collection("users").document(request.userId)

            db.runTransaction { tx ->
                val reqSnap = tx.get(reqRef)
                val currentStatus = reqSnap.getString("status") ?: ""
                if (currentStatus != "PENDING") {
                    throw IllegalStateException("This request was already $currentStatus.")
                }
                tx.update(
                    reqRef,
                    mapOf(
                        "status" to newReqStatus,
                        "approverId" to uid,
                        "approverName" to actor.name,
                        "reviewNote" to reviewNote.trim().take(240),
                        "reviewedAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                tx.update(
                    userRef,
                    mapOf(
                        "status" to newUserStatus,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }.await()

            pushNotification(
                targetUserId = request.userId,
                targetRole = "EMPLOYEE",
                title = if (approve) "Registration Approved" else "Registration Rejected",
                body = if (approve) "Your YUVA account is now active. You can view your rotating QR."
                else "Request rejected${if (reviewNote.isNotBlank()) ": $reviewNote" else "."}",
                type = if (approve) "REGISTRATION_APPROVED" else "REGISTRATION_REJECTED"
            )
            logAudit(
                uid, actor.name, actor.role,
                if (approve) "APPROVE_EMPLOYEE" else "REJECT_EMPLOYEE",
                request.userId,
                "${if (approve) "Approved" else "Rejected"} ${request.name} (${request.mobile})"
            )
            Result.success(if (approve) "${request.name} approved successfully." else "${request.name} rejected.")
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "registration_requests/${request.id}")
            Result.failure(e)
        }
    }

    // ---- Admin: Staff Creation, Permissions, Deactivation, PIN Reset ----

    suspend fun createStaffAccount(
        name: String,
        mobile: String,
        department: String,
        tempPin: String,
        perms: StaffPermission,
        actor: UserProfile
    ): Result<String> {
        val adminUid = requireUserId()
        return try {
            require(name.trim().length >= 2) { "Name is required." }
            require(mobile.trim().matches(Regex("^[0-9]{10,15}$"))) { "Valid 10-digit mobile required." }
            require(tempPin.length >= 6) { "Temporary PIN must be at least 6 characters." }

            val staffUid = "staff_${mobile.trim()}"
            val salt = CryptoUtils.generateRandomHex(16)
            val hash = CryptoUtils.hashPin(tempPin, salt)
            val staffCode = "STF-${mobile.trim().takeLast(4)}"

            val existing = db.collection("users").whereEqualTo("mobile", mobile.trim()).get().await()
            if (!existing.isEmpty) {
                return Result.failure(IllegalStateException("Mobile number already registered."))
            }

            val userPayload = mapOf(
                "orgId" to DEFAULT_ORG_ID,
                "employeeCode" to staffCode,
                "name" to name.trim(),
                "mobile" to mobile.trim(),
                "role" to UserRole.STAFF.name,
                "status" to AccountStatus.ACTIVE.name,
                "department" to department.trim().ifBlank { "Operations" },
                "shiftId" to "default_shift",
                "location" to "Main Office",
                "mustChangePin" to true,
                "pinHash" to hash,
                "pinSalt" to salt,
                "qrKey" to CryptoUtils.generateRandomHex(24),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            val permPayload = mapOf(
                "orgId" to DEFAULT_ORG_ID,
                "staffUid" to staffUid,
                "canScanQr" to perms.canScanQr,
                "canMarkAttendance" to perms.canMarkAttendance,
                "canViewEmployees" to perms.canViewEmployees,
                "canApproveRequests" to perms.canApproveRequests,
                "canViewReports" to perms.canViewReports,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            val batch = db.batch()
            batch.set(db.collection("users").document(staffUid), userPayload)
            batch.set(db.collection("staff_permissions").document(staffUid), permPayload)
            batch.commit().await()

            logAudit(adminUid, actor.name, actor.role, "CREATE_STAFF", staffUid, "Created staff ${name.trim()} ($mobile)")
            Result.success("Staff account created: ${name.trim()} ($staffCode)")
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "users")
            Result.failure(e)
        }
    }

    suspend fun updateStaffPermissions(staffUid: String, perms: StaffPermission, actor: UserProfile): Result<Unit> {
        val adminUid = requireUserId()
        return try {
            db.collection("staff_permissions").document(staffUid).set(
                mapOf(
                    "orgId" to DEFAULT_ORG_ID,
                    "staffUid" to staffUid,
                    "canScanQr" to perms.canScanQr,
                    "canMarkAttendance" to perms.canMarkAttendance,
                    "canViewEmployees" to perms.canViewEmployees,
                    "canApproveRequests" to perms.canApproveRequests,
                    "canViewReports" to perms.canViewReports,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            logAudit(adminUid, actor.name, actor.role, "UPDATE_PERMISSIONS", staffUid, "Updated staff permissions")
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "staff_permissions/$staffUid")
            Result.failure(e)
        }
    }

    suspend fun setUserStatus(target: UserProfile, status: AccountStatus, actor: UserProfile): Result<Unit> {
        val adminUid = requireUserId()
        return try {
            db.collection("users").document(target.id).update(
                mapOf("status" to status.name, "updatedAt" to FieldValue.serverTimestamp())
            ).await()
            logAudit(adminUid, actor.name, actor.role, "USER_STATUS_${status.name}", target.id, "Changed ${target.name} to ${status.name}")
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "users/${target.id}")
            Result.failure(e)
        }
    }

    suspend fun resetUserPin(target: UserProfile, tempPin: String, actor: UserProfile): Result<Unit> {
        val adminUid = requireUserId()
        return try {
            require(tempPin.length >= 6) { "Temporary PIN must be at least 6 characters." }
            val salt = CryptoUtils.generateRandomHex(16)
            val hash = CryptoUtils.hashPin(tempPin, salt)
            db.collection("users").document(target.id).update(
                mapOf(
                    "pinHash" to hash,
                    "pinSalt" to salt,
                    "mustChangePin" to true,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            logAudit(adminUid, actor.name, actor.role, "PIN_RESET", target.id, "Forced PIN reset for ${target.name}")
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "users/${target.id}")
            Result.failure(e)
        }
    }

    // ---- Rotating QR Generation & Atomic Scan Redemption ----

    suspend fun registerRotatingToken(token: GeneratedQrToken): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        return try {
            val payload = mapOf(
                "orgId" to DEFAULT_ORG_ID,
                "userId" to uid,
                "employeeCode" to token.employeeCode,
                "window" to token.window,
                "expiresAtMs" to token.expiresAtMs,
                "signature" to token.signature,
                "used" to false,
                "createdAt" to FieldValue.serverTimestamp()
            )
            db.collection("qr_tokens").document(token.tokenId).set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "qr_tokens/${token.tokenId}")
            Result.failure(e)
        }
    }

    suspend fun scanAndMarkAttendance(
        rawPayload: String,
        actor: UserProfile,
        settings: OrgSettings,
        shifts: List<Shift>
    ): Result<String> {
        val scannerUid = requireUserId()
        val parsed = QrTokenManager.parsePayload(rawPayload)
            ?: return Result.failure(IllegalArgumentException("Invalid QR format. Scan an employee's YUVA rotating QR."))

        return try {
            val userSnap = db.collection("users").document(parsed.userId).get().await()
            val employee = userSnap.toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                ?: return Result.failure(IllegalArgumentException("Employee not found."))

            if (employee.parsedStatus != AccountStatus.ACTIVE) {
                return Result.failure(IllegalStateException("Employee account is ${employee.status}."))
            }

            val (valid, reason) = QrTokenManager.verifyToken(parsed, employee.qrKey)
            if (!valid) {
                return Result.failure(IllegalStateException(reason ?: "Invalid QR token."))
            }

            val dateKey = todayDateKey()
            val timeHm = currentTimeHm()
            val shift = shifts.firstOrNull { it.id == employee.shiftId }
            val lateAfter = shift?.lateAfterTime ?: settings.lateAfterTime
            val halfDayAfter = shift?.halfDayAfterTime ?: settings.halfDayAfterTime
            val status = computeStatus(timeHm, lateAfter, halfDayAfter)
            val recordId = "${dateKey}_${employee.id}".replace(Regex("[^a-zA-Z0-9_\\-]"), "")
            val tokenRef = db.collection("qr_tokens").document(parsed.tokenId)
            val attRef = db.collection("attendance").document(recordId)

            val outcomeMessage = db.runTransaction { tx ->
                val tokSnap = tx.get(tokenRef)
                if (tokSnap.exists()) {
                    if (tokSnap.getBoolean("used") == true) {
                        throw IllegalStateException("QR token already used! Proxy or screenshot scan rejected.")
                    }
                    tx.update(tokenRef, mapOf("used" to true, "usedByUid" to scannerUid))
                }

                val attSnap = tx.get(attRef)
                if (!attSnap.exists()) {
                    tx.set(
                        attRef,
                        mapOf(
                            "orgId" to DEFAULT_ORG_ID,
                            "userId" to employee.id,
                            "employeeCode" to employee.employeeCode.ifBlank { employee.id.take(8) },
                            "employeeName" to employee.name,
                            "dateKey" to dateKey,
                            "checkInTime" to timeHm,
                            "status" to status.name,
                            "shiftId" to employee.shiftId,
                            "location" to employee.location.ifBlank { "Main Office" },
                            "markedByUid" to scannerUid,
                            "markedByName" to actor.name,
                            "tokenId" to parsed.tokenId,
                            "workingMinutes" to 0L,
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                    "CHECK_IN|${employee.name}|$timeHm|${status.name}"
                } else {
                    val existingOut = attSnap.getString("checkOutTime").orEmpty()
                    if (existingOut.isNotBlank()) {
                        throw IllegalStateException("Duplicate scan: ${employee.name} already checked out today at $existingOut.")
                    }
                    val checkIn = attSnap.getString("checkInTime").orEmpty()
                    val mins = (parseMinutes(timeHm) - parseMinutes(checkIn)).coerceAtLeast(0).toLong()
                    tx.update(
                        attRef,
                        mapOf(
                            "checkOutTime" to timeHm,
                            "workingMinutes" to mins,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                    "CHECK_OUT|${employee.name}|$timeHm|$mins"
                }
            }.await()

            val parts = outcomeMessage.split("|")
            val msg = if (parts[0] == "CHECK_IN") {
                pushNotification(
                    targetUserId = employee.id,
                    targetRole = "EMPLOYEE",
                    title = if (parts[3] == "LATE") "Late Check-In Recorded" else "Check-In Successful",
                    body = "Marked ${parts[3]} at ${parts[2]} on $dateKey.",
                    type = if (parts[3] == "LATE") "ATTENDANCE_LATE" else "ATTENDANCE_OK"
                )
                "Check-In: ${parts[1]} (${parts[3]}) at ${parts[2]}"
            } else {
                pushNotification(
                    targetUserId = employee.id,
                    targetRole = "EMPLOYEE",
                    title = "Check-Out Recorded",
                    body = "Checked out at ${parts[2]} (${parts[3]} min worked).",
                    type = "ATTENDANCE_OK"
                )
                "Check-Out: ${parts[1]} at ${parts[2]} (${parts[3]} min)"
            }
            logAudit(scannerUid, actor.name, actor.role, "QR_ATTENDANCE", employee.id, msg)
            Result.success(msg)
        } catch (e: CancellationException) {
            throw e
        } catch (e: FirebaseFirestoreException) {
            if (e.code == FirebaseFirestoreException.Code.UNAVAILABLE) {
                dao.enqueuePendingSync(
                    PendingSyncEntity(
                        userId = parsed.userId,
                        employeeCode = parsed.employeeCode,
                        employeeName = parsed.employeeCode,
                        dateKey = todayDateKey(),
                        timeStr = currentTimeHm(),
                        status = computeStatus(currentTimeHm(), settings.lateAfterTime, settings.halfDayAfterTime).name,
                        location = "Main Office",
                        tokenId = parsed.tokenId,
                        createdAtMs = System.currentTimeMillis()
                    )
                )
                Result.success("Offline: queued scan locally for automatic sync.")
            } else {
                handleFirestoreError(e, OperationType.WRITE, "attendance")
                Result.failure(e)
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun manualCorrection(
        employee: UserProfile,
        dateKey: String,
        checkInTime: String,
        checkOutTime: String,
        status: AttendanceStatus,
        note: String,
        actor: UserProfile
    ): Result<Unit> {
        val adminUid = requireUserId()
        return try {
            val recordId = "${dateKey}_${employee.id}".replace(Regex("[^a-zA-Z0-9_\\-]"), "")
            val attRef = db.collection("attendance").document(recordId)
            val snap = attRef.get().await()
            val workingMins = if (checkOutTime.isNotBlank()) {
                (parseMinutes(checkOutTime) - parseMinutes(checkInTime)).coerceAtLeast(0).toLong()
            } else 0L

            if (!snap.exists()) {
                attRef.set(
                    mapOf(
                        "orgId" to DEFAULT_ORG_ID,
                        "userId" to employee.id,
                        "employeeCode" to employee.employeeCode.ifBlank { employee.id.take(8) },
                        "employeeName" to employee.name,
                        "dateKey" to dateKey,
                        "checkInTime" to checkInTime,
                        "checkOutTime" to checkOutTime,
                        "status" to status.name,
                        "shiftId" to employee.shiftId,
                        "location" to employee.location,
                        "markedByUid" to adminUid,
                        "markedByName" to actor.name,
                        "workingMinutes" to workingMins,
                        "correctionNote" to note.trim().take(240),
                        "correctedByUid" to adminUid,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    ).filterValues { v -> v !is String || v.isNotBlank() || v == "" }
                ).await()
            } else {
                attRef.update(
                    mapOf(
                        "checkInTime" to checkInTime,
                        "checkOutTime" to checkOutTime,
                        "status" to status.name,
                        "workingMinutes" to workingMins,
                        "correctionNote" to note.trim().take(240),
                        "correctedByUid" to adminUid,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            logAudit(adminUid, actor.name, actor.role, "ATTENDANCE_CORRECTION", recordId, "${employee.name} $dateKey -> ${status.name}: $note")
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "attendance")
            Result.failure(e)
        }
    }

    suspend fun syncPendingQueue(actor: UserProfile): Result<Int> {
        val uid = requireUserId()
        return try {
            val pending = dao.getPendingSyncList()
            var synced = 0
            for (item in pending) {
                val recordId = "${item.dateKey}_${item.userId}".replace(Regex("[^a-zA-Z0-9_\\-]"), "")
                val attRef = db.collection("attendance").document(recordId)
                val snap = attRef.get().await()
                if (!snap.exists()) {
                    attRef.set(
                        mapOf(
                            "orgId" to DEFAULT_ORG_ID,
                            "userId" to item.userId,
                            "employeeCode" to item.employeeCode,
                            "employeeName" to item.employeeName,
                            "dateKey" to item.dateKey,
                            "checkInTime" to item.timeStr,
                            "status" to item.status,
                            "location" to item.location,
                            "markedByUid" to uid,
                            "markedByName" to actor.name,
                            "tokenId" to item.tokenId,
                            "workingMinutes" to 0L,
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                }
                dao.deletePendingSync(item.id)
                synced++
            }
            Result.success(synced)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "attendance")
            Result.failure(e)
        }
    }

    // ---- Settings, Shifts, Holidays, Announcements ----

    suspend fun saveSettings(settings: OrgSettings, actor: UserProfile): Result<Unit> {
        val uid = requireUserId()
        return try {
            db.collection("settings").document(DEFAULT_ORG_ID).set(
                mapOf(
                    "orgId" to DEFAULT_ORG_ID,
                    "orgName" to settings.orgName.trim().ifBlank { "YUVA Attendance" },
                    "defaultStartTime" to settings.defaultStartTime,
                    "lateAfterTime" to settings.lateAfterTime,
                    "halfDayAfterTime" to settings.halfDayAfterTime,
                    "qrRotationSeconds" to settings.qrRotationSeconds.coerceIn(5L, 60L),
                    "weeklyOffDays" to settings.weeklyOffDays.take(7),
                    "locations" to settings.locations.take(20),
                    "dailyReminderEnabled" to settings.dailyReminderEnabled,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            logAudit(uid, actor.name, actor.role, "UPDATE_SETTINGS", DEFAULT_ORG_ID, "Late after ${settings.lateAfterTime}, QR ${settings.qrRotationSeconds}s")
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "settings/$DEFAULT_ORG_ID")
            Result.failure(e)
        }
    }

    suspend fun addShift(shift: Shift, actor: UserProfile): Result<Unit> {
        val uid = requireUserId()
        return try {
            val id = "shift_${System.currentTimeMillis()}"
            db.collection("shifts").document(id).set(
                mapOf(
                    "orgId" to DEFAULT_ORG_ID,
                    "name" to shift.name.trim(),
                    "startTime" to shift.startTime,
                    "lateAfterTime" to shift.lateAfterTime,
                    "halfDayAfterTime" to shift.halfDayAfterTime,
                    "endTime" to shift.endTime,
                    "location" to shift.location.trim().ifBlank { "Main Office" },
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()
            logAudit(uid, actor.name, actor.role, "ADD_SHIFT", id, "Added shift ${shift.name}")
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "shifts")
            Result.failure(e)
        }
    }

    suspend fun deleteShift(shiftId: String, actor: UserProfile): Result<Unit> {
        val uid = requireUserId()
        return try {
            db.collection("shifts").document(shiftId).delete().await()
            logAudit(uid, actor.name, actor.role, "DELETE_SHIFT", shiftId, "Deleted shift")
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, "shifts/$shiftId")
            Result.failure(e)
        }
    }

    suspend fun addHoliday(title: String, dateKey: String, actor: UserProfile): Result<Unit> {
        val uid = requireUserId()
        return try {
            val id = "hol_${dateKey}"
            db.collection("holidays").document(id).set(
                mapOf(
                    "orgId" to DEFAULT_ORG_ID,
                    "title" to title.trim(),
                    "dateKey" to dateKey.trim(),
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()
            logAudit(uid, actor.name, actor.role, "ADD_HOLIDAY", id, "Added holiday $title ($dateKey)")
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "holidays")
            Result.failure(e)
        }
    }

    suspend fun deleteHoliday(holidayId: String, actor: UserProfile): Result<Unit> {
        val uid = requireUserId()
        return try {
            db.collection("holidays").document(holidayId).delete().await()
            logAudit(uid, actor.name, actor.role, "DELETE_HOLIDAY", holidayId, "Deleted holiday")
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, "holidays/$holidayId")
            Result.failure(e)
        }
    }

    suspend fun sendAnnouncement(title: String, body: String, actor: UserProfile): Result<Unit> {
        val uid = requireUserId()
        return try {
            pushNotification(null, "ALL", title.trim(), body.trim(), "ANNOUNCEMENT")
            logAudit(uid, actor.name, actor.role, "ANNOUNCEMENT", "ALL", title.trim())
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "notifications")
            Result.failure(e)
        }
    }

    suspend fun markNotificationRead(notificationId: String): Result<Unit> {
        return try {
            db.collection("notifications").document(notificationId).update("read", true).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "notifications/$notificationId")
            Result.failure(e)
        }
    }

    private suspend fun pushNotification(
        targetUserId: String?,
        targetRole: String,
        title: String,
        body: String,
        type: String
    ) {
        runCatching {
            val id = "ntf_${System.currentTimeMillis()}_${(100..999).random()}"
            val payload = mutableMapOf<String, Any>(
                "orgId" to DEFAULT_ORG_ID,
                "targetRole" to targetRole,
                "title" to title.take(120),
                "body" to body.take(500),
                "type" to type.take(40),
                "read" to false,
                "createdAt" to FieldValue.serverTimestamp()
            )
            if (!targetUserId.isNullOrBlank()) payload["targetUserId"] = targetUserId
            db.collection("notifications").document(id).set(payload).await()
        }
    }

    private suspend fun logAudit(
        actorUid: String,
        actorName: String,
        actorRole: String,
        action: String,
        target: String,
        details: String
    ) {
        runCatching {
            val id = "aud_${System.currentTimeMillis()}_${(100..999).random()}"
            db.collection("audit_logs").document(id).set(
                mapOf(
                    "orgId" to DEFAULT_ORG_ID,
                    "actorUid" to actorUid,
                    "actorName" to actorName.ifBlank { "User" }.take(80),
                    "actorRole" to actorRole,
                    "action" to action.take(60),
                    "target" to target.take(120),
                    "details" to details.take(400),
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()
        }
    }
}
