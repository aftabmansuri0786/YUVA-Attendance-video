package com.yuva.attendance

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.yuva.attendance.auth.attemptAutoSignIn
import com.yuva.attendance.auth.signOutUser
import com.yuva.attendance.data.local.PreferencesStore
import com.yuva.attendance.data.model.AccountStatus
import com.yuva.attendance.data.model.UiState
import com.yuva.attendance.data.model.UserProfile
import com.yuva.attendance.data.model.UserRole
import com.yuva.attendance.data.remote.YuvaRepository
import com.yuva.attendance.service.NotificationHelper
import com.yuva.attendance.ui.components.LoadingView
import com.yuva.attendance.ui.components.QuickPrefsRow
import com.yuva.attendance.ui.i18n.AppLanguage
import com.yuva.attendance.ui.i18n.AppStrings
import com.yuva.attendance.ui.i18n.stringsFor
import com.yuva.attendance.ui.screens.AccountStatusScreen
import com.yuva.attendance.ui.screens.AdminDashboardScreen
import com.yuva.attendance.ui.screens.AdminSettingsScreen
import com.yuva.attendance.ui.screens.AuthScreen
import com.yuva.attendance.ui.screens.EmployeeHomeScreen
import com.yuva.attendance.ui.screens.EmployeeQrScreen
import com.yuva.attendance.ui.screens.ForcePinChangeScreen
import com.yuva.attendance.ui.screens.NotificationsScreen
import com.yuva.attendance.ui.screens.OnboardingScreen
import com.yuva.attendance.ui.screens.PeopleAndApprovalsScreen
import com.yuva.attendance.ui.screens.ReportsScreen
import com.yuva.attendance.ui.screens.ScannerScreen
import com.yuva.attendance.ui.screens.StaffDashboardScreen
import com.yuva.attendance.ui.theme.YuvaTheme
import com.yuva.attendance.ui.viewmodel.YuvaViewModel
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        NotificationHelper.ensureChannel(this)
        setContent { YuvaRootApp() }
    }
}

@Composable
private fun YuvaRootApp() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val prefs = remember(context) { PreferencesStore(context) }
    val darkMode by prefs.darkMode.collectAsStateWithLifecycle(initialValue = false)
    val language by prefs.language.collectAsStateWithLifecycle(initialValue = AppLanguage.ENGLISH)
    val strings = remember(language) { stringsFor(language) }

    val credentialManager = remember(context) { CredentialManager.create(context) }
    var currentUser by remember { mutableStateOf(Firebase.auth.currentUser) }

    DisposableEffect(Unit) {
        val listener = FirebaseAuth.AuthStateListener { auth -> currentUser = auth.currentUser }
        Firebase.auth.addAuthStateListener(listener)
        onDispose { Firebase.auth.removeAuthStateListener(listener) }
    }

    LaunchedEffect(Unit) {
        if (currentUser == null) {
            attemptAutoSignIn(
                context = context,
                credentialManager = credentialManager,
                onAuthSuccess = { currentUser = Firebase.auth.currentUser },
                onUnauthenticated = {},
                scope = scope
            )
        }
    }

    val toggleTheme: () -> Unit = { scope.launch { prefs.setDarkMode(!darkMode) } }
    val toggleLang: () -> Unit = {
        scope.launch {
            prefs.setLanguage(if (language == AppLanguage.ENGLISH) AppLanguage.HINDI else AppLanguage.ENGLISH)
        }
    }

    YuvaTheme(darkTheme = darkMode) {
        val user = currentUser
        if (user == null) {
            AuthScreen(
                strings = strings,
                darkMode = darkMode,
                language = language,
                onToggleTheme = toggleTheme,
                onToggleLanguage = toggleLang,
                onAuthSuccess = { currentUser = Firebase.auth.currentUser }
            )
        } else {
            val uid = user.uid
            key(uid) {
                val repo = remember(uid) { YuvaRepository(context) }
                val vm: YuvaViewModel = viewModel(
                    key = uid,
                    factory = viewModelFactory { initializer { YuvaViewModel(uid, repo) } }
                )
                AuthenticatedWorkspace(
                    vm = vm,
                    strings = strings,
                    darkMode = darkMode,
                    language = language,
                    defaultName = user.displayName.orEmpty(),
                    onToggleTheme = toggleTheme,
                    onToggleLanguage = toggleLang,
                    onSignOut = {
                        signOutUser(credentialManager, scope) {
                            currentUser = null
                        }
                    }
                )
            }
        }
    }
}

@Composable
private fun AuthenticatedWorkspace(
    vm: YuvaViewModel,
    strings: AppStrings,
    darkMode: Boolean,
    language: AppLanguage,
    defaultName: String,
    onToggleTheme: () -> Unit,
    onToggleLanguage: () -> Unit,
    onSignOut: () -> Unit
) {
    val context = LocalContext.current
    val profileState by vm.profileState.collectAsStateWithLifecycle()
    val busy by vm.busy.collectAsStateWithLifecycle()
    val banner by vm.banner.collectAsStateWithLifecycle()
    val requests by vm.registrationRequests.collectAsStateWithLifecycle()
    val snackbarHost = remember { SnackbarHostState() }

    val notifLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}
    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    LaunchedEffect(banner) {
        banner?.let {
            snackbarHost.showSnackbar(it.text)
            vm.clearBanner()
        }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHost) },
        containerColor = MaterialTheme.colorScheme.background
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding)) {
            when (val st = profileState) {
                is UiState.Loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    LoadingView("Loading YUVA profile...")
                }
                is UiState.Error -> Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                    AlertDialog(
                        onDismissRequest = {},
                        title = { Text("Connection Error") },
                        text = { Text(st.message) },
                        confirmButton = { TextButton(onClick = onSignOut) { Text(strings.signOut) } }
                    )
                }
                is UiState.Success -> {
                    val profile = st.data
                    when {
                        profile == null -> OnboardingScreen(
                            strings = strings,
                            canClaimAdmin = vm.isBootstrapAdminEmail,
                            defaultName = defaultName,
                            busy = busy,
                            onSubmitEmployee = { name, mobile, dept, pin ->
                                vm.registerEmployee(name, mobile, dept, pin, "default_shift")
                            },
                            onClaimAdmin = { name, mobile, pin ->
                                vm.initializeAdmin(name, mobile, pin)
                            },
                            onSignOut = onSignOut
                        )
                        profile.parsedStatus != AccountStatus.ACTIVE -> AccountStatusScreen(
                            strings = strings,
                            profile = profile,
                            latestRequest = requests.firstOrNull(),
                            onSignOut = onSignOut
                        )
                        profile.mustChangePin -> ForcePinChangeScreen(
                            strings = strings,
                            busy = busy,
                            onSavePin = vm::updateOwnPin,
                            onSignOut = onSignOut
                        )
                        else -> RoleShellScreen(
                            vm = vm,
                            profile = profile,
                            strings = strings,
                            darkMode = darkMode,
                            language = language,
                            onToggleTheme = onToggleTheme,
                            onToggleLanguage = onToggleLanguage,
                            onSignOut = onSignOut
                        )
                    }
                }
            }
        }
    }
}

private data class NavItem(val route: String, val label: String, val icon: ImageVector)

@Composable
private fun RoleShellScreen(
    vm: YuvaViewModel,
    profile: UserProfile,
    strings: AppStrings,
    darkMode: Boolean,
    language: AppLanguage,
    onToggleTheme: () -> Unit,
    onToggleLanguage: () -> Unit,
    onSignOut: () -> Unit
) {
    val users by vm.allUsers.collectAsStateWithLifecycle()
    val permsMap by vm.allStaffPerms.collectAsStateWithLifecycle()
    val myPerms by vm.staffPermission.collectAsStateWithLifecycle()
    val requests by vm.registrationRequests.collectAsStateWithLifecycle()
    val attendance by vm.attendance.collectAsStateWithLifecycle()
    val settings by vm.settings.collectAsStateWithLifecycle()
    val shifts by vm.shifts.collectAsStateWithLifecycle()
    val holidays by vm.holidays.collectAsStateWithLifecycle()
    val notifications by vm.notifications.collectAsStateWithLifecycle()
    val auditLogs by vm.auditLogs.collectAsStateWithLifecycle()
    val pendingSync by vm.pendingSync.collectAsStateWithLifecycle()
    val busy by vm.busy.collectAsStateWithLifecycle()

    val role = profile.parsedRole
    val navItems = remember(role, myPerms, strings) {
        when (role) {
            UserRole.ADMIN -> listOf(
                NavItem("Home", strings.navHome, Icons.Default.Home),
                NavItem("People", strings.navPeople, Icons.Default.Groups),
                NavItem("Scan", strings.navScan, Icons.Default.QrCodeScanner),
                NavItem("Reports", strings.navReports, Icons.Default.BarChart),
                NavItem("Admin", strings.navSettings, Icons.Default.AdminPanelSettings)
            )
            UserRole.STAFF -> buildList {
                add(NavItem("Home", strings.navHome, Icons.Default.Home))
                if (myPerms.canApproveRequests || myPerms.canViewEmployees) {
                    add(NavItem("People", strings.navPeople, Icons.Default.Groups))
                }
                if (myPerms.canScanQr) {
                    add(NavItem("Scan", strings.navScan, Icons.Default.QrCodeScanner))
                }
                if (myPerms.canViewReports) {
                    add(NavItem("Reports", strings.navReports, Icons.Default.BarChart))
                }
                add(NavItem("Alerts", strings.navAlerts, Icons.Default.Notifications))
            }
            UserRole.EMPLOYEE -> listOf(
                NavItem("Home", strings.navHome, Icons.Default.Home),
                NavItem("QR", strings.navQr, Icons.Default.QrCode2),
                NavItem("Alerts", strings.navAlerts, Icons.Default.Notifications)
            )
        }
    }

    var tab by remember { mutableStateOf("Home") }
    if (tab != "Home") BackHandler { tab = "Home" }
    val todayKey = remember { vm.todayDateKey() }

    Column(
        Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 16.dp)
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(top = 10.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.primary),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Default.QrCode2, contentDescription = "YUVA", tint = Color.White, modifier = Modifier.size(22.dp))
            }
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(strings.appName, fontWeight = FontWeight.Bold, fontSize = 20.sp)
                val roleLabel = if (role == UserRole.ADMIN) profile.department.ifBlank { "Workspace" } else profile.role
                Text("$roleLabel • ${profile.name}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            QuickPrefsRow(darkMode, language, onToggleTheme, onToggleLanguage)
            IconButton(onClick = onSignOut, modifier = Modifier.testTag("sign_out_button")) {
                Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = strings.signOut, modifier = Modifier.size(20.dp))
            }
        }

        Box(Modifier.weight(1f).fillMaxWidth()) {
            when (tab) {
                "Home" -> when (role) {
                    UserRole.ADMIN -> AdminDashboardScreen(
                        strings = strings,
                        users = users,
                        requests = requests,
                        attendance = attendance,
                        auditLogs = auditLogs,
                        pendingSyncCount = pendingSync.size,
                        todayKey = todayKey,
                        onSyncNow = vm::syncOfflineQueue,
                        onNavigate = { tab = it }
                    )
                    UserRole.STAFF -> StaffDashboardScreen(
                        strings = strings,
                        profile = profile,
                        perms = myPerms,
                        employeesCount = users.count { it.parsedRole == UserRole.EMPLOYEE },
                        pendingCount = requests.count { it.status == "PENDING" },
                        todayAttendance = attendance.filter { it.dateKey == todayKey },
                        onNavigate = { tab = it }
                    )
                    UserRole.EMPLOYEE -> EmployeeHomeScreen(
                        strings = strings,
                        profile = profile,
                        records = attendance,
                        holidays = holidays,
                        settings = settings,
                        todayKey = todayKey
                    )
                }
                "QR" -> EmployeeQrScreen(
                    strings = strings,
                    profile = profile,
                    rotationSeconds = settings.qrRotationSeconds,
                    onRegisterToken = vm::registerRotatingToken
                )
                "People" -> PeopleAndApprovalsScreen(
                    strings = strings,
                    isAdmin = role == UserRole.ADMIN,
                    canApprove = role == UserRole.ADMIN || myPerms.canApproveRequests,
                    canViewEmployees = role == UserRole.ADMIN || myPerms.canViewEmployees,
                    users = users,
                    staffPermsMap = permsMap,
                    requests = requests,
                    todayKey = todayKey,
                    onReviewRequest = vm::reviewRequest,
                    onCreateStaff = vm::createStaff,
                    onUpdateStaffPerms = vm::updateStaffPerms,
                    onSetUserStatus = vm::setUserStatus,
                    onResetPin = vm::resetUserPin,
                    onManualCorrection = vm::manualCorrection
                )
                "Scan" -> ScannerScreen(
                    strings = strings,
                    busy = busy,
                    onScanPayload = vm::scanQr
                )
                "Reports" -> ReportsScreen(
                    strings = strings,
                    records = attendance,
                    users = users,
                    todayKey = todayKey,
                    onExportMessage = { vm.showMessage(it) }
                )
                "Admin" -> AdminSettingsScreen(
                    strings = strings,
                    settings = settings,
                    shifts = shifts,
                    holidays = holidays,
                    auditLogs = auditLogs,
                    onSaveSettings = vm::saveSettings,
                    onAddShift = vm::addShift,
                    onDeleteShift = vm::deleteShift,
                    onAddHoliday = vm::addHoliday,
                    onDeleteHoliday = vm::deleteHoliday,
                    onSendAnnouncement = vm::sendAnnouncement
                )
                "Alerts" -> NotificationsScreen(
                    strings = strings,
                    notifications = notifications,
                    onMarkRead = vm::markNotificationRead
                )
            }
        }

        Spacer(Modifier.height(6.dp))
        NavigationBar(
            containerColor = MaterialTheme.colorScheme.surface,
            modifier = Modifier
                .padding(bottom = 6.dp)
                .clip(RoundedCornerShape(22.dp))
        ) {
            navItems.forEach { item ->
                NavigationBarItem(
                    selected = tab == item.route,
                    onClick = { tab = item.route },
                    icon = { Icon(item.icon, contentDescription = item.label) },
                    label = { Text(item.label, fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    modifier = Modifier.testTag("nav_${item.route.lowercase()}")
                )
            }
        }
    }
}
