plugins {
  alias(libs.plugins.android.library)
  alias(libs.plugins.kotlin.compose)
  alias(libs.plugins.google.devtools.ksp)
}

android {
  namespace = "com.altayer.core"
  compileSdk { version = release(37) { minorApiLevel = 0 } }

  defaultConfig {
    minSdk = 24
    // Shared public, non-secret Backend API base URL wrapping the EXISTING Neon PostgreSQL database.
    // All 4 apps (:app, :shop, :driver, :admin) talk to the exact same backend server.
    // Configure once via gradle.properties (`ALTAYER_API_BASE_URL=https://...`).
    // NEVER store Neon connection strings, database passwords, or private keys here.
    val apiBaseUrl = (providers.gradleProperty("ALTAYER_API_BASE_URL").orNull ?: "")
      .trim()
      .replace("\"", "\\\"")
    buildConfigField("String", "API_BASE_URL", "\"$apiBaseUrl\"")
    consumerProguardFiles("consumer-rules.pro")
  }

  compileOptions {
    sourceCompatibility = JavaVersion.VERSION_11
    targetCompatibility = JavaVersion.VERSION_11
  }
  buildFeatures {
    compose = true
    buildConfig = true
  }
}

dependencies {
  api(platform(libs.androidx.compose.bom))
  api(libs.androidx.activity.compose)
  api(libs.androidx.compose.material.icons.core)
  api(libs.androidx.compose.material.icons.extended)
  api(libs.androidx.compose.material3)
  api(libs.androidx.compose.ui)
  api(libs.androidx.compose.ui.graphics)
  api(libs.androidx.compose.ui.tooling.preview)
  api(libs.androidx.core.ktx)
  api(libs.androidx.lifecycle.runtime.compose)
  api(libs.androidx.lifecycle.runtime.ktx)
  api(libs.androidx.lifecycle.viewmodel.compose)
  api(libs.coil.compose)
  api(libs.converter.moshi)
  api(libs.kotlinx.coroutines.android)
  api(libs.kotlinx.coroutines.core)
  api(libs.logging.interceptor)
  api(libs.moshi.kotlin)
  api(libs.okhttp)
  api(libs.retrofit)
  "ksp"(libs.moshi.kotlin.codegen)
}
