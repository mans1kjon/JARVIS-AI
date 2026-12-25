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


## Android and Windows clients
- Android: Kotlin + Jetpack Compose, Russian speech input/output, local commands, saved chat history, configurable HTTPS AI endpoint.
- Windows: .NET 8 WinForms desktop app, local commands, saved history and configurable HTTPS AI endpoint. Russian voice recognition requires Windows Russian speech components.
- GitHub Actions builds both targets on pushes to \`main\`.

## AI gateway deployment
Deploy \`server/server.js\` on a Node.js 20+ host with HTTPS. Set the following environment variables on the host:
- \`JARVIS_ACCESS_TOKEN\`: a long random token used by your app clients.
- \`AI_API_KEY\`: your provider API key, stored only on the server.
- \`AI_BASE_URL\`: OpenAI-compatible chat-completions endpoint.
- \`AI_MODEL\`: model supported by that endpoint.

Configure the Android app with the HTTPS URL ending in \`/api/chat\` and the access token. The Android token is kept in memory only and must be entered again after restarting the app. The API key is never entered into either client. The gateway accepts POST JSON containing \`message\` and \`history\`, and returns \`{"reply":"..." }\`.

## Important limitations
- Always-on wake phrase detection is not included. Android background microphone restrictions require an explicit foreground service and persistent notification; Android currently uses tap-to-talk.
- System-wide device control is limited to supported Android intents and user-approved permissions. No hidden actions or covert microphone access.
- Windows voice recognition depends on installed Windows speech components.
- CI builds are unsigned: Android debug APK and Windows self-contained x64 app. There is no signed installer yet.
- The AI gateway is source code only; deploy it and configure your own provider key as a server secret before using free-form AI chat.
- Do not commit real API keys or access tokens to GitHub.
