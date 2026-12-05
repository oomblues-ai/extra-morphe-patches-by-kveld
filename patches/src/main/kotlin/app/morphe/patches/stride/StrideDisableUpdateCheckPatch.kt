package app.morphe.patches.stride

import app.morphe.patcher.StringComparisonType
import app.morphe.patcher.patch.bytecodePatch
import app.morphe.patcher.patch.replaceStrings
import app.morphe.patcher.string
import app.morphe.patches.shared.Constants

private const val RELEASES_URL = "https://api.github.com/repos/NikhilKain/stride/releases/latest"
private const val RELEASES_SINK = "https://127.0.0.1/"

@Suppress("unused")
val strideDisableUpdateCheckPatch = bytecodePatch(
    name = "Disable Update Check",
    description = "Stops the app from checking GitHub for new releases.",
    default = true,
) {
    compatibleWith(Constants.COMPATIBILITY_STRIDE)

    execute {
        val rewritten = replaceStrings(
            string(RELEASES_URL, StringComparisonType.EQUALS) to RELEASES_SINK,
        )
        if (rewritten == 0) {
            error("[Disable Update Check] No GitHub releases endpoint literal found - failing closed.")
        }

        println("[Disable Update Check] Redirected $rewritten release lookup literal(s) to a local sink.")
    }
}
