# CLYRO ProGuard / R8 Rules (GNU GPL-3.0)

# Preserve Room databases, entities, DAOs, and migrations
-keep class * extends androidx.room.RoomDatabase
-keep @androidx.room.Entity class *
-keep @androidx.room.Dao interface *
-dontwarn androidx.room.paging.**

# Preserve Kotlin Serialization serializers & models (including Navigation Compose routes)
-keepattributes *Annotation*,InnerClasses
-dontnote kotlinx.serialization.SerializationKt
-keep @kotlinx.serialization.Serializable class * { *; }
-keep,includedescriptorclasses class com.vyxorix.clyro.**$$serializer { *; }
-keepclassmembers class com.vyxorix.clyro.** {
    *** Companion;
}
-keepclasseswithmembers class com.vyxorix.clyro.** {
    kotlinx.serialization.KSerializer serializer(...);
}

# Preserve WorkManager workers and AppWidget receivers
-keep class com.vyxorix.clyro.platform.backup.ScheduledBackupWorker { *; }
-keep class com.vyxorix.clyro.platform.widget.ClyroWorkspaceWidgetProvider { *; }
-keep class * extends androidx.work.CoroutineWorker { *; }

# Preserve AndroidX BiometricPrompt callbacks
-keepclassmembers class androidx.biometric.** { *; }
