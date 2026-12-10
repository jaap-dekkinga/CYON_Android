# TuneURL SDK: the native library binds to these classes by name (JNI).
-keep class com.dekidea.tuneurl.** { *; }
-keepclasseswithmembernames class * {
    native <methods>;
}

# Library files (favorites, bookmarks, downloads) are stored as JSON with Gson,
# which reads and writes these classes by field name.
-keep class com.dekidea.cyon.domain.model.** { *; }
-keepattributes Signature, *Annotation*

-keepattributes SourceFile, LineNumberTable
-renamesourcefileattribute SourceFile
