package com.mangareminder.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ScanBatchTest {
    private val naruto = Series(id = 1, title = "Naruto", totalVolumes = 5, ownedVolumes = setOf(1, 2))

    @Test
    fun missingVolume_isAdded() {
        val entry = batchEntryFor(ScanMatch.InCollection(naruto, 3), "9782871292258")
        assertEquals(BatchEntry.Added(1, "Naruto", 3), entry)
    }

    @Test
    fun ownedVolume_isReportedNotAdded() {
        val entry = batchEntryFor(ScanMatch.InCollection(naruto, 2), "9782871292258")
        assertEquals(BatchEntry.AlreadyOwned("Naruto", 2), entry)
    }

    @Test
    fun unknownSeries_isUnrecognizedAndNeverCreated() {
        val entry = batchEntryFor(ScanMatch.NewSeries("Bleach - Tome 1", "Bleach", 1), "9782871292258")
        assertEquals(BatchEntry.Unrecognized("Bleach - Tome 1"), entry)
        assertEquals(
            BatchEntry.Unrecognized("9782871292258"),
            batchEntryFor(ScanMatch.NewSeries("", "", null), "9782871292258"),
        )
        assertEquals(
            BatchEntry.Unrecognized("Bleach - Tome 7"),
            batchEntryFor(ScanMatch.OtherBook(Series(1, "Naruto"), "Bleach - Tome 7", 7), "9782871292258"),
        )
    }

    @Test
    fun summary_groupsEntriesByKind() {
        val batch = ScanBatch()
            .withEntry(BatchEntry.Added(1, "Naruto", 3))
            .withEntry(BatchEntry.AlreadyOwned("Naruto", 1))
            .withEntry(BatchEntry.Unrecognized("x"))
            .withEntry(BatchEntry.Added(1, "Naruto", 4))
        assertEquals(2, batch.added.size)
        assertEquals(1, batch.alreadyOwned.size)
        assertEquals(1, batch.unrecognized.size)
    }

    @Test
    fun undo_listsOnlyTheAddedVolumes_perSeries() {
        val batch = ScanBatch()
            .withEntry(BatchEntry.Added(1, "Naruto", 3))
            .withEntry(BatchEntry.Added(1, "Naruto", 4))
            .withEntry(BatchEntry.Added(2, "Bleach", 1))
            .withEntry(BatchEntry.AlreadyOwned("Naruto", 1))
        assertEquals(mapOf(1L to setOf(3, 4), 2L to setOf(1)), volumesToUndo(batch))
        assertTrue(volumesToUndo(ScanBatch()).isEmpty())
    }

    @Test
    fun entries_areCapped() {
        var batch = ScanBatch()
        repeat(MAX_BATCH_ENTRIES + 10) { batch = batch.withEntry(BatchEntry.Unrecognized("$it")) }
        assertEquals(MAX_BATCH_ENTRIES, batch.entries.size)
        assertEquals(BatchEntry.Unrecognized("${MAX_BATCH_ENTRIES + 9}"), batch.entries.last())
    }
}
