# Ffeerder. The rules for kotlinx.serialization and the tip classes come with :lessen and :core (consumer-rules.pro);
# the app's own serializable classes are kept here.
-keep,includedescriptorclasses class nl.constantdynamics.ffeerder.**$$serializer { *; }
-keepclassmembers class nl.constantdynamics.ffeerder.** { *** Companion; }
-keepclasseswithmembers class nl.constantdynamics.ffeerder.** { kotlinx.serialization.KSerializer serializer(...); }

# The Claude SDK reads and writes its requests with Jackson (by reflection, with the Kotlin module): keep its model
# classes and Jackson whole, or R8 strips what reflection needs.
-keep class com.anthropic.** { *; }
-keep class com.fasterxml.jackson.** { *; }
-keep class kotlin.Metadata { *; }
-keepattributes Signature,InnerClasses,EnclosingMethod,*Annotation*,RuntimeVisibleAnnotations,RuntimeVisibleParameterAnnotations
-dontwarn com.fasterxml.jackson.**
-dontwarn com.anthropic.**
-dontwarn java.beans.**
-dontwarn org.slf4j.**
-dontwarn okhttp3.internal.platform.**
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**
-dontwarn com.google.errorprone.annotations.**
-dontwarn javax.annotation.**
# Optional parts of the SDK that Ffeerder does not use (tracing, JSON schemas for structured output).
-dontwarn com.google.auto.value.AutoValue
-dontwarn java.lang.reflect.AnnotatedParameterizedType
-dontwarn java.lang.reflect.AnnotatedType

# Keep line numbers readable in crash reports.
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile
