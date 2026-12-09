plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.cubelab.app"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.cubelab.app"
        minSdk = 26
        targetSdk = 35
        versionCode = 2
        versionName = "1.1"
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            // Signed with the debug key so the APK installs directly.
            // Replace with your own keystore before publishing to Google Play.
            signingConfig = signingConfigs.getByName("debug")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }

    // The web app in ../../cubelab is bundled as assets/www
    sourceSets["main"].assets.srcDir(layout.buildDirectory.dir("generated/www-assets"))
}

val copyWebApp by tasks.registering(Sync::class) {
    from(rootProject.file("../cubelab")) {
        exclude("README.md")
        into("www")
    }
    into(layout.buildDirectory.dir("generated/www-assets"))
}
tasks.named("preBuild") { dependsOn(copyWebApp) }

dependencies {
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.appcompat:appcompat:1.7.0")
    implementation("androidx.webkit:webkit:1.12.1")
}
