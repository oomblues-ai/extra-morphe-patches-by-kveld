# Stride Patches Guide

Technical documentation and patch catalog for Stride (`com.vythera.stride`) on Android.

---

## 1. Target & Compatibility

| Property | Value |
| :--- | :--- |
| **Target App** | Stride |
| **Package Name** | `com.vythera.stride` |
| **Target Version** | `Single pinned version (see README Patch Catalog)` |
| **Target Package Format** | APK (standalone direct release) |
| **Primary Architecture** | universal (`arm64-v8a` / `armeabi-v7a` / `x86` / `x86_64`) |
| **Download Target** | [GitHub Releases](https://github.com/NikhilKain/stride/releases) (`com.vythera.stride`) |
| **Authoritative Source** | GitHub Releases |

---

## 2. Applied Patches Catalog

The authoritative patch catalog with descriptions and options is generated in README.md from the built .mpp; see also patches-list.json.

---

## 3. Technical Breakdown

### A. Pro Entitlement Layer

- **Unlock Pro**:
  - *Objective*: Unlock Stride Pro features (themes, retro skin, liquid glass, streak freeze, island overlay, custom challenge goals) locally without requiring server verification.
  - *How*: Locates the `StridePrefs` data class by its `"licenseKey"` and `"gsPreset"` markers, resolves the zero-argument boolean `isPro` predicate in the current target, and replaces its body with `const/4 v0, 0x1; return v0`.

### B. Offline Entitlement Layer

- **Offline License Validator**:
  - *Objective*: Allow license key activation and background re-verification to succeed offline without contacting the remote entitlement worker.
  - *How*: Intercepts the entitlement HTTP client routine, anchored by the `Stride-Android` user agent and `application/json` request markers, to return a synthetic HTTP 200 `Pair` containing `{"token":"stride_offline_token"}`, and intercepts the ECDSA verifier, anchored by its `P1363` signature error literal, to return a valid token object with an extended expiration timestamp.

### C. Telemetry & Usage Reporting Suppression

- **Disable Telemetry**:
  - *Objective*: Eliminate Firebase crash reporting and analytics, and prevent background `UsageCheckIn` session/heartbeat reporting.
  - *How*: Removes the `FirebaseAnalytics.getInstance` invocation from `StrideApp.onCreate()V`, replaces the `UsageCheckIn` enqueue method (anchored on its outbound URL guard) with `return-void`, and replaces the `/api/checkin` worker with `return-void`. A dependent manifest step disables `FirebaseInitProvider`, the Firebase component discovery, sessions and measurement services plus the DataTransport backend, removes the advertising identifier and ad-services permissions, and sets the Firebase collection opt-out flags; that step stops the Crashlytics settings and Firebase Installations requests the SDK issues at process start even when the analytics initializer is gone.

### D. Promotional Content Suppression

- **Disable Promo Announcements**:
  - *Objective*: Stop the app from downloading and showing promotional banners, including the "Instala Stride desde Play Store" card shown to sideloaded installs.
  - *How*: Resolves the announcements fetch routine by its Supabase endpoint literal and replaces its body with a synchronous empty list, so the caller never suspends and no request leaves the device. The banner, dismissals and cached payload belong to that remote feed.

### E. Update Check Suppression

- **Disable Update Check**:
  - *Objective*: Stop the app from contacting GitHub to look for new releases.
  - *How*: Rewrites the single `api.github.com` releases endpoint literal to a loopback sink. The existing request path fails softly and no release data is parsed, so the automatic and manual checks report no update.

### F. Store Migration Promo Suppression

- **Hide Play Store Promo**:
  - *Objective*: Hide the "Instala Stride desde Play Store" home banner and stop its recurring migration notification.
  - *How*: Raises the banner visibility interval constant above any real timestamp so the home banner never becomes visible, and replaces the `PlayMoveWorker` coroutine body with an immediate success result so the periodic reminder notification is never posted.

---

## 4. Known Limitations

- **Crash Log Sharing**: Stride also keeps a separate first-party crash log under the app's private `crash-logs` directory and shows it to the user to share manually; it is local-only and is not part of the Firebase suppression.
- **User-Initiated Links**: Help, Telegram, Getaway and feedback actions triggered explicitly by user taps remain intact.
- **Announcement Channel**: Disabling promo announcements stops every server-sent announcement, not only the store banner, so future in-app notices from that feed do not appear.

---

## 5. Canonical Universal Patches

Generic resource slimming and device optimization patches are provided by the universal patches in the canonical collection [kveld-morphe-patches](https://git.kvkdns.org/kveld9/kveld-morphe-patches): `Remove Unused Screen Sizes` and `Remove Extra Languages`. Add that source in Morphe Manager alongside this one to use them; universal patches apply to any APK, including Stride.
