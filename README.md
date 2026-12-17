# LOCK IN

LOCK IN is a local-first Android focus app built with Kotlin, Jetpack Compose, and Material 3. It has no account, ads, analytics, or app-operated service that receives your data.

## What works

- Focus sessions for 25, 45, 60, and 90 minutes, plus custom durations. The active end time and completed session history are stored locally and survive app restarts.
- Whole-app blocking through Android Accessibility. Add app package names in Settings and explicitly enable the LOCK IN accessibility service in Android Settings.
- Separate YouTube Shorts and Instagram Reels checks. These traverse at most 500 visible nodes in the official YouTube/Instagram package and match only exact, selected `Shorts`/`Reels` text or content-description labels. The inspected tree is not saved or uploaded. UI labels vary by app version, language, and account, so detection may miss content; selected navigation labels may still cause false positives.
- Website domain blocking through an Android `VpnService`. Android displays its system VPN consent prompt before use. The service filters DNS names against the on-device blocklist and forwards allowed DNS lookups to the active network's configured DNS resolver so ordinary browsing continues. That resolver will see normal DNS queries; LOCK IN does not retain query history or upload browsing history to an app-operated server.
- Local blocklists, daily focus totals, streak count, and session history.

## Limitations and permissions

Accessibility access is powerful: Android provides the service with window text needed to recognize foreground apps and the selected short-form labels. LOCK IN only evaluates those labels locally and does not store or transmit accessibility content. Android may stop the service, and disabling/revoking its permission immediately disables app blocking.

The DNS VPN handles UDP/IPv4 DNS queries to its virtual resolver; DNS-over-TCP, IPv6-only DNS, apps using DNS-over-HTTPS or their own encrypted DNS, cached addresses, direct IP connections, or another VPN can bypass or disrupt domain filtering. Android allows only one active VPN at a time. Stop VPN filtering or revoke its permission in Android Settings to disable it.

Strict focus mode adds a deliberate in-app end-session confirmation; it is not impossible to bypass. A user can revoke permissions, force-stop/uninstall the app, change system settings, or otherwise work around device-level controls. A focus countdown uses a persisted wall-clock end time, so it remains accurate after process death or device sleep; changing the device clock can affect it.

## Build and install

Requirements: Android Studio with Android SDK 35 and JDK 17 (or use the checked-in wrapper).

```sh
./gradlew testDebugUnitTest assembleDebug
```

Install the debug APK on a connected device:

```sh
./gradlew installDebug
```

The APK is at `app/build/outputs/apk/debug/app-debug.apk`. On first launch, follow onboarding and grant only the permissions for features you want. Enabling Accessibility and VPN are separate, explicit Android system consent steps.

## Tests

Unit tests cover session duration validation, domain normalization/matching, and conservative short-form label recognition:

```sh
./gradlew testDebugUnitTest
```

Device tests are still needed to verify accessibility labels on the specific YouTube/Instagram versions and languages installed on a device, VPN behavior across Android OEMs, and permission-revocation flows.

## Project layout

- `data/FocusRepository.kt`: local settings and history persistence
- `focus/`: timer state and session models
- `blocking/`: accessibility and DNS VPN services
- `ui/`: Compose screens and theme
