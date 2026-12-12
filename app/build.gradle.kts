import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

// Release signing secrets: from the environment (CI: KEYSTORE_PATH,
// KEYSTORE_PASSWORD, KEY_ALIAS, KEY_PASSWORD) or from local.properties
// (release.storeFile, release.storePassword, release.keyAlias,
// release.keyPassword). Neither is committed. Without them a release build is
// left unsigned; it is never signed with the debug key.
val localProperties = Properties().apply {
    val f = rootProject.file("local.properties")
    if (f.exists()) f.inputStream().use { load(it) }
}

fun releaseSecret(envName: String, propertyName: String): String? =
    System.getenv(envName)?.takeIf { it.isNotBlank() }
        ?: localProperties.getProperty(propertyName)?.takeIf { it.isNotBlank() }

android {
    namespace = "com.dekidea.cyon"
    // The TuneURL SDK AAR declares minCompileSdk = 37.
    compileSdk = 37

    defaultConfig {
        applicationId = "com.dekidea.cyon"
        minSdk = 26
        targetSdk = 37
        versionCode = 1
        versionName = "1.2"
    }

    signingConfigs {
        val storePath = releaseSecret("KEYSTORE_PATH", "release.storeFile")
        if (storePath != null) {
            create("release") {
                storeFile = file(storePath)
                storePassword = releaseSecret("KEYSTORE_PASSWORD", "release.storePassword")
                keyAlias = releaseSecret("KEY_ALIAS", "release.keyAlias")
                keyPassword = releaseSecret("KEY_PASSWORD", "release.keyPassword")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            signingConfig = signingConfigs.findByName("release")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
    androidResources {
        // the trigger sound is opened with AssetManager.openFd, which needs it stored uncompressed
        noCompress += "wav"
    }
    testOptions {
        unitTests.isReturnDefaultValues = true
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_11)
    }
}

dependencies {
    // TuneURL SDK: the same prebuilt AAR the TuneURL Radio app uses
    // (see app/libs/README.md). Its own dependencies are declared below.
    implementation(files("libs/tuneurl-sdk.aar"))
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.core.splashscreen)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.process)
    implementation(libs.androidx.activity.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.ui)
    implementation(libs.androidx.ui.graphics)
    implementation(libs.androidx.ui.tooling.preview)
    implementation(libs.androidx.material3)
    implementation(libs.androidx.material.icons.extended)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.coil.compose)
    implementation(libs.media3.exoplayer)
    implementation(libs.media3.session)
    implementation(libs.okhttp)
    implementation(libs.gson)
    implementation(libs.coroutines.core)
    implementation(libs.coroutines.android)
    testImplementation(libs.junit)
    testImplementation(libs.coroutines.test)
    // Real org.json for JVM unit tests (android.jar ships stubs only).
    testImplementation(libs.json)
    debugImplementation(libs.androidx.ui.tooling)
}
