# PrivacyGuard nu folosește reflecție, serializare sau JNI, deci regulile implicite
# din proguard-android-optimize.txt sunt suficiente. Componentele declarate în
# AndroidManifest.xml (Activity, Service, TileService) sunt păstrate automat de AGP.

# Elimină apelurile de logging de nivel verbose/debug din build-ul release.
-assumenosideeffects class android.util.Log {
    public static int v(...);
    public static int d(...);
}
