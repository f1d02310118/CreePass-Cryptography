# Remove logging calls from release builds.
-assumenosideeffects class android.util.Log {
    public static *** d(...);
    public static *** v(...);
    public static *** i(...);
    public static *** w(...);
    public static *** e(...);
    public static *** wtf(...);
}

# Room entities and SQLCipher JNI.
-keep class * extends androidx.room.RoomDatabase
-keep @androidx.room.Entity class * { *; }
-keepclasseswithmembers class * {
    native <methods>;
}
-keep class net.zetetic.database.** { *; }
-dontwarn net.zetetic.database.**
