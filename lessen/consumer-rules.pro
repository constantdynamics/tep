# kotlinx.serialization: the catalogue of tips (assets/lessen/tips.json) and what the phone keeps.
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.**
-keepclassmembers class kotlinx.serialization.json.** { *** Companion; }
-keepclasseswithmembers class kotlinx.serialization.json.** { kotlinx.serialization.KSerializer serializer(...); }
-keep,includedescriptorclasses class nl.constantdynamics.lessen.**$$serializer { *; }
-keepclassmembers class nl.constantdynamics.lessen.** { *** Companion; }
-keepclasseswithmembers class nl.constantdynamics.lessen.** { kotlinx.serialization.KSerializer serializer(...); }
