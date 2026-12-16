import java.util.Base64

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "com.vinylla.tv"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.vinylla.tv"
        minSdk = 23
        targetSdk = 34
        // 每次发版 versionCode 必须 +1，tag 用 v<versionName>（PackageInstaller 的 NotNewer 校验依赖它）
        versionCode = 25
        versionName = "0.12.4"

        // One universal APK carrying both ABIs: the dev phone is arm64-v8a,
        // the Mi TV is armeabi-v7a only. No splits on purpose.
        ndk {
            abiFilters += listOf("arm64-v8a", "armeabi-v7a")
        }
    }

    // Signing material is never stored in the repo. CI injects it as
    // environment variables (GitHub Actions secrets). When they are absent the
    // release APK is simply produced unsigned instead of failing the build, and
    // debug falls back to the per-run generated debug keystore.
    //
    // A fixed debug key matters: a debug key regenerated on every fresh runner
    // produces a signature that changes between runs, so `adb install -r` fails
    // with INSTALL_FAILED_UPDATE_INCOMPATIBLE and the old app must be removed
    // every time. With VINYLLA_KEYSTORE_BASE64 set, every run signs with the
    // same key and reinstall just works.
    signingConfigs {
        val keystoreBase64 = System.getenv("VINYLLA_KEYSTORE_BASE64").orEmpty()
        if (keystoreBase64.isNotBlank()) {
            create("release") {
                val keystoreFile =
                    project.layout.buildDirectory.file("signing/release.jks").get().asFile
                keystoreFile.parentFile?.mkdirs()
                keystoreFile.writeBytes(Base64.getMimeDecoder().decode(keystoreBase64))
                storeFile = keystoreFile
                storePassword = System.getenv("VINYLLA_KEYSTORE_PASSWORD")
                keyAlias = System.getenv("VINYLLA_KEY_ALIAS") ?: "vinylla"
                keyPassword = System.getenv("VINYLLA_KEY_PASSWORD")
                    ?: System.getenv("VINYLLA_KEYSTORE_PASSWORD")
            }

            // Fixed key for the debug variant, so consecutive CI runs share one
            // signature and `adb install -r` keeps working.
            create("debugFixed") {
                val keystoreFile =
                    project.layout.buildDirectory.file("signing/stone.keystore").get().asFile
                keystoreFile.parentFile?.mkdirs()
                keystoreFile.writeBytes(Base64.getMimeDecoder().decode(keystoreBase64))
                storeFile = keystoreFile
                storePassword = System.getenv("VINYLLA_KEYSTORE_PASSWORD")
                keyAlias = System.getenv("VINYLLA_KEY_ALIAS") ?: "stone"
                keyPassword = System.getenv("VINYLLA_KEY_PASSWORD")
                    ?: System.getenv("VINYLLA_KEYSTORE_PASSWORD")
            }
        }
    }

    buildTypes {
        debug {
            isMinifyEnabled = false
            signingConfigs.findByName("debugFixed")?.let { signingConfig = it }
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
            signingConfigs.findByName("release")?.let { signingConfig = it }
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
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
}

dependencies {
    implementation(project(":core:designsystem"))
    implementation(project(":core:library"))
    implementation(project(":core:metadata"))
    implementation(project(":core:player"))
    implementation(project(":core:source"))
    implementation(project(":feature:designdemo"))
    implementation(project(":feature:home"))
    implementation(project(":feature:playlist"))
    implementation(project(":feature:player"))
    implementation(project(":feature:search"))
    implementation(project(":feature:settings"))
    implementation(project(":feature:toplist"))
    implementation(project(":feature:library"))

    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.7")

    implementation(platform("androidx.compose:compose-bom:2024.09.03"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.tv:tv-material:1.1.0")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.7.3")
    // 帧诊断（PerfWire）：JankStats 只在 debug 生效，release 不挂（见 MainActivity）
    debugImplementation("androidx.metrics:metrics-performance:1.0.0-beta01")

    debugImplementation("androidx.compose.ui:ui-tooling")

    testImplementation(kotlin("test"))
}
