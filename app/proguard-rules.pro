# kotlinx.serialization ships its own consumer rules; keep our model classes' serializers.
-keep,includedescriptorclasses class app.ascend.calisthenics.data.**$$serializer { *; }
-keepclassmembers class app.ascend.calisthenics.data.** { *** Companion; }
