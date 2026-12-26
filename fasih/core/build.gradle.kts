plugins { kotlin("jvm") }
kotlin { compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) } }
java { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
dependencies {
    compileOnly("com.microsoft.onnxruntime:onnxruntime:1.22.0")     // على أندرويد تأتي من onnxruntime-android
    testImplementation("com.microsoft.onnxruntime:onnxruntime:1.22.0")
    testImplementation(kotlin("test"))
    testImplementation("org.apache.pdfbox:pdfbox:2.0.27")
}
tasks.test { useJUnitPlatform(); testLogging { showStandardStreams = true }; workingDir = rootDir }
