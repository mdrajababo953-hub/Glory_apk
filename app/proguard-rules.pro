# R8 DEX obfuscation & repacking — hides internal class, method, and field names into package 'o'
-repackageclasses 'o'
-allowaccessmodification
-renamesourcefileattribute SourceFile
-keepattributes Signature,InnerClasses,EnclosingMethod

# Chaquopy Python-Kotlin callback bridges
-keep class com.chaquo.python.** { *; }
-dontwarn com.chaquo.python.**
-keep class com.example.python.PythonRuntimeManager$BridgeCallback {
    public *;
}
-keep class com.example.python.PythonRuntimeManager$PackageProgressCallback {
    public *;
}

# IntegrityGuard validates exact class/method structure of MainActivity, ComponentActivity, and ComposeView
-keep class com.example.MainActivity {
    public <init>();
    protected void onCreate(android.os.Bundle);
    protected void onResume();
}
-keepnames class androidx.activity.ComponentActivity
-keepnames class androidx.compose.ui.platform.ComposeView
-keep class com.example.service.PythonRunnerService { *; }

# Keep ONLY JNI NativeShieldBridge stub and Firestore @Keep POJO data models (obfuscate all repositories, vaults & guards)
-keep class com.example.security.NativeShieldBridge { *; }
-keep @androidx.annotation.Keep class com.example.firebase.* { *; }
-keepclassmembers @androidx.annotation.Keep class com.example.firebase.* { *; }
-keep class com.google.android.play.core.integrity.** { *; }

# Strip all debug/info logs and source line leakage in release DEX
-optimizationpasses 5
-assumenosideeffects class android.util.Log {
    public static boolean isLoggable(java.lang.String, int);
    public static int v(...);
    public static int d(...);
    public static int i(...);
}
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn javax.annotation.**
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**
