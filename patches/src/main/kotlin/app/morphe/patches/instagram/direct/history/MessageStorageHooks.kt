package app.morphe.patches.instagram.direct.history

import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.patch.PatchException
import app.morphe.patcher.patch.classDefByOrNull
import app.morphe.patcher.patch.mutableClassDefBy
import app.morphe.patcher.patch.packageMetadata
import app.morphe.patches.instagram.misc.extension.EXTENSION_PACKAGE
import com.android.tools.smali.dexlib2.AccessFlags
import com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction
import com.android.tools.smali.dexlib2.iface.reference.FieldReference

internal fun installMessageStorage460() {
    if (packageMetadata.versionCode.toString() != "386614099") return
    val observer = classDefByOrNull("LX/03IF;")
        ?: throw PatchException("Message storage: Instagram 460 observer missing")
    val key = "Lcom/instagram/model/direct/DirectThreadKey;"
    val signatures = mapOf(
        "FR1" to listOf("LX/02Gy;", key, "Ljava/lang/Long;", "Z"),
        "FR2" to listOf(key, "Ljava/lang/Long;", "Ljava/lang/String;", "Z"),
        "FR3" to listOf("LX/02Gy;", "LX/0JhP;", key, "Z"),
    )
    if (observer.interfaces.none { it == "LX/0JfR;" } || observer.fields.none {
            it.name == "A00" && it.type == "Lcom/instagram/common/session/UserSession;" && AccessFlags.PUBLIC.isSet(it.accessFlags)
        }) throw PatchException("Message storage: Instagram 460 session shape changed")
    val methods = signatures.mapValues { (name, params) ->
        observer.methods.singleOrNull { it.name == name && it.parameterTypes.map(Any::toString) == params && it.returnType == "V" }
            ?: throw PatchException("Message storage: missing Instagram 460 $name callback")
    }
    for (name in listOf("FR1", "FR2")) {
        if (methods.getValue(name).implementation!!.instructions.none {
                val field = (it as? ReferenceInstruction)?.reference as? FieldReference
                field?.definingClass == "LX/06Y1;" && field.name == "A05"
            }) throw PatchException("Message storage: callback $name is not the 460 removal route")
    }
    val helper = "$EXTENSION_PACKAGE/direct/MessageStorage;"
    val available = mutableClassDefBy(helper).methods.single { it.name == "available" && it.parameterTypes.isEmpty() }
    if (available.implementation!!.registerCount < 1) throw PatchException("Message storage: no availability register")
    val edited = mutableClassDefBy(observer).methods
    for ((name, original) in methods) {
        val method = edited.single { it.name == name && it.parameterTypes == original.parameterTypes }
        val call = when (name) {
            "FR1" -> "invoke-static/range {p0 .. p2}, ${helper}->removed(Ljava/lang/Object;Ljava/lang/Object;Ljava/lang/Object;)V"
            "FR2" -> "invoke-static/range {p0 .. p3}, ${helper}->removedId(Ljava/lang/Object;Ljava/lang/Object;Ljava/lang/Object;Ljava/lang/String;)V"
            else -> "invoke-static/range {p0 .. p3}, ${helper}->received(Ljava/lang/Object;Ljava/lang/Object;Ljava/lang/Object;Ljava/lang/Object;)V"
        }
        method.addInstructions(0, call)
    }
    available.addInstructions(0, "const/4 v0, 0x1\nreturn v0")
    println("Installed SHAIGRAM message storage on three Instagram 460 sync callbacks")
}
