package com.yehor.finora.ui.navigation

import android.os.Bundle
import android.os.Parcel
import androidx.navigation3.runtime.NavBackStack
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.serialization.NavBackStackSerializer
import androidx.navigation3.runtime.serialization.NavKeySerializer
import androidx.savedstate.serialization.decodeFromSavedState
import androidx.savedstate.serialization.encodeToSavedState
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.yehor.finora.domain.guide.GuideTopic
import com.yehor.finora.domain.model.CategoryType
import com.yehor.finora.ui.analytics.StatsTab
import com.yehor.finora.ui.operations.EditorMode
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Every key type through the path `rememberNavBackStack` saves a history on: `NavBackStackSerializer`
 * over `NavKeySerializer` into a SavedState Bundle, then through a Parcel as the system stores it.
 */
@RunWith(AndroidJUnit4::class)
class NavKeyBundleTest {

    private val serializer = NavBackStackSerializer(NavKeySerializer<NavKey>())

    @Test
    fun everyKeyTypeSurvivesTheBundleRoundTrip() {
        val keys: List<FinoraRoute> = listOf(
            DashboardRoute,
            TransactionsRoute,
            AccountsRoute,
            StatisticsRoute,
            TransactionsPreset("filter"),
            StatisticsPreset(StatsTab.TAGS, tagId = 2, period = "MONTH|2026-11"),
            TransactionNew(EditorMode.TRANSFER, duplicateOf = 3, sourceAccountId = 7, eventId = 11),
            TransactionEdit(4, EditorMode.TRANSFER),
            AccountNew,
            AccountDetail(5),
            AccountEdit(5),
            AccountAnalytics(5, period = "MONTH|2026-11"),
            Guide,
            GuideChapterRoute(GuideTopic.DEBTS),
            Categories,
            CategoryNew(CategoryType.INCOME, parentId = 8, returnResult = true),
            CategoryEdit(9),
            Tags,
            Recurring,
            RecurringNew,
            RecurringDetail(10),
            RecurringEdit(10),
            Events,
            EventNew,
            EventEdit(11),
            EventDetail(11),
            EventPurchaseForm(11, purchaseId = 12),
            EventSplit(11, purchaseId = 12, ai = true),
            Settings,
            PaymentSuggestions,
            Data,
            DataCsv("filter"),
        )
        // The sealed serializer lists every concrete key: a new key without an instance above fails here.
        val sealedKeys = FinoraRoute.serializer().descriptor.getElementDescriptor(1).elementsCount
        assertEquals(sealedKeys, keys.map { it::class }.toSet().size)

        val stack = NavBackStack<NavKey>(*keys.toTypedArray())
        val restored = decodeFromSavedState(serializer, parcelled(encodeToSavedState(serializer, stack)))

        assertEquals(keys, restored.toList())
    }

    private fun parcelled(bundle: Bundle): Bundle {
        val parcel = Parcel.obtain()
        try {
            parcel.writeBundle(bundle)
            parcel.setDataPosition(0)
            return requireNotNull(parcel.readBundle(javaClass.classLoader))
        } finally {
            parcel.recycle()
        }
    }
}
