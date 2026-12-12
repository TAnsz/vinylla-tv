plugins {
    id("com.android.library")
    id("org.jetbrains.kotlin.android")
    alias(libs.plugins.kotlin.serialization)
}

android {
    namespace = "com.vinylla.tv.metadata"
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
}

dependencies {
    implementation("androidx.core:core-ktx:1.13.1")
    // Reuse the QuickJS host bridge from :core:source (plan decision A:
    // metadata runs the musicSdk JS through the same engine glue).
    implementation(project(":core:source"))
    // 元数据 → 播放曲目的唯一转换点 toTrack() 需要 Track（core/player 不反向依赖本模块）
    implementation(project(":core:player"))
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.8.1")
    implementation(libs.kotlinx.serialization.json)
    testImplementation(kotlin("test"))
}
