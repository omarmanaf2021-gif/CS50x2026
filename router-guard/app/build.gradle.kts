import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

val keyFile = rootProject.file("private/keystore.properties")
val keyProps = Properties().apply { if (keyFile.exists()) keyFile.inputStream().use { load(it) } }

android {
    namespace = "com.home.routerguard"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.home.routerguard"
        minSdk = 24
        // مقصود: أندرويد يمنع التطبيقات التي تستهدف 30+ من قراءة جدول الجيران (IP ← MAC).
        // لا ترفع هذا الرقم، وإلا توقف الفحص المباشر للشبكة عن العمل.
        targetSdk = 29
        versionCode = 1
        versionName = "1.0"
    }

    signingConfigs {
        if (keyFile.exists()) create("personal") {
            storeFile = rootProject.file("private/" + keyProps.getProperty("storeFile"))
            storePassword = keyProps.getProperty("password")
            keyAlias = keyProps.getProperty("alias")
            keyPassword = keyProps.getProperty("password")
        }
    }
    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"))
            signingConfig = signingConfigs.findByName("personal") ?: signingConfigs.getByName("debug")
        }
    }
    // private/assets/devices.txt (غير مرفوع) يحوي قائمة الأجهزة الأولية
    sourceSets["main"].assets.srcDir(rootProject.file("private/assets"))

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildFeatures { compose = true }
    lint { disable += setOf("ExpiredTargetSdkVersion", "OldTargetApi") }
}

kotlin { compilerOptions { jvmTarget = org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17 } }

dependencies {
    implementation(platform("androidx.compose:compose-bom:2025.10.01"))
    implementation("androidx.compose.material3:material3")
    implementation("androidx.activity:activity-compose:1.11.0")
    implementation("androidx.core:core-ktx:1.17.0")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.9.4")
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20250517")
}
