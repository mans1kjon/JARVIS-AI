# JARVIS AI — Android

Personal AI assistant for Android. This is the initial Android application foundation.

## Current version
- Version: 1.0.0
- Platform: Android
- Language: Kotlin
- UI: Jetpack Compose
- Minimum Android: 8.0 (API 26)
- Target / compile SDK: 35

## Build
Open this repository in Android Studio, or use the GitHub Actions workflow:
1. Push the project to the `main` branch.
2. Open **Actions**.
3. Run **Build Android APK**.
4. Download the `JARVIS-AI-debug-apk` artifact from the completed run.

The first build is a UI foundation. Voice recognition and AI connectivity will be added in subsequent steps.

## Security
Never commit API keys, passwords, signing keys, or personal tokens. A public APK must not contain a private OpenAI API key. Production AI requests should go through a protected backend.
