package com.yehor.finora.ui.navigation

import androidx.compose.runtime.Composable
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel

/**
 * The `@AssistedFactory` of a view model that is created from its navigation key [K] (or from
 * arguments built from the key, such as [EditorArgs]).
 */
interface KeyedFactory<K, VM : ViewModel> {
    fun create(key: K): VM
}

/**
 * The view model of the current entry, created by its assisted [F] factory from [key]:
 * `keyedViewModel<AccountDetailViewModel.Factory, _, _>(route)`.
 */
@Composable
inline fun <reified F : KeyedFactory<K, VM>, K, reified VM : ViewModel> keyedViewModel(key: K): VM =
    hiltViewModel<VM, F> { factory -> factory.create(key) }
