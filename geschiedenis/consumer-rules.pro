# kotlinx.serialization: the event file and the saved filters.
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.**
-keepclassmembers class kotlinx.serialization.json.** { *** Companion; }
-keepclasseswithmembers class kotlinx.serialization.json.** { kotlinx.serialization.KSerializer serializer(...); }
-keep,includedescriptorclasses class nl.constantdynamics.geschiedenis.**$$serializer { *; }
-keepclassmembers class nl.constantdynamics.geschiedenis.** { *** Companion; }
-keepclasseswithmembers class nl.constantdynamics.geschiedenis.** { kotlinx.serialization.KSerializer serializer(...); }
