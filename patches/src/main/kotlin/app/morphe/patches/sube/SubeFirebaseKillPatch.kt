package app.morphe.patches.sube

import app.morphe.patcher.StringComparisonType
import app.morphe.patcher.patch.bytecodePatch
import app.morphe.patcher.patch.replaceStrings
import app.morphe.patcher.patch.resourcePatch
import app.morphe.patcher.string
import app.morphe.patches.shared.Constants.COMPATIBILITY_SUBE
import app.morphe.patches.shared.disableComponentsByName
import org.w3c.dom.Element

private val FIREBASE_MESSAGING_COMPONENTS = arrayOf(
    "com.google.firebase.messaging.FirebaseMessagingService",
    "com.google.firebase.iid.FirebaseInstanceIdReceiver",
)

// FirebaseInitProvider MUST remain enabled.
// Disabling FirebaseInitProvider causes a fatal startup crash during MainActivity initialization:
//   java.lang.RuntimeException: Unable to start activity ComponentInfo{com.sube.app/com.sube.app.MainActivity}:
//   java.lang.IllegalStateException: Default FirebaseApp is not initialized in this process com.sube.app. Make sure to call FirebaseApp.initializeApp(Context) first.
//   Caused by: FirebaseApp.getInstance (W6.e.e FirebaseApp.java:56) called from FirebaseCrashlytics (m7.f.a FirebaseCrashlytics.java:1) during MainActivity startup.
// FirebaseInitProvider is explicitly kept enabled so FirebaseApp initialization succeeds, while Firebase Cloud
// Messaging (FCM) background wakeups and push traffic are severed via disabled services/receivers.
@Suppress("unused")
val subeFirebaseKillManifestPatch = resourcePatch(
    name = "Cut Firebase Manifest",
    description = "Disables Firebase Cloud Messaging services and instance ID receivers in AndroidManifest.xml. Breaks push notifications and FCM background delivery.",
    default = false,
) {
    compatibleWith(COMPATIBILITY_SUBE)

    execute {
        val manifestFile = get("AndroidManifest.xml")
        if (!manifestFile.exists()) {
            println("[Cut Firebase Manifest] Skipped: AndroidManifest.xml not found.")
            return@execute
        }

        var disabledCount = 0
        document(manifestFile.absolutePath).use { doc ->
            val root = doc.documentElement
            val application = root.getElementsByTagName("application").item(0) as? Element
            if (application != null) {
                disabledCount = application.disableComponentsByName(*FIREBASE_MESSAGING_COMPONENTS)
            }
        }

        println("[Cut Firebase Manifest] Disabled $disabledCount Firebase messaging component(s).")
    }
}

private const val TARGET_HOST = "firebaseinstallations.googleapis.com"
private const val SINK_HOST = "0.0.0.0"

@Suppress("unused")
val subeFirebaseKillPatch = bytecodePatch(
    name = "Cut Firebase Entirely",
    description = "Rewrites the Firebase Installations API endpoint (firebaseinstallations.googleapis.com) to 0.0.0.0 in DEX bytecode across all classes, severing background FID registration and installation auth tokens. WARNING: Breaks push notifications (FCM) and cloud messaging.",
    default = false,
) {
    compatibleWith(COMPATIBILITY_SUBE)
    dependsOn(subeFirebaseKillManifestPatch)

    execute {
        val rewrittenStrings = replaceStrings(
            string(TARGET_HOST, StringComparisonType.CONTAINS) to SINK_HOST,
        )

        if (rewrittenStrings == 0) {
            error("[Cut Firebase Entirely] No Firebase installations endpoint literals found - failing closed.")
        }

        println("[Cut Firebase Entirely] Applied $rewrittenStrings endpoint rewrite(s) -> $TARGET_HOST redirected to $SINK_HOST.")
    }
}
