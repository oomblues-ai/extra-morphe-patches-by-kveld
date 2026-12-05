package app.morphe.patches.nokoprint

import app.morphe.patcher.patch.resourcePatch
import app.morphe.patches.shared.Constants

@Suppress("unused")
val nokoPrintNetworkSecurityHardeningPatch = resourcePatch(
    name = "Allow LAN Printer Connections",
    description = "Allows cleartext HTTP for LAN printers and trusts user certificates.",
    default = true,
) {
    compatibleWith(Constants.COMPATIBILITY_NOKOPRINT)

    execute {
        decode("res/xml*")
        val configFile = get("res/xml/network_security_config.xml")
        if (!configFile.exists()) {
            println("[Allow LAN Printer Connections] network_security_config.xml not found - skipping.")
            return@execute
        }

        val hardenedConfig = """<?xml version="1.0" encoding="utf-8"?>
<network-security-config>
    <base-config cleartextTrafficPermitted="true">
        <trust-anchors>
            <certificates src="system" />
            <certificates src="user" />
        </trust-anchors>
    </base-config>
</network-security-config>
""".trimIndent()

        configFile.writeText(hardenedConfig)
        println("[Allow LAN Printer Connections] Configured network security config: enabled user certs, preserved cleartext traffic.")
    }
}
