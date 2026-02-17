# WatchYou Android Project

`WatchYou` is a single Android app with two modes:
- `Host Mode`: captures the host screen + microphone audio and streams to clients over WebRTC.
- `Client Mode`: joins a room with a room code, receives live stream/audio, and supports real-time chat.

The app now uses a central signaling server in `apps/server`, so host and clients can connect from different networks if they can reach the same server.

## Features
- Host mode UI with:
  - live screen capture preview
  - server status (`Running` / `Stopped` / `Error`)
  - start/stop controls
  - generated room code
  - chat list with send input
- Client mode UI with:
  - room code entry
  - join/disconnect controls
  - remote video renderer
  - chat list with send input
- Foreground service for MediaProjection capture (`ScreenShareService`)
- Central WebSocket signaling relay server (`apps/server`)
- WebRTC peer connection setup, SDP exchange, and ICE candidate handling
- Real-time chat over signaling WebSocket

## Project Structure
- `app/src/main/java/com/watchyou/app/MainActivity.kt`: permission flow + screen capture entry point.
- `app/src/main/java/com/watchyou/app/service/ScreenShareService.kt`: foreground service, host start/stop.
- `app/src/main/java/com/watchyou/app/webrtc/HostWebRtcManager.kt`: host WebRTC peer/session management.
- `app/src/main/java/com/watchyou/app/webrtc/ClientWebRtcManager.kt`: client WebRTC peer/session management.
- `app/src/main/java/com/watchyou/app/signal/SignalingWebSocketClient.kt`: client signaling socket.
- `app/src/main/java/com/watchyou/app/ui/*`: Compose UI for Host/Client screens and renderer.
- `app/src/main/AndroidManifest.xml`: required permissions and service declaration.
- `apps/server/src/index.ts`: signaling relay server.

## Build In Android Studio
1. Open Android Studio.
2. Choose `Open` and select this folder (`WatchYou`).
3. Let Gradle sync.
4. Run signaling server (`apps/server`) and point Android build to that URL.
5. Install app on host/client devices.

If `gradle/wrapper/gradle-wrapper.jar` is missing in your checkout, open the project in Android Studio and run the Gradle `wrapper` task once to regenerate wrapper binaries.

### Start Signaling Server
```powershell
.\scripts\server-dev.cmd
```

Server defaults to `ws://0.0.0.0:8080`.

### Configure Android Signaling URL
Set a Gradle property before build:

```powershell
.\gradlew.bat :app:assembleDebug -PSIGNALING_SERVER_URL=wss://your-domain.example.com/ws
```

Or place this in `gradle.properties`:

```properties
SIGNALING_SERVER_URL=wss://your-domain.example.com/ws
TURN_SERVER_URL=turn:your-turn.example.com:3478
TURN_SERVER_USERNAME=your-turn-username
TURN_SERVER_PASSWORD=your-turn-password
```

Default if not set: `ws://10.0.2.2:8080`

You can also change signaling/TURN at runtime in the app:
- Open `WatchYou`
- Use `Connection Settings`
- Save your `ws://` or `wss://` signaling URL (plus TURN fields if used)
- Start Host / Join Client after saving

### PowerShell Sync + Open
From project root:

```powershell
.\scripts\android-sync.cmd
.\scripts\android-open.cmd
```

Or run both in one command:

```powershell
.\scripts\android-sync-open.cmd
```

## Test Flow
1. Device A:
   - open app
   - choose `Host Mode`
   - tap `Start Server`
   - grant microphone + capture permissions
   - copy room code displayed on screen
2. Device B:
   - open app
   - choose `Client Mode`
   - paste room code
   - tap `Join Room`
3. Validate:
   - client video shows host screen
   - chat messages are exchanged in real time
4. Tap `Stop Server` on host and verify client gets disconnect/error state.

## Important Notes
- Room codes are fixed 6-character uppercase alphanumeric values (example: `A7K9Q2`).
- Host/client can be on different networks as long as both can reach the signaling server.
- For reliable cross-internet WebRTC, add TURN servers in addition to STUN.
- Audio capture in this sample uses microphone track (`RECORD_AUDIO`).
- This is a practical baseline implementation; production hardening should add:
  - authenticated signaling
  - TURN servers
  - reconnect backoff
  - encryption and session controls
