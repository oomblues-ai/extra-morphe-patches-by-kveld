package app.morphe.patches.nokoprint

import app.morphe.patcher.Fingerprint
import app.morphe.patcher.StringComparisonType
import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.extensions.InstructionExtensions.getInstruction
import app.morphe.patcher.patch.bytecodePatch
import app.morphe.patcher.string
import app.morphe.patcher.util.smali.ExternalLabel
import app.morphe.patches.shared.Constants
import app.morphe.patches.shared.getReference
import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.iface.instruction.Instruction
import com.android.tools.smali.dexlib2.iface.reference.FieldReference
import com.android.tools.smali.dexlib2.iface.reference.MethodReference

private const val PRIVACY_ACCEPTED_KEY = "privacy_accepted"

@Suppress("unused")
val nokoPrintSkipWelcomeDialogPatch = bytecodePatch(
    name = "Skip Welcome Screen",
    description = "Skips the first-launch popup (the About menu still works).",
    default = true,
) {
    compatibleWith(Constants.COMPATIBILITY_NOKOPRINT)

    execute {
        val acceptHandlerMethod = Fingerprint(
            name = "onClick",
            returnType = "V",
            parameters = listOf("Landroid/content/DialogInterface;", "I"),
            strings = listOf(string(PRIVACY_ACCEPTED_KEY, StringComparisonType.EQUALS)),
        ).method

        val acceptInstructions = acceptHandlerMethod.implementation?.instructions?.toList()
            ?: error("[Skip Welcome Screen] Accept handler has no instructions.")

        val prefsField = deriveSharedPreferencesField(acceptInstructions)
        val acceptMethod = derivePostConsentMethod(acceptInstructions)

        val methodParams = acceptMethod.parameterTypes.joinToString("")
        val methodRefStr = "${acceptMethod.definingClass}->${acceptMethod.name}($methodParams)${acceptMethod.returnType}"
        val fieldRefStr = "${prefsField.definingClass}->${prefsField.name}:${prefsField.type}"

        val builderMethod = Fingerprint(
            definingClass = "Lcom/nokoprint/ActivityHome;",
            returnType = "V",
            parameters = listOf("Z"),
            strings = listOf(
                string("purchase_sku", StringComparisonType.EQUALS),
                string("purchase_store", StringComparisonType.EQUALS),
            ),
        ).method

        builderMethod.addInstructions(
            0,
            """
            if-eqz p1, :show_dialog
            iget-object t0, p0, $fieldRefStr
            invoke-interface {t0}, Landroid/content/SharedPreferences;->edit()Landroid/content/SharedPreferences${'$'}Editor;
            move-result-object t0
            const-string t1, "$PRIVACY_ACCEPTED_KEY"
            const/4 t2, 0x1
            invoke-interface {t0, t1, t2}, Landroid/content/SharedPreferences${'$'}Editor;->putBoolean(Ljava/lang/String;Z)Landroid/content/SharedPreferences${'$'}Editor;
            move-result-object t0
            invoke-interface {t0}, Landroid/content/SharedPreferences${'$'}Editor;->apply()V
            invoke-virtual {p0}, $methodRefStr
            return-void
            """.trimIndent(),
            ExternalLabel("show_dialog", builderMethod.getInstruction(0)),
        )

        println("[Skip Welcome Screen] Hooked ActivityHome first-launch dialog -> auto-accepts privacy notice via ${acceptMethod.name}().")
    }
}

private fun deriveSharedPreferencesField(instructions: List<Instruction>): FieldReference =
    instructions.firstNotNullOfOrNull { instruction ->
        if (instruction.opcode == Opcode.IGET_OBJECT) {
            instruction.getReference<FieldReference>()
                ?.takeIf { it.type == "Landroid/content/SharedPreferences;" }
        } else {
            null
        }
    } ?: error("[Skip Welcome Screen] Failed to derive SharedPreferences FieldReference from accept handler.")

private fun derivePostConsentMethod(instructions: List<Instruction>): MethodReference {
    val applyIndex = instructions.indexOfFirst { isSharedPreferencesApply(it) }
    if (applyIndex == -1) {
        error("[Skip Welcome Screen] Failed to derive post-consent MethodReference from accept handler.")
    }

    return instructions.drop(applyIndex + 1).firstNotNullOfOrNull { instruction ->
        if (instruction.opcode == Opcode.INVOKE_VIRTUAL) {
            instruction.getReference<MethodReference>()
        } else {
            null
        }
    } ?: error("[Skip Welcome Screen] Failed to derive post-consent MethodReference from accept handler.")
}

private fun isSharedPreferencesApply(instruction: Instruction): Boolean {
    val methodRef = instruction.getReference<MethodReference>() ?: return false
    return methodRef.definingClass == "Landroid/content/SharedPreferences\$Editor;" &&
        methodRef.name == "apply" &&
        methodRef.returnType == "V"
}
