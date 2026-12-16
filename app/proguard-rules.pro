# Navigation type-safe routes are @Serializable classes looked up reflectively by name.
-keepclassmembers @kotlinx.serialization.Serializable class com.parallax.player.** {
    *** Companion;
    kotlinx.serialization.KSerializer serializer(...);
}
-keepattributes *Annotation*, InnerClasses
