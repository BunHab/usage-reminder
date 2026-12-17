# Project specific ProGuard / R8 rules.
# OkHttp, WorkManager, Compose and kotlinx.coroutines ship their own consumer rules,
# and all JSON handling in this app is written by hand, so nothing extra is required.
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**
