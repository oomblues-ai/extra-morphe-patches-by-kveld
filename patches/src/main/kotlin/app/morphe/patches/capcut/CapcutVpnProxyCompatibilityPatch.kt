package app.morphe.patches.capcut

import app.morphe.patcher.Fingerprint
import app.morphe.patcher.patch.bytecodePatch
import app.morphe.patches.shared.Constants
import app.morphe.patches.shared.replaceWithReturnBoolean
import com.android.tools.smali.dexlib2.AccessFlags

private object NetworkVpnFingerprint : Fingerprint(
    definingClass = "Lcom/vega/infrastructure/util/NetworkUtils;",
    name = "g",
    accessFlags = listOf(AccessFlags.PUBLIC, AccessFlags.STATIC),
    returnType = "Z",
    parameters = listOf(),
)

private object WifiProxyFingerprint : Fingerprint(
    definingClass = "Lcom/bytedance/common/utility/DeviceUtils;",
    name = "isWifiProxy",
    accessFlags = listOf(AccessFlags.PUBLIC, AccessFlags.STATIC),
    returnType = "Z",
    parameters = listOf("Landroid/content/Context;"),
)

private object ChromiumVpnFingerprint : Fingerprint(
    definingClass = "Lcom/ttnet/org/chromium/net/AndroidNetworkLibrary;",
    name = "checkIsVpnOn",
    accessFlags = listOf(AccessFlags.PUBLIC, AccessFlags.STATIC),
    returnType = "Z",
    parameters = listOf(),
)

@Suppress("unused")
val capcutVpnProxyCompatibilityPatch = bytecodePatch(
    name = "VPN & Proxy Compatibility",
    description = "Keeps region-restricted effects and tools working when the device connects through a VPN or an HTTP proxy.",
    default = true,
) {
    compatibleWith(Constants.COMPATIBILITY_CAPCUT)

    execute {
        var patched = 0

        NetworkVpnFingerprint.method.replaceWithReturnBoolean(false)
        patched++

        WifiProxyFingerprint.method.replaceWithReturnBoolean(false)
        patched++

        ChromiumVpnFingerprint.method.replaceWithReturnBoolean(false)
        patched++

        println("[VPN & Proxy Compatibility] Applied $patched hooks -> connection type probes forced off.")
    }
}
