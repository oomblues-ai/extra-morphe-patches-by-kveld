package app.morphe.patches.nokoprint

import app.morphe.patcher.Fingerprint
import app.morphe.patcher.extensions.InstructionExtensions.addInstructionsWithLabels
import app.morphe.patcher.extensions.InstructionExtensions.removeInstructions
import app.morphe.patcher.patch.bytecodePatch
import app.morphe.patcher.patch.resourcePatch
import app.morphe.patches.shared.Constants
import app.morphe.patches.shared.clearTryBlocks
import app.morphe.patches.shared.ensureRegisterCount
import app.morphe.patches.shared.replaceWithReturnBoolean
import app.morphe.patches.shared.replaceWithReturnVoid
import org.w3c.dom.Element

private val nokoPrintAdManifestResourcePatch = resourcePatch(
    name = "Block Ads (Setup)",
    description = "Removes ad screens and ad startup components.",
    default = false,
) {
    compatibleWith(Constants.COMPATIBILITY_NOKOPRINT)

    execute {
        val manifestFile = get("AndroidManifest.xml")
        if (!manifestFile.exists()) {
            println("[Block Ads] AndroidManifest.xml not found - skipping manifest purge.")
            return@execute
        }

        val adComponentPrefixes = listOf(
            "com.applovin.",
            "com.mbridge.msdk.",
            "com.facebook.",
            "com.unity3d.",
            "com.ironsource.",
            "com.fyber.inneractive.",
            "com.vungle.ads.",
            "com.chartboost.sdk.",
            "com.inmobi.ads.",
            "com.amazon.device.ads.",
            "com.amazon.aps.",
            "com.appbrain.",
            "net.pubnative.lite.",
            "com.smaato.sdk.",
            "com.bytedance.sdk.",
            "sg.bigo.ads.",
            "com.ogury.",
            "com.moloco.sdk.",
            "com.pubmatic.sdk.",
            "com.tappx.sdk.",
            "com.google.android.gms.ads.",
            "io.bidmachine.",
            "com.huawei.openalliance.ad.",
            "com.huawei.android.hms.ppskit.",
            "com.huawei.opendevice.open.",
        )

        val providersToDisable = setOf(
            "com.applovin.sdk.AppLovinInitProvider",
            "com.facebook.ads.AudienceNetworkContentProvider",
            "com.facebook.internal.FacebookInitProvider",
            "com.ironsource.lifecycle.IronsourceLifecycleProvider",
            "com.smaato.sdk.core.lifecycle.ProcessLifecycleOwnerInitializer",
            "com.appbrain.AppBrainInitProvider",
            "com.huawei.agconnect.core.provider.AGConnectInitializeProvider",
            "sg.bigo.ads.controller.provider.BigoAdsProvider",
            "com.vungle.ads.VungleProvider",
            "com.mbridge.msdk.config.component.status.MBComponentLifecycleProvider",
            "com.ironsource.lifecycle.LevelPlayActivityLifecycleProvider",
            "com.google.android.gms.ads.MobileAdsInitProvider",
            "io.bidmachine.BidMachineInitProvider",
            "com.tappx.sdk.android.TappxInitializationManager",
            "com.huawei.openalliance.ad.ppskit.provider.InnerApiProvider",
            "com.huawei.openalliance.ad.provider.PPSECProvider",
            "com.nokoprint.com.huawei.openaliance.ad.app.ins",
        )

        val tagCounts = mutableMapOf("activity" to 0, "service" to 0, "receiver" to 0)
        var disabledProviders = 0

        document(manifestFile.absolutePath).use { doc ->
            val tags = listOf("activity", "service", "receiver")
            for (tag in tags) {
                val elements = doc.getElementsByTagName(tag)
                for (i in 0 until elements.length) {
                    val comp = elements.item(i) as? Element ?: continue
                    val name = comp.getAttribute("android:name")
                    if (adComponentPrefixes.any { name.startsWith(it) }) {
                        comp.setAttribute("android:enabled", "false")
                        tagCounts[tag] = (tagCounts[tag] ?: 0) + 1
                    }
                }
            }

            val providers = doc.getElementsByTagName("provider")
            for (i in 0 until providers.length) {
                val provider = providers.item(i) as? Element ?: continue
                val name = provider.getAttribute("android:name")
                if (name in providersToDisable) {
                    provider.setAttribute("android:enabled", "false")
                    disabledProviders++
                }
            }

            val metaDataNodes = doc.getElementsByTagName("meta-data")
            val metaToRemove = mutableListOf<Element>()
            for (i in 0 until metaDataNodes.length) {
                val elem = metaDataNodes.item(i) as? Element ?: continue
                val name = elem.getAttribute("android:name")
                if (name == "com.unity3d.services.core.configuration.AdsSdkInitializer") {
                    metaToRemove.add(elem)
                }
            }
            metaToRemove.forEach { it.parentNode?.removeChild(it) }
        }

        val disabledComponents = tagCounts.values.sum()
        val categoryBreakdown = tagCounts.entries
            .filter { it.value > 0 }
            .joinToString(", ") { "${it.key}=${it.value}" }
        val componentDetails = if (categoryBreakdown.isNotEmpty()) " ($categoryBreakdown)" else ""

        println("[Block Ads] Disabled $disabledComponents ad components$componentDetails, $disabledProviders startup providers.")
    }
}

@Suppress("unused")
val nokoPrintAdDispatchGovernorPatch = bytecodePatch(
    name = "Block Ads",
    description = "Blocks ad loaders and unlocks ad-free status.",
    default = true,
) {
    compatibleWith(Constants.COMPATIBILITY_NOKOPRINT)
    dependsOn(nokoPrintAdManifestResourcePatch)

    execute {
        val hookedMethods = mutableListOf<String>()

        // 1. Force ActivityRoot.g(Z)Z to return true (is_no_ads active across entire activity hierarchy)
        Fingerprint(
            definingClass = "Lcom/nokoprint/ActivityRoot;",
            name = "g",
            parameters = listOf("Z"),
            returnType = "Z",
        ).method.apply {
            replaceWithReturnBoolean(true)
            hookedMethods.add("ActivityRoot.g(isNoAds)")
        }

        // 2. Stub ActivityRoot.A(Z)V (banner container initialization & ad dispatching)
        Fingerprint(
            definingClass = "Lcom/nokoprint/ActivityRoot;",
            name = "A",
            parameters = listOf("Z"),
            returnType = "V",
        ).method.apply {
            replaceWithReturnVoid()
            hookedMethods.add("ActivityRoot.A(bannerDispatcher)")
        }

        // 3. Stub ActivityRoot.u (AdMob ad revenue & impression callback)
        Fingerprint(
            definingClass = "Lcom/nokoprint/ActivityRoot;",
            name = "u",
            parameters = listOf("Ljava/lang/String;", "Lcom/google/android/gms/ads/AdValue;"),
            returnType = "V",
        ).method.apply {
            replaceWithReturnVoid()
            hookedMethods.add("ActivityRoot.u(adMobRevenue)")
        }

        // 4. Stub ActivityRoot.v (AppLovin MAX ad revenue & attribution callback)
        Fingerprint(
            definingClass = "Lcom/nokoprint/ActivityRoot;",
            name = "v",
            parameters = listOf("Ljava/lang/String;", "Ljava/lang/String;", "Lcom/applovin/mediation/MaxAd;"),
            returnType = "V",
        ).method.apply {
            replaceWithReturnVoid()
            hookedMethods.add("ActivityRoot.v(appLovinAdCallback)")
        }

        // 5. Bypass interstitial ad loader in k4.b and invoke target callback immediately
        Fingerprint(
            definingClass = "Lcom/nokoprint/k4;",
            name = "b",
            parameters = listOf("Lcom/google/android/material/carousel/f;", "Lcom/nokoprint/ActivityRoot;", "Ljava/util/Hashtable;"),
            returnType = "V",
        ).method.apply {
            clearTryBlocks()
            ensureRegisterCount(4)
            val count = implementation?.instructions?.count() ?: 0
            if (count > 0) {
                removeInstructions(0, count)
            }
            addInstructionsWithLabels(
                0,
                """
                if-eqz p1, :cond_skip_h
                invoke-virtual {p1}, Lcom/nokoprint/ActivityRoot;->h()V
                :cond_skip_h
                if-eqz p0, :cond_skip_cb
                const/4 v0, 0x0
                invoke-virtual {p0, v0}, Lcom/google/android/material/carousel/f;->b(Lcom/nokoprint/k4;)V
                :cond_skip_cb
                return-void
                """.trimIndent(),
            )
            hookedMethods.add("k4.b(bypassInterstitial)")
        }

        // 6. Bypass interstitial ad display in k4.c and execute completion callback immediately
        Fingerprint(
            definingClass = "Lcom/nokoprint/k4;",
            name = "c",
            parameters = listOf("Lcom/nokoprint/ActivityRoot;", "Lcom/google/android/play/core/hsdp/service/l;"),
            returnType = "V",
        ).method.apply {
            clearTryBlocks()
            val count = implementation?.instructions?.count() ?: 0
            if (count > 0) {
                removeInstructions(0, count)
            }
            addInstructionsWithLabels(
                0,
                """
                if-eqz p1, :cond_skip_h
                invoke-virtual {p1}, Lcom/nokoprint/ActivityRoot;->h()V
                :cond_skip_h
                if-eqz p2, :cond_skip_run
                invoke-virtual {p2}, Lcom/google/android/play/core/hsdp/service/l;->run()V
                :cond_skip_run
                return-void
                """.trimIndent(),
            )
            hookedMethods.add("k4.c(bypassInterstitialDisplay)")
        }

        // 7. Bypass rewarded ad loader in r4.b and execute target callback immediately
        Fingerprint(
            definingClass = "Lcom/nokoprint/r4;",
            name = "b",
            parameters = listOf("Lcom/nokoprint/ActivityRoot;", "Ljava/util/Hashtable;", "Landroidx/compose/runtime/b1;"),
            returnType = "V",
        ).method.apply {
            clearTryBlocks()
            val count = implementation?.instructions?.count() ?: 0
            if (count > 0) {
                removeInstructions(0, count)
            }
            addInstructionsWithLabels(
                0,
                """
                if-eqz p0, :cond_skip_h
                invoke-virtual {p0}, Lcom/nokoprint/ActivityRoot;->h()V
                :cond_skip_h
                if-eqz p2, :cond_skip_run
                iget-object v0, p2, Landroidx/compose/runtime/b1;->d:Ljava/lang/Object;
                check-cast v0, Ljava/lang/Runnable;
                if-eqz v0, :cond_skip_run
                invoke-interface {v0}, Ljava/lang/Runnable;->run()V
                :cond_skip_run
                return-void
                """.trimIndent(),
            )
            hookedMethods.add("r4.b(bypassRewardedAd)")
        }

        // 8. Stub com.pairip.licensecheck.LicenseClient.checkLicense to bypass Google Play anti-tamper exit
        Fingerprint(
            definingClass = "Lcom/pairip/licensecheck/LicenseClient;",
            name = "checkLicense",
            parameters = listOf("Landroid/content/Context;"),
            returnType = "V",
        ).method.apply {
            replaceWithReturnVoid()
            hookedMethods.add("LicenseClient.checkLicense")
        }

        // 9. Stub ActivityRoot.i()Z (MobileAds.initialize) to return false
        Fingerprint(
            definingClass = "Lcom/nokoprint/ActivityRoot;",
            name = "i",
            parameters = emptyList(),
            returnType = "Z",
        ).method.apply {
            replaceWithReturnBoolean(false)
            hookedMethods.add("ActivityRoot.i(initMobileAds)")
        }

        // 10. Stub ActivityRoot.k()Z (AppLovinSdk.initialize) to return false
        Fingerprint(
            definingClass = "Lcom/nokoprint/ActivityRoot;",
            name = "k",
            parameters = emptyList(),
            returnType = "Z",
        ).method.apply {
            replaceWithReturnBoolean(false)
            hookedMethods.add("ActivityRoot.k(initAppLovinSdk)")
        }

        // 11. Stub ActivityRoot.a(J, Z, String)V (ad revenue tracking to Facebook & TikTok)
        Fingerprint(
            definingClass = "Lcom/nokoprint/ActivityRoot;",
            name = "a",
            parameters = listOf("J", "Z", "Ljava/lang/String;"),
            returnType = "V",
        ).method.apply {
            replaceWithReturnVoid()
            hookedMethods.add("ActivityRoot.a(trackAdRevenue)")
        }

        println("[Block Ads] Neutralized ${hookedMethods.size} ad dispatch, promo, and telemetry hooks.")
    }
}
