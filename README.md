# YUVA — QR Attendance (Android APK)

Android Kotlin + Jetpack Compose application following the supplied demo's visual direction: warm ivory/lavender background, purple QR identity cards, yellow scan accents, compact attendance register, and monthly reporting style.

## Included in this starter build
- Employee register with generated employee IDs and unique QR identity cards (`YUVA:EMP-...`).
- CameraX live camera preview and ML Kit QR scanning.
- Automatic date/time check-in and a 09:30 late threshold.
- Duplicate same-day check-in prevention.
- Local persistence for employee profiles and attendance check-ins using Android SharedPreferences (survives app restarts; data remains on this device).
- Dashboard, employee directory, QR profile screen, recent attendance and CSV export to Downloads for Excel.
- GitHub Actions workflow builds a debug APK on push, pull request, and manual `workflow_dispatch`.

## Important limitations — not yet production-ready
This is a working local MVP, not a complete multi-user attendance SaaS. It currently has no secure admin login, no check-out/working-hours calculation, no monthly calendar heatmap, no rotating office QR/anti-proxy validation, no cloud sync, and no encrypted backup. Employee QR is an identifier only; someone could share a screenshot. Do not use this build as the sole record for payroll or compliance until these controls are implemented and tested. Data is local to this device and can be lost if app data is cleared or the phone is lost.

## Build on GitHub using a phone
1. Create an empty GitHub repository named `YUVA-QR-Attendance`.
2. Upload the **contents** of this folder (including hidden `.github` folder) to the repository's `main` branch. Do not upload the outer ZIP as the only file.
3. Open **Actions → Build YUVA Android APK → Run workflow**. The workflow also runs automatically on pushes and pull requests.
4. Open the completed workflow run, scroll to **Artifacts**, and download `YUVA-debug-apk`. Extract the downloaded artifact ZIP to get `app-debug.apk`.

## Build locally
Open this folder in Android Studio and let Gradle sync, then build the debug APK. Minimum SDK 26; compile/target SDK 35; JDK 17; Android Gradle Plugin 8.7.3.
