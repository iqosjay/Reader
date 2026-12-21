plugins {
  alias(libs.plugins.android.library)
}

android {
  namespace = "com.roy.android.reader.reader"
  compileSdk = 37

  defaultConfig {
    minSdk = 24
  }

  compileOptions {
    sourceCompatibility = JavaVersion.VERSION_11
    targetCompatibility = JavaVersion.VERSION_11
  }
}

dependencies {
  api(project(":lib_parser"))
  implementation(project(":lib_common"))
  implementation(project(":lib_theme"))
  implementation(libs.androidx.core.ktx)
  implementation(libs.coroutines)
  testImplementation(libs.junit)
}
