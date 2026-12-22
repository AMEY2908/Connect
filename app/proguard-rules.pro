
# Firebase RTDB reads and writes these Kotlin properties by name.
-keepattributes Signature,*Annotation*
-keep class com.example.whatsAppClone.dependency.PhoneAuthUser { *; }
-keep class com.example.whatsAppClone.homescreen.ChatList { *; }
-keep class com.example.whatsAppClone.viewmodels.Message { *; }

# Pending WorkManager jobs store worker class names across app updates.
-keep class com.example.whatsAppClone.** extends androidx.work.ListenableWorker { public <init>(...); }
