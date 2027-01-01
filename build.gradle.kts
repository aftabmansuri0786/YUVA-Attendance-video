plugins {
    id("com.android.application") version "8.7.3" apply false
    id("org.jetbrains.kotlin.android") version "2.0.21" apply false
    id("org.jetbrains.kotlin.plugin.compose") version "2.0.21" apply false
    id("com.google.devtools.ksp") version "2.0.21-1.0.28" apply false
    id("com.google.gms.google-services") version "4.4.2" apply false
}

// Restore gitignored debug.keystore from debug.keystore.base64 on clean CI runners
// (never modifies an existing debug.keystore or debug.keystore.base64).
val debugKeystoreFile = layout.projectDirectory.file("debug.keystore").asFile
val debugKeystoreB64File = layout.projectDirectory.file("debug.keystore.base64").asFile
if (!debugKeystoreFile.exists() && debugKeystoreB64File.exists()) {
    val cleanB64 = debugKeystoreB64File.readText().replace(Regex("\\s+"), "")
    if (cleanB64.isNotEmpty()) {
        debugKeystoreFile.writeBytes(java.util.Base64.getDecoder().decode(cleanB64))
    }
}

