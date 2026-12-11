import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
    alias(libs.plugins.hilt)
    alias(libs.plugins.baselineprofile)
}

android {
    // namespace and applicationId are both com.tm.meow.sudoku.puzzle
    namespace = "com.tm.meow.sudoku.puzzle"
    // 37.1 needed: Compose 1.13.x AAR metadata requires compileSdk >= 37.1. Needs android-37.1 platform in SDK Manager.
    compileSdk {
        version = release(37) {
            minorApiLevel = 1
        }
    }

    defaultConfig {
        applicationId = "com.tm.meow.sudoku.puzzle"
        minSdk = 24
        targetSdk = 37
        versionCode = 8 //8
        versionName = "1.7" //1.7
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"

        // ---- Ads / UMP (phase 9). ----
        // MASTER SWITCH: useTestAds = true -> ALL ad ids below resolve to Google official TEST ids (pub-3940256099942544). SET FALSE TO RESTORE REAL IDs BEFORE RELEASE.
        // Real ids (pub-4314093941046206, from "Catty Sudoku Ad Strategy.xlsx", 2026-12) stay intact in the else branch of every line. Applies to ALL build types (debug, release, nonMinifiedRelease, benchmarkRelease). Defined ONCE here.
        // Dev devices MUST still be registered as AdMob test devices when useTestAds = false (never click your own live ads).
        // Every sheet unit is wired: 4 separate rewarded units (see RewardedUnitIds). Adaptive banner 7814419481 = ADMOB_BANNER_ID (RC-size-controlled).
        val useTestAds = false
        // Placeholder guard (PLACEHOLDER_MARK = 16 zeros contains-check): passes for real + test IDs so ads stay enabled.
        val admobAppId = if (useTestAds) "ca-app-pub-3940256099942544~3347511713" else "ca-app-pub-4314093941046206~9747457418"
        // Interstitials: ONE slot (and unit) per sheet row, see InterstitialSlot. Levels 1..10 + "Level 11 onwards" (catch-all, daily too); Sudoku per tier.
        val admobInterstitialLevel1Id = if (useTestAds) "ca-app-pub-3940256099942544/1033173712" else "ca-app-pub-4314093941046206/9752519782"
        val admobInterstitialLevel2Id = if (useTestAds) "ca-app-pub-3940256099942544/1033173712" else "ca-app-pub-4314093941046206/7906899732"
        val admobInterstitialLevel3Id = if (useTestAds) "ca-app-pub-3940256099942544/1033173712" else "ca-app-pub-4314093941046206/9303741887"
        val admobInterstitialLevel4Id = if (useTestAds) "ca-app-pub-3940256099942544/1033173712" else "ca-app-pub-4314093941046206/3967654726"
        val admobInterstitialLevel5Id = if (useTestAds) "ca-app-pub-3940256099942544/1033173712" else "ca-app-pub-4314093941046206/6010529985"
        val admobInterstitialLevel6Id = if (useTestAds) "ca-app-pub-3940256099942544/1033173712" else "ca-app-pub-4314093941046206/1341491382"
        val admobInterstitialLevel7Id = if (useTestAds) "ca-app-pub-3940256099942544/1033173712" else "ca-app-pub-4314093941046206/4252781097"
        val admobInterstitialLevel8Id = if (useTestAds) "ca-app-pub-3940256099942544/1033173712" else "ca-app-pub-4314093941046206/4051415206"
        val admobInterstitialLevel9Id = if (useTestAds) "ca-app-pub-3940256099942544/1033173712" else "ca-app-pub-4314093941046206/9028409719"
        val admobInterstitialLevel10Id = if (useTestAds) "ca-app-pub-3940256099942544/1033173712" else "ca-app-pub-4314093941046206/2995860542"
        val admobInterstitialLevel11PlusId = if (useTestAds) "ca-app-pub-3940256099942544/1033173712" else "ca-app-pub-4314093941046206/6743533861"
        val admobInterstitialSudokuEasyId = if (useTestAds) "ca-app-pub-3940256099942544/1033173712" else "ca-app-pub-4314093941046206/2271429679"
        val admobInterstitialSudokuMediumId = if (useTestAds) "ca-app-pub-3940256099942544/1033173712" else "ca-app-pub-4314093941046206/4706021325"
        val admobInterstitialSudokuHardId = if (useTestAds) "ca-app-pub-3940256099942544/1033173712" else "ca-app-pub-4314093941046206/3392939658"
        val admobInterstitialSudokuExpertId = if (useTestAds) "ca-app-pub-3940256099942544/1033173712" else "ca-app-pub-4314093941046206/3734227145"
        val admobInterstitialSudokuMasterId = if (useTestAds) "ca-app-pub-3940256099942544/1033173712" else "ca-app-pub-4314093941046206/7373768456"
        // Extreme has its own unit (sheet row "Sudoku Extreme Interstitial"), never shared with Master.
        val admobInterstitialSudokuExtremeId = if (useTestAds) "ca-app-pub-3940256099942544/1033173712" else "ca-app-pub-4314093941046206/3449557621"
        // Native: Home native (bottom nav, all tabs) + one unit per game placement.
        val admobNativeId = if (useTestAds) "ca-app-pub-3940256099942544/2247696110" else "ca-app-pub-4314093941046206/4495130734"
        val admobNativeLevelsGameId = if (useTestAds) "ca-app-pub-3940256099942544/2247696110" else "ca-app-pub-4314093941046206/8966051727"
        val admobNativeSudokuGameId = if (useTestAds) "ca-app-pub-3940256099942544/2247696110" else "ca-app-pub-4314093941046206/8673186497"
        val admobNativeLevelsCompleteId = if (useTestAds) "ca-app-pub-3940256099942544/2247696110" else "ca-app-pub-4314093941046206/8275786583"
        val admobNativeSudokuCompleteId = if (useTestAds) "ca-app-pub-3940256099942544/2247696110" else "ca-app-pub-4314093941046206/8084214897"
        // Adaptive Banner: shown ONLY when a placement's RC `*_native_ad_size` = "banner" (default never banner). One unit for all placements.
        val admobBannerId = if (useTestAds) "ca-app-pub-3940256099942544/9214589741" else "ca-app-pub-4314093941046206/7814419481"
        // ADMOB_APP_OPEN_ID = "App Open Inner" (resume ad, app wide except splash). Splash first / later sessions have own units.
        val admobAppOpenId = if (useTestAds) "ca-app-pub-3940256099942544/9257395921" else "ca-app-pub-4314093941046206/1766218550"
        val admobSplashFirstAppOpenId = if (useTestAds) "ca-app-pub-3940256099942544/9257395921" else "ca-app-pub-4314093941046206/4609671647"
        val admobSplashLaterAppOpenId = if (useTestAds) "ca-app-pub-3940256099942544/9257395921" else "ca-app-pub-4314093941046206/3037716431"
        // Rewarded: 4 separate units (Levels failed / Levels boosters / Sudoku failed / Sudoku boosters). Test ids are the one Google sample rewarded unit.
        val admobRewardedLevelFailedId = if (useTestAds) "ca-app-pub-3940256099942544/5224354917" else "ca-app-pub-4314093941046206/9921708076"
        val admobRewardedLevelBoostersId = if (useTestAds) "ca-app-pub-3940256099942544/5224354917" else "ca-app-pub-4314093941046206/9524011383"
        val admobRewardedSudokuFailedId = if (useTestAds) "ca-app-pub-3940256099942544/5224354917" else "ca-app-pub-4314093941046206/9631822599"
        val admobRewardedSudokuBoostersId = if (useTestAds) "ca-app-pub-3940256099942544/5224354917" else "ca-app-pub-4314093941046206/3748940527"
        manifestPlaceholders["admobAppId"] = admobAppId
        buildConfigField("String", "ADMOB_APP_ID", "\"$admobAppId\"")
        buildConfigField("String", "ADMOB_INTERSTITIAL_LEVEL_1_ID", "\"$admobInterstitialLevel1Id\"")
        buildConfigField("String", "ADMOB_INTERSTITIAL_LEVEL_2_ID", "\"$admobInterstitialLevel2Id\"")
        buildConfigField("String", "ADMOB_INTERSTITIAL_LEVEL_3_ID", "\"$admobInterstitialLevel3Id\"")
        buildConfigField("String", "ADMOB_INTERSTITIAL_LEVEL_4_ID", "\"$admobInterstitialLevel4Id\"")
        buildConfigField("String", "ADMOB_INTERSTITIAL_LEVEL_5_ID", "\"$admobInterstitialLevel5Id\"")
        buildConfigField("String", "ADMOB_INTERSTITIAL_LEVEL_6_ID", "\"$admobInterstitialLevel6Id\"")
        buildConfigField("String", "ADMOB_INTERSTITIAL_LEVEL_7_ID", "\"$admobInterstitialLevel7Id\"")
        buildConfigField("String", "ADMOB_INTERSTITIAL_LEVEL_8_ID", "\"$admobInterstitialLevel8Id\"")
        buildConfigField("String", "ADMOB_INTERSTITIAL_LEVEL_9_ID", "\"$admobInterstitialLevel9Id\"")
        buildConfigField("String", "ADMOB_INTERSTITIAL_LEVEL_10_ID", "\"$admobInterstitialLevel10Id\"")
        buildConfigField("String", "ADMOB_INTERSTITIAL_LEVEL_11_PLUS_ID", "\"$admobInterstitialLevel11PlusId\"")
        buildConfigField("String", "ADMOB_INTERSTITIAL_SUDOKU_EASY_ID", "\"$admobInterstitialSudokuEasyId\"")
        buildConfigField("String", "ADMOB_INTERSTITIAL_SUDOKU_MEDIUM_ID", "\"$admobInterstitialSudokuMediumId\"")
        buildConfigField("String", "ADMOB_INTERSTITIAL_SUDOKU_HARD_ID", "\"$admobInterstitialSudokuHardId\"")
        buildConfigField("String", "ADMOB_INTERSTITIAL_SUDOKU_EXPERT_ID", "\"$admobInterstitialSudokuExpertId\"")
        buildConfigField("String", "ADMOB_INTERSTITIAL_SUDOKU_MASTER_ID", "\"$admobInterstitialSudokuMasterId\"")
        buildConfigField("String", "ADMOB_INTERSTITIAL_SUDOKU_EXTREME_ID", "\"$admobInterstitialSudokuExtremeId\"")
        buildConfigField("String", "ADMOB_NATIVE_ID", "\"$admobNativeId\"")
        buildConfigField("String", "ADMOB_NATIVE_LEVELS_GAME_ID", "\"$admobNativeLevelsGameId\"")
        buildConfigField("String", "ADMOB_NATIVE_SUDOKU_GAME_ID", "\"$admobNativeSudokuGameId\"")
        buildConfigField("String", "ADMOB_NATIVE_LEVELS_COMPLETE_ID", "\"$admobNativeLevelsCompleteId\"")
        buildConfigField("String", "ADMOB_NATIVE_SUDOKU_COMPLETE_ID", "\"$admobNativeSudokuCompleteId\"")
        buildConfigField("String", "ADMOB_BANNER_ID", "\"$admobBannerId\"")
        buildConfigField("String", "ADMOB_APP_OPEN_ID", "\"$admobAppOpenId\"")
        buildConfigField("String", "ADMOB_SPLASH_FIRST_APP_OPEN_ID", "\"$admobSplashFirstAppOpenId\"")
        buildConfigField("String", "ADMOB_SPLASH_LATER_APP_OPEN_ID", "\"$admobSplashLaterAppOpenId\"")
        buildConfigField("String", "ADMOB_REWARDED_LEVEL_FAILED_ID", "\"$admobRewardedLevelFailedId\"")
        buildConfigField("String", "ADMOB_REWARDED_LEVEL_BOOSTERS_ID", "\"$admobRewardedLevelBoostersId\"")
        buildConfigField("String", "ADMOB_REWARDED_SUDOKU_FAILED_ID", "\"$admobRewardedSudokuFailedId\"")
        buildConfigField("String", "ADMOB_REWARDED_SUDOKU_BOOSTERS_ID", "\"$admobRewardedSudokuBoostersId\"")
        // UMP_DEBUG_GEOGRAPHY (debug builds only): "" = real location, "EEA", "NOT_EEA", "US_STATE".
        // UMP_TEST_DEVICE_HASHED_ID: logcat prints it on first UMP request; blank = none.
        buildConfigField("String", "UMP_DEBUG_GEOGRAPHY", "\"\"")
        buildConfigField("String", "UMP_TEST_DEVICE_HASHED_ID", "\"\"")
    }

    buildTypes {
        // Ad IDs: defaultConfig only (all build types inherit). Nothing ad-related here.
        release {
            isDebuggable = false
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
        }
    }

    compileOptions {
        // minSdk 24: java.time is API 26+, so it is desugared (dependency: coreLibraryDesugaring below).
        isCoreLibraryDesugaringEnabled = true
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    testOptions {
        unitTests.isReturnDefaultValues = true
    }

    sourceSets {
        // Exported Room schemas (app/schemas) as androidTest assets: MigrationTestHelper reads them from there.
        getByName("androidTest").assets.directories.add("$projectDir/schemas")
    }

    // UnstableApiUsage: localeFilters is @Incubating in AGP; intentional, warning-only.
    @Suppress("UnstableApiUsage") androidResources {
        // App ships these 11 languages (see AppLanguages / res/xml/locales_config.xml): drop every other library translation
        // (Material, Play Services, Firebase, ...) from the APK/AAB. zh-rTW = Traditional Chinese.
        localeFilters += listOf("en", "ja", "zh-rTW", "nl", "de", "ko", "it", "es", "fr", "ru", "tr", "pt")
    }

    // UnstableApiUsage: bundle.language.enableSplit is @Incubating in AGP; intentional, warning-only.
    @Suppress("UnstableApiUsage") bundle {
        // Per-app language: keep ALL language resources in the base split. With language splits (default) Play installs only
        // the device-language split, so an in-app language pick (e.g. device = Japanese, pick German) finds no resources.
        language {
            enableSplit = false
        }
    }

    packaging {
        resources {
            // License/notice duplicates + coroutines debug probes: dead weight in the APK.
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
            excludes += "/DebugProbesKt.bin"
        }
    }

    lint {
        // Release lint (lintVital on assembleRelease / bundleRelease) must fail the build on fatal issues.
        abortOnError = true
        checkReleaseBuilds = true
    }
}

// Baseline Profile (generate: ./gradlew :app:generateBaselineProfile with a device attached, see :baselineprofile).
// The plugin adds nonMinifiedRelease + benchmarkRelease via initWith(release) (ad ids come from defaultConfig like every other build type).
// Normal builds do not need a generated profile: without a generated profile (app/src/main/generated/baselineProfiles/) the build is unchanged.
baselineProfile {
    // Dex layout optimisation from the startup profile (no-op until the profile is generated).
    dexLayoutOptimization = true
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
    }
}

// ADS POLICY: GMA Next-Gen SDK only. Legacy play-services-ads family is excluded from EVERY configuration, including
// anything pulled in transitively (Next-Gen ships the compat shims).
configurations.configureEach {
    exclude(group = "com.google.android.gms", module = "play-services-ads")
    exclude(group = "com.google.android.gms", module = "play-services-ads-api")
    exclude(group = "com.google.android.gms", module = "play-services-ads-lite")
}

ksp {
    // Room schema export (kept in VCS for migration tests)
    arg("room.schemaLocation", "$projectDir/schemas")
    arg("room.incremental", "true")
}

dependencies {
    coreLibraryDesugaring(libs.desugar.jdk.libs)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.core.splashscreen)
    implementation(libs.androidx.appcompat) // per-app language: AppCompatDelegate.setApplicationLocales + AppCompatActivity
    implementation(libs.androidx.profileinstaller) // installs the baseline profile on first run
    baselineProfile(project(":baselineprofile"))
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.process) // ProcessLifecycleOwner (resume-only app-open ads)
    implementation(libs.androidx.lifecycle.viewmodel.compose)

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.material3)

    implementation(libs.androidx.navigation.compose)

    implementation(libs.hilt.android)
    ksp(libs.hilt.compiler)
    implementation(libs.androidx.hilt.navigation.compose)

    implementation(libs.androidx.room.runtime)
    ksp(libs.androidx.room.compiler)

    implementation(libs.androidx.datastore.preferences)
    implementation(libs.androidx.work.runtime) // streak-at-risk reminder (one-time work chain, re-evaluated at fire time)
    implementation(libs.kotlinx.coroutines.android)

    // Ads + consent (phase 9): Next-Gen SDK, UMP + AdMob-console mediation adapters (Meta, Unity, Pangle). No manual SDK init: adapters init inside MobileAds.initialize.
    implementation(libs.ads.mobile.sdk)
    implementation(libs.ads.mediation.meta)
    implementation(libs.ads.mediation.unity)
    implementation(libs.unity.ads)
    implementation(libs.ads.mediation.pangle)
    implementation(libs.ump)

    // Shop: Google Play Billing (KTX). Merges the BILLING permission + <queries> + ProxyBillingActivity; ships its own R8 rules.
    implementation(libs.billing.ktx)

    // Firebase (phase 10): Analytics + Crashlytics + Remote Config, versions from the BoM. Compiles without google-services.json;
    // at runtime the code falls back to no-ops when no default FirebaseApp exists (see firebase/FirebaseAvailability.kt).
    implementation(platform(libs.firebase.bom))
    implementation(libs.firebase.analytics)
    implementation(libs.firebase.crashlytics)
    implementation(libs.firebase.config)

    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.turbine)
    testImplementation(libs.mockk)

    // Instrumented Room migration tests (app/src/androidTest). Run: ./gradlew :app:connectedDebugAndroidTest
    androidTestImplementation(libs.androidx.room.testing)
    androidTestImplementation(libs.androidx.test.ext.junit)
}

// Firebase Gradle plugins: applied ONLY when the real config file is present, so the project builds without it.
// Drop the file at app/google-services.json (package must match applicationId), then re-sync.
if (file("google-services.json").exists()) {
    pluginManager.apply("com.google.gms.google-services")
    pluginManager.apply("com.google.firebase.crashlytics")
} else {
    logger.lifecycle("google-services.json not found in :app -> Firebase plugins skipped (Firebase runs as no-op).")
}
