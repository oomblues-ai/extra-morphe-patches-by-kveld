package app.morphe.patches.moovit

import app.morphe.patcher.Fingerprint
import app.morphe.patcher.StringComparisonType
import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.extensions.InstructionExtensions.replaceInstruction
import app.morphe.patcher.patch.PatchException
import app.morphe.patcher.patch.bytecodePatch
import app.morphe.patcher.string
import app.morphe.patches.shared.Constants.COMPATIBILITY_MOOVIT
import app.morphe.patches.shared.replaceWithReturnVoid
import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.iface.instruction.FiveRegisterInstruction
import com.android.tools.smali.dexlib2.iface.instruction.NarrowLiteralInstruction
import com.android.tools.smali.dexlib2.iface.instruction.OneRegisterInstruction
import com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction
import com.android.tools.smali.dexlib2.iface.reference.FieldReference

private val moovitPlusOnboardingActivityFingerprint = Fingerprint(
    definingClass = "Lcom/moovit/app/plus/onboarding/MoovitSubscriptionOnBoardingActivity;",
    name = "onCreate",
    returnType = "V",
    parameters = listOf("Landroid/os/Bundle;"),
)

private val moovitPlusActivityOnReadyFingerprint = Fingerprint(
    definingClass = "Lcom/moovit/app/plus/MoovitSubscriptionActivity;",
    name = "onCreate",
    returnType = "V",
    parameters = listOf("Landroid/os/Bundle;"),
)

private val moovitPlusHelpCenterMenuItemFingerprint = Fingerprint(
    definingClass = "Lcom/moovit/app/plus/MoovitPlusHelpCenterMenuItemFragment;",
    name = "onViewCreated",
    returnType = "V",
    parameters = listOf("Landroid/view/View;", "Landroid/os/Bundle;"),
)

private val moovitPlusMenuItemFingerprint = Fingerprint(
    definingClass = "Lcom/moovit/app/plus/MoovitSubscriptionMenuItemFragment;",
    name = "onViewCreated",
    returnType = "V",
    parameters = listOf("Landroid/view/View;", "Landroid/os/Bundle;"),
)

private val promoCellFragmentOnViewCreatedFingerprint = Fingerprint(
    definingClass = "Lcom/moovit/app/subscription/MoovitSubscriptionsPromoCellFragment;",
    name = "onViewCreated",
    returnType = "V",
    parameters = listOf("Landroid/view/View;", "Landroid/os/Bundle;"),
)

private val moovitPlusPackagePopupFingerprint = Fingerprint(
    definingClass = "Lcom/moovit/app/plus/popup/MoovitPlusPackagePopupFragment;",
    name = "onViewCreated",
    returnType = "V",
    parameters = listOf("Landroid/view/View;", "Landroid/os/Bundle;"),
)

// id/go_premium_button (0x7f0a0471) and android.view.View.GONE.
private const val GO_PREMIUM_BUTTON_ID = 2131362929L
private const val VIEW_GONE = 8L

private val myMoovitPlusGoPremiumCardFingerprint = Fingerprint(
    returnType = "Ljava/lang/Object;",
    parameters = listOf("L", "L"),
    strings = listOf(string("goPremiumCard", StringComparisonType.EQUALS)),
)

@Suppress("unused")
val moovitSuppressPaywallsPatch = bytecodePatch(
    name = "Suppress Paywalls",
    description = "Suppresses subscription paywalls, onboarding upgrade dialogs, and promotional cards.",
    default = true,
) {
    compatibleWith(COMPATIBILITY_MOOVIT)

    execute {
        var patched = 0

        // 1. Onboarding activity -> finish onboarding right after super.onCreate().
        // Returning before super.onCreate() raises SuperNotCalledException and kills the process.
        val onboardingInstructions = moovitPlusOnboardingActivityFingerprint.method.implementation!!.instructions.toList()
        val onboardingSuperIndex = onboardingInstructions.indexOfFirst { instruction ->
            instruction.opcode == Opcode.INVOKE_SUPER &&
                (instruction as? ReferenceInstruction)?.reference.toString()?.contains("->onCreate(Landroid/os/Bundle;)V") == true
        }
        check(onboardingSuperIndex >= 0) { "super.onCreate call not found in MoovitSubscriptionOnBoardingActivity.onCreate." }
        moovitPlusOnboardingActivityFingerprint.method.addInstructions(
            onboardingSuperIndex + 1,
            """
                invoke-direct {p0}, Lcom/moovit/app/plus/onboarding/MoovitSubscriptionOnBoardingActivity;->finishOnboarding()V
                return-void
            """.trimIndent(),
        )
        patched++

        // 2. MoovitSubscriptionActivity -> exit right after super.onCreate() (same reason as hook 1).
        val plusActivityInstructions = moovitPlusActivityOnReadyFingerprint.method.implementation!!.instructions.toList()
        val plusActivitySuperIndex = plusActivityInstructions.indexOfFirst { instruction ->
            instruction.opcode == Opcode.INVOKE_SUPER &&
                (instruction as? ReferenceInstruction)?.reference.toString()?.contains("->onCreate(Landroid/os/Bundle;)V") == true
        }
        check(plusActivitySuperIndex >= 0) { "super.onCreate call not found in MoovitSubscriptionActivity.onCreate." }
        moovitPlusActivityOnReadyFingerprint.method.addInstructions(
            plusActivitySuperIndex + 1,
            """
                invoke-virtual {p0}, Landroid/app/Activity;->finish()V
                return-void
            """.trimIndent(),
        )
        patched++

        // 3. Help center menu item -> suppress view setup
        moovitPlusHelpCenterMenuItemFingerprint.method.replaceWithReturnVoid()
        patched++

        // 4. Plus menu item -> set GONE
        moovitPlusMenuItemFingerprint.method.addInstructions(
            0,
            """
                const/16 v0, 0x8
                invoke-virtual {p1, v0}, Landroid/view/View;->setVisibility(I)V
                return-void
            """.trimIndent(),
        )
        patched++

        // 5. Promo cell -> set GONE
        promoCellFragmentOnViewCreatedFingerprint.method.addInstructions(
            0,
            """
                const/16 v0, 0x8
                invoke-virtual {p1, v0}, Landroid/view/View;->setVisibility(I)V
                return-void
            """.trimIndent(),
        )
        patched++

        // 6. Package popup -> dismiss dialog
        moovitPlusPackagePopupFingerprint.method.addInstructions(
            0,
            """
                invoke-virtual {p0}, Landroidx/fragment/app/i;->dismiss()V
                return-void
            """.trimIndent(),
        )
        patched++

        // 7. Go Premium card -> force GONE where the premium-promo branch makes the card VISIBLE.
        // The card renderer looks the CTA up by id/go_premium_button (0x7f0a0471) and then sets the
        // card view VISIBLE; retarget that literal register to the View.GONE register.
        val goPremiumInstructions = myMoovitPlusGoPremiumCardFingerprint.method.implementation!!.instructions.toList()

        val buttonIdIndex = goPremiumInstructions.indexOfFirst { instruction ->
            (instruction as? NarrowLiteralInstruction)?.narrowLiteral?.toLong() == GO_PREMIUM_BUTTON_ID
        }
        check(buttonIdIndex >= 0) { "go_premium_button resource id instruction not found." }

        val cardFieldOffset = goPremiumInstructions
            .drop(buttonIdIndex)
            .indexOfFirst { instruction ->
                instruction.opcode == Opcode.IGET_OBJECT &&
                    ((instruction as? ReferenceInstruction)?.reference as? FieldReference)?.type == "Landroid/view/View;"
            }
        check(cardFieldOffset >= 0) { "go_premium_card view field read not found after go_premium_button marker." }

        val cardFieldIndex = buttonIdIndex + cardFieldOffset
        val cardViewReg = (goPremiumInstructions.elementAt(cardFieldIndex) as OneRegisterInstruction).registerA

        val cardVisibilityIndex = (cardFieldIndex until goPremiumInstructions.size).firstOrNull { index ->
            val instruction = goPremiumInstructions.elementAt(index)
            instruction.opcode == Opcode.INVOKE_VIRTUAL &&
                (instruction as? ReferenceInstruction)?.reference.toString() == "Landroid/view/View;->setVisibility(I)V" &&
                (instruction as? FiveRegisterInstruction)?.registerC == cardViewReg
        } ?: throw PatchException("setVisibility invocation for the Go Premium card not found.")

        val goneConstIndex = goPremiumInstructions
            .subList(0, cardVisibilityIndex)
            .indexOfLast { instruction ->
                instruction is OneRegisterInstruction &&
                    (instruction as? NarrowLiteralInstruction)?.narrowLiteral?.toLong() == VIEW_GONE
            }
        if (goneConstIndex < 0) {
            throw PatchException("Could not locate register holding View.GONE (8) before the card setVisibility.")
        }
        val goneReg = (goPremiumInstructions.elementAt(goneConstIndex) as OneRegisterInstruction).registerA

        myMoovitPlusGoPremiumCardFingerprint.method.replaceInstruction(
            cardVisibilityIndex,
            "invoke-virtual {v$cardViewReg, v$goneReg}, Landroid/view/View;->setVisibility(I)V",
        )
        patched++

        println("[Suppress Paywalls] Applied $patched hooks -> Paywalls and upgrade dialogs suppressed.")
    }
}
