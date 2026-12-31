-keepattributes Signature, *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt

-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}

-keep,includedescriptorclasses class id.kas.buku.data.**$$serializer { *; }
-keepclassmembers class id.kas.buku.data.** {
    *** Companion;
}
-keepclasseswithmembers class id.kas.buku.data.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep class id.kas.buku.data.BackupPayload { *; }
-keep class id.kas.buku.data.BackupServiceDto { *; }
-keep class id.kas.buku.data.BackupTransactionDto { *; }

# Keep Room generated implementations referenced reflectively by RoomDatabase.
-keep class * extends androidx.room.RoomDatabase {
    <init>();
}
-keep class id.kas.buku.data.AppDatabase_Impl { *; }

# Keep Drive backup models and WorkManager worker instantiated reflectively.
-keep class id.kas.buku.cloud.** { *; }
-keep class * extends androidx.work.CoroutineWorker {
    public <init>(android.content.Context, androidx.work.WorkerParameters);
}

# Keep in-app updater kotlinx.serialization DTOs under R8.
-keep,includedescriptorclasses class id.kas.buku.updater.**$$serializer { *; }
-keepclassmembers class id.kas.buku.updater.** {
    *** Companion;
}
-keepclasseswithmembers class id.kas.buku.updater.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep class id.kas.buku.updater.GitHubReleaseDto { *; }
-keep class id.kas.buku.updater.GitHubAssetDto { *; }
