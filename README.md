# LOCK IN

A personal Android focus blocker prototype built with Kotlin and Jetpack Compose.

## Current prototype
- Focus session presets (25 / 45 / 60 / 90 minutes)
- Strict-session setting
- Accessibility-based whole-app blocking for selected apps
- Best-effort Shorts/Reels screen detection using visible accessibility text
- Cloud APK build workflow via GitHub Actions

## Important limitations
- Website blocking is not implemented in this starter build.
- Feed detection depends on the app's visible accessibility labels and can break when YouTube/Instagram change their UI.
- Strict mode is a friction feature, not tamper-proof security. Device owners can revoke accessibility access, force-stop, or uninstall the app.
- Accessibility access is powerful. Enable it only after reviewing the source and understanding the permission.
- The debug APK is for testing. A release APK should be signed with a private signing key before sharing widely.

## Build
Run `gradle assembleDebug` with JDK 17 and Android SDK 35 installed, or push to GitHub and use Actions.
