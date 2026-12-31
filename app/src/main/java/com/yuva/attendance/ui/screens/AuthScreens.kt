package com.yuva.attendance.ui.screens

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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.HourglassTop
import androidx.compose.material.icons.filled.LockReset
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.yuva.attendance.auth.GoogleSignInButton
import com.yuva.attendance.data.model.RegistrationRequest
import com.yuva.attendance.data.model.UserProfile
import com.yuva.attendance.ui.components.QuickPrefsRow
import com.yuva.attendance.ui.components.StatusPill
import com.yuva.attendance.ui.components.YuvaCard
import com.yuva.attendance.ui.i18n.AppLanguage
import com.yuva.attendance.ui.i18n.AppStrings
import com.yuva.attendance.ui.theme.BrandAmber
import com.yuva.attendance.ui.theme.BrandCrimson
import com.yuva.attendance.ui.theme.BrandIndigo
import com.yuva.attendance.ui.theme.BrandViolet

@Composable
fun AuthScreen(
    strings: AppStrings,
    darkMode: Boolean,
    language: AppLanguage,
    onToggleTheme: () -> Unit,
    onToggleLanguage: () -> Unit,
    onAuthSuccess: () -> Unit
) {
    var errorMsg by remember { mutableStateOf<String?>(null) }
    val gradient = Brush.verticalGradient(listOf(BrandIndigo, BrandViolet))

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(20.dp)
            .verticalScroll(rememberScrollState()),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            QuickPrefsRow(darkMode, language, onToggleTheme, onToggleLanguage)
        }
        Spacer(Modifier.height(24.dp))
        Box(
            modifier = Modifier
                .size(92.dp)
                .clip(RoundedCornerShape(28.dp))
                .background(gradient),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                Icons.Default.QrCode2,
                contentDescription = "YUVA Logo",
                tint = Color.White,
                modifier = Modifier.size(52.dp)
            )
        }
        Spacer(Modifier.height(18.dp))
        Text(strings.appName, fontSize = 34.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 2.sp)
        Text(
            strings.tagline,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.primary
        )
        Spacer(Modifier.height(8.dp))
        Text(
            strings.signInSubtitle,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(28.dp))

        YuvaCard(Modifier.fillMaxWidth()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.VerifiedUser, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(8.dp))
                Text("Secure Organization Login", style = MaterialTheme.typography.titleMedium)
            }
            Spacer(Modifier.height(12.dp))
            GoogleSignInButton(
                label = strings.signInWithGoogle,
                onAuthSuccess = {
                    errorMsg = null
                    onAuthSuccess()
                },
                onAuthError = { errorMsg = it }
            )
            if (!errorMsg.isNullOrBlank()) {
                Spacer(Modifier.height(10.dp))
                Surface(
                    color = MaterialTheme.colorScheme.error.copy(alpha = 0.12f),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        errorMsg!!,
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(10.dp)
                    )
                }
            }
            Spacer(Modifier.height(12.dp))
            Text(
                strings.authProviderNote,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

@Composable
fun OnboardingScreen(
    strings: AppStrings,
    canClaimAdmin: Boolean,
    defaultName: String,
    busy: Boolean,
    onSubmitEmployee: (name: String, mobile: String, dept: String, pin: String) -> Unit,
    onClaimAdmin: (name: String, mobile: String, pin: String) -> Unit,
    onSignOut: () -> Unit
) {
    var mode by remember { mutableStateOf(if (canClaimAdmin) "ADMIN" else "EMPLOYEE") }
    var name by remember { mutableStateOf(defaultName) }
    var mobile by remember { mutableStateOf("") }
    var department by remember { mutableStateOf("Office") }
    var pin by remember { mutableStateOf("") }
    var confirmPin by remember { mutableStateOf("") }
    var localError by remember { mutableStateOf<String?>(null) }

    Column(
        Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(20.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(strings.completeProfileTitle, style = MaterialTheme.typography.headlineMedium)
        if (canClaimAdmin) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = mode == "ADMIN",
                    onClick = { mode = "ADMIN" },
                    label = { Text(strings.adminSetupTab) },
                    leadingIcon = { Icon(Icons.Default.AdminPanelSettings, contentDescription = null, modifier = Modifier.size(18.dp)) },
                    modifier = Modifier.testTag("mode_admin_chip")
                )
                FilterChip(
                    selected = mode == "EMPLOYEE",
                    onClick = { mode = "EMPLOYEE" },
                    label = { Text(strings.registerEmployeeTab) },
                    modifier = Modifier.testTag("mode_employee_chip")
                )
            }
        }

        YuvaCard(Modifier.fillMaxWidth()) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(strings.fullName) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("reg_name_input")
                )
                OutlinedTextField(
                    value = mobile,
                    onValueChange = { if (it.length <= 15 && it.all(Char::isDigit)) mobile = it },
                    label = { Text(strings.mobileNumber) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    modifier = Modifier.fillMaxWidth().testTag("reg_mobile_input")
                )
                if (mode == "EMPLOYEE") {
                    OutlinedTextField(
                        value = department,
                        onValueChange = { department = it },
                        label = { Text(strings.department) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("reg_department_input")
                    )
                }
                OutlinedTextField(
                    value = pin,
                    onValueChange = { pin = it },
                    label = { Text(strings.pinLabel) },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    modifier = Modifier.fillMaxWidth().testTag("reg_pin_input")
                )
                OutlinedTextField(
                    value = confirmPin,
                    onValueChange = { confirmPin = it },
                    label = { Text(strings.confirmPinLabel) },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    modifier = Modifier.fillMaxWidth().testTag("reg_confirm_pin_input")
                )
                if (!localError.isNullOrBlank()) {
                    Text(localError!!, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
                }
                Button(
                    onClick = {
                        localError = when {
                            name.trim().length < 2 -> "Enter your full name."
                            !mobile.matches(Regex("^[0-9]{10,15}$")) -> "Enter a valid 10-digit mobile number."
                            pin.length < 6 -> "PIN/Password must be at least 6 characters."
                            pin != confirmPin -> "PIN/Password confirmation does not match."
                            else -> null
                        }
                        if (localError == null) {
                            if (mode == "ADMIN") onClaimAdmin(name, mobile, pin)
                            else onSubmitEmployee(name, mobile, department, pin)
                        }
                    },
                    enabled = !busy,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth().height(50.dp).testTag("onboarding_submit_button")
                ) {
                    if (busy) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                    else Text(if (mode == "ADMIN") strings.setupAdminButton else strings.submitRegistration)
                }
            }
        }
        OutlinedButton(
            onClick = onSignOut,
            modifier = Modifier.fillMaxWidth().height(48.dp)
        ) {
            Text(strings.signOut)
        }
    }
}

@Composable
fun AccountStatusScreen(
    strings: AppStrings,
    profile: UserProfile,
    latestRequest: RegistrationRequest?,
    onSignOut: () -> Unit
) {
    val isPending = profile.status == "PENDING"
    val isRejected = profile.status == "REJECTED"
    val icon = when {
        isPending -> Icons.Default.HourglassTop
        else -> Icons.Default.Block
    }
    val tint = if (isPending) BrandAmber else BrandCrimson
    val title = when {
        isPending -> strings.pendingTitle
        isRejected -> strings.rejectedTitle
        else -> strings.deactivatedTitle
    }
    val body = when {
        isPending -> strings.pendingBody
        isRejected -> strings.rejectedBody
        else -> strings.deactivatedBody
    }

    Column(
        Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        YuvaCard(Modifier.fillMaxWidth()) {
            Column(
                Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(54.dp))
                StatusPill(profile.status, profile.status)
                Text(title, style = MaterialTheme.typography.headlineMedium, textAlign = TextAlign.Center)
                Text(
                    body,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
                Text("${profile.name} • ${profile.mobile}", style = MaterialTheme.typography.labelLarge)
                if (!latestRequest?.reviewNote.isNullOrBlank()) {
                    Text(
                        "Note: ${latestRequest!!.reviewNote}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                }
                Spacer(Modifier.height(6.dp))
                OutlinedButton(
                    onClick = onSignOut,
                    modifier = Modifier.fillMaxWidth().height(48.dp)
                ) {
                    Text(strings.signOut)
                }
            }
        }
    }
}

@Composable
fun ForcePinChangeScreen(
    strings: AppStrings,
    busy: Boolean,
    onSavePin: (String) -> Unit,
    onSignOut: () -> Unit
) {
    var pin by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf("") }
    var err by remember { mutableStateOf<String?>(null) }

    Column(
        Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(24.dp),
        verticalArrangement = Arrangement.Center
    ) {
        YuvaCard(Modifier.fillMaxWidth()) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Icon(Icons.Default.LockReset, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(40.dp))
                Text(strings.forcePinTitle, style = MaterialTheme.typography.headlineMedium)
                Text(strings.forcePinBody, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                OutlinedTextField(
                    value = pin,
                    onValueChange = { pin = it },
                    label = { Text(strings.pinLabel) },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("force_new_pin_input")
                )
                OutlinedTextField(
                    value = confirm,
                    onValueChange = { confirm = it },
                    label = { Text(strings.confirmPinLabel) },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("force_confirm_pin_input")
                )
                if (!err.isNullOrBlank()) Text(err!!, color = MaterialTheme.colorScheme.error)
                Button(
                    onClick = {
                        err = when {
                            pin.length < 6 -> "PIN/Password must be at least 6 characters."
                            pin != confirm -> "Confirmation does not match."
                            else -> null
                        }
                        if (err == null) onSavePin(pin)
                    },
                    enabled = !busy,
                    modifier = Modifier.fillMaxWidth().height(50.dp).testTag("force_save_pin_button")
                ) {
                    Text(strings.savePinButton)
                }
                OutlinedButton(onClick = onSignOut, modifier = Modifier.fillMaxWidth().height(48.dp)) {
                    Text(strings.signOut)
                }
            }
        }
    }
}
