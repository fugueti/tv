import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

// Fugueti TV: home screen for Android TV / Google TV.
// Release signing reads these files at the repository root (storeFile, storePassword, keyAlias,
// keyPassword), one key per store: Google Play rejects a bundle signed with the GitHub key, and TVs
// reject an update signed with another key. Without its file a release build stops; add
// -PdebugSigning to sign it with the debug key (e.g. to measure performance on an emulator).
val keystoreFiles = mapOf("github" to "keystore.properties", "play" to "keystore-play.properties")
val keystores = keystoreFiles.mapValues { (_, name) ->
    Properties().apply { rootProject.file(name).takeIf { it.isFile }?.inputStream()?.use(::load) }
}
val debugSigning = providers.gradleProperty("debugSigning").isPresent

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
        versionCode = 1_001_000
        versionName = "1.0.10"
    }

    signingConfigs {
        keystores.filterValues { it.isNotEmpty() }.forEach { (store, keystore) ->
            create(store) {
                storeFile = rootProject.file(keystore.getProperty("storeFile"))
                storePassword = keystore.getProperty("storePassword")
                keyAlias = keystore.getProperty("keyAlias")
                keyPassword = keystore.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        release {
            // From each flavor (below).
            signingConfig = null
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
            signingConfig = signingConfigs.findByName("github") ?: signingConfigs.getByName("debug")
            buildConfigField("boolean", "PLAY_STORE", "false")
        }
        // Google Play: the Android TV form factor of the Fugueti Launcher listing (same package as
        // the phone app, its own TV track). Own version line from 1.0.0; versionCode uses the same
        // scheme and must never collide with the phone's (16.x = 16_000_000+). Built and uploaded
        // by hand: bundlePlayRelease.
        create("play") {
            dimension = "store"
            applicationId = "app.fugueti.launcher.play"
            signingConfig = signingConfigs.findByName("play") ?: signingConfigs.getByName("debug")
            versionName = "1.0.10"
            versionCode = 1_001_000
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
        localeFilters += listOf("en", "pt-rBR", "es", "fr", "de", "it", "tr", "in", "pl", "nl")
    }
}

androidComponents {
    onVariants(selector().withBuildType("release")) { variant ->
        val store = variant.flavorName.orEmpty()
        if (debugSigning || keystores.getValue(store).isNotEmpty()) return@onVariants
        val message = "${keystoreFiles[store]} is missing: this $store release would be signed with the debug key " +
            "(-PdebugSigning to do that on purpose)."
        val name = variant.name.replaceFirstChar { it.uppercase() }
        tasks.matching { it.name == "package$name" || it.name == "sign${name}Bundle" }.configureEach {
            doFirst { throw GradleException(message) }
        }
    }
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
    // android.jar only has stubs of org.json.
    testImplementation(libs.org.json)
    testImplementation(libs.kotlinx.coroutines.test)
}
