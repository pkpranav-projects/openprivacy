plugins {
  alias(libs.plugins.android.application)
  alias(libs.plugins.compose.compiler)
  alias(libs.plugins.kotlin.serialization)
  alias(libs.plugins.ksp)
}

android {
  namespace = "dev.momentum.daily"
  compileSdk = 37

  defaultConfig {
    applicationId = "dev.momentum.daily"
    minSdk = 26
    targetSdk = 36
    versionCode = 2
    versionName = "0.2.0-alpha"
    testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    buildConfigField("boolean", "ALLOW_USAGE_INSIGHTS", "false")
    buildConfigField("boolean", "ALLOW_ASSISTED_PROTECTION", "false")
    buildConfigField("String", "PROTECTION_FLAVOR", "\"manual\"")
  }

  flavorDimensions += "protection"
  productFlavors {
    create("manual") {
      dimension = "protection"
      applicationIdSuffix = ".manual"
      buildConfigField("boolean", "ALLOW_USAGE_INSIGHTS", "false")
      buildConfigField("boolean", "ALLOW_ASSISTED_PROTECTION", "false")
      buildConfigField("String", "PROTECTION_FLAVOR", "\"manual\"")
    }
    create("insights") {
      dimension = "protection"
      applicationIdSuffix = ".insights"
      buildConfigField("boolean", "ALLOW_USAGE_INSIGHTS", "true")
      buildConfigField("boolean", "ALLOW_ASSISTED_PROTECTION", "false")
      buildConfigField("String", "PROTECTION_FLAVOR", "\"insights\"")
    }
    create("assisted") {
      dimension = "protection"
      // Base development appId per brief §01.1
      buildConfigField("boolean", "ALLOW_USAGE_INSIGHTS", "true")
      buildConfigField("boolean", "ALLOW_ASSISTED_PROTECTION", "true")
      buildConfigField("String", "PROTECTION_FLAVOR", "\"assisted\"")
    }
  }

  buildTypes {
    debug {
      isDebuggable = true
      buildConfigField("boolean", "ENABLE_DEBUG_FIXTURES", "true")
    }
    release {
      isMinifyEnabled = false
      isShrinkResources = false
      buildConfigField("boolean", "ENABLE_DEBUG_FIXTURES", "false")
      proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
    }
  }

  compileOptions {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
  }

  buildFeatures {
    compose = true
    buildConfig = true
    aidl = false
    shaders = false
  }

  sourceSets {
    getByName("androidTest").assets.directories.add("$projectDir/schemas")
  }

  packaging {
    resources {
      excludes += "/META-INF/{AL2.0,LGPL2.1}"
    }
  }

  lint {
    abortOnError = false
    checkReleaseBuilds = true
  }

  testOptions {
    unitTests.isReturnDefaultValues = true
  }
}

kotlin {
  jvmToolchain(17)
}

ksp {
  arg("room.schemaLocation", "$projectDir/schemas")
  arg("room.incremental", "true")
  arg("room.generateKotlin", "true")
}

dependencies {
  implementation(project(":core-domain"))

  val composeBom = platform(libs.androidx.compose.bom)
  implementation(composeBom)
  androidTestImplementation(composeBom)

  implementation(libs.androidx.core.ktx)
  implementation(libs.androidx.core.splashscreen)
  implementation(libs.androidx.lifecycle.runtime.ktx)
  implementation(libs.androidx.lifecycle.runtime.compose)
  implementation(libs.androidx.lifecycle.viewmodel.compose)
  implementation(libs.androidx.lifecycle.viewmodel.navigation3)
  implementation(libs.androidx.activity.compose)

  implementation(libs.androidx.compose.ui)
  implementation(libs.androidx.compose.ui.graphics)
  implementation(libs.androidx.compose.ui.tooling.preview)
  implementation(libs.androidx.compose.foundation)
  implementation(libs.androidx.compose.animation)
  implementation(libs.androidx.compose.material3)

  implementation(libs.androidx.navigation3.runtime)
  implementation(libs.androidx.navigation3.ui)

  implementation(libs.androidx.datastore.preferences)
  implementation(libs.androidx.room.runtime)
  implementation(libs.androidx.room.ktx)
  ksp(libs.androidx.room.compiler)

  implementation(libs.androidx.work.runtime.ktx)
  implementation(libs.androidx.glance.appwidget)
  implementation(libs.androidx.glance.material3)

  implementation(libs.kotlinx.coroutines.android)
  implementation(libs.kotlinx.serialization.json)

  debugImplementation(libs.androidx.compose.ui.tooling)
  debugImplementation(libs.androidx.compose.ui.test.manifest)

  testImplementation(libs.junit)
  testImplementation(libs.kotlinx.coroutines.test)

  androidTestImplementation(libs.androidx.test.core)
  androidTestImplementation(libs.androidx.test.ext.junit)
  androidTestImplementation(libs.androidx.test.runner)
  androidTestImplementation(libs.androidx.test.espresso.core)
  androidTestImplementation(libs.androidx.compose.ui.test.junit4)
  androidTestImplementation(libs.androidx.room.testing)
}
