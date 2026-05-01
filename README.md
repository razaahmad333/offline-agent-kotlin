# LocalNet SMS Agent

## What this app does
This Android app connects to your LocalNet Lab server on local network and acts as a trusted SMS agent.
When it receives a valid `SEND_SMS` command, it can send SMS using the phone SIM via Android `SmsManager`.

## UI Overview
- Connection card: pairing state, server info, connection health, and connect controls.
- Permissions card: SMS + camera permission states with guided SMS permission action.
- Safety card: confirmation toggle, auto-send toggle, daily limit, and today's usage.
- Recent commands card: last command status and command history.
- Debug panel: collapsible diagnostics for parsed URL, transport mode, raw QR preview, and socket errors.

## How it connects to LocalNet Lab server
- Scan pairing QR from LocalNet Lab dashboard
- App extracts `serverUrl` and `pairingToken`, saves them locally, and can auto-connect
- App opens a WebSocket connection to the same URL converted to `ws://` or `wss://`
- App sends:
  - `agent:register`
  - `agent:heartbeat` every 5 seconds after registration

Supported QR payload formats:
- URL format:
  - `http://192.168.43.120:3000/pair?token=abc123`
- JSON format:
  - `{"serverUrl":"http://192.168.43.120:3000","pairingToken":"abc123","project":"LocalNet Lab"}`

## Required Android permissions
- `INTERNET`
- `ACCESS_NETWORK_STATE`
- `SEND_SMS`
- `CAMERA`

## Why SEND_SMS is needed
`SEND_SMS` is required to send SMS through Android native APIs from the device SIM.

## Why READ_SMS is not needed
This app only sends SMS and does not read inbox or message history.
So `READ_SMS`/`RECEIVE_SMS` are intentionally not requested.

## How to run from Android Studio
1. Open project in Android Studio.
2. Sync Gradle.
3. Connect Android device.
4. Run app module.

## How to test with Samsung + Mac on same hotspot/Wi-Fi
1. Start LocalNet Lab server on Mac.
2. Open Mac dashboard.
3. Make sure dashboard shows pairing QR.
4. Connect Samsung and Mac to same Wi-Fi/hotspot.
5. Open LocalNet SMS Agent.
6. Tap `Scan Pairing QR`.
7. Scan QR from Mac dashboard.
8. Grant camera permission if asked.
9. Verify server URL is saved.
10. Tap `Connect` (or app auto-connects after scan).
11. Request SMS permission.
12. Send `SEND_SMS` command from dashboard.
13. Confirm and send SMS.

## Example server URL
`http://192.168.43.120:3000`

## Example SEND_SMS command payload
```json
{
  "type": "agent:command",
  "payload": {
    "commandId": "cmd_123",
    "type": "SEND_SMS",
    "payload": {
      "to": "+919876543210",
      "message": "Your token is 23"
    }
  }
}
```

## Safety defaults
- confirmation ON
- auto-send OFF
- daily limit 20

## Known limitations
- Success means `SmsManager` accepted the send request, not guaranteed final carrier delivery.
- Carrier SMS charges may apply.
- App must remain open/connected for MVP.
- Local HTTP cleartext is only for LAN development.

## Troubleshooting
- Connection error: `unexpected end of stream`
  - Full `/pair?...` URL accidentally used as socket URL.
  - Socket.IO client/server version or transport mismatch.
  - Plain WebSocket client used against Socket.IO server.
  - Cleartext HTTP blocked on Android.
  - Wrong namespace/path/transport configuration on server.
- QR scan fails:
  - Ensure QR is fully visible and not blurred.
- Camera permission denied:
  - Re-enable camera permission in Android app settings.
- QR scanned but cannot connect:
  - Verify saved server URL is reachable from phone browser.
- Phone and Mac are not on same network:
  - Put both on same Wi-Fi/hotspot LAN.
- Server URL uses localhost:
  - Use Mac LAN IP (`192.168.x.x`) instead of `localhost`/`127.0.0.1`.
- Pairing token expired or wrong:
  - Generate a fresh QR from dashboard.
- Mac firewall blocks connection:
  - Allow LocalNet Lab server port (example `3000`) inbound on local network.

Debug steps:
1. Open server URL in Samsung browser.
2. In app, check parsed server URL in Debug section.
3. Tap `Connect` and verify HTTP health status line.
4. If health works but socket fails, use `Retry Connection` to cycle transport (`websocket,polling` -> `polling` -> `websocket`).
5. Check Logcat for `MainActivity` / `AgentSocketClient` error details.

## Future Scope / Incoming Phases
- [x] Better pairing with QR scan
- [ ] Persist trusted server identity
- [ ] Sent/delivery callbacks using PendingIntent
- [ ] Background foreground service for reliable connection
- [ ] Notification when new command arrives
- [ ] Device capability reporting to dashboard
- [ ] Support vibrate/sound commands natively
- [ ] Support camera/file upload as native Android agent
- [ ] Stronger auth with signed commands/HMAC
- [ ] Command replay protection
- [ ] Per-recipient allowlist
- [ ] Export SMS command audit log
