plugins {
    id("com.android.library")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "com.vinylla.tv.feature.search"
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
    implementation(project(":core:designsystem"))
    implementation(project(":core:player"))
    implementation(project(":core:source"))
    implementation(platform("androidx.compose:compose-bom:2024.09.03"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.runtime:runtime")
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.tv:tv-material:1.1.0")
    // 图标：官方 Material Icons（扩展集，Apache 2.0），Icons.Rounded.* 单一来源。
    implementation("androidx.compose.material:material-icons-extended")
    // 手机扫码输入：搜索页把 /input 网页地址画成二维码（ZXing core，仅编码）
    implementation(libs.zxing.core)
    testImplementation(kotlin("test"))
}
