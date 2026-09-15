# Keep kotlinx.serialization models
-keepattributes *Annotation*, InnerClasses
-keep,includedescriptorclasses class com.jellyfinmusic.player.network.model.**$$serializer { *; }
-keepclassmembers class com.jellyfinmusic.player.network.model.** {
    *** Companion;
}
-keepclasseswithmembers class com.jellyfinmusic.player.network.model.** {
    kotlinx.serialization.KSerializer serializer(...);
}

# The Cast SDK finds this class by its fully-qualified name, referenced
# only as a string in AndroidManifest.xml's OPTIONS_PROVIDER_CLASS_NAME
# meta-data - nothing in Kotlin code calls it directly, so without this
# rule R8 could strip or rename it as apparently unused in a release build.
-keep class com.jellyfinmusic.player.cast.CastOptionsProvider { *; }
