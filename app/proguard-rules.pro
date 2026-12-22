# Preserve stack trace line numbers for redacted error diagnostics
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# Annotations & Kotlin metadata for reflection/serialization
-keepattributes *Annotation*,Signature,InnerClasses,EnclosingMethod
-keep class androidx.annotation.Keep
-keep @androidx.annotation.Keep class * { *; }

# Firestore CloudModels (also annotated with @Keep)
-keep class com.example.cloud.** { *; }

# Room entities, DAOs, Database, and generated _Impl classes
-keep class * extends androidx.room.RoomDatabase
-keep @androidx.room.Entity class * { *; }
-keep @androidx.room.Dao interface * { *; }
-keep class com.example.data.*_Impl { *; }

# Diagnostics models and breadcrumb serializer
-keep class com.example.diagnostics.** { *; }

# WorkManager workers instantiated via reflection
-keep class com.example.work.** extends androidx.work.ListenableWorker {
    public <init>(android.content.Context, androidx.work.WorkerParameters);
}

# Credential Manager & Google Sign-In
-keep class androidx.credentials.** { *; }
-keep class com.google.android.libraries.identity.googleid.** { *; }

# Firebase AI / Firestore / App Check
-keep class com.google.firebase.ai.** { *; }
-keep class com.google.firebase.firestore.** { *; }
-keep class com.google.firebase.appcheck.** { *; }

