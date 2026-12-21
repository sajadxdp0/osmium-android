# native/src/android.rs resolves the Activity handle and callbacks by JVM name.
# Native entry points and GeckoView's own JNI targets have library keep rules.
-keepclassmembers,allowoptimization class com.sajadxdp.osmium.MainActivity {
    public long nativeHandle;
    public void *(...);
}
