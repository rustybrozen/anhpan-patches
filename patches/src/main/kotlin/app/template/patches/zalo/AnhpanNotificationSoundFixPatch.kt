package app.template.patches.zalo

import app.morphe.patcher.Fingerprint
import app.morphe.patcher.extensions.InstructionExtensions.replaceInstruction
import app.morphe.patcher.patch.bytecodePatch
import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction21t
import com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction


private const val EXPECTED_SOUND_FIELD = "Lgct;->a:Z"
private const val CLEAR_SOUND_HELPER =
    "Llbu;->y(Landroid/app/NotificationChannel;Landroid/media/AudioAttributes;)V"


internal object NotificationChannelCreateFingerprint : Fingerprint(
    definingClass = "Lmbu;",
    name = "a",
    returnType = "Ljava/lang/Object;",
    parameters = emptyList(),
)


@Suppress("unused")
val anhpanNotificationSoundFixPatch = bytecodePatch(
    name = "Fix notification sound reset",
    description = "Fixes an inverted sound check in Zalo that resets notification channel sound to None.",
    default = true,
) {
    compatibleWith(zaloCompatibility)

    execute {
        check(NotificationChannelCreateFingerprint.matchAll(1..1).size == 1)
        val method = NotificationChannelCreateFingerprint.method
        val instructions = method.implementation!!.instructions

        val branchIndices = buildList {
            for (i in 0 until instructions.lastIndex) {
                val read = instructions[i]
                if (read.opcode != Opcode.IGET_BOOLEAN) continue
                if ((read as? ReferenceInstruction)?.reference?.toString() != EXPECTED_SOUND_FIELD) continue

                val branch = instructions[i + 1]
                if (branch.opcode != Opcode.IF_EQZ) continue

                val hasClearSoundCall = (i + 2..minOf(i + 5, instructions.lastIndex)).any { j ->
                    instructions[j].opcode == Opcode.INVOKE_STATIC &&
                        (instructions[j] as? ReferenceInstruction)?.reference?.toString() == CLEAR_SOUND_HELPER
                }
                if (hasClearSoundCall) add(i + 1)
            }
        }

        check(branchIndices.size == 2) {
            "Expected 2 inverted notification sound branches in Lmbu;->a(), found ${branchIndices.size}"
        }

        for (branchIndex in branchIndices) {
            val branch = instructions[branchIndex] as BuilderInstruction21t
            method.replaceInstruction(
                branchIndex,
                BuilderInstruction21t(Opcode.IF_NEZ, branch.registerA, branch.target),
            )
        }
    }
}
