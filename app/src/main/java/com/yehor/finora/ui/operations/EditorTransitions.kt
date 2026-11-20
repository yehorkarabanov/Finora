package com.yehor.finora.ui.operations

/**
 * Where Back goes from [stage]; `null` means the entry closes.
 * A new entry starts on the keypad, so Back from the keypad closes it and from details returns to the keypad.
 * An existing entry starts on details, so Back from details closes it and from the keypad returns to details.
 */
fun stageOnBack(stage: EditorStage, isEdit: Boolean): EditorStage? = when (stage) {
    EditorStage.AMOUNT -> if (isEdit) EditorStage.DETAILS else null
    EditorStage.DETAILS -> if (isEdit) null else EditorStage.AMOUNT
}
