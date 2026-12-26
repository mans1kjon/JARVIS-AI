# NEXUS OS — JARVIS Edition

Personal Android launcher project. Initial target: Redmi 12 / Android 15.

## Version 1.1.0 — launcher and module action foundation
- Native Kotlin + Jetpack Compose Android launcher.
- HOME / DEFAULT intent filter so Android can offer NEXUS as the home app.
- JARVIS-inspired dark navy and electric-blue dashboard.
- Six integrated module entry points with separate detail screens.
- Dashboard shortcut opens Android's Home settings so the user can switch launchers.
- NEXUS AI opens Android speech recognition for Russian voice input. This is voice capture, not an AI conversation engine yet.
- NEXUS Control opens Android Settings; direct toggles remain limited by Android permissions and system APIs.
- NEXUS Garage opens Bluetooth settings as a first step toward pairing an OBD-II adapter. No vehicle diagnostics are claimed until an adapter protocol is implemented and tested.
- NEXUS World opens a map app centered on a Dushanbe search.
- NEXUS Studio opens the system media picker for images or videos.
- NEXUS Security opens Android security settings. It does not scan the device or identify account owners.

## Important scope and limitations
This is an Android launcher, not replacement firmware or an OS kernel. It can be selected as the home app. System controls are limited by Android APIs, permissions, manufacturer restrictions, and user-confirmed system panels. No root access is assumed.

The current release is a working launcher foundation with real links into Android system features. It is not yet a complete AI assistant, full device-control suite, OBD-II diagnostic tool, 3D city/game, media-generation studio, or security scanner. Those require separate implementations, service integrations, permissions, hardware, and device testing. Do not treat placeholder module descriptions as completed functionality.

## Build
Run from this directory:
```bash
gradle assembleDebug
```
APK: `app/build/outputs/apk/debug/app-debug.apk`

## Package
`com.nexus.os`
