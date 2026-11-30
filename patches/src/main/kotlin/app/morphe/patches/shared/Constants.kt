package app.morphe.patches.shared

import app.morphe.patcher.patch.ApkFileType
import app.morphe.patcher.patch.AppTarget
import app.morphe.patcher.patch.Compatibility

/**
 * Single source of truth for target apps: package names, the one supported
 * version per app, and the [app.morphe.patcher.patch.Compatibility] contracts
 * consumed by patches through `compatibleWith(...)`.
 *
 * Template for a new target:
 *
 * ```
 * const val EXAMPLE_PACKAGE_NAME = "com.example.app"
 * const val EXAMPLE_TARGET_VERSION = "1.0.0"
 * const val EXAMPLE_INPUT_SHA256 = ""
 *
 * val COMPATIBILITY_EXAMPLE = Compatibility(
 *     name = "Example",
 *     packageName = EXAMPLE_PACKAGE_NAME,
 *     apkFileType = ApkFileType.APK,
 *     appIconColor = 0x000000,
 *     targets = listOf(
 *         AppTarget(
 *             version = EXAMPLE_TARGET_VERSION,
 *             description = "Download com.example.app v$EXAMPLE_TARGET_VERSION (APK) from APKMirror",
 *         )
 *     )
 * )
 * ```
 */
object Constants {
    const val INSTAGRAM_PACKAGE_NAME = "com.instagram.android"
    const val INSTAGRAM_TARGET_VERSION = "456.0.0.53.78"
    const val INSTAGRAM_INPUT_SHA256 = "6d14f606c4d851055d323c7b72fe2740aa64a340726e74be766005cd0396648d"

    val COMPATIBILITY_INSTAGRAM = Compatibility(
        name = "Instagram",
        packageName = INSTAGRAM_PACKAGE_NAME,
        apkFileType = ApkFileType.APKM,
        appIconColor = 0xE1306C,
        targets = listOf(
            AppTarget(
                version = INSTAGRAM_TARGET_VERSION,
                description = "Download $INSTAGRAM_PACKAGE_NAME v$INSTAGRAM_TARGET_VERSION (APKM) arm64-v8a 480-640dpi versionCode 386214574 from APKMirror",
            )
        )
    )

    const val TWITTER_PACKAGE_NAME = "com.twitter.android"
    const val TWITTER_TARGET_VERSION = "12.45.1-prod.01"
    const val TWITTER_INPUT_SHA256 = "fb00da3921e9f91b538f910122137f951d54a1cfc5c2a6118ff77ae3fa820a51"

    val COMPATIBILITY_TWITTER = Compatibility(
        name = "X",
        packageName = TWITTER_PACKAGE_NAME,
        apkFileType = ApkFileType.APKM,
        appIconColor = 0x000000,
        targets = listOf(
            AppTarget(
                version = TWITTER_TARGET_VERSION,
                description = "Download $TWITTER_PACKAGE_NAME v$TWITTER_TARGET_VERSION (APKM) arm64-v8a 480-640dpi versionCode 312451001 (BUNDLE 28 S) from APKMirror",
            )
        )
    )

    const val MOOVIT_PACKAGE_NAME = "com.tranzmate"
    const val MOOVIT_TARGET_VERSION = "5.205.0.1815"
    const val MOOVIT_INPUT_SHA256 = "5e02792547e77b5bf9d9dbe0c4f5540177d540a539e9124991a8603dfe12fc27"

    val COMPATIBILITY_MOOVIT = Compatibility(
        name = "Moovit",
        packageName = MOOVIT_PACKAGE_NAME,
        apkFileType = ApkFileType.APKM,
        appIconColor = 0x1864E4,
        targets = listOf(
            AppTarget(
                version = MOOVIT_TARGET_VERSION,
                description = "Download $MOOVIT_PACKAGE_NAME v$MOOVIT_TARGET_VERSION (APKM) arm64-v8a 160-640dpi versionCode 1815 (BUNDLE) from APKMirror",
            )
        )
    )

    const val CAPCUT_PACKAGE_NAME = "com.lemon.lvoverseas"
    const val CAPCUT_TARGET_VERSION = "20.3.0"
    const val CAPCUT_INPUT_SHA256 = "6f893d2fc80f9619646b7ae8f39b89e8250c4cfc7e879f5ac7c6e883513dea5e"

    val COMPATIBILITY_CAPCUT = Compatibility(
        name = "CapCut",
        packageName = CAPCUT_PACKAGE_NAME,
        apkFileType = ApkFileType.APK,
        appIconColor = 0x000000,
        targets = listOf(
            AppTarget(
                version = CAPCUT_TARGET_VERSION,
                description = "Download $CAPCUT_PACKAGE_NAME v$CAPCUT_TARGET_VERSION (APK) arm64-v8a nodpi versionCode 20300002 from APKMirror",
            )
        )
    )

    const val HEVY_PACKAGE_NAME = "com.hevy"
    const val HEVY_TARGET_VERSION = "3.2.7.1"
    const val HEVY_INPUT_SHA256 = "4ec216fe09fde243f3a8a50645faf4fcbc7b010d65c76f1b2f4594fe2222df7d"

    val COMPATIBILITY_HEVY = Compatibility(
        name = "Hevy - Gym Log Workout Tracker",
        packageName = HEVY_PACKAGE_NAME,
        apkFileType = ApkFileType.APKM,
        appIconColor = 0xFF4500,
        targets = listOf(
            AppTarget(
                version = HEVY_TARGET_VERSION,
                description = "Download $HEVY_PACKAGE_NAME v$HEVY_TARGET_VERSION (APKM) arm64-v8a 120-640dpi versionCode 3449157 (BUNDLE) from APKMirror",
            )
        )
    )

    const val NOKOPRINT_PACKAGE_NAME = "com.nokoprint"
    const val NOKOPRINT_TARGET_VERSION = "5.30.8"
    const val NOKOPRINT_INPUT_SHA256 = "7732f0e111cc9d90834ddf319a9ec13dbcf5d784da37e69a8db5f2352e81ba22"

    val COMPATIBILITY_NOKOPRINT = Compatibility(
        name = "NokoPrint - WiFi, Bluetooth, USB",
        packageName = NOKOPRINT_PACKAGE_NAME,
        apkFileType = ApkFileType.APKS,
        appIconColor = 0x0288D1,
        targets = listOf(
            AppTarget(
                version = NOKOPRINT_TARGET_VERSION,
                description = "Download $NOKOPRINT_PACKAGE_NAME v$NOKOPRINT_TARGET_VERSION (APKS bundle) from APKCube",
            )
        )
    )

    const val XIAOMI_EARBUDS_PACKAGE_NAME = "com.mi.earphone"
    const val XIAOMI_EARBUDS_TARGET_VERSION = "1.39.0i"
    const val XIAOMI_EARBUDS_INPUT_SHA256 = "1bc46305c9747584dc337acecff6f4b7ba83a87f87f6849da4dbd95b11981426"

    val COMPATIBILITY_XIAOMI_EARBUDS = Compatibility(
        name = "Xiaomi Earbuds",
        packageName = XIAOMI_EARBUDS_PACKAGE_NAME,
        apkFileType = ApkFileType.XAPK,
        appIconColor = 0xFF6700,
        targets = listOf(
            AppTarget(
                version = XIAOMI_EARBUDS_TARGET_VERSION,
                description = "Download $XIAOMI_EARBUDS_PACKAGE_NAME v$XIAOMI_EARBUDS_TARGET_VERSION (XAPK bundle) from APKCube",
            )
        )
    )

    const val SUBE_PACKAGE_NAME = "com.sube.app"
    const val SUBE_TARGET_VERSION = "2.7.25"
    const val SUBE_INPUT_SHA256 = "491e3b51913ed49c0b8e3a5baa430d928f6174df47002129410bac894e5410cc"

    val COMPATIBILITY_SUBE = Compatibility(
        name = "SUBE",
        packageName = SUBE_PACKAGE_NAME,
        apkFileType = ApkFileType.APKM,
        appIconColor = 0x00A4E4,
        targets = listOf(
            AppTarget(
                version = SUBE_TARGET_VERSION,
                description = "Download $SUBE_PACKAGE_NAME v$SUBE_TARGET_VERSION (APKM) universal 120-640dpi versionCode 212 from APKMirror",
            )
        )
    )

    const val SDMSE_PACKAGE_NAME = "eu.darken.sdmse"
    const val SDMSE_TARGET_VERSION = "2.2.3-rc0"
    const val SDMSE_INPUT_SHA256 = "29a98e6160cab1e0fe137e7b19210651122c6ea43791cddc66924ca12e103ac2"

    val COMPATIBILITY_SDMSE = Compatibility(
        name = "SD Maid SE",
        packageName = SDMSE_PACKAGE_NAME,
        apkFileType = ApkFileType.APK,
        appIconColor = 0x4CAF50,
        targets = listOf(
            AppTarget(
                version = SDMSE_TARGET_VERSION,
                description = "Download $SDMSE_PACKAGE_NAME v$SDMSE_TARGET_VERSION (APK) FOSS-RELEASE versionCode 20203000",
            )
        )
    )

    const val IBIS_PAINT_PACKAGE_NAME = "jp.ne.ibis.ibispaintx.app"
    const val IBIS_PAINT_TARGET_VERSION = "14.1.6"
    const val IBIS_PAINT_INPUT_SHA256 = "7dc32f73a99ffd381b7fea140e7c56b8b62bcd72dba519150ac361c693b6cc84"

    val COMPATIBILITY_IBIS_PAINT = Compatibility(
        name = "IbisPaint X",
        packageName = IBIS_PAINT_PACKAGE_NAME,
        apkFileType = ApkFileType.APKS,
        appIconColor = 0x0B649B,
        targets = listOf(
            AppTarget(
                version = IBIS_PAINT_TARGET_VERSION,
                description = "Download $IBIS_PAINT_PACKAGE_NAME v$IBIS_PAINT_TARGET_VERSION (APKS bundle) from APKCube",
            )
        )
    )

    const val STRIDE_PACKAGE_NAME = "com.vythera.stride"
    const val STRIDE_TARGET_VERSION = "1.0.17-direct"
    const val STRIDE_INPUT_SHA256 = "cecf3b3c389a02a433c514802981f0e4643fb8b22e3043d08895312dac8f257c"

    val COMPATIBILITY_STRIDE = Compatibility(
        name = "Stride",
        packageName = STRIDE_PACKAGE_NAME,
        apkFileType = ApkFileType.APK,
        appIconColor = 0x4CAF50,
        targets = listOf(
            AppTarget(
                version = STRIDE_TARGET_VERSION,
                description = "Download $STRIDE_PACKAGE_NAME v$STRIDE_TARGET_VERSION (APK) from GitHub Releases",
            )
        )
    )
}
