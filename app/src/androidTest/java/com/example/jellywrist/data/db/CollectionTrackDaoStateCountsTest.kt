package com.example.jellywrist.data.db

import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Instrumented SQL verification for [CollectionTrackDao.observeStateCounts] across all
 * [TrackState] buckets and multiple collections.
 */
@RunWith(AndroidJUnit4::class)
class CollectionTrackDaoStateCountsTest {

    private lateinit var db: JellyDatabase

    @Before
    fun setUp() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        db = Room.inMemoryDatabaseBuilder(context, JellyDatabase::class.java)
            .allowMainThreadQueries()
            .build()
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun observeStateCounts_aggregatesEachTrackStatePerCollection() = runBlocking {
        db.collectionDao().upsertAll(
            listOf(
                CollectionEntity(id = "c1", type = CollectionType.PLAYLIST, name = "Mix A", pinned = true),
                CollectionEntity(id = "c2", type = CollectionType.ALBUM, name = "Album B", pinned = true),
            ),
        )
        db.trackDao().upsertAll(
            listOf(
                TrackEntity(id = "t1", title = "Ready 1", state = TrackState.READY),
                TrackEntity(id = "t2", title = "Ready 2", state = TrackState.READY),
                TrackEntity(id = "t3", title = "Unsupported", state = TrackState.UNSUPPORTED),
                TrackEntity(id = "t4", title = "Downloading", state = TrackState.DOWNLOADING),
                TrackEntity(id = "t5", title = "Queued", state = TrackState.TO_DOWNLOAD),
                TrackEntity(id = "t6", title = "Deferred", state = TrackState.PENDING_BUDGET),
                TrackEntity(id = "t7", title = "Errored", state = TrackState.ERROR),
            ),
        )
        db.collectionTrackDao().insertAll(
            listOf(
                CollectionTrackEntity("c1", "t1", 0),
                CollectionTrackEntity("c1", "t2", 1),
                CollectionTrackEntity("c1", "t3", 2),
                CollectionTrackEntity("c1", "t4", 3),
                CollectionTrackEntity("c1", "t5", 4),
                CollectionTrackEntity("c1", "t6", 5),
                CollectionTrackEntity("c1", "t7", 6),
                CollectionTrackEntity("c2", "t1", 0),
                CollectionTrackEntity("c2", "t7", 1),
            ),
        )

        val counts = db.collectionTrackDao().observeStateCounts().first().associateBy { it.collectionId }

        assertEquals(
            CollectionTrackStateCounts(
                collectionId = "c1",
                total = 7,
                ready = 2,
                unsupported = 1,
                downloading = 1,
                toDownload = 1,
                pendingBudget = 1,
                error = 1,
            ),
            counts["c1"],
        )
        assertEquals(
            CollectionTrackStateCounts(
                collectionId = "c2",
                total = 2,
                ready = 1,
                unsupported = 0,
                downloading = 0,
                toDownload = 0,
                pendingBudget = 0,
                error = 1,
            ),
            counts["c2"],
        )
    }
}
