package com.maxim.jarvis.data.datasource.remote

import com.maxim.jarvis.core.common.IoDispatcher
import com.maxim.jarvis.core.network.github.GithubApiService
import com.maxim.jarvis.data.datasource.local.SettingsDataStore
import com.maxim.jarvis.data.mapper.toUpdateInfo
import com.maxim.jarvis.domain.model.UpdateInfo
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import timber.log.Timber
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class GithubRemoteDataSource @Inject constructor(
    private val githubApiService: GithubApiService,
    private val settingsDataStore: SettingsDataStore,
    @IoDispatcher private val ioDispatcher: CoroutineDispatcher,
) {

    suspend fun fetchLatestRelease(includePreReleases: Boolean): UpdateInfo? =
        withContext(ioDispatcher) {
            val (owner, repo) = settingsDataStore.getGithubRepoConfig()
            try {
                if (!includePreReleases) {
                    val latest = githubApiService.getLatestRelease(owner = owner, repo = repo)
                    if (!latest.draft && !latest.prerelease) {
                        return@withContext latest.toUpdateInfo()
                    }
                }

                val releases = githubApiService.getReleases(
                    owner = owner,
                    repo = repo,
                    perPage = 20,
                    page = 1,
                )
                val matchingRelease = releases.firstOrNull { release ->
                    !release.draft && (includePreReleases || !release.prerelease)
                }
                matchingRelease?.toUpdateInfo()
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (throwable: Throwable) {
                Timber.w(throwable, "Failed to fetch GitHub release for %s/%s", owner, repo)
                null
            }
        }
}
