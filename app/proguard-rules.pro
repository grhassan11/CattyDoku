# Catty Sudoku R8 rules (full mode, AGP default). Hilt, Room, Compose, DataStore, Coroutines, Billing, Firebase, UMP, GMA Next-Gen (all ship consumer rules).
# No blanket keeps of com.tm.meow.sudoku.puzzle.** : the app has no reflection on its own classes (audited: no Class.forName / getDeclared* /
# getIdentifier / Gson / Moshi / kotlinx.serialization). Persisted ids use StableIds (explicit ints / string keys), not enum
# name() or ordinal, so obfuscation cannot change stored data.

# Crashlytics: readable stack traces (the Crashlytics Gradle plugin uploads mapping.txt on release builds when applied).
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# Optimization / obfuscation levers (full mode).
-allowaccessmodification
-repackageclasses ''

# Release: strip verbose/debug/info logging. Log.w/e kept (non-sensitive: billing/ads failure notes). Log.d calls are already
# guarded by BuildConfig.DEBUG; this removes the string building too. Requires proguard-android-optimize.txt (set in build.gradle.kts).
-assumenosideeffects class android.util.Log {
    public static int v(...);
    public static int d(...);
    public static int i(...);
}

# Pangle mediation adapter (com.google.ads.mediation:pangle). Pangle SDK ships its own consumer rules; only suppress the
# R8-reported missing refs (from missing_rules.txt). No extra keeps added.
-dontwarn com.bytedance.sdk.openadsdk.core.model.NetExtParams$RenderType
-dontwarn com.bytedance.sdk.openadsdk.core.settings.TTSdkSettings$FETCH_REQUEST_SOURCE
