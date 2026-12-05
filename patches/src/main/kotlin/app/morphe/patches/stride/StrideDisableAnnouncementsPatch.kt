package app.morphe.patches.stride

import app.morphe.patcher.Fingerprint
import app.morphe.patcher.StringComparisonType
import app.morphe.patcher.extensions.InstructionExtensions.replaceInstructions
import app.morphe.patcher.patch.PatchException
import app.morphe.patcher.patch.bytecodePatch
import app.morphe.patcher.patch.replaceStrings
import app.morphe.patcher.string
import app.morphe.patches.shared.Constants

@Suppress("unused")
val strideDisableAnnouncementsPatch = bytecodePatch(
    name = "Disable Promo Announcements",
    description = "Stops the app from downloading and showing promotional banners.",
    default = true,
) {
    compatibleWith(Constants.COMPATIBILITY_STRIDE)

    execute {
        val announcementsFingerprint = Fingerprint(
            strings = listOf("https://ngktilujqenyicjvppes.supabase.co/functions/v1/announcements"),
        )
        val fetchMethod = announcementsFingerprint.methodOrNull
            ?: throw PatchException("Could not locate the Stride announcements fetch method")

        // Suspend function: return a fresh empty list synchronously so the caller never
        // suspends and no request reaches the announcements endpoint.
        fetchMethod.replaceInstructions(
            0,
            """
                new-instance v0, Ljava/util/ArrayList;
                invoke-direct {v0}, Ljava/util/ArrayList;-><init>()V
                return-object v0
            """,
        )

        val rewritten = replaceStrings(
            string("ngktilujqenyicjvppes.supabase.co", StringComparisonType.CONTAINS) to "https://127.0.0.1/",
        )
        if (rewritten == 0) {
            error("[Disable Promo Announcements] No announcements host literal found - failing closed.")
        }

        println(
            "[Disable Promo Announcements] Patched " +
                "${fetchMethod.definingClass}->${fetchMethod.name} to return no announcements " +
                "and redirected $rewritten host literal(s) to a local sink.",
        )
    }
}
