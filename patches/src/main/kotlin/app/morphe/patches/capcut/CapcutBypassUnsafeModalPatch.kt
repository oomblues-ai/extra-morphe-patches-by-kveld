package app.morphe.patches.capcut

import app.morphe.patcher.Fingerprint
import app.morphe.patcher.StringComparisonType
import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.extensions.InstructionExtensions.addInstructionsWithLabels
import app.morphe.patcher.patch.bytecodePatch
import app.morphe.patcher.string
import app.morphe.patches.shared.Constants
import com.android.tools.smali.dexlib2.iface.instruction.OneRegisterInstruction
import com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction
import com.android.tools.smali.dexlib2.iface.reference.StringReference

private object LynxUnsafeModalDefaultFingerprint : Fingerprint(
    definingClass = "Lcom/vega/lynx/LynxSchemaConfig;",
    name = "<init>",
    strings = listOf(string("image_lynx_global_unsafe_pkg_modal", StringComparisonType.CONTAINS)),
)

private object LynxDeeplinkTrampolineFingerprint : Fingerprint(
    definingClass = "Lcom/vega/launcher/precondition/DeeplinkActivity;",
    name = "onCreate",
    returnType = "V",
    parameters = listOf("Landroid/os/Bundle;"),
)

private object LynxModalHostFingerprint : Fingerprint(
    definingClass = "Lcom/vega/main/LynxActivity;",
    name = "onCreate",
    returnType = "V",
    parameters = listOf("Landroid/os/Bundle;"),
)

private const val UNSAFE_MODAL_MARKER = "unsafe_pkg_modal"

private const val UNSAFE_MODAL_URL =
    "capcut://main/lynx?channel=image_lynx_global_unsafe_pkg_modal&bundle=template.js&hide_loading=0&hide_nav_bar=1&immersive_mode=1&enter_mode=modal&present_style=over_full_screen&loading_bgcolor=00000000&dynamic=3&exit_mode=none"

private const val TEMPLATE_PORTAL_URL =
    "capcut://lynxview?channel=image_lynx_template_portal&bundle=template.js"

@Suppress("unused")
val capcutBypassUnsafeModalPatch = bytecodePatch(
    name = "Bypass Unsafe Package Modal",
    description = "Stops the blocking security notice: the unsafe-package fallback opens the template portal instead, and any page that would render that notice is redirected to templates.",
    default = true,
) {
    compatibleWith(Constants.COMPATIBILITY_CAPCUT)

    execute {
        val method = LynxUnsafeModalDefaultFingerprint.method
        val instructions = method.implementation?.instructions?.toList()
            ?: error("[Bypass Unsafe Package Modal] Target <init> has no instructions.")

        val matches = instructions.mapIndexedNotNull { index, ins ->
            val ref = (ins as? ReferenceInstruction)?.reference
            if (ref is StringReference && ref.string == UNSAFE_MODAL_URL) {
                val reg = (ins as? OneRegisterInstruction)?.registerA
                    ?: error("[Bypass Unsafe Package Modal] const-string has no register.")
                index to reg
            } else {
                null
            }
        }

        if (matches.isEmpty()) {
            error("[Bypass Unsafe Package Modal] Unsafe modal URL default not found.")
        }

        matches.sortedByDescending { it.first }.forEach { (index, reg) ->
            method.addInstructions(
                index + 1,
                "const-string v$reg, \"$TEMPLATE_PORTAL_URL\"",
            )
        }

        LynxDeeplinkTrampolineFingerprint.method.addInstructionsWithLabels(
            0,
            """
                move-object/from16 v0, p0
                invoke-virtual {v0}, Landroid/app/Activity;->getIntent()Landroid/content/Intent;
                move-result-object v0
                if-eqz v0, :capcut_unsafe_modal_skip
                invoke-virtual {v0}, Landroid/content/Intent;->getData()Landroid/net/Uri;
                move-result-object v1
                if-eqz v1, :capcut_unsafe_modal_skip
                invoke-virtual {v1}, Landroid/net/Uri;->toString()Ljava/lang/String;
                move-result-object v1
                const-string v2, "$UNSAFE_MODAL_MARKER"
                invoke-virtual {v1, v2}, Ljava/lang/String;->contains(Ljava/lang/CharSequence;)Z
                move-result v1
                if-eqz v1, :capcut_unsafe_modal_skip
                const-string v2, "$TEMPLATE_PORTAL_URL"
                invoke-static {v2}, Landroid/net/Uri;->parse(Ljava/lang/String;)Landroid/net/Uri;
                move-result-object v1
                invoke-virtual {v0, v1}, Landroid/content/Intent;->setData(Landroid/net/Uri;)Landroid/content/Intent;
                :capcut_unsafe_modal_skip
                nop
            """.trimIndent(),
        )

        LynxModalHostFingerprint.method.addInstructionsWithLabels(
            0,
            """
                move-object/from16 v0, p0
                invoke-virtual {v0}, Landroid/app/Activity;->getIntent()Landroid/content/Intent;
                move-result-object v0
                if-eqz v0, :capcut_unsafe_modal_skip2
                invoke-virtual {v0}, Landroid/content/Intent;->getData()Landroid/net/Uri;
                move-result-object v1
                if-eqz v1, :capcut_unsafe_modal_skip2
                invoke-virtual {v1}, Landroid/net/Uri;->toString()Ljava/lang/String;
                move-result-object v1
                const-string v2, "$UNSAFE_MODAL_MARKER"
                invoke-virtual {v1, v2}, Ljava/lang/String;->contains(Ljava/lang/CharSequence;)Z
                move-result v1
                if-eqz v1, :capcut_unsafe_modal_skip2
                const-string v2, "$TEMPLATE_PORTAL_URL"
                invoke-static {v2}, Landroid/net/Uri;->parse(Ljava/lang/String;)Landroid/net/Uri;
                move-result-object v1
                invoke-virtual {v0, v1}, Landroid/content/Intent;->setData(Landroid/net/Uri;)Landroid/content/Intent;
                :capcut_unsafe_modal_skip2
                nop
            """.trimIndent(),
        )

        val hooks = matches.size + 2
        println("[Bypass Unsafe Package Modal] Applied $hooks hook(s) -> security notice blocked.")
    }
}
