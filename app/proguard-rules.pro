# Keep Room entities and DAOs
-keep class com.assetpulse.app.data.local.** { *; }
-keep class com.assetpulse.app.data.model.** { *; }

# Keep Jsoup and OkHttp
-dontwarn org.jsoup.**
-dontwarn okhttp3.**
