plugins {
  alias(libs.plugins.android.application)
  alias(libs.plugins.kotlin.compose)
  alias(libs.plugins.kotlin.serialization)
}

fun propOrFallback(name: String, fallback: String): String =
  (project.findProperty(name) as? String)?.takeIf { it.isNotBlank() } ?: fallback

val testAppId = "ca-app-pub-3940256099942544~3347511713"
val testBannerId = "ca-app-pub-3940256099942544/9214589741"
val testInterstitialId = "ca-app-pub-3940256099942544/1033173712"
val testRewardedId = "ca-app-pub-3940256099942544/5224354917"
val testAppOpenId = "ca-app-pub-3940256099942544/9257395921"

val releaseAppId = propOrFallback("RELEASE_ADMOB_APP_ID", testAppId)
val releaseBannerId = propOrFallback("RELEASE_AD_UNIT_BANNER", testBannerId)
val releaseInterstitialId = propOrFallback("RELEASE_AD_UNIT_INTERSTITIAL", testInterstitialId)
val releaseRewardedId = propOrFallback("RELEASE_AD_UNIT_REWARDED", testRewardedId)
val releaseAppOpenId = propOrFallback("RELEASE_AD_UNIT_APP_OPEN", testAppOpenId)

android {
  namespace = "com.example"
  compileSdk = 36

  defaultConfig {
    applicationId = "com.brgvlabs.slippath"
    minSdk = 24
    targetSdk = 36
    versionCode = 1
    versionName = "1.0.0"

    testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    vectorDrawables {
      useSupportLibrary = true
    }
  }

  // Do not remove or modify these signingConfigs. They are necessary for building, installing,
  // and updating Android apps in AI Studio.
  signingConfigs {
    create("release") {
      val keystorePath = System.getenv("KEYSTORE_PATH") ?: "${rootDir}/my-upload-key.jks"
      storeFile = file(keystorePath)
      storePassword = System.getenv("STORE_PASSWORD")
      keyAlias = "upload"
      keyPassword = System.getenv("KEY_PASSWORD")
    }
    create("debugConfig") {
      storeFile = file("${rootDir}/debug.keystore")
      storePassword = "android"
      keyAlias = "androiddebugkey"
      keyPassword = "android"
    }
  }

  buildTypes {
    release {
      isCrunchPngs = true
      isMinifyEnabled = true
      isShrinkResources = true
      proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
      manifestPlaceholders["admobAppId"] = releaseAppId
      buildConfigField("String", "AD_UNIT_BANNER", "\"$releaseBannerId\"")
      buildConfigField("String", "AD_UNIT_INTERSTITIAL", "\"$releaseInterstitialId\"")
      buildConfigField("String", "AD_UNIT_REWARDED", "\"$releaseRewardedId\"")
      buildConfigField("String", "AD_UNIT_APP_OPEN", "\"$releaseAppOpenId\"")
      val allowTestAds = (project.findProperty("ALLOW_TEST_ADS") as? String)?.equals("true", ignoreCase = true) == true
      val usesTestReleaseIds = releaseAppId == testAppId ||
          releaseBannerId == testBannerId ||
          releaseInterstitialId == testInterstitialId ||
          releaseRewardedId == testRewardedId ||
          releaseAppOpenId == testAppOpenId
      if (usesTestReleaseIds) {
        val isReleaseTaskRequested = gradle.startParameter.taskNames.any {
          it.contains("Release", ignoreCase = true)
        }
        if (isReleaseTaskRequested && !allowTestAds) {
          throw GradleException(
            "SlipPath release build blocked: RELEASE_ADMOB_* still uses Google test IDs. " +
              "Replace them with production IDs or pass -PALLOW_TEST_ADS=true for non-production testing."
          )
        } else if (isReleaseTaskRequested) {
          logger.warn("SlipPath WARNING: Release build allowed with Google test AdMob IDs (-PALLOW_TEST_ADS=true).")
        }
      }
      // Do not remove or modify this signingConfig assignment. It is necessary for Android apps in
      // AI Studio.
      signingConfig = signingConfigs.getByName("release")
    }
    debug {
      manifestPlaceholders["admobAppId"] = testAppId
      buildConfigField("String", "AD_UNIT_BANNER", "\"$testBannerId\"")
      buildConfigField("String", "AD_UNIT_INTERSTITIAL", "\"$testInterstitialId\"")
      buildConfigField("String", "AD_UNIT_REWARDED", "\"$testRewardedId\"")
      buildConfigField("String", "AD_UNIT_APP_OPEN", "\"$testAppOpenId\"")
      // Do not remove or modify this signingConfig assignment. It is necessary for Android apps in
      // AI Studio.
      signingConfig = signingConfigs.getByName("debugConfig")
    }
  }
  compileOptions {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
    isCoreLibraryDesugaringEnabled = true
  }
  buildFeatures {
    compose = true
    buildConfig = true
  }
  packaging {
    resources {
      excludes += "/META-INF/{AL2.0,LGPL2.1}"
    }
  }
  testOptions {
    unitTests {
      isIncludeAndroidResources = true
      isReturnDefaultValues = true
    }
  }
  dependenciesInfo {
    includeInApk = false
    includeInBundle = true
  }
}

dependencies {
  coreLibraryDesugaring(libs.desugar.jdk.libs)

  implementation(platform(libs.androidx.compose.bom))
  implementation(libs.androidx.activity.compose)
  implementation(libs.androidx.compose.material.icons.core)
  implementation(libs.androidx.compose.material.icons.extended)
  implementation(libs.androidx.compose.material3)
  implementation(libs.androidx.compose.ui)
  implementation(libs.androidx.compose.ui.graphics)
  implementation(libs.androidx.compose.ui.tooling.preview)
  implementation(libs.androidx.core.ktx)
  implementation(libs.androidx.datastore.preferences)
  implementation(libs.androidx.lifecycle.process)
  implementation(libs.androidx.lifecycle.runtime.compose)
  implementation(libs.androidx.lifecycle.runtime.ktx)
  implementation(libs.androidx.lifecycle.viewmodel.compose)
  implementation(libs.kotlinx.coroutines.android)
  implementation(libs.kotlinx.coroutines.core)
  implementation(libs.kotlinx.serialization.json)

  // Monetization & Consent (Play Store compliant)
  implementation(libs.google.play.services.ads)
  implementation(libs.google.ump)

  testImplementation(libs.androidx.compose.ui.test.junit4)
  testImplementation(libs.androidx.core)
  testImplementation(libs.androidx.junit)
  testImplementation(libs.junit)
  testImplementation(libs.kotlinx.coroutines.test)
  testImplementation(libs.robolectric)
  androidTestImplementation(platform(libs.androidx.compose.bom))
  androidTestImplementation(libs.androidx.compose.ui.test.junit4)
  androidTestImplementation(libs.androidx.espresso.core)
  androidTestImplementation(libs.androidx.junit)
  androidTestImplementation(libs.androidx.runner)
  debugImplementation(libs.androidx.compose.ui.test.manifest)
  debugImplementation(libs.androidx.compose.ui.tooling)
}
