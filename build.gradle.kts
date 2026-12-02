plugins {
    // AGP 8.12+ is the minimum supported by KSP 2.3.x.
    id("com.android.application") version "8.13.2" apply false
    // Kotlin 2.3.x is required: Firebase BoM 35.x (firebase-auth 25.x) ships Kotlin 2.4 metadata,
    // which older Kotlin compilers (2.0.x) cannot read.
    id("org.jetbrains.kotlin.android") version "2.3.21" apply false
    id("org.jetbrains.kotlin.plugin.compose") version "2.3.21" apply false
    // KSP2 (2.3.x) is independent of the Kotlin compiler version.
    id("com.google.devtools.ksp") version "2.3.14" apply false
    id("com.google.gms.google-services") version "4.6.0" apply false
}
