# kotlinx.serialization, Ktor, Koin, Coil and SQLDelight ship their own consumer
# rules. Only what they can't know about goes here.

# Ktor looks up its engine through ServiceLoader; keep the stack traces readable
-keepattributes SourceFile,LineNumberTable
-dontwarn org.slf4j.impl.StaticLoggerBinder

# ML Kit's code scanner finds its parts at runtime through a component registry
# that R8 can't see into: shrinking it crashes the scanner with an NPE on launch.
-keep class com.google.mlkit.** { *; }
-keep class com.google.android.gms.internal.mlkit_code_scanner.** { *; }
-keep class com.google.android.gms.internal.mlkit_common.** { *; }
