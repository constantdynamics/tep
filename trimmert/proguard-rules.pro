# Memorytrimmert. The rules for kotlinx.serialization and the result classes come with :geheugen and :core
# (consumer-rules.pro); the app's own serializable classes are kept here.
-keep,includedescriptorclasses class nl.constantdynamics.memorytrimmert.**$$serializer { *; }
-keepclassmembers class nl.constantdynamics.memorytrimmert.** { *** Companion; }
-keepclasseswithmembers class nl.constantdynamics.memorytrimmert.** { kotlinx.serialization.KSerializer serializer(...); }

# Keep line numbers readable in crash reports.
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile
