package app.morphe.patches.stride

import app.morphe.patcher.Fingerprint
import app.morphe.patcher.extensions.InstructionExtensions.removeInstruction
import app.morphe.patcher.extensions.InstructionExtensions.replaceInstructions
import app.morphe.patcher.methodCall
import app.morphe.patcher.patch.PatchException
import app.morphe.patcher.patch.patch
import app.morphe.patches.shared.Constants
import com.android.tools.smali.dexlib2.Opcode

@Suppress("unused")
val strideDisableTelemetryPatch = patch(
    name = "Disable Telemetry",
    description = "Disables analytics initialization and background usage check-ins.",
    default = true,
) {
    compatibleWith(Constants.COMPATIBILITY_STRIDE)

    execute {
        var patched = 0

        val strideAppFingerprint = Fingerprint(
            definingClass = "Lcom/vythera/stride/StrideApp;",
            name = "onCreate",
            returnType = "V",
            parameters = emptyList(),
            filters = listOf(
                methodCall(
                    definingClass = "Lcom/google/firebase/analytics/FirebaseAnalytics;",
                    name = "getInstance",
                    opcode = Opcode.INVOKE_STATIC,
                ),
            ),
        )

        val onCreateMatch = strideAppFingerprint.instructionMatches.firstOrNull()
            ?: throw PatchException("Could not locate FirebaseAnalytics.getInstance call in StrideApp.onCreate")
        strideAppFingerprint.method.removeInstruction(onCreateMatch.index)
        patched++

        // Neutralize UsageCheckIn endpoint resolution and check-in dispatch
        val usageCheckInMethod = Fingerprint(
            returnType = "Ljava/lang/String;",
            parameters = listOf("Landroid/content/Context;"),
            strings = listOf("usage_checkin", "installation_id"),
        ).methodOrNull ?: throw PatchException("Could not locate UsageCheckIn class")

        val usageCheckInClass = usageCheckInMethod.definingClass

        val endpointFingerprint = Fingerprint(
            definingClass = usageCheckInClass,
            returnType = "Ljava/lang/String;",
            parameters = listOf("Landroid/content/Context;"),
            filters = listOf(
                methodCall(
                    definingClass = "Landroid/content/Context;",
                    name = "getString",
                    opcode = Opcode.INVOKE_VIRTUAL,
                ),
            ),
        )
        val endpointMethod = endpointFingerprint.methodOrNull
            ?: throw PatchException("Could not locate UsageCheckIn endpoint resolver in $usageCheckInClass")

        endpointMethod.replaceInstructions(
            0,
            """
                const-string v0, ""
                return-object v0
            """,
        )
        patched++

        val dispatchFingerprint = Fingerprint(
            definingClass = usageCheckInClass,
            returnType = "V",
            parameters = listOf("Ljava/lang/String;"),
        )
        val dispatchMethod = dispatchFingerprint.methodOrNull
            ?: throw PatchException("Could not locate UsageCheckIn dispatch method in $usageCheckInClass")

        dispatchMethod.replaceInstructions(0, "return-void")
        patched++

        val checkInWorkerMethod = Fingerprint(
            returnType = "V",
            parameters = emptyList(),
            strings = listOf("/api/checkin", "UsageCheckIn"),
        ).methodOrNull ?: throw PatchException("Could not locate UsageCheckIn HTTP worker")

        checkInWorkerMethod.replaceInstructions(0, "return-void")
        patched++

        println("[Disable Telemetry] Applied $patched telemetry neutralization hooks.")
    }
}
