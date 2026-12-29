package com.crescendo.cindertime

import org.junit.Assert.assertEquals
import org.junit.Test

class CacheTest {
    @Test fun playedRecordsMakeWayFirst() {
        val kept = listOf(Kept("rain-a.m4a", 10, 1), Kept("rain-b.m4a", 10, 2), Kept("rain-c.m4a", 10, 3))
        assertEquals(listOf("rain-c.m4a"), toDrop(kept, 20, played = setOf("rain-c.m4a")))
        assertEquals(listOf("rain-a.m4a"), toDrop(kept, 20))
    }

    @Test fun heardPackedRecordsStandAsideForFetchedOnes() {
        val packed = listOf("rain-a.m4a", "keys-a.m4a")
        assertEquals(listOf("keys-a.m4a", "rain-b.m4a"), current(packed, listOf("rain-b.m4a"), setOf("rain-a.m4a", "keys-a.m4a"), keep = 0))
    }

    @Test fun aHundredStayHoweverOftenHeard() {
        val packed = (1..33).map { "rain-p$it.m4a" }
        val fetched = (1..80).map { "rain-f$it.m4a" }
        val heard = (packed + fetched).toSet()
        assertEquals(KEEP, current(packed, fetched, heard).size)
        assertEquals(43, current(packed, fetched.take(10), heard).size)
        assertEquals(2, replaced((packed + fetched).toList(), emptySet(), heard, spare = 2).size)
        assertEquals(emptyList<String>(), replaced(fetched, emptySet(), heard, spare = -5))
    }

    @Test fun replacedRecordsGoButNeverTheLastOfAStation() {
        val kept = listOf("rain-a.m4a", "rain-b.m4a", "keys-a.m4a")
        val played = setOf("rain-a.m4a", "keys-a.m4a")
        assertEquals(listOf("rain-a.m4a"), replaced(kept, setOf("rain-b.m4a"), played))
        assertEquals(emptyList<String>(), replaced(kept, setOf("rain-a.m4a", "rain-b.m4a", "keys-a.m4a"), played))
    }
}
