# X (Twitter) Patches Guide

Technical documentation and patch catalog for X (Twitter) on Android.

UI and debloating patches were removed because Piko-NewX covers them; this repository maintains only the complementary patch set focusing on background optimization, resource reduction, and telemetry blocking.

---

## 1. Target & Compatibility

| Property | Value |
| :--- | :--- |
| **Target App** | X |
| **Package Name** | `com.twitter.android` |
| **Target Version** | `Single pinned version (see README Patch Catalog)` |
| **Target Package Format** | APKM |
| **Primary Architecture** | `arm64-v8a` |
| **Target Version Authority** | Piko NewX (`crimera/piko` `dev`, `newx` `Constants.kt`): the checker reports the highest version Piko declares, not the newest upstream release, and files a version drift issue plus a failing run when the local target is newer than that version |
| **Authoritative Source** | APKMirror |
| **Download Target** | [X (arm64-v8a, 480-640dpi)](https://www.apkmirror.com/apk/x-corp/x/) |

### Version Policy (Piko NewX)

The target follows the highest version Piko declares for the new X app in `crimera/piko` (branch `dev`, `patches/src/main/kotlin/app/crimera/patches/newx/utils/Constants.kt`), not the newest APK release. The legacy `twitter/` tree pins the older 12.19 line and is not the authority for this target. This repository ships the complementary patch set that runs on top of Piko's build, so moving past Piko's target means patching a build the patch set it complements does not support.

`scripts/check_app_updates.py` reports Piko's version as the remote version, files a `Version drift` issue labeled `app-update` and fails the update-check run when the local target is newer, and resolves the APKMirror direct download of that exact version. Bumping X is therefore a response to Piko moving, never to a new upstream release.

---

## 2. Applied Patches Catalog

The authoritative patch catalog with descriptions and options is generated in README.md from the built .mpp; see also patches-list.json.

---

## 3. Deep Technical Breakdown

### A. Manifest & Background Optimization Layer (`resourcePatch`)

1. **Reduce Background Activity**:
   - **Objective**: Reduce background battery and memory usage.
   - **How**: Disables background periodic jobs, home screen widgets, and Cast/NFC companion services.

### B. Bytecode Modification Layer (`bytecodePatch`)

1. **Block Telemetry & Trackers**:
   - **Objective**: Stop runtime metric and event submission, redirect tracker endpoints, and strip tracking components.
   - **How**: Injects immediate returns into measurement and performance tracking methods; redirects Braze API base URLs, Sentry ingest endpoints, Google Ads/DoubleClick, and Firebase Crashlytics remote settings endpoints to `http://0.0.0.0`; provides an opt-in toggle (`blockPaymentsTelemetry`, default `false`) to redirect Plaid, ScribeUp, and anti-fraud financial endpoints; automatically executes internal manifest purge to strip advertising permissions, disable analytics services, and purge Sentry auto-initialization metadata.

---

## 4. Behavioral Hazards Warning

1. **Block Telemetry & Trackers (`blockPaymentsTelemetry`)**:
   Enabling the opt-in `blockPaymentsTelemetry` option redirects Plaid, ScribeUp, and anti-fraud telemetry endpoints to `http://0.0.0.0`, which disables X Payments and banking verification features.

---

## 5. Known Limitations

None evidenced by patch sources.

---

## 6. Canonical Universal Patches

The MLKit slimming removed from this guide is covered by the `Block Trackers` universal patch in the canonical collection [kveld-morphe-patches](https://git.kvkdns.org/kveld9/kveld-morphe-patches): enable its `disableMlKit` option to disable `MlKitInitProvider`, the component discovery service and the vision registrars (same warning applies: in-app QR and barcode scanning breaks). That collection also provides further generic maintenance (`Remove Unused Screen Sizes`, `Remove Extra Languages`, `Clean App Packaging`, `Stop Background Sync`, `Remove Tracking Libraries`). Add that source in Morphe Manager alongside this one to use them; universal patches apply to any APK, including X.
