<a name="top"></a>
<p align="center">
  <a href="https://git.kvkdns.org/kveld9/kveld-extra-morphe-patches"><img src="https://img.shields.io/badge/Source-Forgejo-2185D0?style=flat-square&logo=forgejo&logoColor=white" alt="Source repository" /></a>
  <img src="https://img.shields.io/badge/Build_Engine-Morphe_Patcher-8A2BE2?style=flat-square" alt="Build engine: Morphe patcher" />
  <a href="LICENSE"><img src="https://img.shields.io/badge/License-GPLv3-8A2BE2?style=flat-square" alt="License: GNU GPLv3" /></a>
</p>

<h1 align="center">kveld9 Extra Patches</h1>

<p align="center">
  Standalone, app-specific patches for companion targets for use with the <b><a href="https://morphe.software">Morphe</a></b> patcher framework.<br>
  Companion to the main collection: <a href="https://git.kvkdns.org/kveld9/kveld-morphe-patches">kveld-morphe-patches</a>.
</p>

<p align="center">
  <a href="https://git.kvkdns.org/kveld9/kveld-extra-morphe-patches/releases"><img src="https://img.shields.io/badge/Direct_Download-Get_.MPP_Bundle-0070F3?style=for-the-badge&logo=forgejo&logoColor=white" alt="Download Latest Release" /></a>
  &nbsp;&nbsp;
  <a href="https://t.me/kveldmorphe"><img src="https://img.shields.io/badge/Telegram-Official_Support-2CA5E0?style=for-the-badge&logo=telegram&logoColor=white" alt="Official Telegram Support Group" /></a>
</p>

---

## Table of Contents

![](images/divider-purple.svg)

- [Quick Start](#quick-start)
- [Supported Targets & Downloads](#supported-targets--downloads)
- [Universal Patches (Companion Source)](#universal-patches-companion-source)
- [Patch Catalog](#patch-catalog)
- [Documentation & Guides](#documentation--guides)
- [Contributing & Feature Requests](#contributing--feature-requests)
- [Community & Support](#community--support)
- [Credits & Contributors](#credits--contributors)
- [Legal Disclaimer](#legal-disclaimer)
- [License](#license)

<a name="quick-start"></a>
## Quick Start

![](images/divider-purple.svg)

1. **Install Morphe Manager**: Download and install the latest release of [Morphe Manager](https://github.com/morphe-app/morphe-manager) on your Android device.
2. **Download Target APK**: Download the supported APK or APKM bundle for your target application, matching the exact version listed in its [Application Guide](#application-guides) (section 1, Target & Compatibility).
3. **Add Patch Source**: In Morphe Manager, open **Settings > Sources** and paste this URL exactly:
   ```text
   https://git.kvkdns.org/kveld9/kveld-extra-morphe-patches/raw/branch/main/patches-bundle.json
   ```
   This URL is the update source for the extra patches: when a new release is published, Morphe Manager detects the new version automatically. You can also download the `.mpp` from the releases page and import it.

   For the universal patches that apply to these apps, add the main collection as a second source:
   ```text
   https://git.kvkdns.org/kveld9/kveld-morphe-patches/raw/branch/main/patches-bundle.json
   ```
4. **Patch & Install**: Open Morphe Manager, select the downloaded target APK/APKM, select your desired patches, tap **Patch**, and install the resulting build.

> [!NOTE]
> Root access is not required. Morphe modifies application packages directly in userland. Always use the exact target version specified in the app's guide to satisfy compile-time fingerprint assertions.

<p align="center"><a href="#top"><b>&uarr; Back to top</b></a></p>

<a name="supported-targets--downloads"></a>
## Supported Targets & Downloads

![](images/divider-purple.svg)

Each app targets exactly one version. Instagram and X follow the version declared by the Piko patch set they complement, so their target is the newest release Piko supports, not the newest release the app ships; every other app follows the newest upstream release. See the [Patch Catalog](#patch-catalog) for the per-app supported version. Each [Application Guide](#application-guides) (section 1, Target & Compatibility) carries the package name, variant, download source, and, where it applies, the version authority; always use the exact version listed in the Patch Catalog.

<p align="center"><a href="#top"><b>&uarr; Back to top</b></a></p>

<a name="universal-patches-companion-source"></a>
## Universal Patches (Companion Source)

![](images/divider-purple.svg)

This source ships app-specific patches only. Generic maintenance that works on any app (unused languages, screen sizes, packaging leftovers, background activity, common trackers) lives in the companion collection [kveld-morphe-patches](https://git.kvkdns.org/kveld9/kveld-morphe-patches) as universal patches, and applies to every app in this repo as well.

To use them, add `kveld9/kveld-morphe-patches` as a second source in Morphe Manager (or paste `https://git.kvkdns.org/kveld9/kveld-morphe-patches/raw/branch/main/patches-bundle.json` under **Settings > Sources**) alongside this collection.

<p align="center"><a href="#top"><b>&uarr; Back to top</b></a></p>

<a name="patch-catalog"></a>
## Patch Catalog

![](images/divider-purple.svg)


<!-- PATCHES_START -->
<details>
<summary>Instagram&nbsp;&nbsp;•&nbsp;&nbsp;<b>3 patches</b></summary>
<br>

**Supported versions:**

| 456.0.0.53.78 |
| :---: |
| Download com.instagram.android v456.0.0.53.78 (APKM) arm64-v8a 480-640dpi versionCode 386214574 from APKMirror |

| Patch | Description | Options |
|----------|----------------|-----------|
| **AR Effects Slimmer** | Strips ARCore native binaries (libarcore_sdk_c.so, libarcore_sdk_jni.so) and AR effect/face tracking asset models. WARNING: Disables camera AR filters, 3D face effects, and body/face tracking. |  |
| **Block Crash & Diagnostics** | Neutralizes crash-dump uploaders, Lacrima detector broadcasts, debug diagnostics, carrier preload trackers, and lead-ads entrypoints. |  |
| **Block Telemetry & Trackers** | Neutralizes Facebook Analytics2, DataTransport, FDID/PhoneId providers, and strips AD_ID permissions. |  |

</details>

<details>
<summary>X&nbsp;&nbsp;•&nbsp;&nbsp;<b>2 patches</b></summary>
<br>

**Supported versions:**

| 12.46.1-prod.01 |
| :---: |
| Download com.twitter.android v12.46.1-prod.01 (APKM) arm64-v8a 480-640dpi versionCode 312461001 (BUNDLE 28 S) from APKMirror |

| Patch | Description | Options |
|----------|----------------|-----------|
| **Background Slimmer** | Disables background periodic jobs, home screen widgets, and companion services to reduce resource usage. | • Disable WorkManager and Boot Receivers<br>• Disable Home Screen Widgets<br>• Disable Cast and NFC Companion Services |
| **Block Telemetry & Trackers** | Blocks tracking services, analytics collection, and advertising identifiers, redirects Braze and Sentry endpoints to 0.0.0.0, and purges Sentry manifest metadata. | • Block Payments & Anti-Fraud Telemetry |

</details>

<details>
<summary>NokoPrint - WiFi, Bluetooth, USB&nbsp;&nbsp;•&nbsp;&nbsp;<b>7 patches</b></summary>
<br>

**Supported versions:**

| 5.30.8 |
| :---: |
| Download com.nokoprint v5.30.8 (APKS bundle) from APKCube |

| Patch | Description | Options |
|----------|----------------|-----------|
| **Block Ads** | Blocks ad loaders and unlocks ad-free status. |  |
| **Block Trackers** | Blocks analytics and ad tracking. |  |
| **Printer-Compatible Connections** | Keeps HTTP cleartext for LAN printers and driver downloads and trusts user certificates. Less strict than stock; on by default because some printers need it, disable for maximum strictness. |  |
| **Remove Extra Files** | Deletes hidden ad files and trackers to shrink the app. |  |
| **Remove Extra Stores** | Disables payment components for other app stores you do not use. |  |
| **Skip Welcome Screen** | Skips the first-launch popup (the About menu still works). |  |
| **Stop Background Sync** | Stops background tasks that drain the battery. |  |

</details>

<details>
<summary>CapCut&nbsp;&nbsp;•&nbsp;&nbsp;<b>14 patches</b></summary>
<br>

**Supported versions:**

| 20.3.0 |
| :---: |
| Download com.lemon.lvoverseas v20.3.0 (APK) arm64-v8a nodpi versionCode 20300002 from APKMirror |

| Patch | Description | Options |
|----------|----------------|-----------|
| **Block Telemetry & Trackers** | Neutralizes Google AppMeasurement, AppsFlyer, ByteDance AppLog, APM/Slardar, Gecko, Pitaya, BDTuring, and UserGrowth event dispatchers. |  |
| **Bypass Effects Region Restriction** | Fixes effects, transitions, and templates failing to load (ByteDance Shark WAF block) by spoofing device_platform to 'windows' and using a stable per-install device identifier in effect requests. |  |
| **Bypass GeoBlock Region Restriction** | Forces CapCut GeoBlock config lists (cert, dock, entrance, page, scheme) to empty so region-blocked surfaces stay enabled. Server-refused content may still fail to load. |  |
| **Bypass Signature Check** | Spoofs the official APK signature (SHA-256) for tamper telemetry, drops the server-driven signature blacklist, silences the abnormal-source toast, and disables the Godzilla inject-detect gate so re-signed builds are not blocked. |  |
| **Bypass Unsafe Package Modal** | Stops the blocking security notice: the unsafe-package fallback opens the template portal instead, and any page that would render that notice is redirected to templates. |  |
| **Locale Assets Slimmer** | Strips unselected CapCut asset locale bundles (assets/locales/*.json) from the APK. English is always preserved. For res/values-* string tables use the canonical universal Remove Extra Languages patch. | • Locales to keep |
| **Native Bloat Slimmer** | Strips non-essential companion native libraries by zeroing bytes in-situ. Always zeroes AppLovin ad crash reporter. WARNING: Stripping speech recognition and synthesis engines (libspeech*.so) disables voice recognition, voiceover captions, and speech-to-text features. | • Trim Speech Engines (Breaks Voice Features) |
| **Neutralize Play Billing** | Stubs Google Play Billing client calls and disables billing manifest components for graceful degradation on devices without GMS. |  |
| **Redirect API to v2 Boot** | Loads effects, feeds and templates where default endpoints are blocked by using official alternate endpoints. |  |
| **Remove Watermark** | Forces CapCut watermark-removal gates and default ending gate to allow export without watermark or outro. |  |
| **Unlock Premium** | Forces CapCut VIP gates to return true (SubscribeImpl, PayVipImpl, UserVipInfo, UserDetailInfo, VipUserServiceImpl, SubscribeCloudImpl) plus central account status flags (BusinessManager). Cloud-gated assets may still fail. |  |
| **Unlock Premium Templates** | Marks premium template styles as available so locked template features stay usable. |  |
| **Unlock Ultra HD Export** | Forces CapCut Ultra HD / high-resolution export gates to unlocked so 4K export options stay available. |  |
| **VPN & Proxy Compatibility** | Keeps region-restricted effects and tools working when the device connects through a VPN or an HTTP proxy. |  |

</details>

<details>
<summary>Moovit&nbsp;&nbsp;•&nbsp;&nbsp;<b>6 patches</b></summary>
<br>

**Supported versions:**

| 5.206.0.1816 |
| :---: |
| Download com.tranzmate v5.206.0.1816 (APKM) arm64-v8a 160-640dpi versionCode 1816 (BUNDLE) from APKMirror |

| Patch | Description | Options |
|----------|----------------|-----------|
| **Block Telemetry & Trackers** | Neutralizes AppsFlyer, Braze, and Inneractive DEX dispatchers, disables analytics services/providers, and strips advertising permissions. |  |
| **Fix Google Maps** | Restores Google Maps rendering by spoofing the original package signature to Google Play Services. | • Google Maps Platform API key<br>• Force Google Maps engine |
| **Remove Ads** | Hides banner and inline ads and neutralizes ad unit ID lookups. |  |
| **Suppress Paywalls** | Suppresses subscription paywalls, onboarding upgrade dialogs, and promotional cards. |  |
| **Unlock Moovit+** | Unlocks Moovit+ premium subscription features locally, including address search in favorites. |  |
| **Use Places API (New)** | Switches search autocomplete from Places API (Legacy) to Places API (New). Legacy Places is not available in new Cloud projects. Requires Places API (New) to be enabled for the API key. |  |

</details>

<details>
<summary>SUBE&nbsp;&nbsp;•&nbsp;&nbsp;<b>5 patches</b></summary>
<br>

**Supported versions:**

| 2.7.27 |
| :---: |
| Download com.sube.app v2.7.27 (APKM) universal 120-640dpi versionCode 218 from APKMirror |

| Patch | Description | Options |
|----------|----------------|-----------|
| **Block Telemetry & Trackers** | Neutralizes Google AppMeasurement, Firebase Analytics, and Firebase Crashlytics event dispatchers at bytecode entrypoints. |  |
| **Bypass SUBE NFC antenna check** | Bypasses the com.nxp.mifare system feature check in SUBE so the app runs on devices whose ROM does not declare NXP Mifare support. |  |
| **Cut Firebase Entirely** | Rewrites the Firebase Installations API endpoint (firebaseinstallations.googleapis.com) to 0.0.0.0 in DEX bytecode across all classes, severing background FID registration and installation auth tokens. WARNING: Breaks push notifications (FCM) and cloud messaging. |  |
| **Cut Firebase Manifest** | Disables Firebase Cloud Messaging services and instance ID receivers in AndroidManifest.xml. Breaks push notifications and FCM background delivery. |  |
| **SUBE Telemetry Manifest Purge** | Strips advertising permissions, disables measurement services, providers, and install receivers, and injects opt-out metadata flags in AndroidManifest.xml. |  |

</details>

<details>
<summary>Hevy - Gym Log Workout Tracker&nbsp;&nbsp;•&nbsp;&nbsp;<b>4 patches</b></summary>
<br>

**Supported versions:**

| 3.2.7.1 |
| :---: |
| Download com.hevy v3.2.7.1 (APKM) arm64-v8a 120-640dpi versionCode 3449157 (BUNDLE) from APKMirror |

| Patch | Description | Options |
|----------|----------------|-----------|
| **Block Trackers** | Blocks crash reporting, ad attribution and referral tracking. |  |
| **Remove Extra Files** | Deletes tutorial videos, editor stickers and junk to shrink the app. |  |
| **Stop Background Sync** | Stops background sync tasks and alarms that drain the battery. |  |
| **Unlock Pro** | Unlocks Pro features stored on the device (routines, folders, charts). Server-limited items may still need a subscription. |  |

</details>

<details>
<summary>Xiaomi Earbuds&nbsp;&nbsp;•&nbsp;&nbsp;<b>11 patches</b></summary>
<br>

**Supported versions:**

| 1.39.0i |
| :---: |
| Download com.mi.earphone v1.39.0i (XAPK bundle) from APKCube |

| Patch | Description | Options |
|----------|----------------|-----------|
| **Block Trackers** | Stops analytics and usage reporting. |  |
| **Device Privacy Guard** | Hides hardware IDs and lets Bluetooth work without location. |  |
| **Offline Only** | Fully disconnects the app from the internet. Pair your earbuds first. |  |
| **Run on Rooted Devices** | Lets the app run on rooted phones and network tools without crashing. |  |
| **Safer Connections** | Blocks unencrypted traffic and disables certificate pinning. |  |
| **Show All Models** | Shows every earbud model for pairing. |  |
| **Skip Popups & Tutorials** | Skips startup agreements, tutorials, and promo banners. |  |
| **Stop Background Activity** | Stops persistent notifications and background battery drain. |  |
| **Unlock Sound Features** | Enables spatial audio and hearing features on all devices. |  |
| **Unlock for Other Phones** | Enables full features on Samsung, Pixel, and other non-Xiaomi phones. |  |
| **Update Without Account** | Lets guests check and install earbud firmware updates. |  |

</details>

<details>
<summary>Stride&nbsp;&nbsp;•&nbsp;&nbsp;<b>7 patches</b></summary>
<br>

**Supported versions:**

| 1.0.19-direct |
| :---: |
| Download com.vythera.stride v1.0.19-direct (APK) from GitHub Releases |

| Patch | Description | Options |
|----------|----------------|-----------|
| **Disable Promo Announcements** | Stops the app from downloading and showing promotional banners. |  |
| **Disable Telemetry** | Disables analytics initialization and background usage check-ins. |  |
| **Disable Update Check** | Stops the app from checking GitHub for new releases. |  |
| **Hide Play Store Promo** | Hides the Play Store migration banner and stops its recurring reminder notification. |  |
| **Offline License Validator** | Lets license activation and background checks succeed offline without contacting the license server. |  |
| **Remove Firebase Tracking (Setup)** | Removes Firebase components, ad identifiers and tracking permissions from the manifest. |  |
| **Unlock Pro** | Unlocks Stride Pro themes, retro skin, streak freeze, island overlay, and custom challenge goals locally. |  |

</details>

<details>
<summary>IbisPaint X&nbsp;&nbsp;•&nbsp;&nbsp;<b>1 patch</b></summary>
<br>

**Supported versions:**

| 14.1.6 |
| :---: |
| Download jp.ne.ibis.ibispaintx.app v14.1.6 (APKS bundle) from APKCube |

| Patch | Description | Options |
|----------|----------------|-----------|
| **Enable Prime membership** | Enables app features locked behind the subscription paywall. |  |

</details>

<details>
<summary>SD Maid SE&nbsp;&nbsp;•&nbsp;&nbsp;<b>1 patch</b></summary>
<br>

**Supported versions:**

| 2.2.3-rc0 |
| :---: |
| Download eu.darken.sdmse v2.2.3-rc0 (APK) FOSS-RELEASE versionCode 20203000 |

| Patch | Description | Options |
|----------|----------------|-----------|
| **Unlock Pro** | Unlocks SD Maid SE Pro features. |  |

</details>

<!-- PATCHES_END -->

<p align="center"><a href="#top"><b>&uarr; Back to top</b></a></p>

<a name="documentation--guides"></a>
## Documentation & Guides

![](images/divider-purple.svg)

### General Documentation

| Document | Description |
| :--- | :--- |
| [Building & Development](docs/building.md) | Toolchain prerequisites, Gradle build tasks, in-situ patching gate, and catalog synchronization. |
| [Project Scope](docs/out-of-scope.md) | Compile-time invariants, single-version policy, and rejected feature categories. |
| [Security Policy](SECURITY.md) | Vulnerability disclosure procedures and supported security models. |
| [Changelog](CHANGELOG.md) | Complete history of changes, patch updates, and releases. |

### Application Guides

| App | Guide |
| :--- | :--- |
| Instagram | [Guide](docs/apps/instagram.md) |
| X | [Guide](docs/apps/twitter.md) |
| Moovit | [Guide](docs/apps/moovit.md) |
| CapCut | [Guide](docs/apps/capcut.md) |
| Hevy | [Guide](docs/apps/hevy.md) |
| NokoPrint | [Guide](docs/apps/nokoprint.md) |
| Xiaomi Earbuds | [Guide](docs/apps/xiaomi_earbuds.md) |
| SUBE | [Guide](docs/apps/sube.md) |
| SD Maid SE | [Guide](docs/apps/sdmse.md) |
| IbisPaint X | [Guide](docs/apps/ibispaint.md) |
| Stride | [Guide](docs/apps/stride.md) |

<p align="center"><a href="#top"><b>&uarr; Back to top</b></a></p>

<a name="contributing--feature-requests"></a>
## Contributing & Feature Requests

![](images/divider-purple.svg)

Before proposing new features, review the [Project Scope](docs/out-of-scope.md). Every patch change must pass the in-situ verification gate with 0 failed patches, 0 fingerprint mismatches, and 0 smali compile errors:

```bash
./gradlew runPatchTest -Papp=<targetApp>   # targetApp is the app id (see docs/apps/)
./gradlew check
```

For bug reports, patch inquiries, or feature proposals, use the [Telegram support group](https://t.me/kveldmorphe): the public issue tracker is read-only for visitors (see [Community & Support](#community--support)).

<p align="center"><a href="#top"><b>&uarr; Back to top</b></a></p>

<a name="community--support"></a>
## Community & Support

![](images/divider-purple.svg)

| Channel / Resource | Link | Description |
| :--- | :--- | :--- |
| **Telegram Support** | [t.me/kveldmorphe](https://t.me/kveldmorphe) | Official community discussion, updates, and support group. |
| **Issue Tracker** | [the issue tracker](https://git.kvkdns.org/kveld9/kveld-extra-morphe-patches/issues) | Read-only for visitors. Bug reports and feature requests go to the Telegram group. |
| **Security Policy** | [SECURITY.md](SECURITY.md) | Reporting security vulnerabilities and disclosure guidelines. |
| **Release Notes** | [Changelog](CHANGELOG.md) / [Releases](https://git.kvkdns.org/kveld9/kveld-extra-morphe-patches/releases) | Detailed history of releases and patch changes. |

> [!IMPORTANT]
> **The public issue tracker is read-only for visitors.** Account registration is disabled on this server, so nobody outside can create an issue. Send bug reports and feature requests to the Telegram group instead, including the exact app version, the APK variant, the patch options you enabled and the full patching log.

> [!NOTE]
> This repository is a companion collection for standalone applications. For Brave, Gboard Lite, TikTok, and other primary targets, visit the main patch repository: **[kveld-morphe-patches](https://git.kvkdns.org/kveld9/kveld-morphe-patches)**.

<p align="center"><a href="#top"><b>&uarr; Back to top</b></a></p>

<a name="credits--contributors"></a>
## Credits & Contributors

![](images/divider-purple.svg)

> [!NOTE]
> This table is a manual record of past contributions. New contributors are credited by name in the release notes for the version that ships their request; the table is not generated from the issue tracker.

<!-- CONTRIBUTORS_START -->
<table width="100%">
  <tbody>
    <tr>
      <td align="center" valign="top" width="14.29%"><a href="https://github.com/aeries0x"><img src="https://github.com/aeries0x.png" alt="" width="64" height="64" style="border-radius: 50%;" /><br /><sub><b>@aeries0x</b></sub></a></td>
      <td align="center" valign="top" width="14.29%"><a href="https://github.com/TheJNXx"><img src="https://github.com/TheJNXx.png" alt="" width="64" height="64" style="border-radius: 50%;" /><br /><sub><b>@TheJNXx</b></sub></a></td>
      <td align="center" valign="top" width="14.29%"><a href="https://github.com/springfurst"><img src="https://github.com/springfurst.png" alt="" width="64" height="64" style="border-radius: 50%;" /><br /><sub><b>@springfurst</b></sub></a></td>
    </tr>
  </tbody>
</table>
<!-- CONTRIBUTORS_END -->

<p align="center"><a href="#top"><b>&uarr; Back to top</b></a></p>

<a name="legal-disclaimer"></a>
## Legal Disclaimer

![](images/divider-purple.svg)

**kveld9 Extra Patches** is an independent, community-driven open-source project and is not affiliated, associated, authorized, endorsed by, or in any way officially connected with any of the respective app publishers or their subsidiaries or affiliates.

All product names, logos, brands, and registered trademarks mentioned in this repository are the property of their respective holders. Their inclusion does not imply affiliation with or endorsement by them.

### Distribution & Precompiled APKs Disclaimer

> [!WARNING]
> **No Precompiled APKs**: The maintainer does **not** distribute, share, or host precompiled APKs, patched application packages, or prebuilt binaries under any circumstances. This repository provides strictly open-source patch declarations, extensions, and `.mpp` patch bundles for use with the Morphe patcher framework.
>
> Any precompiled APK, mod, or modified application found circulating across the web (e.g., Telegram channels, external websites, forums, or third-party file hosts) is **not** authored, maintained, or verified by the project owner—regardless of whether it carries the maintainer's name, handle, or project branding. The maintainer assumes zero responsibility or liability for third-party builds, modified APKs, or external distributions.
>
> - **Security & Tampering Risks**: Installing precompiled APKs from unverified external sources poses severe privacy and security risks. Third-party redistributors may bundle adware, spyware, or malicious payloads. Always build your own patched APKs on-device using official Morphe tooling and verified base APKs.
> - **No Support for External Builds**: Issue triage and support are strictly reserved for builds patched directly by the user via official Morphe tooling on clean, untampered base APKs. Bug reports or inquiries involving third-party precompiled packages will be closed immediately without triage.
>
> **The sole authoritative source of truth is this repository** ([kveld-extra-morphe-patches](https://git.kvkdns.org/kveld9/kveld-extra-morphe-patches)) and its official releases page.

### AI-Assisted Development

Work across both this repository and its companion ([kveld-morphe-patches](https://git.kvkdns.org/kveld9/kveld-morphe-patches)) is conducted with the assistance of autonomous LLM agents.

<p align="center"><a href="#top"><b>&uarr; Back to top</b></a></p>

<a name="license"></a>
## License

![](images/divider-purple.svg)

This project is licensed under the GNU General Public License v3.0. See [LICENSE](LICENSE) and [NOTICE](NOTICE) for the full license text and copyright notices.

<p align="center"><a href="#top"><b>&uarr; Back to top</b></a></p>
