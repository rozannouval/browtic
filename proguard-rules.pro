# Browtic v0.3.0 ProGuard / R8 Rules
-keepattributes *Annotation*
-keepattributes Signature, InnerClasses, EnclosingMethod

# Keep AndroidX / WebView classes safely
-keepclassmembers class * extends android.webkit.WebViewClient {
    public *;
}
-keepclassmembers class * extends android.webkit.WebChromeClient {
    public *;
}

# Suppress harmless warnings from optional JDK / Android platform references
-dontwarn org.json.**
-dontwarn java.lang.invoke.**
