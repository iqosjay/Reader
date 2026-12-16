plugins {
  alias(libs.plugins.android.library)
}

android {
  namespace = "com.roy.android.reader.common"
  compileSdk = 37

  defaultConfig {
    minSdk = 24
    consumerProguardFiles("consumer-rules.pro")
    externalNativeBuild {
      cmake {
        arguments.add("-DANDROID_STL=c++_static")
      }
    }
  }
  externalNativeBuild.cmake.apply {
    this.path = file("src/main/cpp/CMakeLists.txt")
    this.version = "3.22.1"
  }

  buildFeatures {
    dataBinding = true
    viewBinding = true
  }

  compileOptions {
    sourceCompatibility = JavaVersion.VERSION_11
    targetCompatibility = JavaVersion.VERSION_11
  }
}

dependencies {
  api(libs.androidx.activity.ktx)
  api(libs.androidx.appcompat)
  api(libs.androidx.core.ktx)
  api(libs.material)
  api(libs.recycler)
  api(libs.lifecycle.runtime)
  api(libs.lifecycle.vm)
  api(libs.coroutines)
  testImplementation(libs.junit)
}
