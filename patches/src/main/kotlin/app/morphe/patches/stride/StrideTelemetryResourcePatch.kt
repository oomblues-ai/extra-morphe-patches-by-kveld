package app.morphe.patches.stride

import app.morphe.patcher.patch.resourcePatch
import app.morphe.patches.shared.Constants
import org.w3c.dom.Document
import org.w3c.dom.Element

private val FIREBASE_PROVIDERS = setOf(
    "com.google.firebase.provider.FirebaseInitProvider",
)

private val FIREBASE_SERVICES = setOf(
    "com.google.firebase.components.ComponentDiscoveryService",
    "com.google.firebase.sessions.SessionLifecycleService",
    "com.google.android.gms.measurement.AppMeasurementService",
    "com.google.android.gms.measurement.AppMeasurementJobService",
    "com.google.android.datatransport.runtime.backends.TransportBackendDiscovery",
    "com.google.android.datatransport.runtime.scheduling.jobscheduling.JobInfoSchedulerService",
)

private val FIREBASE_RECEIVERS = setOf(
    "com.google.android.gms.measurement.AppMeasurementReceiver",
    "com.google.android.datatransport.runtime.scheduling.jobscheduling.AlarmManagerSchedulerBroadcastReceiver",
)

private val TRACKING_PERMISSIONS = setOf(
    "com.google.android.gms.permission.AD_ID",
    "android.permission.ACCESS_ADSERVICES_ATTRIBUTION",
    "android.permission.ACCESS_ADSERVICES_AD_ID",
    "android.permission.ACCESS_ADSERVICES_CUSTOM_AUDIENCE",
    "android.permission.ACCESS_ADSERVICES_TOPICS",
    "com.google.android.finsky.permission.BIND_GET_INSTALL_REFERRER_SERVICE",
)

private val COLLECTION_OPT_OUT_FLAGS = mapOf(
    "firebase_analytics_collection_enabled" to "false",
    "firebase_crashlytics_collection_enabled" to "false",
    "google_analytics_adid_collection_enabled" to "false",
)

@Suppress("unused")
val strideTelemetryResourcePatch = resourcePatch(
    name = "Remove Firebase Tracking (Setup)",
    description = "Removes Firebase components, ad identifiers and tracking permissions from the manifest.",
    default = false,
) {
    compatibleWith(Constants.COMPATIBILITY_STRIDE)

    execute {
        val manifestFile = get("AndroidManifest.xml")
        if (!manifestFile.exists()) {
            error("[Remove Firebase Tracking] AndroidManifest.xml not found.")
        }

        var removedPermissions = 0
        var disabledComponents = 0
        var injectedFlags = 0

        document(manifestFile.absolutePath).use { doc ->
            val application = doc.getElementsByTagName("application").item(0) as? Element
                ?: error("[Remove Firebase Tracking] <application> element not found.")

            val permissionsToRemove = mutableListOf<Element>()
            for (tagName in listOf("uses-permission", "uses-permission-sdk-23")) {
                val nodes = doc.getElementsByTagName(tagName)
                for (index in 0 until nodes.length) {
                    val element = nodes.item(index) as? Element ?: continue
                    if (element.getAttribute("android:name") in TRACKING_PERMISSIONS) {
                        permissionsToRemove.add(element)
                    }
                }
            }
            permissionsToRemove.forEach { permission ->
                permission.parentNode?.removeChild(permission)
                removedPermissions++
            }

            val componentGroups = listOf(
                "provider" to FIREBASE_PROVIDERS,
                "service" to FIREBASE_SERVICES,
                "receiver" to FIREBASE_RECEIVERS,
            )
            for ((tagName, names) in componentGroups) {
                val nodes = doc.getElementsByTagName(tagName)
                for (index in 0 until nodes.length) {
                    val element = nodes.item(index) as? Element ?: continue
                    if (element.getAttribute("android:name") in names) {
                        element.setAttribute("android:enabled", "false")
                        disabledComponents++
                    }
                }
            }

            for ((name, value) in COLLECTION_OPT_OUT_FLAGS) {
                if (hasMetaData(doc, name)) continue
                val metaData = doc.createElement("meta-data")
                metaData.setAttribute("android:name", name)
                metaData.setAttribute("android:value", value)
                application.appendChild(metaData)
                injectedFlags++
            }
        }

        println(
            "[Remove Firebase Tracking] Stripped $removedPermissions permission(s), " +
                "disabled $disabledComponents component(s) and injected $injectedFlags opt-out flag(s).",
        )
    }
}

private fun hasMetaData(doc: Document, name: String): Boolean {
    val nodes = doc.getElementsByTagName("meta-data")
    for (index in 0 until nodes.length) {
        val element = nodes.item(index) as? Element ?: continue
        if (element.getAttribute("android:name") == name) return true
    }
    return false
}
