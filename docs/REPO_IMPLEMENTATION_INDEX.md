# Repo Implementation Index (Concept -> File)

Use this as a fast lookup map while reading `LEARNING_KOTLIN_ANDROID_THROUGH_THIS_REPO.md`.

## App entry and orchestration
- [MainActivity.kt](/Users/ahmad/learningStuffs/kotlinsmsapp/app/src/main/java/com/example/kotlinhello/MainActivity.kt)
  - UI initialization
  - pairing flow
  - health check
  - command parsing + dispatch
  - SMS/vibrate/sound/upload execution

## Socket connection and realtime protocol
- [AgentSocketClient.kt](/Users/ahmad/learningStuffs/kotlinsmsapp/app/src/main/java/com/example/kotlinhello/network/AgentSocketClient.kt)
  - Socket.IO namespace `/device`
  - auth handshake (`token`, `deviceId`)
  - events:
    - inbound: `device:command`
    - outbound: `device:heartbeat`, `device:command:received`, `device:command:result`, `device:upload:opened`

## Pairing and URL handling
- [QrPairingParser.kt](/Users/ahmad/learningStuffs/kotlinsmsapp/app/src/main/java/com/example/kotlinhello/util/QrPairingParser.kt)
  - supports URL and JSON QR payload formats
- [ServerUrlUtils.kt](/Users/ahmad/learningStuffs/kotlinsmsapp/app/src/main/java/com/example/kotlinhello/util/ServerUrlUtils.kt)
  - URL normalization, localhost protection

## Persistence / settings / identity
- [AgentSettings.kt](/Users/ahmad/learningStuffs/kotlinsmsapp/app/src/main/java/com/example/kotlinhello/data/AgentSettings.kt)
  - pairing info storage
  - toggles and limits
  - daily counters
  - stable persisted device ID

## SMS
- [SmsPermissionHelper.kt](/Users/ahmad/learningStuffs/kotlinsmsapp/app/src/main/java/com/example/kotlinhello/sms/SmsPermissionHelper.kt)
  - runtime permission check/request
- [SmsSender.kt](/Users/ahmad/learningStuffs/kotlinsmsapp/app/src/main/java/com/example/kotlinhello/sms/SmsSender.kt)
  - multipart SMS send

## Models and logs
- [AgentModels.kt](/Users/ahmad/learningStuffs/kotlinsmsapp/app/src/main/java/com/example/kotlinhello/model/AgentModels.kt)
  - command model
  - log entry model
- [CommandLogStore.kt](/Users/ahmad/learningStuffs/kotlinsmsapp/app/src/main/java/com/example/kotlinhello/data/CommandLogStore.kt)
  - in-memory recent logs (cap at 50)

## Time utilities
- [TimeUtils.kt](/Users/ahmad/learningStuffs/kotlinsmsapp/app/src/main/java/com/example/kotlinhello/util/TimeUtils.kt)
  - ISO UTC timestamp
  - local date key

## UI layout/theme resources
- [activity_main.xml](/Users/ahmad/learningStuffs/kotlinsmsapp/app/src/main/res/layout/activity_main.xml)
  - card-based dashboard sections
- [styles.xml](/Users/ahmad/learningStuffs/kotlinsmsapp/app/src/main/res/values/styles.xml)
  - app theme
- [colors.xml](/Users/ahmad/learningStuffs/kotlinsmsapp/app/src/main/res/values/colors.xml)
- [values-night/colors.xml](/Users/ahmad/learningStuffs/kotlinsmsapp/app/src/main/res/values-night/colors.xml)
- [status_chip_bg.xml](/Users/ahmad/learningStuffs/kotlinsmsapp/app/src/main/res/drawable/status_chip_bg.xml)
- [ic_app_logo.xml](/Users/ahmad/learningStuffs/kotlinsmsapp/app/src/main/res/drawable/ic_app_logo.xml)

## Android app manifest + network config
- [AndroidManifest.xml](/Users/ahmad/learningStuffs/kotlinsmsapp/app/src/main/AndroidManifest.xml)
  - permissions
  - icon
  - cleartext + network security config
- [network_security_config.xml](/Users/ahmad/learningStuffs/kotlinsmsapp/app/src/main/res/xml/network_security_config.xml)

## Build/dependencies
- [app/build.gradle.kts](/Users/ahmad/learningStuffs/kotlinsmsapp/app/build.gradle.kts)
  - app dependencies (`OkHttp`, `Socket.IO`, `Material`, `ZXing`)
- [build.gradle.kts](/Users/ahmad/learningStuffs/kotlinsmsapp/build.gradle.kts)
- [settings.gradle.kts](/Users/ahmad/learningStuffs/kotlinsmsapp/settings.gradle.kts)
- [gradle.properties](/Users/ahmad/learningStuffs/kotlinsmsapp/gradle.properties)

## Suggested reading order
1. `MainActivity.kt`
2. `AgentSocketClient.kt`
3. `AgentSettings.kt`
4. `SmsPermissionHelper.kt` and `SmsSender.kt`
5. `QrPairingParser.kt` and `ServerUrlUtils.kt`
6. `activity_main.xml` and theme/color resources
7. Manifest and Gradle files
