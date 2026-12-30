plugins { id("com.android.library") }

android {
  namespace = "org.sidephone.ui"
  compileSdk = 35
  defaultConfig { minSdk = 31 }
  compileOptions {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
  }
}
