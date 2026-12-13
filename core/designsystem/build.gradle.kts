plugins {
    id("com.android.library")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "com.vinylla.tv.designsystem"
    compileSdk = 35

    defaultConfig {
        minSdk = 23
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
    }
}

dependencies {
    implementation(platform("androidx.compose:compose-bom:2024.09.03"))
    api("androidx.compose.ui:ui")
    api("androidx.compose.foundation:foundation")
    api("androidx.compose.runtime:runtime")
    api("androidx.core:core-ktx:1.13.1")
    api("androidx.tv:tv-material:1.0.0")
    // 官方 Material Icons（扩展集，Apache 2.0）。只经 VinyllaIcons 封装层引用。
    api("androidx.compose.material:material-icons-extended")
    // Icon 组件本体（compose-material3，BOM 管理）。
    api("androidx.compose.material3:material3")
    // 封面与头像加载。Coil 是纯 Kotlin/JVM 依赖，不带 .so，32 位 ABI 无压力。
    api("io.coil-kt:coil-compose:2.7.0")
    testImplementation("junit:junit:4.13.2")
}
