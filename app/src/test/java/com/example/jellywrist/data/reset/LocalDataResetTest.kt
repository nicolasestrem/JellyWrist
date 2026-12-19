package com.example.jellywrist.data.reset

import com.example.jellywrist.data.auth.AuthSession
import com.example.jellywrist.data.auth.TokenStore
import com.example.jellywrist.data.db.AccountDao
import com.example.jellywrist.data.db.AccountEntity
import com.example.jellywrist.data.db.CollectionEntity
import com.example.jellywrist.data.db.CollectionTrackEntity
import com.example.jellywrist.data.db.CollectionType
import com.example.jellywrist.data.db.ServerDao
import com.example.jellywrist.data.db.ServerEntity
import com.example.jellywrist.data.db.SyncLogEntity
import com.example.jellywrist.data.db.SyncOutcome
import com.example.jellywrist.data.db.TrackEntity
import com.example.jellywrist.data.db.TrackState
import com.example.jellywrist.data.repo.AuthRepository
import com.example.jellywrist.download.DownloadProgress
import com.example.jellywrist.download.TrackDownloader
import com.example.jellywrist.support.FakeCollectionDao
import com.example.jellywrist.support.FakeCollectionTrackDao
import com.example.jellywrist.support.FakeSettingsRepository
import com.example.jellywrist.support.FakeSyncLogDao
import com.example.jellywrist.support.FakeTokenStore
import com.example.jellywrist.support.FakeTrackDao
import com.example.jellywrist.support.OkHttpJellyfinAuthBackend
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class LocalDataResetTest {

    @Test
    fun `factoryReset erases session token first and clears downloads, Room tables, queue, and settings`() = runTest {
        val events = mutableListOf<String>()
        val backingTokenStore = FakeTokenStore()
        val tokenStore = object : TokenStore by backingTokenStore {
            override fun clear() {
                events.add("tokenCleared")
                backingTokenStore.clear()
            }
        }.apply {
            save(
                AuthSession(
                    baseUrl = "https://jellyfin.example.com",
                    accessToken = "secret-token",
                    userId = "u1",
                    userName = "Avery",
                    serverId = "s1",
                ),
            )
        }
        val authRepo = AuthRepository(OkHttpJellyfinAuthBackend(), tokenStore)
        val collectionDao = FakeCollectionDao()
        val trackDao = FakeTrackDao()
        val collectionTrackDao = FakeCollectionTrackDao(collectionDao, trackDao)
        val syncLogDao = FakeSyncLogDao()
        val accountDao = RecordingAccountDao()
        val serverDao = RecordingServerDao()
        val settingsRepo = FakeSettingsRepository().apply {
            setPinnedCertificate("4657279f5bd73d10cbe8c4fb1b5a309b9a173b2f835804be7cf9bd60e16cfd65")
        }
        val removedIds = mutableListOf<String>()
        val downloader = object : TrackDownloader {
            override suspend fun enqueue(trackIds: List<String>) = Unit
            override suspend fun remove(trackIds: List<String>) {
                events.add("downloadsRemoved")
                removedIds.addAll(trackIds)
            }
            override fun observeProgress(): Flow<List<DownloadProgress>> = MutableStateFlow(emptyList())
            override suspend fun usedBytes(): Long = 0L
            override suspend fun hasOutstandingWork(): Boolean = false
            override suspend fun pauseAll() = Unit
            override suspend fun resumeAll() = Unit
        }

        collectionDao.upsertAll(
            listOf(CollectionEntity(id = "c1", type = CollectionType.PLAYLIST, name = "Mix", pinned = true)),
        )
        trackDao.upsertAll(
            listOf(TrackEntity(id = "t1", title = "Song", state = TrackState.READY)),
        )
        collectionTrackDao.insertAll(listOf(CollectionTrackEntity("c1", "t1", 0)))
        syncLogDao.insert(SyncLogEntity(startedAtEpochMs = 100L, outcome = SyncOutcome.SUCCESS))
        accountDao.upsert(AccountEntity(userId = "u1", serverId = "s1", userName = "Avery"))
        serverDao.upsert(ServerEntity(id = "s1", baseUrl = "https://jellyfin.example.com", name = "Home"))

        var syncCancelled = false
        var queueCleared = false
        val reset = LocalDataReset(
            cancelAllSyncWork = {
                events.add("syncCancelled")
                syncCancelled = true
            },
            trackDao = trackDao,
            trackDownloader = downloader,
            collectionTrackDao = collectionTrackDao,
            collectionDao = collectionDao,
            syncLogDao = syncLogDao,
            accountDao = accountDao,
            serverDao = serverDao,
            clearPlaybackQueue = {
                events.add("queueCleared")
                queueCleared = true
            },
            settingsRepository = settingsRepo,
            authRepository = authRepo,
        )

        reset.factoryReset()

        assertEquals("tokenCleared", events.first())
        assertNull(authRepo.currentSession())
        assertTrue(syncCancelled)
        assertEquals(listOf("t1"), removedIds)
        assertTrue(trackDao.rows.isEmpty())
        assertTrue(collectionDao.rows.isEmpty())
        assertTrue(syncLogDao.entries.isEmpty())
        assertNull(accountDao.current.value)
        assertNull(serverDao.current.value)
        assertTrue(queueCleared)
        assertNull(settingsRepo.settings.first().pinnedCertificateSha256)
    }

    @Test
    fun `factoryReset guarantees token is cleared even when downstream purge throws`() = runTest {
        val tokenStore = FakeTokenStore().apply {
            save(
                AuthSession(
                    baseUrl = "https://jellyfin.example.com",
                    accessToken = "secret-token",
                    userId = "u1",
                    userName = "Avery",
                    serverId = "s1",
                ),
            )
        }
        val authRepo = AuthRepository(OkHttpJellyfinAuthBackend(), tokenStore)
        val trackDao = FakeTrackDao().apply {
            upsertAll(listOf(TrackEntity(id = "t1", title = "Song", state = TrackState.READY)))
        }
        val collectionDao = FakeCollectionDao()
        val failingDownloader = object : TrackDownloader {
            override suspend fun enqueue(trackIds: List<String>) = Unit
            override suspend fun remove(trackIds: List<String>) {
                throw IllegalStateException("Cache remove failed")
            }
            override fun observeProgress(): Flow<List<DownloadProgress>> = MutableStateFlow(emptyList())
            override suspend fun usedBytes(): Long = 0L
            override suspend fun hasOutstandingWork(): Boolean = false
            override suspend fun pauseAll() = Unit
            override suspend fun resumeAll() = Unit
        }

        val reset = LocalDataReset(
            cancelAllSyncWork = {},
            trackDao = trackDao,
            trackDownloader = failingDownloader,
            collectionTrackDao = FakeCollectionTrackDao(collectionDao, trackDao),
            collectionDao = collectionDao,
            syncLogDao = FakeSyncLogDao(),
            accountDao = RecordingAccountDao(),
            serverDao = RecordingServerDao(),
            clearPlaybackQueue = {},
            settingsRepository = FakeSettingsRepository(),
            authRepository = authRepo,
        )

        try {
            reset.factoryReset()
            fail("Expected purge exception to propagate")
        } catch (_: IllegalStateException) {
            // Security guarantee (REQ-005): token was erased BEFORE the purge failed.
            assertNull(authRepo.currentSession())
        }
    }

    private class RecordingAccountDao : AccountDao {
        val current = MutableStateFlow<AccountEntity?>(null)
        override suspend fun upsert(account: AccountEntity) {
            current.value = account
        }
        override fun observeCurrent(): Flow<AccountEntity?> = current
        override suspend fun clear() {
            current.value = null
        }
    }

    private class RecordingServerDao : ServerDao {
        val current = MutableStateFlow<ServerEntity?>(null)
        override suspend fun upsert(server: ServerEntity) {
            current.value = server
        }
        override suspend fun byId(id: String): ServerEntity? = current.value?.takeIf { it.id == id }
        override fun observeCurrent(): Flow<ServerEntity?> = current
        override suspend fun clear() {
            current.value = null
        }
    }
}
