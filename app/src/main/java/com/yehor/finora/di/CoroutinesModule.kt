package com.yehor.finora.di

import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import javax.inject.Qualifier
import javax.inject.Singleton

/** The process-wide scope that hosts shared flows and background work. Never cancelled. */
@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class ApplicationScope

@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class DefaultDispatcher

/** How long a shared flow keeps its upstream running after the last subscriber leaves. */
const val SHARED_FLOW_STOP_MS = 60_000L

@Module
@InstallIn(SingletonComponent::class)
object CoroutinesModule {

    @Provides
    @DefaultDispatcher
    fun dispatcher(): CoroutineDispatcher = Dispatchers.Default

    /**
     * Process-wide scope for shared flows. An upstream failure in a shared flow on this scope is
     * fatal by design: there is no CoroutineExceptionHandler, so the process crashes as it did before
     * with viewModelScope. Do not add a handler without adding retry to the shared flows, or the
     * SharedFlow would stay dead for the process with a frozen replay.
     */
    @Provides
    @Singleton
    @ApplicationScope
    fun scope(@DefaultDispatcher d: CoroutineDispatcher): CoroutineScope = CoroutineScope(SupervisorJob() + d)
}
