package com.labteto.dshmobile.notify

import android.content.Context
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import javax.inject.Provider

/**
 * Entry point for background entry points (services, workers) that are not Hilt-injected
 * activities and must make sure completion notifications are observed before a connection can
 * emit frames. A [Provider] keeps the observer (and the SessionStore and ConnectionManager it
 * pulls in) out of the Hilt graph until the entry actually needs it.
 */
@EntryPoint
@InstallIn(SingletonComponent::class)
interface NotificationObserverEntryPoint {
    fun notificationObserver(): Provider<NotificationObserver>
}

/**
 * Starts the process's [NotificationObserver] if it is not already running. Safe to call from any
 * entry point or thread: [NotificationObserver.start] is idempotent.
 */
fun ensureNotificationObserverStarted(context: Context) {
    EntryPointAccessors.fromApplication(
        context.applicationContext,
        NotificationObserverEntryPoint::class.java,
    ).notificationObserver().get().start()
}
