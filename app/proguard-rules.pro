# Keep the per-import diagnostic collector; strip only verbose console logging from optimized builds.
-assumenosideeffects class android.util.Log {
    public static int v(...);
    public static int d(...);
    public static int i(...);
}

# Error categories in the text diagnostic use exception simple names.
-keepnames class dev.fluentmai.** extends java.lang.Throwable
