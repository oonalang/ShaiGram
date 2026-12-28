package app.morphe.patches.instagram.misc

import app.morphe.patcher.patch.resourcePatch
import app.morphe.patches.shared.compat.AppCompatibilities
import org.w3c.dom.Element

@Suppress("unused")
val floatingWindowsPatch = resourcePatch(
    name = "Resizable windows",
    description = "Allow Android split screen and floating windows where the device supports them.",
    default = false,
) {
    compatibleWith(*AppCompatibilities.instagram())
    execute {
        document("AndroidManifest.xml").use { manifest ->
            val application = manifest.getElementsByTagName("application").item(0) as Element
            application.setAttribute("android:resizeableActivity", "true")
            val activities = application.getElementsByTagName("activity")
            for (index in 0 until activities.length) {
                val activity = activities.item(index) as Element
                val actions = activity.getElementsByTagName("action")
                if ((0 until actions.length).any {
                        (actions.item(it) as Element).getAttribute("android:name") == "android.intent.action.MAIN"
                    } || activity.getAttribute("android:name").endsWith(".MainActivity")) {
                    activity.setAttribute("android:resizeableActivity", "true")
                }
            }
        }
    }
}
