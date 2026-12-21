plugins {
  alias(libs.plugins.android.library)
}

android {
  namespace = "lib.roy.ktv"
  compileSdk = 37

  defaultConfig {
    minSdk = 24
    consumerProguardFiles("consumer-rules.keep", "consumer-rules.pro")
  }
  compileOptions {
    sourceCompatibility = JavaVersion.VERSION_11
    targetCompatibility = JavaVersion.VERSION_11
  }
}

dependencies {
  api(libs.lifecycle.runtime)
  api(libs.lifecycle.vm)
  implementation(libs.androidx.core.ktx)
  testImplementation(libs.junit)
}
