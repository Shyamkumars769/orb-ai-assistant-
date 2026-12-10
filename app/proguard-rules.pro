# Orb ProGuard / R8 rules.
# Library rules (OkHttp, Gson, Hilt, Compose, security-crypto/Tink) ship with their AARs;
# only app-specific reflection needs to be kept here.

# DTOs that Gson (de)serializes by reflection.
-keepclassmembers class com.orb.assistant.data.dto.** { *; }

# Gson TypeToken generic signatures.
-keepattributes Signature, *Annotation*, InnerClasses, EnclosingMethod
-keep class * extends com.google.gson.reflect.TypeToken

# Readable stack traces.
-keepattributes SourceFile, LineNumberTable

-dontwarn okhttp3.**
-dontwarn okio.**
