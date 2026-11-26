package com.maxim.jarvis.di

import android.app.Application
import android.content.Context
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

/**
 * Provides application-wide core bindings.
 * Coroutine dispatcher qualifiers and bindings live in `:core:common` ([com.maxim.jarvis.core.common.CoroutineDispatchersModule]).
 */
@Module
@InstallIn(SingletonComponent::class)
object AppModule {

    @Provides
    @Singleton
    fun provideApplicationContext(application: Application): Context =
        application.applicationContext
}
