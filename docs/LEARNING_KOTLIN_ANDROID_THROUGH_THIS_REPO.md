# Kotlin + Android for Complete Beginners (Using This Repo)

If you are starting from zero, this guide is for you.

You do **not** need prior Kotlin or Android knowledge.  
You will learn by reading and running this real project.

## 1. What this app is (in simple words)

This app turns your Android phone into a local “agent” that can:
- connect to your Mac server on same Wi-Fi
- receive commands from dashboard
- send SMS (with permission)
- vibrate / play sound
- open file picker and upload a file

Think of it as a “remote control app” for local testing.

---

## 2. What you should install first

1. Android Studio  
Official: https://developer.android.com/studio

2. Android SDK + emulator (or real Android phone)

3. JDK (Android Studio usually manages this)

4. Basic terminal comfort (`cd`, `ls`, running `./gradlew ...`)

---

## 3. Big picture of Android app structure

In this repo:

- `app/src/main/java/...` = Kotlin code (app logic)
- `app/src/main/res/layout` = XML UI layout
- `app/src/main/res/values` = colors/theme/text styles
- `app/src/main/AndroidManifest.xml` = permissions + app config
- `app/build.gradle.kts` = dependencies/build setup

Read this map next:
- [REPO_IMPLEMENTATION_INDEX.md](/Users/ahmad/learningStuffs/kotlinsmsapp/docs/REPO_IMPLEMENTATION_INDEX.md)

---

## 4. Kotlin basics you need (minimum)

### 4.1 Variables
- `val` = read-only
- `var` = mutable

### 4.2 Null safety
Kotlin helps avoid null crashes:
- `?.` safe call
- `?:` fallback value

### 4.3 Data classes
Used to store structured data like commands/logs.

Official Kotlin docs:
- https://kotlinlang.org/docs/basic-syntax.html
- https://kotlinlang.org/docs/null-safety.html
- https://kotlinlang.org/docs/data-classes.html

---

## 5. First file to study: MainActivity

Open:
- [MainActivity.kt](/Users/ahmad/learningStuffs/kotlinsmsapp/app/src/main/java/com/example/kotlinhello/MainActivity.kt)

This is the “brain” of the app screen.

What it does:
- initializes UI controls
- handles button clicks
- requests permissions
- runs health check
- connects socket client
- receives commands and executes actions

Important Android concept:
- Activity lifecycle (`onCreate`, `onResume`, `onDestroy`)

Docs:
- https://developer.android.com/guide/components/activities/activity-lifecycle

---

## 6. UI in this project (XML approach)

This project uses **XML Views**, not Compose.

Main layout:
- [activity_main.xml](/Users/ahmad/learningStuffs/kotlinsmsapp/app/src/main/res/layout/activity_main.xml)

UI is organized into cards:
- Connection
- Permissions
- Safety
- Recent Commands
- Debug Panel

Theme/colors:
- [styles.xml](/Users/ahmad/learningStuffs/kotlinsmsapp/app/src/main/res/values/styles.xml)
- [colors.xml](/Users/ahmad/learningStuffs/kotlinsmsapp/app/src/main/res/values/colors.xml)
- [values-night/colors.xml](/Users/ahmad/learningStuffs/kotlinsmsapp/app/src/main/res/values-night/colors.xml)

---

## 7. Permissions (very important in Android)

Declared in:
- [AndroidManifest.xml](/Users/ahmad/learningStuffs/kotlinsmsapp/app/src/main/AndroidManifest.xml)

Runtime request flow:
- [SmsPermissionHelper.kt](/Users/ahmad/learningStuffs/kotlinsmsapp/app/src/main/java/com/example/kotlinhello/sms/SmsPermissionHelper.kt)

Used permissions:
- INTERNET
- ACCESS_NETWORK_STATE
- SEND_SMS
- CAMERA
- VIBRATE

Docs:
- https://developer.android.com/training/permissions/requesting

---

## 8. Pairing flow (QR -> server URL + token)

Files:
- [QrPairingParser.kt](/Users/ahmad/learningStuffs/kotlinsmsapp/app/src/main/java/com/example/kotlinhello/util/QrPairingParser.kt)
- [ServerUrlUtils.kt](/Users/ahmad/learningStuffs/kotlinsmsapp/app/src/main/java/com/example/kotlinhello/util/ServerUrlUtils.kt)
- [AgentSettings.kt](/Users/ahmad/learningStuffs/kotlinsmsapp/app/src/main/java/com/example/kotlinhello/data/AgentSettings.kt)

Steps:
1. Scan QR
2. Parse URL/token
3. Save locally in SharedPreferences
4. Use saved values to connect

Docs:
- SharedPreferences: https://developer.android.com/training/data-storage/shared-preferences

---

## 9. Network model used here

The app uses **two networking types**:

1. HTTP (OkHttp)
- `/health`
- `/api/uploads`

2. Socket.IO
- real-time command flow

Files:
- [AgentSocketClient.kt](/Users/ahmad/learningStuffs/kotlinsmsapp/app/src/main/java/com/example/kotlinhello/network/AgentSocketClient.kt)

Docs:
- OkHttp: https://square.github.io/okhttp/
- Socket.IO: https://socket.io/docs/v4/

---

## 10. Command lifecycle (must understand this)

Server sends:
- `device:command`

App replies quickly:
- `device:command:received`

After execution app sends:
- `device:command:result` (`ok=true/false`)

This is how dashboard knows progress.

---

## 11. Native actions implemented

### SEND_SMS
- [SmsSender.kt](/Users/ahmad/learningStuffs/kotlinsmsapp/app/src/main/java/com/example/kotlinhello/sms/SmsSender.kt)
- Uses `SmsManager`

Docs:
- https://developer.android.com/reference/android/telephony/SmsManager

### VIBRATE
- Uses `Vibrator` / `VibratorManager`

Docs:
- https://developer.android.com/reference/android/os/Vibrator

### PLAY_SOUND
- Uses `ToneGenerator`

Docs:
- https://developer.android.com/reference/android/media/ToneGenerator

### OPEN_UPLOAD_SCREEN
- opens native document picker
- uploads selected file via multipart POST

Docs:
- https://developer.android.com/reference/androidx/activity/result/contract/ActivityResultContracts.OpenDocument
- https://developer.android.com/guide/topics/providers/document-provider

---

## 12. Daily learning plan (best for beginners)

### Day 1
- Run app
- read `MainActivity` top-to-bottom once
- identify UI IDs in XML and where they are bound in Kotlin

### Day 2
- understand permission flow
- trigger SMS permission request and observe status changes

### Day 3
- inspect QR parse + URL normalize + saved settings
- print/debug saved server URL/token (masked)

### Day 4
- follow HTTP health check code
- follow socket connection code/events

### Day 5
- follow command handling path:
  - parse
  - ack
  - execute
  - result

### Day 6
- test `VIBRATE`, `PLAY_SOUND`, upload
- check command logs in app and dashboard

### Day 7
- do a small change yourself:
  - add a new debug field in UI
  - or add one more command validation rule

---

## 13. Common beginner mistakes

1. Using `localhost` on Android phone
- `localhost` means phone itself, not your Mac.

2. Forgetting runtime permissions
- manifest permission alone is not enough.

3. Mixing Socket.IO and plain WebSocket assumptions
- they are not the same protocol.

4. Not checking command payload shape
- always validate before action.

---

## 14. Where to go next (after basics)

1. Learn MVVM architecture
2. Move network/session logic into ViewModel/Repository
3. Add foreground service for persistent connection
4. Add tests:
   - unit tests for parser/validator
   - instrumentation tests for permission/UI flow

Recommended docs:
- App architecture: https://developer.android.com/topic/architecture
- ViewModel: https://developer.android.com/topic/libraries/architecture/viewmodel
- Coroutines: https://developer.android.com/kotlin/coroutines

---

## 15. Quick “read in order” checklist

1. [activity_main.xml](/Users/ahmad/learningStuffs/kotlinsmsapp/app/src/main/res/layout/activity_main.xml)
2. [MainActivity.kt](/Users/ahmad/learningStuffs/kotlinsmsapp/app/src/main/java/com/example/kotlinhello/MainActivity.kt)
3. [AgentSocketClient.kt](/Users/ahmad/learningStuffs/kotlinsmsapp/app/src/main/java/com/example/kotlinhello/network/AgentSocketClient.kt)
4. [AgentSettings.kt](/Users/ahmad/learningStuffs/kotlinsmsapp/app/src/main/java/com/example/kotlinhello/data/AgentSettings.kt)
5. [QrPairingParser.kt](/Users/ahmad/learningStuffs/kotlinsmsapp/app/src/main/java/com/example/kotlinhello/util/QrPairingParser.kt)
6. [ServerUrlUtils.kt](/Users/ahmad/learningStuffs/kotlinsmsapp/app/src/main/java/com/example/kotlinhello/util/ServerUrlUtils.kt)
7. [SmsPermissionHelper.kt](/Users/ahmad/learningStuffs/kotlinsmsapp/app/src/main/java/com/example/kotlinhello/sms/SmsPermissionHelper.kt)
8. [SmsSender.kt](/Users/ahmad/learningStuffs/kotlinsmsapp/app/src/main/java/com/example/kotlinhello/sms/SmsSender.kt)

If you want, next I can create a **hands-on exercise workbook** file with tasks and checkpoints after each section.
