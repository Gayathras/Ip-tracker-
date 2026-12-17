# Keep OkHttp and JSON parsing classes intact
-dontwarn okhttp3.**
-dontwarn okio.**

# Keep Glance AppWidget receivers and action callbacks for R8 release builds
-keep class com.ipfinder.app.widget.** { *; }
-keepclassmembers class * extends androidx.glance.appwidget.GlanceAppWidgetReceiver {
    public <init>();
}
-keepclassmembers class * implements androidx.glance.appwidget.action.ActionCallback {
    public <init>();
}
