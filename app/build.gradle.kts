plugins { id("com.android.application"); id("org.jetbrains.kotlin.android") }
android {
  namespace = "com.fileviewer.app"
  compileSdk = 34
  defaultConfig {
    applicationId = "com.fileviewer.app"; minSdk = 24; targetSdk = 34
    versionCode = (project.findProperty("vc") as String?)?.toInt() ?: 1
    versionName = "1.0"
  }
  signingConfigs { create("release") {
    storeFile = file(System.getenv("KS_PATH") ?: "none.jks")
    storePassword = System.getenv("KS_PASS"); keyAlias = "fv"; keyPassword = System.getenv("KS_PASS")
  } }
  buildTypes { release { signingConfig = signingConfigs.getByName("release") } }
  lint { abortOnError = false; checkReleaseBuilds = false }
  compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
  kotlinOptions { jvmTarget = "17" }
}
dependencies { implementation("androidx.webkit:webkit:1.11.0") }
