import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
    alias(libs.plugins.kotlin.serialization)
}

// Firebase opsional: plugin hanya aktif bila app/google-services.json ada.
// Tanpa file itu aplikasi tetap bisa di-build dan berjalan offline penuh (AI cloud, Remote Config, Crashlytics nonaktif).
val hasFirebase = file("google-services.json").exists()

// Pengaturan App Check lokal (local.properties, tidak ikut git):
//   struku.appCheck=off                  -> build debug tidak memasang App Check sama sekali
//                                           (pasangkan dengan status "Unenforced" di Firebase Console)
//   struku.appCheckDebugToken=<uuid>     -> build debug selalu memakai token debug ini, jadi cukup daftar sekali
val localProps = Properties().apply {
    rootProject.file("local.properties").takeIf { it.exists() }?.inputStream()?.use { load(it) }
}
val appCheckDebugOn = localProps.getProperty("struku.appCheck", "on").trim().lowercase() !in setOf("off", "false", "0")
val appCheckDebugToken = localProps.getProperty("struku.appCheckDebugToken", "").trim()
if (hasFirebase) {
    apply(plugin = "com.google.gms.google-services")
    apply(plugin = "com.google.firebase.crashlytics")
}

android {
    namespace = "id.struku.app"
    compileSdk = 35

    defaultConfig {
        applicationId = "id.struku.app"
        minSdk = 26
        targetSdk = 35
        versionCode = 1
        versionName = "0.1.0-mvp"
        vectorDrawables { useSupportLibrary = true }
        buildConfigField("boolean", "HAS_FIREBASE", hasFirebase.toString())
        // ID produk langganan di Play Console (Monetize > Subscriptions).
        buildConfigField("String", "PREMIUM_PRODUCT_ID", "\"struku_premium\"")
    }

    buildTypes {
        debug {
            buildConfigField("boolean", "APP_CHECK", appCheckDebugOn.toString())
            buildConfigField("String", "APP_CHECK_DEBUG_TOKEN", "\"$appCheckDebugToken\"")
        }
        release {
            // Build rilis selalu memakai App Check (Play Integrity).
            buildConfigField("boolean", "APP_CHECK", "true")
            buildConfigField("String", "APP_CHECK_DEBUG_TOKEN", "\"\"")
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
    }
}

ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons.extended)
    debugImplementation(libs.androidx.compose.ui.tooling)

    implementation(libs.androidx.navigation.compose)

    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)

    implementation(libs.androidx.datastore.preferences)

    implementation(libs.androidx.camera.camera2)
    implementation(libs.androidx.camera.lifecycle)
    implementation(libs.androidx.camera.view)
    implementation(libs.mlkit.text.recognition)

    // F-09: database terenkripsi, kunci biometrik/PIN, backup terenkripsi
    implementation(libs.sqlcipher.android)
    implementation(libs.androidx.biometric)
    implementation(libs.androidx.fragment.ktx)
    implementation(libs.kotlinx.serialization.json)

    // F-01: deteksi tepi & luruskan perspektif otomatis (lewat Google Play services)
    implementation(libs.mlkit.document.scanner)

    // Pengingat anggaran, sinkron templat, backup otomatis terjadwal
    implementation(libs.androidx.work.runtime)
    // Premium (Google Play Billing)
    implementation(libs.billing)
    // Firebase: Gemini lewat Firebase AI Logic, Remote Config, Crashlytics.
    // Library ikut dipasang, tetapi baru aktif bila google-services.json ada.
    implementation(platform(libs.firebase.bom))
    implementation(libs.firebase.ai)
    implementation(libs.firebase.config)
    implementation(libs.firebase.crashlytics)
    // App Check: Play Integrity untuk rilis, debug provider (token di logcat) untuk build debug.
    implementation(libs.firebase.appcheck.playintegrity)
    debugImplementation(libs.firebase.appcheck.debug)

    testImplementation(libs.junit)
}
