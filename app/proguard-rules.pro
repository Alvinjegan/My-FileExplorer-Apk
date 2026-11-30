# MyFile Explorer R8 / ProGuard Configuration

# Preserve stack trace line numbers while hiding raw source filenames
-keepattributes SourceFile,LineNumberTable,*Annotation*,InnerClasses,Signature
-renamesourcefileattribute SourceFile

# Kotlinx Serialization & Type-Safe Navigation Compose Routes
-dontnote kotlinx.serialization.AnnotationsKt
-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class com.example.presentation.navigation.**$$serializer { *; }
-keepclassmembers class com.example.presentation.navigation.** {
    *** Companion;
}
-keepclasseswithmembers class com.example.presentation.navigation.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep class com.example.domain.model.** { *; }

# Room SQLite Database & Entities/DAOs
-keep class * extends androidx.room.RoomDatabase
-keep class com.example.database.** { *; }
-dontwarn androidx.room.**

# Hilt & Coroutines
-keep class dagger.hilt.** { *; }
-keep class javax.inject.** { *; }
-dontwarn okio.**
-dontwarn org.slf4j.**
