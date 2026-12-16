plugins {
    id("com.android.library")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "com.vinylla.tv.feature.settings"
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
    implementation(project(":core:source"))
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation(platform("androidx.compose:compose-bom:2024.09.03"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.runtime:runtime")
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.tv:tv-material:1.1.0")
    // 图标：官方 Material Icons（扩展集，Apache 2.0），Icons.Rounded.* 单一来源。
    implementation("androidx.compose.material:material-icons-extended")
    // 扫码配源：设置页把局域网导入网址画成二维码（ZXing core，仅编码，无界面依赖）
    implementation(libs.zxing.core)
    testImplementation(kotlin("test"))
}
