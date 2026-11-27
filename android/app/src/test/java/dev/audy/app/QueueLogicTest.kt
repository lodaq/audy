package dev.audy.app

import dev.audy.app.model.QueueAction
import dev.audy.app.model.QueueLogic
import dev.audy.app.model.RepeatMode
import dev.audy.app.model.formatDuration
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class QueueLogicTest {
    private val tracks = listOf("a", "b", "c")

    @Test
    fun previousRestartsAfterThreeSecondsOrAtFirstTrack() {
        val prevFromSecondEarly = QueueLogic.nextTarget(
            tracks = tracks,
            current = "b",
            action = QueueAction.PREV,
            elapsedMs = 3000L,
            repeat = RepeatMode.OFF,
            shuffle = false,
            visited = setOf("b"),
        )
        assertEquals("a", prevFromSecondEarly.nextUri)

        val prevFromSecondLate = QueueLogic.nextTarget(
            tracks = tracks,
            current = "b",
            action = QueueAction.PREV,
            elapsedMs = 3001L,
            repeat = RepeatMode.OFF,
            shuffle = false,
            visited = setOf("b"),
        )
        assertEquals("b", prevFromSecondLate.nextUri)

        val prevFromFirst = QueueLogic.nextTarget(
            tracks = tracks,
            current = "a",
            action = QueueAction.PREV,
            elapsedMs = 500L,
            repeat = RepeatMode.OFF,
            shuffle = false,
            visited = setOf("a"),
        )
        assertEquals("a", prevFromFirst.nextUri)
    }

    @Test
    fun linearNextAndRepeatModes() {
        assertEquals(
            "b",
            QueueLogic.nextTarget(tracks, "a", QueueAction.END, 0L, RepeatMode.OFF, false, setOf("a")).nextUri
        )
        assertNull(
            QueueLogic.nextTarget(tracks, "c", QueueAction.NEXT, 0L, RepeatMode.OFF, false, setOf("c")).nextUri
        )
        assertEquals(
            "a",
            QueueLogic.nextTarget(tracks, "c", QueueAction.END, 0L, RepeatMode.ALL, false, setOf("c")).nextUri
        )
        assertEquals(
            "b",
            QueueLogic.nextTarget(tracks, "b", QueueAction.END, 0L, RepeatMode.ONE, true, setOf("b")).nextUri
        )
        assertEquals(
            "c",
            QueueLogic.nextTarget(tracks, "b", QueueAction.NEXT, 0L, RepeatMode.ONE, false, setOf("b")).nextUri
        )
    }

    @Test
    fun shuffleNeverRepeatsUntilCycleCompletes() {
        val first = QueueLogic.nextTarget(
            tracks = tracks,
            current = "a",
            action = QueueAction.NEXT,
            elapsedMs = 0L,
            repeat = RepeatMode.OFF,
            shuffle = true,
            visited = setOf("a"),
            pickRandom = { it.first() },
        )
        assertEquals("b", first.nextUri)
        assertEquals(setOf("a", "b"), first.updatedVisited)

        val second = QueueLogic.nextTarget(
            tracks = tracks,
            current = "b",
            action = QueueAction.NEXT,
            elapsedMs = 0L,
            repeat = RepeatMode.OFF,
            shuffle = true,
            visited = first.updatedVisited,
            pickRandom = { it.first() },
        )
        assertEquals("c", second.nextUri)
        assertEquals(setOf("a", "b", "c"), second.updatedVisited)

        val exhaustedOff = QueueLogic.nextTarget(
            tracks = tracks,
            current = "c",
            action = QueueAction.END,
            elapsedMs = 0L,
            repeat = RepeatMode.OFF,
            shuffle = true,
            visited = second.updatedVisited,
            pickRandom = { it.first() },
        )
        assertNull(exhaustedOff.nextUri)

        val wrappedAll = QueueLogic.nextTarget(
            tracks = tracks,
            current = "c",
            action = QueueAction.END,
            elapsedMs = 0L,
            repeat = RepeatMode.ALL,
            shuffle = true,
            visited = second.updatedVisited,
            pickRandom = { it.first() },
        )
        assertEquals("a", wrappedAll.nextUri)
        assertEquals(setOf("a"), wrappedAll.updatedVisited)
    }

    @Test
    fun durationFormatting() {
        assertEquals("–", formatDuration(null))
        assertEquals("0:00", formatDuration(0L))
        assertEquals("1:05", formatDuration(65_000L))
        assertEquals("1:02:03", formatDuration(3723_000L))
    }
}
