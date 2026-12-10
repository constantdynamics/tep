# kotlinx.serialization: the pending challenge on Tep and the results.
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.**
-keepclassmembers class kotlinx.serialization.json.** { *** Companion; }
-keepclasseswithmembers class kotlinx.serialization.json.** { kotlinx.serialization.KSerializer serializer(...); }
-keep,includedescriptorclasses class nl.constantdynamics.geheugen.**$$serializer { *; }
-keepclassmembers class nl.constantdynamics.geheugen.** { *** Companion; }
-keepclasseswithmembers class nl.constantdynamics.geheugen.** { kotlinx.serialization.KSerializer serializer(...); }
