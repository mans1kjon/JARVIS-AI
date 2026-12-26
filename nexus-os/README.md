# NEXUS OS — JARVIS Edition

Personal Android launcher project. Initial target: Redmi 12 / Android 15.

## Current foundation (1.0.0)
- Native Kotlin + Jetpack Compose Android launcher.
- HOME / DEFAULT intent filter so Android can offer NEXUS as the home app.
- JARVIS-inspired dark navy and electric-blue dashboard.
- Six integrated module entry points: NEXUS AI, Control, Garage, World, Studio and Security.
- Separate module detail screens and a single NEXUS Core shell.

## Important scope
This is an Android launcher, not a replacement Android firmware or OS kernel. It can become the selected home screen after installation. System controls are limited by Android APIs, permissions, and user-confirmed system panels. No hidden access or root requirement is assumed.

The module screens in this foundation are honest starting points; they are not represented as fully implemented AI, OBD diagnostics, 3D city, media generation, or security scanning features yet.

## Build
Run from this directory:
```bash
gradle assembleDebug
```
APK: `app/build/outputs/apk/debug/app-debug.apk`

## Package
`com.nexus.os`
