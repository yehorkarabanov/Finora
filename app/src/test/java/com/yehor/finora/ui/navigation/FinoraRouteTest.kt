package com.yehor.finora.ui.navigation

import com.yehor.finora.domain.guide.GuideTopic
import com.yehor.finora.domain.model.CategoryType
import com.yehor.finora.domain.operation.FilterCodec
import com.yehor.finora.domain.operation.FilterScope
import com.yehor.finora.domain.operation.TransactionFilter
import com.yehor.finora.ui.analytics.StatsTab
import com.yehor.finora.ui.operations.EditorMode
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.PolymorphicSerializer
import kotlinx.serialization.json.Json
import kotlinx.serialization.modules.SerializersModule
import kotlinx.serialization.modules.polymorphic
import kotlinx.serialization.modules.subclassesOfSealed
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FinoraRouteTest {

    /** One instance of each key type, with non-default arguments where a key has any. */
    private val allKeys: List<FinoraRoute> = listOf(
        DashboardRoute,
        TransactionsRoute,
        AccountsRoute,
        StatisticsRoute,
        TransactionsPreset(FilterCodec.encode(TransactionFilter(accountIds = setOf(4)))),
        StatisticsPreset(StatsTab.TAGS, tagId = 2, period = "MONTH|2026-11"),
        TransactionNew(EditorMode.TRANSFER, duplicateOf = 3, sourceAccountId = 7, eventId = 4),
        TransactionEdit(9, EditorMode.INCOME),
        AccountNew,
        AccountDetail(5),
        AccountEdit(5),
        AccountAnalytics(5, period = "YEAR|2026"),
        Guide,
        GuideChapterRoute(GuideTopic.DEBTS),
        Categories,
        CategoryNew(CategoryType.INCOME, parentId = 8, returnResult = true),
        CategoryEdit(8),
        Tags,
        Recurring,
        RecurringNew,
        RecurringDetail(6),
        RecurringEdit(6),
        Events,
        EventNew,
        EventEdit(4),
        EventDetail(4),
        EventPurchaseForm(4, purchaseId = 5),
        EventSplit(4, purchaseId = 5, ai = true),
        Settings,
        PaymentSuggestions,
        Data,
        DataCsv(FilterCodec.encode(TransactionFilter(tagIds = setOf(1)))),
    )

    @OptIn(ExperimentalSerializationApi::class)
    private val json = Json {
        // The default discriminator "type" collides with CategoryNew.type. Nav 3 saves keys through
        // SavedState encoding, not JSON, so only this test needs a different one.
        classDiscriminator = "#class"
        serializersModule = SerializersModule {
            polymorphic(FinoraRoute::class) { subclassesOfSealed<FinoraRoute>() }
        }
    }

    @Test
    fun `every key round-trips through Json`() {
        // The sealed serializer lists every concrete key: a new key without an instance above fails here.
        val sealedKeys = FinoraRoute.serializer().descriptor.getElementDescriptor(1).elementsCount
        assertEquals(sealedKeys, allKeys.map { it::class }.toSet().size)
        allKeys.forEach { original ->
            val serializer = PolymorphicSerializer(FinoraRoute::class)
            val encoded = json.encodeToString(serializer, original)
            assertEquals(original, json.decodeFromString(serializer, encoded))
        }
    }

    @Test
    fun `showsBottomBar false exactly for the forms`() {
        val withoutBar = allKeys.filterNot { it.showsBottomBar }.map { it::class }.toSet()
        assertEquals(
            setOf(
                // Not a form, but it has the whole screen as well.
                GuideChapterRoute::class,
                TransactionNew::class,
                AccountNew::class,
                AccountEdit::class,
                CategoryNew::class,
                CategoryEdit::class,
                RecurringNew::class,
                RecurringEdit::class,
                EventNew::class,
                EventEdit::class,
                EventPurchaseForm::class,
                EventSplit::class,
            ),
            withoutBar,
        )
        assertTrue(TransactionEdit(1).showsBottomBar)
    }

    @Test
    fun `preset factories equal FilterScope preset`() {
        assertEquals(
            FilterScope.preset(accountId = 5, tagId = null, categoryId = null),
            FilterCodec.decode(TransactionsPreset.forAccount(5).filter),
        )
        assertEquals(
            FilterScope.preset(accountId = null, tagId = 5, categoryId = null),
            FilterCodec.decode(TransactionsPreset.forTag(5).filter),
        )
        assertEquals(
            FilterScope.preset(accountId = null, tagId = null, categoryId = 5),
            FilterCodec.decode(TransactionsPreset.forCategory(5).filter),
        )
        val filter = TransactionFilter(accountIds = setOf(1, 2), tagIds = setOf(3))
        assertEquals(filter, FilterCodec.decode(TransactionsPreset.of(filter).filter))
    }

    @Test
    fun `TransactionNew and TransactionEdit map to EditorArgs`() {
        assertEquals(
            EditorArgs(mode = EditorMode.INCOME, operationId = null, duplicateOf = 3, sourceAccountId = 7),
            TransactionNew(EditorMode.INCOME, duplicateOf = 3, sourceAccountId = 7).toEditorArgs(),
        )
        assertEquals(
            EditorArgs(mode = EditorMode.TRANSFER, operationId = 9, duplicateOf = null, sourceAccountId = null),
            TransactionEdit(9, EditorMode.TRANSFER).toEditorArgs(),
        )
        assertEquals(EditorMode.EXPENSE, TransactionEdit(9).toEditorArgs().mode)
        assertEquals(EditorMode.EXPENSE, TransactionNew().toEditorArgs().mode)
    }

    @Test
    fun `tab roots keep the tab order`() {
        assertEquals(
            listOf(DashboardRoute, TransactionsRoute, AccountsRoute, StatisticsRoute),
            Tab.entries.map { it.root },
        )
    }
}
