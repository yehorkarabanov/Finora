package com.yehor.finora.designsystem.component.list

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.unit.Density
import org.junit.Assert.assertEquals
import org.junit.Test

class SliceShapeTest {
    private fun RoundedCornerShape.px() =
        listOf(topStart, topEnd, bottomEnd, bottomStart).map { it.toPx(Size(200f, 200f), Density(1f)) }

    @Test
    fun `single slice is fully rounded`() =
        assertEquals(listOf(22f, 22f, 22f, 22f), sliceShape(0, 1).px())

    @Test
    fun `first slice rounds only the top`() =
        assertEquals(listOf(22f, 22f, 4f, 4f), sliceShape(0, 3).px())

    @Test
    fun `middle slice uses inner corners`() =
        assertEquals(listOf(4f, 4f, 4f, 4f), sliceShape(1, 3).px())

    @Test
    fun `last slice rounds only the bottom`() =
        assertEquals(listOf(4f, 4f, 22f, 22f), sliceShape(2, 3).px())
}
