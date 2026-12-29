plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
    alias(libs.plugins.hilt)
    alias(libs.plugins.room)
    alias(libs.plugins.roborazzi)
}

// The tag the current commit is built on, without the "v" (e.g. v1.1.0 -> 1.1.0), used when
// CI does not pass -PversionName. Any commit that is not exactly on a v* tag (or no git) is a
// dev build: "0.0.0-dev".
val gitTagVersion: String = providers.exec {
    commandLine("git", "describe", "--tags", "--exact-match", "--match", "v*", "HEAD")
    isIgnoreExitValue = true
}.standardOutput.asText.map { it.trim().removePrefix("v") }.orNull
    ?.takeIf { it.isNotEmpty() } ?: "0.0.0-dev"

android {
    namespace = "com.yehor.finora"
    compileSdk {
        version = release(37) {
            minorApiLevel = 1
        }
    }

    defaultConfig {
        applicationId = "com.yehor.finora"
        minSdk = 33
        targetSdk = 37
        // CI passes -PversionName=<tag without v> (release.yml). Other builds take versionName
        // from the tag HEAD is on, else 0.0.0-dev.
        val resolvedVersionName = (findProperty("versionName") as String?) ?: gitTagVersion
        versionName = resolvedVersionName
        // versionCode comes from versionName: major * 10000 + minor * 100 + patch, so 1.2.0 is
        // 10200 and every newer tag gets a bigger code (minor and patch must stay below 100).
        // -PversionCode overrides it. Dev builds (0.0.0-dev) get 1.
        versionCode = (findProperty("versionCode") as String?)?.toInt()
            ?: Regex("""^(\d+)\.(\d+)\.(\d+)$""").matchEntire(resolvedVersionName)
                ?.destructured
                ?.let { (major, minor, patch) ->
                    require(minor.toInt() < 100 && patch.toInt() < 100) {
                        "versionName $resolvedVersionName: minor and patch must be below 100"
                    }
                    major.toInt() * 10_000 + minor.toInt() * 100 + patch.toInt()
                }
            ?: 1

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        // A test that hangs fails under its own name instead of holding the CI job until its limit. The slowest
        // tests take seconds.
        testInstrumentationRunnerArguments["timeout_msec"] = "180000"
    }

    // The release key comes from env vars, set only in CI (.github/workflows/release.yml).
    val releaseKeystore = System.getenv("RELEASE_KEYSTORE_PATH")
    signingConfigs {
        create("release") {
            if (releaseKeystore != null) {
                storeFile = file(releaseKeystore)
                // The keystore is PKCS12. In PKCS12 keytool always gives the key the store's
                // password, so one secret serves as both.
                val password = System.getenv("RELEASE_KEYSTORE_PASSWORD")
                storePassword = password
                keyAlias = System.getenv("RELEASE_KEY_ALIAS")
                keyPassword = password
            }
        }
    }

    buildTypes {
        release {
            // CI signs with the release key. Local builds without RELEASE_KEYSTORE_PATH use the
            // debug keystore, so a release APK installs over a debug one without losing app data
            // (scripts/perf relies on this).
            signingConfig =
                signingConfigs.getByName(if (releaseKeystore != null) "release" else "debug")
            optimization {
                // Optimize the whole app. Do not add packageScope back: with
                // packageScope = androidx/kotlin/kotlinx, R8 (AGP 9.5.1) repackaged a Kotlin
                // multifile-facade part (CollectionsKt__MutableCollectionsJVMKt) away from its
                // package-private superclass, and release crashed on launch with IllegalAccessError.
                enable = true
            }
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
    // The pictures of the previews are drawn by Robolectric, which needs the resources of the app.
    testOptions.unitTests.isIncludeAndroidResources = true
    sourceSets {
        // Production schema JSON files, needed by MigrationTestHelper. The scratch migration
        // test uses its own folder, schemas-test (design section 7).
        getByName("androidTest").assets.directories.add("$projectDir/schemas")
    }
}

// Draws every @Preview of these packages to a PNG on this computer, without an emulator.
roborazzi {
    @OptIn(com.github.takahirom.roborazzi.ExperimentalRoborazziApi::class)
    generateComposePreviewRobolectricTests {
        enable = true
        packages = listOf("com.yehor.finora.ui.analytics")
        includePrivatePreviews = true
        // The screen of the test emulator (scripts/device-tests.ps1). The plain Application keeps Hilt and the
        // background work of the app out of a picture.
        robolectricConfig = mapOf(
            "sdk" to "[37]",
            "qualifiers" to "\"w320dp-h640dp-mdpi\"",
            "application" to "android.app.Application::class",
        )
    }
}

room {
    schemaDirectory("$projectDir/schemas")
    // androidTest variants write ScratchDatabase's schema to its own folder (design section 7).
    schemaDirectory("debugAndroidTest", "$projectDir/schemas-test")
}

// Room looks up schema JSON in a folder named after the database class. Copy the production
// v1 schema into the ScratchDatabase folder so the scratch migration starts from the real v1.
val copyScratchSchema = tasks.register<Copy>("copyScratchSchema") {
    from("$projectDir/schemas/com.yehor.finora.data.db.FinoraDatabase/1.json")
    into("$projectDir/schemas-test/com.yehor.finora.scratch.ScratchDatabase")
}
tasks.matching { it.name.startsWith("copyRoomSchemasToAndroidTestAssets") || it.name.startsWith("kspDebugAndroidTest") }.configureEach {
    dependsOn(copyScratchSchema)
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.navigation3.runtime)
    implementation(libs.androidx.navigation3.ui)
    implementation(libs.androidx.lifecycle.viewmodel.navigation3)
    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)
    implementation(libs.androidx.paging.runtime)
    implementation(libs.androidx.paging.compose)
    implementation(libs.androidx.room.paging)
    implementation(libs.hilt.android)
    ksp(libs.hilt.compiler)
    // Newer than the one hilt-compiler brings, so Hilt can read the metadata of the Kotlin we use.
    ksp(libs.kotlin.metadata.jvm)
    implementation(libs.androidx.hilt.lifecycle.viewmodel.compose)
    implementation(libs.androidx.work.runtime.ktx)
    // Pinned so the app APK and the androidTest APK resolve the same runtime. Room's schema bundle
    // (MigrationTestHelper) needs a recent kotlinx.serialization.
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.kotlinx.serialization.core)
    implementation(libs.kotlinx.serialization.json)
    debugImplementation(libs.androidx.compose.ui.tooling)
    // The empty activity that hosts compose content in androidTest (FinoraNavDisplayTest).
    debugImplementation(libs.androidx.compose.ui.test.manifest)

    testImplementation(libs.junit)
    testImplementation(libs.robolectric)
    testImplementation(libs.roborazzi)
    testImplementation(libs.roborazzi.compose)
    testImplementation(libs.roborazzi.preview.scanner)
    testImplementation(libs.preview.scanner)
    testImplementation(platform(libs.androidx.compose.bom))
    testImplementation(libs.androidx.compose.ui.test.junit4)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.turbine)
    testImplementation(libs.mockk)
    testImplementation(libs.androidx.paging.testing)
    androidTestImplementation(libs.androidx.paging.testing)

    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(libs.androidx.test.runner)
    androidTestImplementation(libs.androidx.room.testing)
    kspAndroidTest(libs.androidx.room.compiler)
    androidTestImplementation(libs.kotlinx.coroutines.test)
    androidTestImplementation(libs.turbine)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
}
