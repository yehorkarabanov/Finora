package com.yehor.finora.data.settings

import com.yehor.finora.R
import com.yehor.finora.domain.category.DefaultCategories
import org.junit.Assert.assertEquals
import org.junit.Test

class DefaultCategoryNamesKeysTest {

    @Test
    fun mapCoversExactlyTheSeedKeys() =
        assertEquals(DefaultCategories.allKeys.toSet(), DefaultCategoryNames.BY_KEY.keys)

    @Test
    fun everyKeyPointsAtItsNamedResource() = DefaultCategoryNames.BY_KEY.forEach { (key, res) ->
        assertEquals(key, R.string::class.java.getField("default_category_$key").getInt(null), res)
    }
}
