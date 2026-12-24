# Keep data models and DNS classes
-keep class com.dnsagent.app.data.** { *; }
-keep class com.dnsagent.app.dns.** { *; }
-keep class com.dnsagent.app.vpn.** { *; }
-keep class com.dnsagent.app.agent.** { *; }

# Keep WorkManager workers instantiated by reflection
-keep class * extends androidx.work.ListenableWorker {
    public <init>(android.content.Context, androidx.work.WorkerParameters);
}

# Suppress harmless warnings for optional Android/Kotlin annotations
-dontwarn java.lang.invoke.**
-dontwarn javax.annotation.**
