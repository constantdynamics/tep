# kotlinx.serialization
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.**
-keepclassmembers class kotlinx.serialization.json.** { *** Companion; }
-keepclasseswithmembers class kotlinx.serialization.json.** { kotlinx.serialization.KSerializer serializer(...); }
-keep,includedescriptorclasses class nl.constantdynamics.tep.**$$serializer { *; }
-keepclassmembers class nl.constantdynamics.tep.** { *** Companion; }
-keepclasseswithmembers class nl.constantdynamics.tep.** { kotlinx.serialization.KSerializer serializer(...); }
# curve25519-elisabeth uses reflection-free code; keep it intact.
-keep class cafe.cryptography.** { *; }
