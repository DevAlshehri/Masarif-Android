# Keep Room entities, DAOs & generated database classes
-keep class com.masarif.tracker.data.local.** { *; }
-keep class com.masarif.tracker.domain.model.** { *; }

# Keep Android entry points & BroadcastReceiver for R8 release builds
-keep class com.masarif.tracker.MasarifApplication { *; }
-keep class com.masarif.tracker.MainActivity { *; }
-keep class com.masarif.tracker.data.sms.BankSmsBroadcastReceiver { *; }
