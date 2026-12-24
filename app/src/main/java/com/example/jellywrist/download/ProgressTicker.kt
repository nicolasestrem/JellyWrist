package com.example.jellywrist.download

/**
 * Keeps the download percentages moving.
 *
 * Media3 calls its listener when a download changes state, not when bytes arrive, so a snapshot
 * taken only there stays at the first few percent until the track is complete. While something is
 * transferring, this asks for a new snapshot after each delay, and it stops by itself when nothing is.
 *
 * Not thread-safe: [onSnapshot] and the scheduled block must run on the same thread.
 *
 * @param schedule runs the given block once, a moment later.
 * @param refresh takes a new snapshot, and calls [onSnapshot] again.
 */
internal class ProgressTicker(
    private val schedule: (() -> Unit) -> Unit,
    private val refresh: () -> Unit,
) {
    private var pending = false

    fun onSnapshot(transferring: Boolean) {
        if (!transferring || pending) return
        pending = true
        schedule {
            pending = false
            refresh()
        }
    }
}
