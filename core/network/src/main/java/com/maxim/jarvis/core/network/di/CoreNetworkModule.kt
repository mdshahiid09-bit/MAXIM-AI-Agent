package com.maxim.jarvis.core.network.di

import com.maxim.jarvis.core.common.Constants
import com.maxim.jarvis.core.network.AiApiService
import com.maxim.jarvis.core.network.AiApiServiceImpl
import com.maxim.jarvis.core.network.AiProviderConfigResolver
import com.maxim.jarvis.core.network.github.GithubApiService
import com.maxim.jarvis.core.network.interceptor.ApiKeyResolver
import com.maxim.jarvis.core.network.interceptor.AuthInterceptor
import com.maxim.jarvis.core.network.interceptor.LoggingInterceptor
import com.maxim.jarvis.core.network.interceptor.RetryInterceptor
import com.maxim.jarvis.core.network.provider.ProviderFactory
import com.maxim.jarvis.core.network.streaming.SseReader
import dagger.Binds
import dagger.BindsOptionalOf
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import java.util.Optional
import java.util.concurrent.TimeUnit
import javax.inject.Qualifier
import javax.inject.Singleton

/**
 * Qualifier for the AI-provider [OkHttpClient] configured with auth, retry, and SSE-safe logging.
 */
@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class AiHttpClient

/**
 * Hilt DI module providing the MAXIM AI provider stack, SSE streaming, interceptors, and GitHub API.
 */
@Module
@InstallIn(SingletonComponent::class)
object CoreNetworkModule {

    @Provides
    @Singleton
    fun provideAuthInterceptor(
        apiKeyResolver: Optional<ApiKeyResolver>,
    ): AuthInterceptor = AuthInterceptor(
        apiKeyResolver = apiKeyResolver.orElse(ApiKeyResolver { _, _ -> null }),
    )

    @Provides
    @Singleton
    fun provideLoggingInterceptor(): LoggingInterceptor = LoggingInterceptor()

    @Provides
    @Singleton
    fun provideRetryInterceptor(): RetryInterceptor = RetryInterceptor()

    @Provides
    @Singleton
    @AiHttpClient
    fun provideAiOkHttpClient(
        authInterceptor: AuthInterceptor,
        retryInterceptor: RetryInterceptor,
        loggingInterceptor: LoggingInterceptor,
    ): OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(Constants.CONNECT_TIMEOUT_SECONDS, TimeUnit.SECONDS)
        .readTimeout(Constants.READ_TIMEOUT_SECONDS, TimeUnit.SECONDS)
        .writeTimeout(Constants.WRITE_TIMEOUT_SECONDS, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .addInterceptor(authInterceptor)
        .addInterceptor(retryInterceptor)
        .addInterceptor(loggingInterceptor)
        .build()

    @Provides
    @Singleton
    fun provideSseReader(
        @AiHttpClient okHttpClient: OkHttpClient,
        json: Json,
    ): SseReader = SseReader(
        okHttpClient = okHttpClient,
        json = json,
    )

    @Provides
    @Singleton
    fun provideProviderFactory(
        @AiHttpClient okHttpClient: OkHttpClient,
        sseReader: SseReader,
        json: Json,
    ): ProviderFactory = ProviderFactory(
        okHttpClient = okHttpClient,
        sseReader = sseReader,
        json = json,
    )

    @Provides
    @Singleton
    fun provideGithubApiService(
        retrofitBuilder: Retrofit.Builder,
    ): GithubApiService = retrofitBuilder
        .baseUrl(GithubApiService.BASE_URL)
        .build()
        .create(GithubApiService::class.java)
}

/**
 * Hilt abstract bindings for [AiApiService] and optional external credential/provider resolvers.
 */
@Module
@InstallIn(SingletonComponent::class)
abstract class CoreNetworkBindingsModule {

    @Binds
    @Singleton
    abstract fun bindAiApiService(impl: AiApiServiceImpl): AiApiService

    @BindsOptionalOf
    abstract fun bindOptionalApiKeyResolver(): ApiKeyResolver

    @BindsOptionalOf
    abstract fun bindOptionalAiProviderConfigResolver(): AiProviderConfigResolver
}
