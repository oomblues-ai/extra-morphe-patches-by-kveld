package app.morphe.patches.stride

import app.morphe.patcher.Fingerprint
import app.morphe.patcher.extensions.InstructionExtensions.replaceInstructions
import app.morphe.patcher.patch.PatchException
import app.morphe.patcher.patch.patch
import app.morphe.patches.shared.Constants

@Suppress("unused")
val strideOfflineLicensePatch = patch(
    name = "Offline License Validator",
    description = "Lets license activation and background checks succeed offline without contacting the license server.",
    default = true,
) {
    compatibleWith(Constants.COMPATIBILITY_STRIDE)

    execute {
        // The endpoint literal is decoded at runtime, so the client is anchored on the
        // request markers it still carries as plain strings.
        val workerFingerprint = Fingerprint(
            parameters = listOf("Ljava/lang/String;", "Ljava/lang/String;"),
            strings = listOf("Stride-Android", "application/json"),
        )
        val netMethod = workerFingerprint.methodOrNull
            ?: throw PatchException("Could not locate Stride entitlement verification routine")

        val definingClass = netMethod.definingClass
        val pairClass = netMethod.returnType

        // Intercept outbound HTTP call so activations succeed offline without network
        netMethod.replaceInstructions(
            0,
            """
                const/16 v0, 0xc8
                invoke-static {v0}, Ljava/lang/Integer;->valueOf(I)Ljava/lang/Integer;
                move-result-object v0
                new-instance v1, Lorg/json/JSONObject;
                const-string v2, "{\"token\":\"stride_offline_token\"}"
                invoke-direct {v1, v2}, Lorg/json/JSONObject;-><init>(Ljava/lang/String;)V
                new-instance v2, $pairClass
                invoke-direct {v2, v0, v1}, $pairClass-><init>(Ljava/lang/Object;Ljava/lang/Object;)V
                return-object v2
            """,
        )

        // Intercept cryptographic token verifier in the same class
        // The signature algorithm name is decoded at runtime too; the P1363 error literal
        // is unique to the verifier in this build.
        val tokenVerifyFingerprint = Fingerprint(
            strings = listOf("expected 64-byte P1363 signature"),
        )
        val tokenVerifyMethod = tokenVerifyFingerprint.methodOrNull
            ?: throw PatchException("Could not locate token verification method in $definingClass")

        val resultClass = tokenVerifyMethod.returnType
        tokenVerifyMethod.replaceInstructions(
            0,
            """
                new-instance v0, $resultClass
                const-string v1, "stride_offline_token"
                const-wide v2, 0x5f5e0fffeeL
                const-wide v4, 0x5f5e0fffeeL
                invoke-direct/range {v0 .. v5}, $resultClass-><init>(Ljava/lang/String;JJ)V
                return-object v0
            """,
        )

        println("[Offline License Validator] Patched HTTP client and ECDSA verifier in $definingClass")
    }
}
