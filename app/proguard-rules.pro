# Navigation type-safe routes are @Serializable classes looked up reflectively by name.
-keepclassmembers @kotlinx.serialization.Serializable class com.parallax.player.** {
    *** Companion;
    kotlinx.serialization.KSerializer serializer(...);
}
-keepattributes *Annotation*, InnerClasses

# Keep class and method names so a crash report (Settings > Crash log) can be read.
# R8 still removes unused code and optimises the rest, which is where the speed comes from.
-dontobfuscate
