plugins { id("com.android.application"); kotlin("android"); kotlin("plugin.compose") }
android {
    namespace = "com.fasih.app"
    compileSdk = 35
    defaultConfig {
        applicationId = "com.fasih.app"; minSdk = 26; targetSdk = 35; versionCode = 1; versionName = "1.0"
        ndk { abiFilters += (project.findProperty("abis") as String? ?: "arm64-v8a,armeabi-v7a").split(",") }
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }
    buildTypes { release {
        isMinifyEnabled = true; isShrinkResources = true
        proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        signingConfig = signingConfigs.getByName("debug")       // للتثبيت المباشر؛ استبدله بمفتاحك قبل النشر في متجر
    } }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
    kotlinOptions { jvmTarget = "17" }
    buildFeatures { compose = true }
    androidResources { noCompress += listOf("onnx", "bin") }     // تُقرأ النماذج من الحزمة مباشرة
    packaging { resources.excludes += setOf("META-INF/*", "**/*.kotlin_module"); jniLibs.useLegacyPackaging = false; jniLibs.excludes += "lib/x86/**" }
    testOptions.unitTests { isIncludeAndroidResources = true
        all { t -> t.maxHeapSize = "3g"; (project.findProperty("mavenMirror") as String?)?.let { t.systemProperty("robolectric.dependency.repo.url", it) } } }
}
dependencies {
    implementation(project(":core"))
    implementation(files("libs/sherpa-onnx.aar"))
    implementation("com.microsoft.onnxruntime:onnxruntime-android:1.22.0")
    implementation("com.tom-roush:pdfbox-android:2.0.27.0")
    implementation(platform("androidx.compose:compose-bom:2025.05.01"))
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.activity:activity-compose:1.10.1")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.9.0")
    implementation("androidx.core:core-ktx:1.16.0")
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.robolectric:robolectric:4.14.1")
    testImplementation("com.microsoft.onnxruntime:onnxruntime:1.22.0")      // نسخة سطح المكتب لتشغيل النموذج في الاختبار
    testImplementation(platform("androidx.compose:compose-bom:2025.05.01"))
    testImplementation("androidx.compose.ui:ui-test-junit4")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
    androidTestImplementation("androidx.test:runner:1.6.2")
    androidTestImplementation("androidx.test.ext:junit:1.2.1")
}
