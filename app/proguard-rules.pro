# VibeChat ProGuard / R8 Rules
-keepattributes SourceFile,LineNumberTable
-keepattributes Signature,InnerClasses,EnclosingMethod

# Keep Moshi & Retrofit models
-keep class com.example.data.remote.** { *; }
-keep @com.squareup.moshi.JsonClass class * { *; }

# Keep Room entities
-keep class com.example.data.local.** { *; }
