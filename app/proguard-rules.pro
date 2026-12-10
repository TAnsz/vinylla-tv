# Media3 / ExoPlayer
-keep class androidx.media3.** { *; }

# kotlinx.serialization
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.**
-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}

# 音源脚本宿主桥（WebView JSBridge 通过反射/注解调用）
-keepclassmembers class com.vinylla.tv.source.** {
    @android.webkit.JavascriptInterface <methods>;
}
