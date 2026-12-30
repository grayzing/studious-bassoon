plugins { id("com.android.application") }

android {
  namespace = "org.sidephone.launcher"
  compileSdk = 35
  defaultConfig {
    applicationId = "org.sidephone.launcher"
    minSdk = 31
    targetSdk = 35
    versionCode = 1
    versionName = "0.1"
  }
  compileOptions {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
  }
  testOptions.unitTests {
    isIncludeAndroidResources = true
    all { it.maxParallelForks = 2 }
    all { it.systemProperty("screens", layout.buildDirectory.dir("screens").get().asFile.path) }
  }
}

dependencies {
  implementation(project(":ui"))
  testImplementation("junit:junit:4.13.2")
  testImplementation("org.robolectric:robolectric:4.16")
}
