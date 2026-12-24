package com.example.jellywrist.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

/**
 * Access to known servers.
 *
 * The DAOs are interfaces so the repositories stay testable on the JVM with in-memory
 * fakes — Room requires a `Context`, unavailable in a pure unit test
 * (see docs/claude-code-reference.md "Testing the Jellyfin layer on JVM").
 */
@Dao
interface ServerDao {
    @Upsert
    suspend fun upsert(server: ServerEntity)

    @Query("SELECT * FROM servers WHERE id = :id")
    suspend fun byId(id: String): ServerEntity?

    @Query("SELECT * FROM servers LIMIT 1")
    fun observeCurrent(): Flow<ServerEntity?>

    @Query("DELETE FROM servers")
    suspend fun clear()
}

@Dao
interface AccountDao {
    @Upsert
    suspend fun upsert(account: AccountEntity)

    @Query("SELECT * FROM accounts LIMIT 1")
    fun observeCurrent(): Flow<AccountEntity?>

    @Query("DELETE FROM accounts")
    suspend fun clear()
}

@Dao
interface CollectionDao {
    @Upsert
    suspend fun upsertAll(collections: List<CollectionEntity>)

    @Query("SELECT * FROM collections WHERE type = :type ORDER BY COALESCE(sortName, name)")
    fun observeByType(type: CollectionType): Flow<List<CollectionEntity>>

    @Query("SELECT * FROM collections WHERE pinned = 1")
    suspend fun pinned(): List<CollectionEntity>

    @Query("SELECT * FROM collections WHERE pinned = 1")
    fun observePinned(): Flow<List<CollectionEntity>>

    @Query("SELECT * FROM collections WHERE id = :id")
    suspend fun byId(id: String): CollectionEntity?

    @Query("SELECT * FROM collections WHERE id IN (:ids)")
    suspend fun byIds(ids: List<String>): List<CollectionEntity>

    @Query("SELECT * FROM collections WHERE id = :id")
    fun observeById(id: String): Flow<CollectionEntity?>

    @Query("UPDATE collections SET pinned = :pinned WHERE id = :id")
    suspend fun setPinned(id: String, pinned: Boolean)

    @Query("UPDATE collections SET lastSyncAtEpochMs = :epochMs, reconWatermark = :watermark WHERE id = :id")
    suspend fun markSynced(id: String, epochMs: Long, watermark: String?)

    @Query("UPDATE collections SET estimatedBytes = :bytes, trackCount = :count WHERE id = :id")
    suspend fun updateSizing(id: String, bytes: Long, count: Int)

    @Query("DELETE FROM collections WHERE id = :id")
    suspend fun delete(id: String)

    @Query("DELETE FROM collections")
    suspend fun clear()
}

@Dao
interface TrackDao {
    @Upsert
    suspend fun upsertAll(tracks: List<TrackEntity>)

    @Query("SELECT * FROM tracks WHERE id = :id")
    suspend fun byId(id: String): TrackEntity?

    @Query("SELECT * FROM tracks WHERE id IN (:ids)")
    suspend fun byIds(ids: List<String>): List<TrackEntity>

    @Query("SELECT * FROM tracks WHERE state = :state")
    suspend fun byState(state: TrackState): List<TrackEntity>

    @Query("SELECT * FROM tracks")
    fun observeAll(): Flow<List<TrackEntity>>

    @Query("UPDATE tracks SET state = :state, downloadedBytes = :downloadedBytes, errorMessage = :error WHERE id = :id")
    suspend fun updateProgress(id: String, state: TrackState, downloadedBytes: Long, error: String?)

    @Query("UPDATE tracks SET state = :state WHERE id = :id")
    suspend fun updateState(id: String, state: TrackState)

    /** Bytes effectively stored offline — feeds the storage gauge. */
    @Query("SELECT COALESCE(SUM(sizeBytes), 0) FROM tracks WHERE state IN ('READY', 'UNSUPPORTED')")
    suspend fun storedBytes(): Long

    @Query("SELECT COALESCE(SUM(sizeBytes), 0) FROM tracks WHERE state IN ('READY', 'UNSUPPORTED')")
    fun observeStoredBytes(): Flow<Long>

    @Query("DELETE FROM tracks WHERE id IN (:ids)")
    suspend fun deleteByIds(ids: List<String>)

    @Query("DELETE FROM tracks")
    suspend fun clear()
}

@Dao
interface CollectionTrackDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(links: List<CollectionTrackEntity>)

    @Query("DELETE FROM collection_tracks WHERE collectionId = :collectionId")
    suspend fun deleteForCollection(collectionId: String)

    @Query(
        """
        SELECT t.* FROM tracks t
        INNER JOIN collection_tracks ct ON ct.trackId = t.id
        WHERE ct.collectionId = :collectionId
        ORDER BY ct.sortIndex
        """,
    )
    fun observeTracks(collectionId: String): Flow<List<TrackEntity>>

    @Query(
        """
        SELECT t.* FROM tracks t
        INNER JOIN collection_tracks ct ON ct.trackId = t.id
        WHERE ct.collectionId = :collectionId
        ORDER BY ct.sortIndex
        """,
    )
    suspend fun tracks(collectionId: String): List<TrackEntity>

    @Query("SELECT trackId FROM collection_tracks WHERE collectionId = :collectionId ORDER BY sortIndex")
    suspend fun trackIds(collectionId: String): List<String>

    /**
     * Tracks that no longer belong to any pinned collection: candidates for purging
     * (REQ-006). The reference counting is done in SQL to stay atomic with respect to
     * a concurrent unpin.
     */
    @Query(
        """
        SELECT t.id FROM tracks t
        WHERE NOT EXISTS (
            SELECT 1 FROM collection_tracks ct
            INNER JOIN collections c ON c.id = ct.collectionId
            WHERE ct.trackId = t.id AND c.pinned = 1
        )
        """,
    )
    suspend fun orphanTrackIds(): List<String>

    /**
     * Tracks in [state] that belong to at least one pinned collection.
     *
     * Opening an album stores its tracks as `TO_DOWNLOAD` whether or not it is pinned, so the
     * state alone does not mean that the watch is going to download them.
     */
    @Query(
        """
        SELECT t.* FROM tracks t
        WHERE t.state = :state AND EXISTS (
            SELECT 1 FROM collection_tracks ct
            INNER JOIN collections c ON c.id = ct.collectionId
            WHERE ct.trackId = t.id AND c.pinned = 1
        )
        """,
    )
    fun observePinnedByState(state: TrackState): Flow<List<TrackEntity>>

    /** Downloaded tracks, each with whether a pinned collection still refers to it. */
    @Query(
        """
        SELECT t.id AS id, EXISTS (
            SELECT 1 FROM collection_tracks ct
            INNER JOIN collections c ON c.id = ct.collectionId
            WHERE ct.trackId = t.id AND c.pinned = 1
        ) AS kept
        FROM tracks t
        WHERE t.state = 'READY'
        """,
    )
    fun observePlayable(): Flow<List<PlayableTrack>>

    /**
     * Tracks the download queue still owes: those of pinned collections, counted from the
     * states the sync pass writes.
     *
     * Room rather than Media3 on purpose: `SyncEngine` writes `TO_DOWNLOAD` *before* handing
     * the ids to the downloader, so this count is true the instant the pass returns. Asking
     * `DownloadManager` instead would race — `addDownload` only posts to its internal thread,
     * so `currentDownloads` can still be empty for a pass that just enqueued forty tracks.
     */
    @Query(
        """
        SELECT COUNT(*) FROM tracks t
        WHERE t.state IN ('TO_DOWNLOAD', 'DOWNLOADING') AND EXISTS (
            SELECT 1 FROM collection_tracks ct
            INNER JOIN collections c ON c.id = ct.collectionId
            WHERE ct.trackId = t.id AND c.pinned = 1
        )
        """,
    )
    suspend fun outstandingCount(): Int

    /** Atomically replaces a collection's track links in a single transaction (server → local diff). */
    @Transaction
    suspend fun replaceContent(collectionId: String, links: List<CollectionTrackEntity>) {
        deleteForCollection(collectionId)
        insertAll(links)
    }

    /** Per-collection track counts grouped by [TrackState] for Hub/Browse status labels. */
    @Query(
        """
        SELECT
            ct.collectionId AS collectionId,
            COUNT(*) AS total,
            COALESCE(SUM(CASE WHEN t.state = 'READY' THEN 1 ELSE 0 END), 0) AS ready,
            COALESCE(SUM(CASE WHEN t.state = 'UNSUPPORTED' THEN 1 ELSE 0 END), 0) AS unsupported,
            COALESCE(SUM(CASE WHEN t.state = 'DOWNLOADING' THEN 1 ELSE 0 END), 0) AS downloading,
            COALESCE(SUM(CASE WHEN t.state = 'TO_DOWNLOAD' THEN 1 ELSE 0 END), 0) AS toDownload,
            COALESCE(SUM(CASE WHEN t.state = 'PENDING_BUDGET' THEN 1 ELSE 0 END), 0) AS pendingBudget,
            COALESCE(SUM(CASE WHEN t.state = 'ERROR' THEN 1 ELSE 0 END), 0) AS error
        FROM collection_tracks ct
        INNER JOIN tracks t ON t.id = ct.trackId
        GROUP BY ct.collectionId
        """,
    )
    fun observeStateCounts(): Flow<List<CollectionTrackStateCounts>>

    @Query("DELETE FROM collection_tracks")
    suspend fun clear()
}

/** A downloaded track. [kept]: whether it belongs to at least one pinned collection. */
data class PlayableTrack(
    val id: String,
    val kept: Boolean,
)

/** Precomputed per-collection track counts grouped by download state. */
data class CollectionTrackStateCounts(
    val collectionId: String,
    val total: Int,
    val ready: Int,
    val unsupported: Int,
    val downloading: Int,
    val toDownload: Int,
    val pendingBudget: Int,
    val error: Int,
)

@Dao
interface SyncLogDao {
    @Insert
    suspend fun insert(entry: SyncLogEntity): Long

    @Upsert
    suspend fun upsert(entry: SyncLogEntity)

    @Query("SELECT * FROM sync_log ORDER BY startedAtEpochMs DESC LIMIT :limit")
    fun observeRecent(limit: Int = 20): Flow<List<SyncLogEntity>>

    @Query("SELECT * FROM sync_log ORDER BY startedAtEpochMs DESC LIMIT 1")
    fun observeLatest(): Flow<SyncLogEntity?>

    /** Log rotation: keep only the last [keep] runs (PLAN.md §8 task 13). */
    @Query("DELETE FROM sync_log WHERE id NOT IN (SELECT id FROM sync_log ORDER BY startedAtEpochMs DESC LIMIT :keep)")
    suspend fun trimTo(keep: Int)

    @Query("DELETE FROM sync_log")
    suspend fun clear()
}
