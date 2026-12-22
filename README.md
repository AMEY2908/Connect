# Connect

**An Android messaging app that turns conversations into tasks and reminders.**

When someone sends â€œSubmit the report tomorrow at 5 PM,â€ long-press the message, choose **Create task**, and review the suggested deadline. Set a reminder and track the task in **Workspace** without copying the message into another app.

[Version 1.4.1](https://github.com/AMEY2908/Connect/tree/v1.4.1) Â· Android 10+ Â· Kotlin Â· Jetpack Compose Â· Firebase Â· ML Kit

## What you can do

| Area | Features |
| --- | --- |
| Chats | Send one-to-one messages, swipe to reply, react, edit, delete, search and star messages. Check delivery and read receipts. |
| Workspace | Organize tasks and notes, assign priorities, schedule reminders and track progress. |
| Chat tools | Get suggested replies for supported English conversations, translate text, detect dates in English and scan Latin text from photos. |
| Settings | Choose a theme, hide message previews, check storage usage and remove downloaded translation languages. |

## How it works

- **Messaging.** Firebase Authentication identifies users by phone number. Firebase Realtime Database stores conversations under a pair of sorted user IDs. [ChatRepository](app/src/main/java/com/example/whatsAppClone/data/ChatRepository.kt) listens for updates and handles receipts.
- **Offline use.** [Room](app/src/main/java/com/example/whatsAppClone/data/MessageStore.kt) stores messages locally. A [WorkManager worker](app/src/main/java/com/example/whatsAppClone/data/SyncWorker.kt) processes pending changes when connectivity returns. Drafts, pins and Workspace items stay on the device.
- **On-device processing.** [DeviceAssist](app/src/main/java/com/example/whatsAppClone/assist/DeviceAssist.kt) uses ML Kit. Translation and date detection may download models on first use. Photo scanning requires Google Play services and may need an initial download. **Gemini is disabled by default.**

## Run locally

> [!WARNING]
> Use test accounts and fictional profile details. The included database rules allow every signed-in user to read all registered profiles. Review access controls before using real personal data.

1. Clone the repository and open the project root in Android Studio.

   ```sh
   git clone https://github.com/AMEY2908/Connect.git
   cd Connect
   ```

2. Select **JDK 21** for Gradle and install Android SDK Platform 35. Use a device or emulator running Android 10 or later with Google Play services.
3. Create a Firebase test project and a Realtime Database. Register the Android app with the exact application ID `com.example.whatsAppClone`. Add the debug signing certificateâ€™s SHA-1 and SHA-256 fingerprints. Run `./gradlew signingReport` or `.\gradlew.bat signingReport` on Windows to find them.
4. Download the Firebase configuration to `app/google-services.json`. Keep your local configuration out of Git.
5. In **Authentication â†’ Sign-in method**, enable **Phone** and configure two fictional test numbers with verification codes. These let you try the app without sending real SMS messages.
6. In **Realtime Database â†’ Rules**, review and publish [firebase-rules.json](firebase-rules.json) in your test project. Back up any existing rules first.
7. Sync Gradle and run the app. Sign in on two devices or emulators, complete both profiles and open **People** to start a chat.

**Try offline sync.** Open an existing conversation, disconnect one device, send a message and reconnect. Check that the other device receives the message once. Then try turning it into a task.

For projects upgrading from the early phone-number schema, existing messages are not migrated automatically. New conversations use `threads/<lower UID>/<higher UID>` in lexicographic order.

## Build and test

Run these commands from the project root in PowerShell. On macOS or Linux, replace `.\gradlew.bat` with `./gradlew`.

```powershell
.\gradlew.bat :app:testDebugUnitTest
.\gradlew.bat :app:assembleDebug
.\gradlew.bat :app:packageRelease -PconnectArm64Only=true
```

The last command produces an unsigned ARM64 APK for size inspection. Leave out the ARM64 flag when generating a signed Android App Bundle for distribution.

## Release size

Version 1.4.1 enables R8 and resource shrinking, removes unused images and downloads the text scanner through Google Play services on demand.

| Unsigned release APK | Measured file size |
| --- | ---: |
| ARM64 only | 45.58 MB |
| Universal, four CPU architectures | 122.37 MB |

These are APK file sizes. Android reports installed storage separately, and cached files and downloaded models can increase total usage.
