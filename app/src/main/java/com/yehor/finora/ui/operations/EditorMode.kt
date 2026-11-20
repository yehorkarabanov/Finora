package com.yehor.finora.ui.operations

import androidx.annotation.Keep

/**
 * The three tabs of the unified transaction editor; the `kind` of the editor's navigation keys.
 * Kept so its serializer survives minification.
 */
@Keep
enum class EditorMode {
    EXPENSE,
    INCOME,
    TRANSFER,
}
