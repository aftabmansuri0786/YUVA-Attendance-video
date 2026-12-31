# YUVA — Smart QR Attendance (Android)

Complete Android Kotlin + Jetpack Compose QR Attendance Management application backed by **Firebase Authentication**, **Cloud Firestore**, **Room Database** (offline cache & sync queue), **CameraX + ML Kit QR Scanner**, and **ZXing**.

## Features Implemented
- **Three Roles**: `ADMIN`, `STAFF`, `EMPLOYEE` with strict role-based UI and Firestore Security Rules.
- **Account Provisioning & Approval Workflow**:
  - Employee self-registration submits a `PENDING` request (`registration_requests`).
  - Admin or authorized Staff approves/rejects using an **atomic Firestore transaction** (only one action can succeed), records approver ID/name/timestamp, notifies the employee, and writes an immutable `audit_logs` entry.
  - Admin creates Staff accounts and controls granular permissions (`canScanQr`, `canMarkAttendance`, `canViewEmployees`, `canApproveRequests`, `canViewReports`).
  - Forced PIN/password change on first login (`mustChangePin`) and salted SHA-256 hashing (no plaintext passwords stored).
  - Account deactivation and PIN reset by Admin.
- **Rotating 5-Second Signed QR Attendance**:
  - Each active Employee has a personal rotating QR code refreshing every 5 seconds (configurable 5–60s).
  - Signed with HMAC-SHA256 using per-user `qrKey`, time-limited, and redeemed atomically via `qr_tokens` to prevent screenshot/replay/proxy scans.
  - CameraX + ML Kit live scanner records **Check-In** and **Check-Out** (with working minutes), automatic `PRESENT` / `LATE` (default after `09:30`) / `HALF_DAY` calculation, and duplicate prevention.
- **Attendance Rules & Admin Controls**:
  - Multiple shifts, multiple locations, holiday management, weekly off days, manual corrections with reason & audit trail, and announcements.
- **Dashboards**:
  - **Admin**: Total Employees, Total Staff, Present/Absent/Late Today, Pending Requests, Attendance %, Monthly Attendance Bar Chart, Recent Activities, Offline Queue Sync.
  - **Staff**: Strictly displays only modules authorized by Admin.
  - **Employee**: Profile, rotating personal QR with live countdown bar, Today's Check-In/Out, Monthly color-coded Calendar, Attendance History, Alerts.
- **Reports & Real Exports**:
  - Daily, Weekly, Monthly, Employee-wise, Late, Absent reports + Attendance %.
  - Exports genuine **CSV**, **Excel (`.xlsx`)**, and **PDF** files to `Downloads/YUVA/`.
- **UI & Localization**:
  - Material 3 Light Mode & Dark Mode (persisted in DataStore).
  - Runtime **English + Hindi (हिन्दी)** switching.
  - Custom adaptive launcher icon.

## Firebase Setup & Security Rules
- Database ID is configured in `app/src/main/res/values/firebase_applet_config.xml`.
- All 11 collections are secured in `firestore.rules`:
  `organizations`, `users`, `registration_requests`, `attendance`, `qr_tokens`, `staff_permissions`, `notifications`, `settings`, `audit_logs`, `holidays`, `shifts`.
- Schema blueprint is documented in `firebase-blueprint.json`.
- Deploy rules with Firebase CLI:
  ```bash
  firebase deploy --only firestore:rules
  ```
- Run local rules unit tests:
  ```bash
  firebase emulators:start --only firestore --project demo-no-project
  FIRESTORE_EMULATOR_HOST="127.0.0.1:8085" node --test firestore.test.js
  ```

### Initial Account Setup (Secure — No Hardcoded Passwords)
No passwords, personal emails, or production secrets are exposed in the UI or README.
1. Sign in with the configured organization owner Google account.
2. Complete the **Workspace Setup** screen (enter your name, mobile number, and a strong PIN/password).
3. The app atomically initializes the organization workspace, settings, and default shift documents.

### Enabling Optional Firebase Console Providers
This build uses **Google Sign-In (Jetpack Credential Manager)** for Firebase Auth as provisioned automatically. To optionally enable:
- **Firebase Cloud Messaging (FCM)** push delivery: enable Cloud Messaging in Firebase Console and send notifications targeting user/topic tokens (`YuvaMessagingService` and Android notification channel `yuva_attendance_alerts` are already wired).
- **Email/Password Auth**: enable Email/Password under Firebase Console → Authentication → Sign-in method if you wish to transition from Google Sign-In in a custom deployment.

## Build APK Locally & on GitHub Actions
- Local debug APK:
  ```bash
  ./gradlew :app:assembleDebug
  ```
  Output: `app/build/outputs/apk/debug/app-debug.apk`
- **GitHub Actions (`.github/workflows/android.yml`)**:
  - Runs automatically on push (`main` / `master`) and via manual **Actions → Run workflow**.
  - Uploads **`YUVA-debug-apk`**.
  - To also build and upload **`YUVA-release-apk`**, add repository secrets:
    - `KEYSTORE_BASE64`
    - `KEYSTORE_PASSWORD`
    - `KEY_ALIAS`
    - `KEY_PASSWORD`
    - (Optional) `GOOGLE_SERVICES_JSON_B64` if `app/google-services.json` is not committed.
