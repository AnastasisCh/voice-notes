plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
}

android {
    namespace = "gr.voicenotes"
    compileSdk = 35

    defaultConfig {
        applicationId = "gr.voicenotes"
        minSdk = 26
        targetSdk = 35
        versionCode = providers.gradleProperty("notesBuild").orNull?.toInt() ?: 1
        versionName = "0.1.$versionCode"
        ndk { abiFilters += "arm64-v8a" }
        buildConfigField("boolean", "NEEDS_DOTPROD", "${"dotprod" in providers.gradleProperty("notesArmArch").get()}")
    }
    // The key is never in the repository. CI writes it to a temporary file from GitHub Secrets.
    // Every release needs the same key, or Android refuses to update the app over the old one.
    val keystore = providers.environmentVariable("SIGNING_KEYSTORE_FILE").orNull
    if (keystore != null) signingConfigs.create("release") {
        storeFile = file(keystore)
        storeType = "pkcs12"
        storePassword = providers.environmentVariable("SIGNING_PASSWORD").get()
        keyAlias = "voicenotes"
        keyPassword = storePassword
    }
    buildTypes {
        release {
            // Without the key, a local release build comes out unsigned.
            signingConfig = signingConfigs.findByName("release")
            isMinifyEnabled = false
        }
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
}

ksp { arg("room.schemaLocation", "$projectDir/schemas") }

dependencies {
    implementation(project(":whisper"))
    implementation(project(":embedder"))
    implementation(libs.core.ktx)
    implementation(libs.activity.compose)
    implementation(libs.lifecycle.viewmodel)
    implementation(libs.lifecycle.runtime.compose)
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.foundation)
    implementation(libs.compose.material3)
    implementation(libs.room.runtime)
    implementation(libs.room.ktx)
    ksp(libs.room.compiler)
    implementation(libs.coroutines.android)
    testImplementation(libs.junit)
}
