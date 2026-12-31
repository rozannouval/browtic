# Browtic v0.6.0 ProGuard / R8 Rules
-keepattributes *Annotation*
-keepattributes Signature, InnerClasses, EnclosingMethod

# Keep AndroidX / WebView classes safely
-keepclassmembers class * extends android.webkit.WebViewClient {
    public *;
}
-keepclassmembers class * extends android.webkit.WebChromeClient {
    public *;
}

# Keep Google AI Edge LiteRT-LM / MediaPipe native JNI bindings
-keep class com.google.ai.edge.litertlm.** { *; }
-keep class com.google.ai.edge.litert.** { *; }
-keep class com.google.mediapipe.** { *; }
-dontwarn com.google.ai.edge.**
-dontwarn com.google.mediapipe.**

# Suppress harmless warnings from optional JDK / Android platform references
-dontwarn org.json.**
-dontwarn java.lang.invoke.**

-keep class id.browtic.mobile.agent.NativePolicy { *; }
-keep class io.flutter.** { *; }
