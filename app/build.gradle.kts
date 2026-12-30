import java.util.Base64

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
    alias(libs.plugins.roborazzi)
}

// Die Signatur kommt aus einer einzigen Umgebungsvariable:
// erste Zeile Passwort, zweite Zeile Schlüsseldatei (PKCS12) in Base64.
val signatur: List<String>? = System.getenv("SIGNATUR")?.trim()?.lines()?.takeIf { it.size == 2 }

android {
    namespace = "de.stressapp"
    compileSdk { version = release(37) { minorApiLevel = 1 } }

    defaultConfig {
        // Nie ändern: Android würde die App sonst als neue App ohne Einträge installieren.
        applicationId = "de.stressapp"
        minSdk = 33
        targetSdk = 37
        versionCode = 7
        versionName = "1.4"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        ndk { abiFilters += listOf("arm64-v8a", "x86_64") }
    }

    signingConfigs {
        if (signatur != null) create("release") {
            val datei = layout.buildDirectory.file("signatur.p12").get().asFile
            datei.parentFile.mkdirs()
            datei.writeBytes(Base64.getDecoder().decode(signatur[1].trim()))
            storeFile = datei
            storeType = "PKCS12"
            storePassword = signatur[0].trim()
            keyAlias = "stressapp"
            keyPassword = signatur[0].trim()
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            signingConfig = signingConfigs.findByName("release")
        }
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }
    // Der Update-Test auf dem Emulator baut damit die Datenbank früherer Versionen nach.
    sourceSets { getByName("androidTest") { assets.directories.add("$projectDir/schemas") } }
    testOptions { unitTests { isIncludeAndroidResources = true } }
    lint {
        warningsAsErrors = false
        abortOnError = true
        // Nur für den eigenen Gebrauch, nicht für den Play Store.
        disable += listOf("ExactAlarm", "BatteryLife", "GradleDependency", "NewerVersionAvailable", "AndroidGradlePluginVersion")
    }
}

kotlin { jvmToolchain(21) }
ksp { arg("room.schemaLocation", "$projectDir/schemas") }
roborazzi { outputDir = layout.buildDirectory.dir("bilder") }

dependencies {
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.material3)
    implementation(libs.activity.compose)
    implementation(libs.lifecycle.viewmodel.compose)
    implementation(libs.lifecycle.runtime.compose)
    implementation(libs.core.ktx)
    implementation(libs.room.runtime)
    implementation(libs.room.ktx)
    ksp(libs.room.compiler)
    implementation(libs.sqlcipher)
    implementation(libs.genai.prompt)
    implementation(libs.genai.speech)

    debugImplementation(libs.compose.ui.test.manifest)
    testImplementation(platform(libs.compose.bom))
    testImplementation(libs.junit)
    testImplementation(libs.robolectric)
    testImplementation(libs.androidx.junit)
    testImplementation(libs.compose.ui.test)
    testImplementation(libs.roborazzi)
    testImplementation(libs.roborazzi.compose)
    testImplementation(libs.coroutines.test)

    androidTestImplementation(platform(libs.compose.bom))
    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(libs.androidx.test.runner)
    androidTestImplementation(libs.compose.ui.test)
}
