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
  - *Objective*: Eliminate Firebase Analytics initialization on launch and prevent background `UsageCheckIn` session/heartbeat reporting.
  - *How*: Removes the `FirebaseAnalytics.getInstance` invocation from `StrideApp.onCreate()V`, replaces the `UsageCheckIn` enqueue method (anchored on its outbound URL guard) with `return-void`, and replaces the `/api/checkin` worker with `return-void`. The separate endpoint-resolver hook was removed because endpoint resolution moved into the dispatch method.

---

## 4. Known Limitations

- **Firebase Component Discovery**: `FirebaseInitProvider` in `AndroidManifest.xml` continues to initialize Firebase Crashlytics and Firebase Sessions at process launch; stripping `FirebaseAnalytics.getInstance` suppresses explicit application-level analytics initialization only.
- **User-Initiated Links**: Help, Telegram, and feedback actions triggered explicitly by user taps remain intact.

---

## 5. Canonical Universal Patches

Generic resource slimming and device optimization patches are provided by the universal patches in the canonical collection [kveld-morphe-patches](https://git.kvkdns.org/kveld9/kveld-morphe-patches): `Remove Unused Screen Sizes` and `Remove Extra Languages`. Add that source in Morphe Manager alongside this one to use them; universal patches apply to any APK, including Stride.
