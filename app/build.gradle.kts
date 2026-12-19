plugins { id("com.android.application"); id("org.jetbrains.kotlin.android") }
val ksFile = rootProject.file("nhiptim.p12")
android {
    namespace = "com.nhiptim.app"
    compileSdk = 34
    defaultConfig { applicationId = "com.nhiptim.app"; minSdk = 24; targetSdk = 34; versionCode = (System.getenv("VERSION_CODE") ?: "1").toInt(); versionName = System.getenv("VERSION_NAME") ?: "1.0.0"
        resValue("string", "gh_repo", System.getenv("GITHUB_REPOSITORY") ?: "") }
    signingConfigs { create("release") { if (ksFile.exists()) { storeFile = ksFile; storeType = "pkcs12"; storePassword = System.getenv("KS_PASS"); keyAlias = "nhiptim"; keyPassword = System.getenv("KS_PASS") } } }
    buildTypes { getByName("release") { isMinifyEnabled = false; signingConfig = if (ksFile.exists()) signingConfigs.getByName("release") else signingConfigs.getByName("debug") } }
    lint { abortOnError = false; checkReleaseBuilds = false }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
    kotlinOptions { jvmTarget = "17" }
}
dependencies {
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.activity:activity-ktx:1.9.1")
    implementation("androidx.camera:camera-core:1.3.4")
    implementation("androidx.camera:camera-camera2:1.3.4")
    implementation("androidx.camera:camera-lifecycle:1.3.4")
}
