package com.yehor.finora.ui.navigation.entries

import androidx.navigation3.runtime.EntryProviderScope
import androidx.navigation3.runtime.result.LocalResultEventBus
import com.yehor.finora.domain.guide.GuideTopic
import com.yehor.finora.domain.model.CategoryType
import com.yehor.finora.ui.analytics.StatsTab
import com.yehor.finora.ui.categories.CategoriesScreen
import com.yehor.finora.ui.categories.CategoryEditScreen
import com.yehor.finora.ui.categories.CategoryEditViewModel
import com.yehor.finora.ui.data.CsvExportScreen
import com.yehor.finora.ui.data.CsvExportViewModel
import com.yehor.finora.ui.data.DataScreen
import com.yehor.finora.ui.guide.GuidedPage
import com.yehor.finora.ui.navigation.Categories
import com.yehor.finora.ui.navigation.CategoryEdit
import com.yehor.finora.ui.navigation.CategoryNew
import com.yehor.finora.ui.navigation.Data
import com.yehor.finora.ui.navigation.DataCsv
import com.yehor.finora.ui.navigation.FinoraNavigator
import com.yehor.finora.ui.navigation.FinoraRoute
import com.yehor.finora.ui.navigation.PaymentSuggestions
import com.yehor.finora.ui.navigation.Recurring
import com.yehor.finora.ui.navigation.RecurringDetail
import com.yehor.finora.ui.navigation.RecurringEdit
import com.yehor.finora.ui.navigation.RecurringNew
import com.yehor.finora.ui.navigation.Settings
import com.yehor.finora.ui.navigation.StatisticsPreset
import com.yehor.finora.ui.navigation.Tags
import com.yehor.finora.ui.navigation.TransactionEdit
import com.yehor.finora.ui.navigation.TransactionsPreset
import com.yehor.finora.ui.navigation.forCategory
import com.yehor.finora.ui.navigation.forTag
import com.yehor.finora.ui.navigation.formRoute
import com.yehor.finora.ui.navigation.keyedViewModel
import com.yehor.finora.ui.navigation.of
import com.yehor.finora.ui.navigation.rememberNavigate
import com.yehor.finora.ui.payments.PaymentSuggestionsScreen
import com.yehor.finora.ui.recurring.RecurringDetailScreen
import com.yehor.finora.ui.recurring.RecurringDetailViewModel
import com.yehor.finora.ui.recurring.RecurringEditScreen
import com.yehor.finora.ui.recurring.RecurringEditViewModel
import com.yehor.finora.ui.recurring.RecurringScreen
import com.yehor.finora.ui.settings.SettingsScreen
import com.yehor.finora.ui.tags.TagsScreen

/** A category created from the transaction form's picker, sent back to that form. */
data class CreatedCategory(val id: Long)

/** The "More" screens: categories, tags, recurring, settings and data. */
fun EntryProviderScope<FinoraRoute>.moreEntries(navigator: FinoraNavigator) {
    categoryEntries(navigator)
    entry<Tags> {
        val navigate = rememberNavigate(navigator)
        GuidedPage(GuideTopic.CATEGORIES_AND_TAGS, navigate) {
            TagsScreen(
                onBack = navigator::goBack,
                onShowTransactions = { navigate(TransactionsPreset.forTag(it)) },
                onAnalyze = { navigate(StatisticsPreset(StatsTab.TAGS, it)) },
            )
        }
    }
    recurringEntries(navigator)
    entry<Settings> {
        val navigate = rememberNavigate(navigator)
        SettingsScreen(onBack = navigator::goBack, onOpenData = { navigate(Data) })
    }
    entry<PaymentSuggestions> {
        val navigate = rememberNavigate(navigator)
        GuidedPage(GuideTopic.PAYMENTS, navigate) {
            PaymentSuggestionsScreen(onBack = navigator::goBack, onOpen = { navigate(it.formRoute()) })
        }
    }
    entry<Data> {
        val navigate = rememberNavigate(navigator)
        GuidedPage(GuideTopic.BACKUP, navigate) {
            DataScreen(onBack = navigator::goBack, onOpenCsvExport = { navigate(DataCsv.of()) })
        }
    }
    entry<DataCsv> { key ->
        CsvExportScreen(
            onBack = navigator::goBack,
            viewModel = keyedViewModel<CsvExportViewModel.Factory, _, _>(key),
        )
    }
}

private fun EntryProviderScope<FinoraRoute>.categoryEntries(navigator: FinoraNavigator) {
    entry<Categories> {
        val navigate = rememberNavigate(navigator)
        GuidedPage(GuideTopic.CATEGORIES_AND_TAGS, navigate) {
            CategoriesScreen(
                onBack = navigator::goBack,
                onAdd = { type, parentId -> navigate(CategoryNew(type, parentId)) },
                onEdit = { navigate(CategoryEdit(it)) },
                onReviewTransactions = { navigate(TransactionsPreset.forCategory(it)) },
            )
        }
    }
    entry<CategoryNew> { key ->
        val results = LocalResultEventBus.current
        CategoryEditScreen(
            onBack = navigator::goBack,
            onCreated = { id ->
                // Only an opener that waits for it gets the result; otherwise it would wait in the bus.
                if (key.returnResult) results.sendResult(CreatedCategory(id))
                navigator.goBack()
            },
            viewModel = keyedViewModel<CategoryEditViewModel.Factory, _, _>(key),
        )
    }
    entry<CategoryEdit> { key ->
        CategoryEditScreen(
            onBack = navigator::goBack,
            viewModel = keyedViewModel<CategoryEditViewModel.Factory, _, _>(key),
        )
    }
}

private fun EntryProviderScope<FinoraRoute>.recurringEntries(navigator: FinoraNavigator) {
    entry<Recurring> {
        val navigate = rememberNavigate(navigator)
        GuidedPage(GuideTopic.RECURRING, navigate) {
            RecurringScreen(
                onBack = navigator::goBack,
                onAdd = { navigate(RecurringNew) },
                onOpen = { navigate(RecurringDetail(it)) },
            )
        }
    }
    entry<RecurringNew> { key ->
        val navigate = rememberNavigate(navigator)
        RecurringEditScreen(
            onBack = navigator::goBack,
            // The schedule form does not take the created category back (as before).
            onNavigateCreateCategory = { type -> navigate(CategoryNew(CategoryType.valueOf(type))) },
            viewModel = keyedViewModel<RecurringEditViewModel.Factory, _, _>(key),
        )
    }
    entry<RecurringDetail> { key ->
        val navigate = rememberNavigate(navigator)
        RecurringDetailScreen(
            onBack = navigator::goBack,
            onEdit = { navigate(RecurringEdit(it)) },
            onOpenTransaction = { navigate(TransactionEdit(it)) },
            viewModel = keyedViewModel<RecurringDetailViewModel.Factory, _, _>(key),
        )
    }
    entry<RecurringEdit> { key ->
        val navigate = rememberNavigate(navigator)
        RecurringEditScreen(
            onBack = navigator::goBack,
            onNavigateCreateCategory = { type -> navigate(CategoryNew(CategoryType.valueOf(type))) },
            viewModel = keyedViewModel<RecurringEditViewModel.Factory, _, _>(key),
        )
    }
}
