-keepattributes SourceFile,LineNumberTable,*Annotation*,Signature,InnerClasses,EnclosingMethod
# The native core calls into Java by name (JNI) - keep the whole SDK.
-keep class app.organicmaps.sdk.** { *; }
-keep class org.chromium.base.** { *; }
-keepclasseswithmembernames class * { native <methods>; }
-keep @androidx.annotation.Keep class * { *; }
-keepclassmembers class * { @androidx.annotation.Keep *; }
-dontwarn java.lang.reflect.AnnotatedType

# Gọi từ JNI theo tên.
-keep class app.offlinemap.tiles.TileNative { *; }
