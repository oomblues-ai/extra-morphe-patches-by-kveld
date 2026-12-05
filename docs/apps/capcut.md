# CapCut Patches Guide

Technical documentation and patch catalog for CapCut on Android.

---

## 1. Target & Compatibility

| Property | Value |
| :--- | :--- |
| **Target App** | CapCut |
| **Package Name** | `com.lemon.lvoverseas` |
| **Target Version** | `Single pinned version (see README Patch Catalog)` |
| **Target Package Format** | standalone APK |
| **Primary Architecture** | `arm64-v8a` |
| **Authoritative Source** | APKMirror |
| **Download Target** | [CapCut (arm64-v8a, nodpi)](https://www.apkmirror.com/apk/bytedance-pte-ltd/capcut/) |

---

## 2. Applied Patches Catalog

The authoritative patch catalog with descriptions and options is generated in README.md from the built .mpp; see also patches-list.json.

---

## 3. Deep Technical Breakdown

### A. Manifest Purge Layer (`resourcePatch`)

1. **CapCut Telemetry Manifest Purge**:
   - **Objective**: Prevent tracker initialization, install attribution, and background telemetry collection.
   - **How**: Strips advertising and attribution permissions from the manifest, disables tracking, install attribution, and dynamic ad components (including VungleProvider, BDInstallProvider, AppLog Collector, LogService, and Pangle BinderPoolService), prunes discovery registrars, and injects opt-out flags.

2. **CapCut Play Billing Manifest Purge**:
   - **Objective**: Strip Google Play Billing permission and disable Play Billing activity components to prevent service binding attempts and unresolved intent launches on devices without GMS.
   - **How**: Strips `com.android.vending.BILLING` from manifest permissions via `stripPermissionsWhere` and disables `com.android.billingclient.api.ProxyBillingActivity` and `com.android.billingclient.api.ProxyBillingActivityV2` via `disableComponentsByName`.

### B. Bytecode Dispatcher Neutralization Layer (`bytecodePatch`)

1. **Block Telemetry & Trackers**:
   - **Objective**: Stop runtime telemetry event dispatching across first-party and third-party tracking pipelines.
   - **How**: Intercepts event logging entrypoints (Google AppMeasurement, CapCut AppsFlyerAnalytics and AppsFlyer delegate entrypoints, ByteDance AppLogInstance event dispatchers, APM/Slardar, Gecko, Pitaya, BDTuring, and UserGrowth dispatchers) and injects immediate void returns, and neutralizes the TempStatics network interceptor as a passthrough.

2. **Bypass Effects Region Restriction**:
   - **Objective**: Restore loading of effects, transitions, and templates blocked by region firewalls.
   - **How**: Spoofs the device platform parameter to "windows" and sends a stable random identifier unique to each installation in effect requests.

3. **Bypass GeoBlock Region Restriction**:
   - **Objective**: Keep region-restricted application entrypoints and pages accessible.
   - **How**: Forces internal geographic restriction configuration lists to return empty lists.

4. **Bypass Signature Check**:
   - **Objective**: Allow re-signed application packages to run without integrity errors or tamper alerts.
   - **How**: Returns the official APK signature hash during telemetry checks, clears the signature blacklist, silences tamper toasts, disables injection detection gates, stubs the cracking verdict persistence plus the security dialog render, neutralizes a second cracking interceptor on the template feed (it would otherwise relaunch the notice on specific server verdicts) so the blocking notice can never display, stubs Pangle PGL signature verification gates, disables the startup version update gate so a repackaged build is never shown the blocking dialog that sends the user to the app store, and spoofs the official signing certificate in the application package manager and service manager cache so remote security verification never requests the blocking unsafe package notice.

   #### Official Signing Certificate Reporting

   When running a modified package, CapCut queries the installed signing certificate from the Android package manager and transmits that value to remote servers. If the reported certificate does not match the official release key, the backend returns a security response that renders a blocking safety notice dialog.

   The patch installs an in-process proxy over the package manager interface (`ActivityThread.sPackageManager`) and binds it to the system service cache (`ServiceManager.sCache`). Any query returning `PackageInfo` for the application provides the official release certificate across both legacy signature arrays (`signatures`) and modern signing history structures (`signingInfo`). It also clears persisted security verdict keys (`sa`, `se`) from shared preferences and replaces the Pangle SSDK signature reporting helper (`com.pgl.ssdk.t.f`) so runtime queries resolve to the official certificate immediately upon application startup. Because the application reports the official signing certificate across all package manager queries and security helpers, the server never issues the unsafe package security notice.

5. **Skip Unsafe-Package Warning**:
   - **Objective**: Prevent blocking security warning dialogs on startup.
   - **How**: Rewrites the Lynx schema fallback to the template portal and redirects any page that would render the unsafe-package notice to templates, so the blocking security warning never appears.

6. **Unlock Premium**:
   - **Objective**: Enable VIP editing capabilities and premium user interface elements locally.
   - **How**: Forces subscription status and VIP account entitlement checks to return true, including central account-status flags.

7. **Remove Watermark**:
   - **Objective**: Allow exporting videos without watermark by unlocking watermark removal options.
   - **How**: Overrides watermark eligibility checks and scene removal gates to allow export without watermarks, disables the default-on brand watermark flag, and forces the default ending gate off so exports ship without the outro.

8. **Unlock Ultra HD Export**:
   - **Objective**: Keep Ultra HD and 4K video export options available during export.
   - **How**: Forces template export Ultra HD availability and feature gates to return true, bypassing high-resolution export restrictions. This also enables HD in flows that consult these gates even when a stored per-template HD preference is off.

9. **Unlock Premium Templates**:
   - **Objective**: Keep locked premium template styles and features usable in the template editor.
   - **How**: Overrides template purchase feature flags in the template view-model, forcing access and style availability gates to return true while disabling purchase restrictions.

10. **Use Alternate API Endpoints**:
    - **Objective**: Restore loading of effects, templates, feeds, and commerce/passport features in regions where default API hosts return choking or rate-limiting responses ("Too many people are using this feature now. Try again later").
    - **How**: Performs client-side bytecode const-string rewrites on candidate methods across the DEX string pool, mapping verified functional hosts (`editor-api.capcutapi.com`, `feed-api.capcutapi.com`, `commerce-api.capcutapi.com`, `passport-api.capcutapi.com`) to official alternate v2-boot hosts (`editor-api-v2-boot.capcutapi.com`, `feed-api-v2-boot.capcutapi.com`, `commerce-api-v2-boot.capcutapi.com`, `passport-api-v2-boot.capcutapi.com`). Additionally, the alternate hosts are registered as valid domains in the app's internal network pipeline (`ValidDomainManager`), so feeds and templates load instead of showing a connection error. Note: both `editor-api.capcut.com` and `i18n-api.faceueditor.com` were pruned per Rule R2 as their 2 occurrences each in classes20.dex are non-executable pool entries rather than rewritable bytecode const-strings (all active editor endpoints use `editor-api.capcutapi.com`). Telemetry and tracker hosts (APM/Slardar `mon.*`, Gecko `*gecko*`, AppLog `log.*` / `i.*`, BDTuring `vcs-*`, Pitaya, UserGrowth) are strictly excluded from redirection because their dispatchers are already neutralized in Block Telemetry & Trackers and must remain inactive.

11. **Disable CapCut Billing**:
    - **Objective**: Prevent crashes, hangs, and unhandled exceptions when Google Play Billing is invoked on devices without Google Mobile Services.
    - **How**: Stubs `BillingClientImpl.h` (`launchBillingFlow`) and `BillingClientImpl.f` (`isFeatureSupported`) to return `BillingResult` with `BILLING_UNAVAILABLE` (`zzdb.b`), stubs `BillingClientImpl.m` (`startConnection`) to notify `BillingClientStateListener.d` immediately with `BILLING_UNAVAILABLE`, stubs `BillingClientImpl.k` (`queryPurchasesAsync`) to return `BILLING_UNAVAILABLE` with an empty list, forces `BillingClientImpl.g` (`isReady`) to return `false`, and stubs `GoogleBillingService.isSupportGooglePay` and `GoogleIapExternalServiceProvider.isSupportGooglePay` to return `false`.

12. **VPN & Proxy Compatibility**:
    - **Objective**: Keep region-restricted effects, templates and tools working when the device connects through a VPN or an HTTP proxy.
    - **How**: Forces the VPN probe, the Wi-Fi proxy probe and the Chromium network library VPN probe to return false, so the app never tags the session as tunnelled and the server does not apply its tunnel policy.

### C. Resource and Binary Debloat Axes

1. **Remove Extra Language Assets (`resourcePatch`)**:
   - **Objective**: Reduce package size by removing unneeded CapCut asset language bundles.
   - **How**: Deletes unselected `assets/locales/*.json` files while preserving English. `res/values-*` string tables are left to the canonical universal Remove Extra Languages patch.

2. **Remove Unused Native Libraries (`rawResourcePatch`)**:
   - **Objective**: Reduce disk space by stripping unused native libraries.
   - **How**: Empties target crash reporter and optional speech recognition binaries directly within the native library directories.

---

## 4. Behavioral Hazards Warning

1. **Opt-in Status**:
   Telemetry, resource slimmer, and API v2-boot redirection patches are opt-in and disabled by default.
2. **Remove Extra Language Assets**:
   Asset language bundles for stripped languages will fall back to English. res/values-* tables are untouched by this patch.
3. **Remove Unused Native Libraries**:
   Stripping speech recognition and synthesis engines disables voice effects, text-to-speech, and automatic captions.

4. **VPN & Proxy Compatibility**:
   The patch is on by default. It only changes what the app reports about the connection and does not change the actual route traffic takes.

---

## 5. Maintenance Risk Between Updates

CapCut re-obfuscates a large part of its own code on every release, so how long a patch survives
depends on what it anchors to, not on how complex it is. The tiers below come from the anchors each
patch uses today.

### A. Breaks on every release

These anchor on single-letter obfuscated methods or on a fully obfuscated class name, so the first
release that renumbers them leaves the patch without a target. The mechanical contract check compares
their literal anchors only, so a predicate that stops matching is not reported and they have to be
re-verified by hand on every bump.

- **Unlock Ultra HD Export**: every gate is a lettered method (`c`, `d`, `e`, `j`, `p`) inside the obfuscated class `LX/A8R;`, selected by predicates that require the `ITemplateExportUltraHdBusinessFunction` reference.
- **Unlock Premium Templates**: the gates are the lettered methods `O6`, `R6`, `Q6`, `T6` and `U6` of `CutSamePurchaseViewModel`, each picked by a predicate over `IGeneralTemplatePaidExportFunction` and `IBusinessTemplateExportFunction`.
- **Unlock Premium**: six of the fourteen gates are lettered methods (`B`, `y`, `x`, `v`, `A`, `t`) of `BusinessManager` selected by predicates; the other eight are stable named methods.
- **Remove Watermark**: anchors on the lettered methods `C4`, `P0`, `D4`, `F4`, `w4` and `A2` of `WatermarkBusinessFunction`, plus `EditConfig.k`.
- **Disable CapCut Billing**: anchors on the R8-renamed `BillingClientImpl` methods `h`, `m`, `g`, `f` and `k`, which change letter on every Play Billing bump.
- **Bypass Signature Check**: the widest bytecode surface of the set (signature reports, cracking verdicts, the security dialog, the version update gate, the package manager and service manager proxies, and the Pangle SSDK helper), so any of those entry points moving breaks it.

### B. Breaks on most releases

These depend on obfuscated or internal members that move between builds, but keep at least one
stable anchor:

- **Bypass Effects Region Restriction** (the effect configuration builder and `EffectConfiguration.setDeviceId`)
- **Bypass GeoBlock Region Restriction** (the `GeoBlockConfig` list getters)
- **Skip Unsafe-Package Warning** (the Lynx schema constructor plus the deeplink and Lynx activities)
- **Use Alternate API Endpoints** (the host string pool plus `ValidDomainManager`)
- **VPN & Proxy Compatibility** (`NetworkUtils.g` is lettered; the proxy and VPN probes are named)

### C. Fails silently

These resolve their targets by class name and return quietly when the class is gone, so a release
that renames them still reports a successful patching run while the hook does nothing:

- **Block Telemetry & Trackers**: fourteen dispatcher classes are looked up by name and skipped on a miss, and one AppMeasurement fingerprint is anonymous, so the applied-hook summary in the run log is the only signal that a target moved.

### D. Holds across releases

Manifest, asset and resource work does not depend on obfuscated names and survives bumps:

- **Remove Extra Language Assets** and **Remove Unused Native Libraries** (asset and native library axes)
- The manifest purge layers of **Block Telemetry & Trackers** and **Disable CapCut Billing**

### Triage order for the next release

1. **Unlock Ultra HD Export**, **Unlock Premium Templates**, **Unlock Premium**, **Remove Watermark**, **Disable CapCut Billing** and **Bypass Signature Check** first: they break on every bump.
2. Then the patches in section B, widest surface first.
3. Then read the applied-hook summary of **Block Telemetry & Trackers** in the run log: a class that moved is skipped without failing the run.

---

## 6. Known Limitations

1. **Templates Catalog**:
   The templates feed returns an empty list on re-signed builds due to remote signature verification.
2. **Security Modal Re-prompting**:
   On clean installs the blocking security notice does not appear with the published patch set. An experiment that replaced the integrity interceptor re-triggered it and was reverted; an earlier per-install effects identifier experiment also re-triggered it before the signing-certificate fix was added. If a notice appears on a clean install from current sources, report it with the build date.
3. **Cloud VIP Assets**:
   Remote cloud-hosted VIP assets and server-validated processing remain locked.
4. **Server-Side Capacity and Region Rejections**:
   The API v2-boot redirection routes requests to official alternate endpoints to bypass region-level choking ("Too many people are using this feature now"), but server-refused content or endpoints that require server-side cryptographic attestation / unbanned IP ranges may still refuse requests. That message is a client string shown by the template feed error view when the server refuses the feed request; it is not a local flag the patches miss. The v2-boot redirect is opt-in (default off): builds made with default options still use the stock hosts and can show this message where the alternates would succeed. The v2-boot hosts are real and reachable; stock builds already use `-v2-boot` variants for some telemetry traffic, so those names in a patched APK are not an artifact of the redirect.
5. **Cloud and AI Features Reporting No Connection**:
   Image templates, smart-pack, AI workflow, and digital-human surfaces show "No internet connection" when their request fails at transport level (internal error -7: no route, timeout, or TLS failure), not when a local gate is missed. If online features worked before patching options changed, compare three builds from the same sources: stock unpatched, patched with defaults, and patched with every option on. Stock failing too means a region block no patch can fix; defaults failing while all-options passes means the v2-boot redirect (opt-in) is required in that region; all-options failing points at the manifest purge (TicketGuard / device-registration components) or another opt-in, which can be isolated by toggling one option at a time.
6. **Per-Install Effects Device Identifier**:
   Effects and template requests generate and persist a unique, stable random identifier for each installation instead of sharing a single device ID. This prevents request throttling caused by multiple users sharing the same server-side rate limit bucket. The platform identifier remains spoofed as Windows to preserve region restriction bypasses.
7. **Version Update Dialog Suppression**:
   The version update dialog is suppressed entirely, including ordinary non-blocking update prompts, because the same backend-driven panel is what renders the blocking notice on a repackaged build; updating is manual afterwards.

---

## 7. Canonical Universal Patches

The generic maintenance patches removed from this guide (screen densities, `res/values-*` languages) are covered by the universal patches in the canonical collection [kveld-morphe-patches](https://git.kvkdns.org/kveld9/kveld-morphe-patches): `Remove Unused Screen Sizes` and `Remove Extra Languages`. For further generic maintenance (packaging leftovers, background sync, native trackers, telemetry) that collection also provides `Clean App Packaging`, `Stop Background Sync`, `Remove Tracking Libraries` and `Block Trackers`. Add that source in Morphe Manager alongside this one to use them; universal patches apply to any APK, including CapCut.
