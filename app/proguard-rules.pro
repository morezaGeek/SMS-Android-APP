# Keep Room entities & DAOs
-keep class com.morezageek.swiftsms.data.local.** { *; }

# Keep Android telephony & broadcast receivers
-keep class com.morezageek.swiftsms.sms.** { *; }
-keep class com.morezageek.swiftsms.notification.** { *; }

# OkHttp rules
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn javax.annotation.**
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**
