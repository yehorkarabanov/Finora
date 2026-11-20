package com.yehor.finora.ui.operations

import com.yehor.finora.ui.operations.EditorStage.AMOUNT
import com.yehor.finora.ui.operations.EditorStage.DETAILS
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class EditorTransitionsTest {
    @Test fun editDetailsBackCloses() = assertNull(stageOnBack(DETAILS, isEdit = true))

    @Test fun editAmountBackReturnsToDetails() = assertEquals(DETAILS, stageOnBack(AMOUNT, isEdit = true))

    @Test fun newAmountBackCloses() = assertNull(stageOnBack(AMOUNT, isEdit = false))

    @Test fun newDetailsBackReturnsToAmount() = assertEquals(AMOUNT, stageOnBack(DETAILS, isEdit = false))
}
