package app.morphe.patches.instagram.misc

import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.patch.*
import app.morphe.patcher.util.proxy.mutableTypes.MutableMethod.Companion.toMutable
import app.morphe.patches.instagram.misc.extension.EXTENSION_PACKAGE
import app.morphe.patches.instagram.misc.extension.instagramExtensionPatch
import app.morphe.patches.shared.compat.AppCompatibilities
import com.android.tools.smali.dexlib2.AccessFlags
import com.android.tools.smali.dexlib2.immutable.ImmutableMethod
import com.android.tools.smali.dexlib2.immutable.ImmutableMethodImplementation
import com.android.tools.smali.dexlib2.immutable.ImmutableMethodParameter
import org.w3c.dom.Document
import org.w3c.dom.Element

internal fun configureFloatingWindows(manifest: Document) {
    val application = manifest.getElementsByTagName("application").item(0) as Element
    val pkg = manifest.documentElement.getAttribute("package")
    fun full(name: String) = when {
        name.startsWith(".") -> pkg + name
        '.' !in name -> "$pkg.$name"
        else -> name
    }
    val nodes = application.getElementsByTagName("*")
    val components = (0 until nodes.length).map { nodes.item(it) }.filterIsInstance<Element>()
        .filter { it.tagName == "activity" || it.tagName == "activity-alias" }
    val targets = components.filter { component ->
        val actions = component.getElementsByTagName("action")
        (0 until actions.length).any { (actions.item(it) as Element).getAttribute("android:name") == "android.intent.action.MAIN" }
    }.map { full(it.getAttribute(if (it.tagName == "activity-alias") "android:targetActivity" else "android:name")) }.toSet()
    if (targets.isEmpty()) throw PatchException("Resizable windows: no launcher activity")
    val activities = components.filter { it.tagName == "activity" && full(it.getAttribute("android:name")) in targets }
    if (activities.size != targets.size) throw PatchException("Resizable windows: unresolved launcher alias")
    application.setAttribute("android:resizeableActivity", "true")
    for (activity in activities) {
        activity.setAttribute("android:resizeableActivity", "true")
        activity.setAttribute("android:screenOrientation", "unspecified")
    }
    val children = application.childNodes
    val existing = (0 until children.length).map { children.item(it) }.filterIsInstance<Element>()
        .filter { it.tagName == "meta-data" && it.getAttribute("android:name") == "android.supports_size_changes" }
    val metadata = existing.ifEmpty { listOf(manifest.createElement("meta-data").also {
        it.setAttribute("android:name", "android.supports_size_changes")
        application.appendChild(it)
    }) }
    metadata.forEach { it.removeAttribute("android:resource"); it.setAttribute("android:value", "true") }
}

private val floatingWindowBehaviorPatch = patch {
    dependsOn(instagramExtensionPatch)
    execute {
        val type = "Lcom/instagram/mainactivity/InstagramMainActivity;"
        val root = mutableClassDefBy(type)
        val helper = "$EXTENSION_PACKAGE/misc/WindowSizing;"
        val setter = root.methods.singleOrNull { it.name == "setRequestedOrientation" && it.parameterTypes.map(Any::toString) == listOf("I") }
        if (setter != null) setter.addInstructions(0, "invoke-static {p0, p1}, ${helper}->requested(Landroid/app/Activity;I)I\nmove-result p1")
        else {
            var parent = root.superclass
            while (parent != null && parent != "Landroid/app/Activity;") {
                val definition = classDefByOrNull(parent) ?: throw PatchException("Resizable windows: missing activity parent $parent")
                if (definition.methods.any { it.name == "setRequestedOrientation" && AccessFlags.FINAL.isSet(it.accessFlags) })
                    throw PatchException("Resizable windows: orientation setter is final")
                parent = definition.superclass
            }
            root.methods.add(ImmutableMethod(type, "setRequestedOrientation", listOf(ImmutableMethodParameter("I", null, null)), "V",
                AccessFlags.PUBLIC.value, null, null, ImmutableMethodImplementation(2, emptyList(), null, null)).toMutable().apply {
                addInstructions(0, """
                    invoke-static {p0, p1}, ${helper}->requested(Landroid/app/Activity;I)I
                    move-result p1
                    invoke-super {p0, p1}, ${root.superclass}->setRequestedOrientation(I)V
                    return-void
                """.trimIndent())
            })
        }
        val callbacks = mutableClassDefBy("Landroidx/activity/ComponentActivity;").methods.filter {
            it.name == "onMultiWindowModeChanged" && it.parameterTypes.firstOrNull()?.toString() == "Z" && it.returnType == "V"
        }
        if (callbacks.size != 2) throw PatchException("Resizable windows: window callbacks changed")
        callbacks.forEach { it.addInstructions(0, "invoke-static/range {p0 .. p1}, ${helper}->changed(Landroid/app/Activity;Z)V") }
        println("Installed SHAIGRAM window orientation handling")
    }
}

@Suppress("unused")
val floatingWindowsPatch = resourcePatch(
    name = "Resizable windows",
    description = "Allow Android split screen and floating windows where the device supports them.",
    default = false,
) {
    dependsOn(floatingWindowBehaviorPatch)
    compatibleWith(*AppCompatibilities.instagram())
    execute { document("AndroidManifest.xml").use { configureFloatingWindows(it) } }
}
