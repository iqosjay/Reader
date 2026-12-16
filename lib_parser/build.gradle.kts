plugins {
  alias(libs.plugins.android.library)
}

android {
  namespace = "com.roy.android.reader.parser"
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
  implementation(libs.jsoup)
  implementation(libs.charset)
  implementation(libs.coroutines)
  testImplementation(libs.junit)
  testImplementation(libs.json)
}
