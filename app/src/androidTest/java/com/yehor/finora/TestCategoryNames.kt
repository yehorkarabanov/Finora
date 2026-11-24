package com.yehor.finora

import androidx.test.platform.app.InstrumentationRegistry
import com.yehor.finora.data.settings.AppLocaleController
import com.yehor.finora.data.settings.DefaultCategoryNames

/** A real [DefaultCategoryNames] built on the instrumentation target context, for repository tests. */
fun testDefaultCategoryNames(
    controller: AppLocaleController = AppLocaleController(InstrumentationRegistry.getInstrumentation().targetContext),
): DefaultCategoryNames {
    val context = InstrumentationRegistry.getInstrumentation().targetContext
    return DefaultCategoryNames(context, controller)
}
