package app.morphe.patches.capcut

import app.morphe.patcher.Fingerprint
import app.morphe.patcher.StringComparisonType
import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.extensions.InstructionExtensions.removeInstructions
import app.morphe.patcher.patch.bytecodePatch
import app.morphe.patcher.string
import app.morphe.patches.shared.Constants
import app.morphe.patches.shared.clearTryBlocks
import app.morphe.patches.shared.ensureRegisterCount
import app.morphe.patches.shared.replaceWithReturnBoolean
import app.morphe.patches.shared.replaceWithReturnVoid
import app.morphe.patches.shared.sharedExtensionPatch
import com.android.tools.smali.dexlib2.AccessFlags

private object AppUtilsGetSignatureFingerprint : Fingerprint(
    definingClass = "Lcom/lm/components/utils/AppUtils;",
    name = "a",
    accessFlags = listOf(AccessFlags.PUBLIC, AccessFlags.STATIC),
    returnType = "Ljava/lang/String;",
    parameters = listOf(),
)

private object JniToastShowApkErrorFingerprint : Fingerprint(
    definingClass = "Lcom/xt/retouch/baseui/JniToast;",
    name = "showApkError",
    accessFlags = listOf(AccessFlags.PUBLIC, AccessFlags.STATIC),
    returnType = "V",
    parameters = listOf("Landroid/content/Context;"),
)

private object InjectSignatureBlFingerprint : Fingerprint(
    definingClass = "Lcom/xt/retouch/painter/PainterSdkImpl\$injectSignatureBl\$1;",
    name = "invoke",
    accessFlags = listOf(AccessFlags.PUBLIC, AccessFlags.FINAL),
    returnType = "Ljava/lang/Object;",
    parameters = listOf("Ljava/lang/Object;"),
)

private object PainterInitReportFingerprint : Fingerprint(
    definingClass = "Lcom/xt/retouch/painter/PainterSdkImpl\$init\$2;",
    name = "invokeSuspend",
    accessFlags = listOf(AccessFlags.PUBLIC, AccessFlags.FINAL),
    returnType = "Ljava/lang/Object;",
    parameters = listOf("Ljava/lang/Object;"),
)

private object GodzillaGateFingerprint : Fingerprint(
    definingClass = "Lcom/vega/launcher/godzilla/GodzillaHookedTagManager;",
    name = "a",
    accessFlags = listOf(AccessFlags.PUBLIC, AccessFlags.STATIC),
    returnType = "Z",
    parameters = listOf(),
)

private object CrackingVerdictPersistFingerprint : Fingerprint(
    definingClass = "Lcom/vega/launcher/network/interceptors/CrackingInterceptor;",
    name = "c",
    accessFlags = listOf(AccessFlags.PUBLIC, AccessFlags.FINAL),
    returnType = "V",
    parameters = listOf("I"),
    strings = listOf(
        string("isCracking", StringComparisonType.EQUALS),
        string("crackCode", StringComparisonType.EQUALS),
    ),
)

private object CrackingDialogRenderFingerprint : Fingerprint(
    definingClass = "Lcom/vega/launcher/network/interceptors/CrackingInterceptor\$showGlobalSecurityDialog\$1;",
    name = "invoke",
    accessFlags = listOf(AccessFlags.PUBLIC, AccessFlags.FINAL),
    returnType = "Ljava/lang/Object;",
    parameters = listOf(),
    strings = listOf(string("lynx_overlay_id", StringComparisonType.EQUALS)),
)

private object TemplateFeedCrackingInterceptFingerprint : Fingerprint(
    definingClass = "Lcom/xt/retouch/applauncher/core/interceptor/CrackingInterceptor;",
    name = "intercept",
    accessFlags = listOf(AccessFlags.PUBLIC, AccessFlags.FINAL),
    returnType = "Lcom/bytedance/retrofit2/SsResponse;",
    parameters = listOf("Lcom/bytedance/retrofit2/intercept/Interceptor${'$'}Chain;"),
)

private object PglSignatureCheckFingerprint : Fingerprint(
    definingClass = "Lcom/pgl/ssdk/t;",
    name = "g",
    accessFlags = listOf(AccessFlags.PUBLIC, AccessFlags.STATIC),
    returnType = "Z",
    parameters = listOf(),
)

private object PglSignatureValidateFingerprint : Fingerprint(
    definingClass = "Lcom/pgl/ssdk/t;",
    name = "d",
    accessFlags = listOf(AccessFlags.PUBLIC, AccessFlags.STATIC),
    returnType = "V",
    parameters = listOf(),
)

private object VersionUpdateGateFingerprint : Fingerprint(
    definingClass = "Lcom/vega/main/update/VersionUpdateService;",
    name = "a",
    accessFlags = listOf(AccessFlags.PUBLIC, AccessFlags.FINAL),
    returnType = "Z",
    parameters = listOf(),
)

private object ScaffoldApplicationOnCreateFingerprint : Fingerprint(
    definingClass = "Lcom/vega/launcher/ScaffoldApplication;",
    name = "onCreate",
    returnType = "V",
    parameters = listOf(),
)

private object PglSignatureReportFingerprint : Fingerprint(
    definingClass = "Lcom/pgl/ssdk/t;",
    name = "f",
    returnType = "Ljava/lang/String;",
    parameters = listOf(),
)

@Suppress("unused")
val capcutBypassSignaturePatch = bytecodePatch(
    name = "Bypass Signature Check",
    description = "Spoofs the official APK signature (SHA-256) for tamper telemetry, drops the server-driven signature blacklist, silences the abnormal-source toast, and disables the Godzilla inject-detect gate so re-signed builds are not blocked.",
    default = true,
) {
    compatibleWith(Constants.COMPATIBILITY_CAPCUT)
    dependsOn(sharedExtensionPatch)

    execute {
        var patched = 0

        val scaffoldOnCreateMethod = ScaffoldApplicationOnCreateFingerprint.methodOrNull
            ?: error("[CapCut Signature Report] ScaffoldApplication.onCreate fingerprint did not resolve.")
        scaffoldOnCreateMethod.addInstructions(
            0,
            "invoke-static/range {p0 .. p0}, Lcom/kveld9/morphe/extra/extension/CapcutSignatureSpoof;->init(Landroid/content/Context;)V",
        )
        patched++

        val pglReportMethod = PglSignatureReportFingerprint.methodOrNull
            ?: error("[CapCut Signature Report] com.pgl.ssdk.t;->f() fingerprint did not resolve.")
        pglReportMethod.clearTryBlocks()
        pglReportMethod.ensureRegisterCount(1)
        pglReportMethod.removeInstructions(0, pglReportMethod.implementation?.instructions?.count() ?: 0)
        pglReportMethod.addInstructions(
            0,
            """
                const-string v0, "52:CD:57:3E:F0:AA:FF:4C:18:8A:72:6D:37:40:1A:73:DF:7E:B0:6D"
                return-object v0
            """.trimIndent(),
        )
        patched++

        AppUtilsGetSignatureFingerprint.method.addInstructions(
            0,
            """
                const-string v0, "6F:33:FD:44:6F:6E:83:A7:67:D4:FF:F9:C1:9C:EC:F7:60:59:81:4E:A6:A7:EA:71:DF:1D:0D:EF:2D:75:DB:31"
                return-object v0
            """,
        )
        patched++

        JniToastShowApkErrorFingerprint.method.replaceWithReturnVoid()
        patched++

        InjectSignatureBlFingerprint.method.addInstructions(
            0,
            """
                sget-object v0, Lkotlin/Unit;->INSTANCE:Lkotlin/Unit;
                return-object v0
            """,
        )
        patched++

        PainterInitReportFingerprint.method.addInstructions(
            0,
            """
                sget-object v0, Lkotlin/Unit;->INSTANCE:Lkotlin/Unit;
                return-object v0
            """,
        )
        patched++

        GodzillaGateFingerprint.method.replaceWithReturnBoolean(false)
        patched++

        CrackingVerdictPersistFingerprint.method.replaceWithReturnVoid()
        patched++

        CrackingDialogRenderFingerprint.method.addInstructions(
            0,
            """
                sget-object v0, Lkotlin/Unit;->INSTANCE:Lkotlin/Unit;
                return-object v0
            """,
        )
        patched++

        TemplateFeedCrackingInterceptFingerprint.method.addInstructions(
            0,
            """
                invoke-interface {p1}, Lcom/bytedance/retrofit2/intercept/Interceptor${'$'}Chain;->request()Lcom/bytedance/retrofit2/client/Request;
                move-result-object v0
                invoke-interface {p1, v0}, Lcom/bytedance/retrofit2/intercept/Interceptor${'$'}Chain;->proceed(Lcom/bytedance/retrofit2/client/Request;)Lcom/bytedance/retrofit2/SsResponse;
                move-result-object v0
                return-object v0
            """,
        )
        patched++

        PglSignatureCheckFingerprint.method.replaceWithReturnBoolean(false)
        patched++

        PglSignatureValidateFingerprint.method.replaceWithReturnVoid()
        patched++

        VersionUpdateGateFingerprint.method.replaceWithReturnBoolean(false)
        patched++

        println("[Bypass Signature Check] Applied $patched hooks -> Official signing certificate reporting spoofed in PackageManager and ServiceManager, PGL signature reporting spoofed, APK signature spoofed to official, tamper gates disabled, cracking verdict persistence and security dialog render stubbed, template-feed cracking interceptor neutralized, PGL signature verification stubbed, startup version update dialog never rendered.")
    }
}
