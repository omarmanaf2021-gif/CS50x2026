import java.security.SecureRandom
import java.util.Base64
import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

// Secrets never live in the repository. They come from secrets.properties (git-ignored),
// or from -P / environment variables.
val secrets = Properties().apply {
    val f = rootProject.file(providers.gradleProperty("secretsFile").getOrElse("secrets.properties"))
    if (f.exists()) f.inputStream().use { load(it) }
}
fun secret(name: String): String =
    secrets.getProperty(name) ?: providers.gradleProperty(name).orNull ?: System.getenv(name) ?: ""

/** Splits the key in two random-looking halves so it is not readable with `strings`. This is obfuscation, not security. */
fun splitKey(key: String): Pair<String, String> {
    if (key.isEmpty()) return "" to ""
    val rnd = SecureRandom()
    val pad = ByteArray(key.length).also { rnd.nextBytes(it) }
    val mix = ByteArray(key.length) { (key[it].code xor pad[it].toInt()).toByte() }
    val b64 = Base64.getEncoder()
    return b64.encodeToString(pad) to b64.encodeToString(mix)
}
val keyParts = splitKey(secret("CLAUDE_API_KEY").trim())

android {
    namespace = "com.waraqati.app"
    compileSdk = 36
    ndkVersion = "28.2.13676358"

    defaultConfig {
        applicationId = "com.waraqati.app"
        minSdk = 24
        targetSdk = 36
        versionCode = 5
        versionName = "1.4"
        buildConfigField("String", "K1", "\"${keyParts.first}\"")
        buildConfigField("String", "K2", "\"${keyParts.second}\"")
        ndk { abiFilters += providers.gradleProperty("abis").getOrElse("arm64-v8a,armeabi-v7a").split(",") }
        externalNativeBuild {
            cmake {
                arguments += listOf("-DANDROID_STL=c++_shared", "-DANDROID_SUPPORT_FLEXIBLE_PAGE_SIZES=ON")
                providers.gradleProperty("llamaDir").orNull?.let { arguments += "-DLLAMA_DIR=$it" }
                // No "targets" filter: the ggml-cpu-* backends are loaded at run time, and would be left out of the APK.
            }
        }
    }
    externalNativeBuild { cmake { path = file("src/main/cpp/CMakeLists.txt"); version = "3.22.1+" } }

    signingConfigs {
        create("release") {
            val store = secret("KEYSTORE_FILE")
            if (store.isNotEmpty()) {
                storeFile = file(store)
                storePassword = secret("KEYSTORE_PASSWORD")
                keyAlias = secret("KEY_ALIAS")
                keyPassword = secret("KEY_PASSWORD").ifEmpty { secret("KEYSTORE_PASSWORD") }
            }
        }
    }
    buildTypes {
        release {
            isMinifyEnabled = false
            signingConfig = signingConfigs.getByName(if (secret("KEYSTORE_FILE").isEmpty()) "debug" else "release")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
        isCoreLibraryDesugaringEnabled = true // java.time and streams on Android 7
    }
    buildFeatures { compose = true; buildConfig = true }
    androidResources { noCompress += "onnx" }
    // Reading fails on every phone without the CPU backends, so never ship an APK that lacks them.
    applicationVariants.all {
        val variant = name.replaceFirstChar { it.uppercase() }
        tasks.matching { it.name == "strip${variant}DebugSymbols" }.configureEach {
            doLast { val large = android.defaultConfig.ndk.abiFilters.contains("arm64-v8a"); check(!large || outputs.files.asFileTree.any { it.name.startsWith("libggml-cpu") }) { "ggml-cpu backends are missing from the APK" } }
        }
    }
    packaging {
        // llama.cpp picks the fastest CPU backend by scanning the native library folder.
        jniLibs { useLegacyPackaging = true; pickFirsts += "**/libc++_shared.so" }
        resources.excludes += setOf("META-INF/{AL2.0,LGPL2.1}", "META-INF/DEPENDENCIES", "META-INF/LICENSE*", "META-INF/NOTICE*", "META-INF/*.kotlin_module", "META-INF/versions/**")
    }
    testOptions.unitTests {
        isIncludeAndroidResources = true
        // -Pe2e.libs=<dir with host builds of libexamllm and libopencv_java4> -Pe2e.model= -Pe2e.vision= -Pe2e.photos= (see README)
        all { t ->
            listOf("e2e.model", "e2e.vision", "e2e.photos", "e2e.pixels", "e2e.beam").forEach { k -> providers.gradleProperty(k).orNull?.let { v -> t.systemProperty(k, v) } }
            providers.gradleProperty("e2e.libs").orNull?.let { v -> t.jvmArgs("-Djava.library.path=$v"); t.maxHeapSize = "2g" }
            t.outputs.upToDateWhen { false }
        }
    }
}

kotlin { compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) } }

dependencies {
    implementation(platform("androidx.compose:compose-bom:2025.10.01"))
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.activity:activity-compose:1.11.0")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.9.4")
    implementation("androidx.core:core-ktx:1.17.0")
    implementation("androidx.exifinterface:exifinterface:1.4.1")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.10.2")
    implementation("org.opencv:opencv:4.14.0")
    implementation("com.anthropic:anthropic-java:3.27.0")

    coreLibraryDesugaring("com.android.tools:desugar_jdk_libs:2.1.5")

    testImplementation("junit:junit:4.13.2")
    testImplementation("org.robolectric:robolectric:4.16")
    testImplementation("androidx.compose.ui:ui-test-junit4")
    testImplementation("androidx.test.ext:junit:1.3.0")
    testImplementation("com.squareup.okhttp3:mockwebserver:4.12.0")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
}
