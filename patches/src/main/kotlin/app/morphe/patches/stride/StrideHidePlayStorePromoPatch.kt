package app.morphe.patches.stride

import app.morphe.patcher.Fingerprint
import app.morphe.patcher.extensions.InstructionExtensions.instructionsOrNull
import app.morphe.patcher.extensions.InstructionExtensions.replaceInstruction
import app.morphe.patcher.extensions.InstructionExtensions.replaceInstructions
import app.morphe.patcher.patch.PatchException
import app.morphe.patcher.patch.bytecodePatch
import app.morphe.patches.shared.Constants
import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.iface.instruction.NarrowLiteralInstruction
import com.android.tools.smali.dexlib2.iface.instruction.OneRegisterInstruction

private const val BANNER_INTERVAL_SECONDS = 172800000

@Suppress("unused")
val strideHidePlayStorePromoPatch = bytecodePatch(
    name = "Hide Play Store Promo",
    description = "Hides the Play Store migration banner and stops its recurring reminder notification.",
    default = true,
) {
    compatibleWith(Constants.COMPATIBILITY_STRIDE)

    execute {
        val bannerFingerprint = Fingerprint(strings = listOf("banner_shown_at"))
        val bannerMethod = bannerFingerprint.methodOrNull
            ?: throw PatchException("Could not locate the Play Store banner visibility routine")

        val instructions = bannerMethod.instructionsOrNull
            ?: throw PatchException("Could not read the Play Store banner visibility routine")
        val intervalIndex = instructions.indexOfFirst { instruction ->
            instruction.opcode == Opcode.CONST_WIDE_32 &&
                (instruction as? NarrowLiteralInstruction)?.narrowLiteral == BANNER_INTERVAL_SECONDS
        }
        if (intervalIndex < 0) {
            throw PatchException("Could not locate the Play Store banner interval constant")
        }
        val intervalRegister = (instructions[intervalIndex] as OneRegisterInstruction).registerA
        bannerMethod.replaceInstruction(
            intervalIndex,
            "const-wide v$intervalRegister, 0x7fffffffffffffffL",
        )

        val workerFingerprint = Fingerprint(
            definingClass = "Lcom/vythera/stride/data/store/PlayMoveWorker;",
            name = "c",
        )
        val workerMethod = workerFingerprint.methodOrNull
            ?: throw PatchException("Could not locate the Play Store reminder worker")

        workerMethod.replaceInstructions(
            0,
            """
                invoke-static {}, Li62;->a()Li62;
                move-result-object v0
                return-object v0
            """,
        )

        println(
            "[Hide Play Store Promo] Suppressed the banner interval and stubbed " +
                "${workerMethod.definingClass}->${workerMethod.name}.",
        )
    }
}
