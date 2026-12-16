import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

// Fugueti TV: home screen for Android TV / Google TV.
// Release signing reads keystore.properties at the repository root (storeFile, storePassword,
// keyAlias, keyPassword; the same key as Fugueti). Without it the release is signed with the debug key.
val keystoreFile: File = rootProject.file("keystore.properties")
val releaseKeystore = Properties().apply {
    if (keystoreFile.isFile) keystoreFile.inputStream().use(::load)
}

android {
    namespace = "app.fugueti.launcher.tv"
    compileSdk {
        version = release(37) { minorApiLevel = 2 }
    }

    defaultConfig {
        applicationId = "app.fugueti.launcher.tv"
        minSdk = 24
        targetSdk = 36
        // versionCode = major * 1_000_000 + minor * 10_000 + patch * 100 (same scheme as Fugueti)
        versionCode = 1_000_300
        versionName = "1.0.3"
    }

    signingConfigs {
        if (releaseKeystore.isNotEmpty()) {
            create("release") {
                storeFile = rootProject.file(releaseKeystore.getProperty("storeFile"))
                storePassword = releaseKeystore.getProperty("storePassword")
                keyAlias = releaseKeystore.getProperty("keyAlias")
                keyPassword = releaseKeystore.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        release {
            signingConfig = signingConfigs.findByName("release") ?: signingConfigs.getByName("debug")
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
        debug {
            applicationIdSuffix = ".debug"
        }
    }

    // github: the APK on GitHub Releases (self-updater). play: the Google Play build: no
    // self-updater (Play updates it), plus "Set as default home".
    flavorDimensions += "store"
    productFlavors {
        create("github") {
            dimension = "store"
            buildConfigField("boolean", "PLAY_STORE", "false")
        }
        // Google Play: the Android TV form factor of the Fugueti Launcher listing (same package as
        // the phone app, its own TV track). Own version line from 1.0.0; versionCode uses the same
        // scheme and must never collide with the phone's (16.x = 16_000_000+). Built and uploaded
        // by hand: bundlePlayRelease.
        create("play") {
            dimension = "store"
            applicationId = "app.fugueti.launcher.play"
            versionName = "1.0.3"
            versionCode = 1_000_300
            buildConfigField("boolean", "PLAY_STORE", "true")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
        // java.time (LocalDate, Instant) on Android 7.x, below its API 26.
        isCoreLibraryDesugaringEnabled = true
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    androidResources {
        localeFilters += listOf("en", "pt-rBR", "es", "fr", "de", "it")
    }
}

androidComponents {
    onVariants { variant ->
        variant.outputs.forEach { output ->
            if (output is com.android.build.api.variant.impl.VariantOutputImpl) {
                // GitHub keeps FuguetiTV-x.y.z.release.apk (the updater and fugueti.app/tv/apk look for it).
                val store = if (variant.flavorName == "play") ".play" else ""
                output.outputFileName.set("FuguetiTV-${output.versionName.get()}$store.${variant.buildType}.apk")
            }
        }
    }
}

dependencies {
    coreLibraryDesugaring(libs.desugar.jdk.libs)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.datastore.preferences)
    implementation(libs.zxing.core)
    implementation(libs.coil.compose)
    implementation(libs.coil.network)

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.foundation)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.tv.material)
    debugImplementation(libs.androidx.compose.ui.tooling)

    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
}
