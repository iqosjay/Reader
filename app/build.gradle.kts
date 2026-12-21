plugins {
  alias(libs.plugins.android.application)
}

android {
  namespace = "com.roy.android.reader"
  compileSdk {
    version = release(37)
  }

  defaultConfig {
    applicationId = "com.roy.android.reader"
    minSdk = 24
    targetSdk = 37
    versionCode = 1
    versionName = "1.0.0"

    testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
  }

  androidResources {
    localeFilters += listOf("zh", "zh-rCN", "zh-rTW", "zh-rHK", "b+zh+Hans", "b+zh+Hant", "en", "ja")
  }

  buildFeatures {
    dataBinding = true
    viewBinding = true
  }

  val publicSigning = signingConfigs.create("public") {
    storeFile = rootProject.file("signing/roy_pub.jks")
    storePassword = "Aa123456."
    keyAlias = "Roy"
    keyPassword = "Aa123456."
  }

  buildTypes {
    debug {
      signingConfig = publicSigning
    }
    release {
      signingConfig = publicSigning
      optimization {
        enable = true
      }
    }
  }
  compileOptions {
    sourceCompatibility = JavaVersion.VERSION_11
    targetCompatibility = JavaVersion.VERSION_11
  }
}

dependencies {
  implementation(libs.camera.camera2)
  implementation(libs.camera.lifecycle)
  implementation(libs.camera.view)
  implementation(libs.concurrent.futures.ktx)
  implementation(libs.zxing)
  implementation(project(":lib_common"))
  implementation(project(":lib_ktv"))
  implementation(libs.datastore)
  implementation(project(":lib_parser"))
  implementation(project(":lib_theme"))
  implementation(project(":lib_reader"))
  implementation(libs.documents)
  implementation(libs.gson)
  implementation(libs.androidx.activity.ktx)
  implementation(libs.androidx.appcompat)
  implementation(libs.androidx.constraintlayout)
  implementation(libs.androidx.core.ktx)
  implementation(libs.material)
  implementation(libs.viewpager2)
  implementation(libs.androidx.drawerlayout)
  testImplementation(libs.junit)
  testImplementation(libs.json)
  androidTestImplementation(libs.androidx.espresso.core)
  androidTestImplementation(libs.androidx.junit)
}
