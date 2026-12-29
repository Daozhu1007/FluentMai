package dev.fluentmai.android.core.importer

import dev.fluentmai.android.core.model.*
import org.junit.Assert.*
import org.junit.Test

class VisitTest {
    private val old = VisitSnapshot("1", 201, setOf("a"), mapOf("a" to VisitScore(99.0, 320, null, null)))
    private val now = VisitSnapshot("2", 215, setOf("b"), mapOf(
        "a" to VisitScore(100.0, 380, "fc", null), "b" to VisitScore(100.5, 450, null, null),
    ))
    private val goals = listOf(VisitGoal("a", 100.0))
    @Test fun repeatedBatchHasNoRecap() { assertNull(compareVisit(old, old, goals, false)) }
    @Test fun missingDataNeverCreatesALoss() {
        val partial = compareVisit(old, now.copy(scores = now.scores - "a"), goals, false)!!
        assertTrue(partial.partial)
        assertNull(partial.gain)
        assertTrue(partial.exited.isEmpty())
        assertTrue(partial.achieved.isEmpty())
    }
    @Test fun firstImportIsNotARecord() {
        val first = compareVisit(old.copy(scores = emptyMap()), now, goals, false)!!
        assertTrue(first.first)
        assertTrue(first.records.isEmpty())
        assertNull(first.gain)
    }
    @Test fun fullImportShowsGainsAndTargets() {
        val full = compareVisit(old, now, goals, false)!!
        assertEquals(14, full.gain)
        assertEquals(setOf("b"), full.entered)
        assertEquals(setOf("a"), full.exited)
        assertEquals(setOf("a"), full.achieved)
        assertEquals(2, full.records.size)
    }
}
