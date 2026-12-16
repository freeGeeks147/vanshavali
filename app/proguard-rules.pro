# kotlinx.serialization (backup files)
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.**
-keepclassmembers class com.vanshavali.core.** {
    *** Companion;
}
-keepclasseswithmembers class com.vanshavali.core.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class com.vanshavali.core.**$$serializer { *; }
