# Keep kotlinx.serialization serializers & Room database generated implementations
-keepattributes *Annotation*, InnerClasses, Signature
-keepclassmembers class kotlinx.serialization.json.** { *; }
-keep,allowobfuscation,allowshrinking interface kotlinx.serialization.KSerializer
-keep class * extends androidx.room.RoomDatabase
-keep @androidx.room.Entity class *
-keep class dev.momentum.daily.widget.** { *; }
