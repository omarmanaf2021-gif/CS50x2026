import java.security.SecureRandom
import java.util.Base64
import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

fun loadProps(name: String) = Properties().apply {
    rootProject.file(name).takeIf { it.exists() }?.inputStream()?.use { load(it) }
}

// The Claude key is read at build time from an untracked file or the environment, never from source.
// It is only masked in the APK, which stops casual string searches and nothing more.
val claudeKey: String = System.getenv("NEBRAS_CLAUDE_KEY") ?: loadProps("local.properties").getProperty("claude.apiKey", "")
val pad = ByteArray(claudeKey.length).also { SecureRandom().nextBytes(it) }
val masked = ByteArray(pad.size) { (claudeKey[it].code xor pad[it].toInt()).toByte() }
fun b64(b: ByteArray): String = Base64.getEncoder().encodeToString(b)

// Points a test build at a local mock server: -Pnebras.baseUrl=http://10.0.2.2:8787
val testBaseUrl = (findProperty("nebras.baseUrl") as String?).orEmpty()
val signing = loadProps("keystore.properties")

android {
    namespace = "app.nebras"
    compileSdk = 36
    defaultConfig {
        applicationId = "app.nebras"
        minSdk = 28
        targetSdk = 36
        versionCode = 2
        versionName = "2.0"
        buildConfigField("String", "SEED_A", "\"${b64(pad)}\"")
        buildConfigField("String", "SEED_B", "\"${b64(masked)}\"")
        buildConfigField("String", "BASE_URL", "\"$testBaseUrl\"")
        manifestPlaceholders["cleartext"] = testBaseUrl.startsWith("http://").toString()
    }
    signingConfigs {
        if (signing.containsKey("storeFile")) create("release") {
            storeFile = file(signing.getProperty("storeFile"))
            storePassword = signing.getProperty("storePassword")
            keyAlias = signing.getProperty("keyAlias")
            keyPassword = signing.getProperty("keyPassword")
        }
    }
    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs.findByName("release") ?: signingConfigs.getByName("debug")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    buildFeatures { compose = true; buildConfig = true }
    packaging { resources.excludes += setOf("META-INF/DEPENDENCIES", "META-INF/LICENSE*", "META-INF/NOTICE*", "META-INF/*.md") }
    testOptions { unitTests.isReturnDefaultValues = true }
}

dependencies {
    implementation(platform("androidx.compose:compose-bom:2025.10.01"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.activity:activity-compose:1.11.0")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.9.4")
    implementation("androidx.lifecycle:lifecycle-process:2.9.4")
    implementation("androidx.core:core-ktx:1.17.0")
    implementation("com.anthropic:anthropic-java:3.27.0")
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20240303")
}
