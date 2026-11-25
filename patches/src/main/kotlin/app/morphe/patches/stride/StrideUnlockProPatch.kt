package app.morphe.patches.stride

import app.morphe.patcher.StringComparisonType
import app.morphe.patcher.extensions.InstructionExtensions.instructionsOrNull
import app.morphe.patcher.extensions.InstructionExtensions.replaceInstructions
import app.morphe.patcher.patch.PatchException
import app.morphe.patcher.patch.classDefByStrings
import app.morphe.patcher.patch.mutableClassDefBy
import app.morphe.patcher.patch.patch
import app.morphe.patches.shared.Constants
import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction
import com.android.tools.smali.dexlib2.iface.reference.StringReference

@Suppress("unused")
val strideUnlockProPatch = patch(
    name = "Unlock Pro",
    description = "Unlocks Stride Pro themes, retro skin, streak freeze, island overlay, and custom challenge goals locally.",
    default = true,
) {
    compatibleWith(Constants.COMPATIBILITY_STRIDE)

    execute {
        val stridePrefsClassDef = classDefByStrings("licenseKey", StringComparisonType.EQUALS).firstOrNull { classDef ->
            classDef.methods.any { method ->
                method.name == "<init>" && method.parameters.size > 20 &&
                    method.instructionsOrNull?.any { instruction ->
                        instruction.opcode == Opcode.CONST_STRING &&
                            ((instruction as? ReferenceInstruction)?.reference as? StringReference)?.string == "gsPreset"
                    } == true
            }
        } ?: throw PatchException("Could not locate StridePrefs class")

        val mutableStridePrefsClass = mutableClassDefBy(stridePrefsClassDef)
        val isProMethod = mutableStridePrefsClass.methods.firstOrNull { method ->
            method.returnType == "Z" && method.parameters.isEmpty() &&
                method.instructionsOrNull?.none { it.opcode == Opcode.INVOKE_VIRTUAL } == true &&
                (method.instructionsOrNull?.count { it.opcode == Opcode.IGET_BOOLEAN } ?: 0) >= 2
        } ?: throw PatchException("Could not locate isPro method in StridePrefs (${stridePrefsClassDef.type})")

        isProMethod.replaceInstructions(
            0,
            """
                const/4 v0, 0x1
                return v0
            """,
        )

        println("[Unlock Pro] Patched ${mutableStridePrefsClass.type}->${isProMethod.name}()Z")
    }
}
