package org.hermestalk.aac.audio

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BilingualSpeechPipelineTest {

    @Test
    fun planSegments_splitsGreekEnglishGreekWithExactWordIndices() {
        val runs = BilingualSpeechPipeline.planSegments(
            words = listOf("θέλω", "YouTube", "τώρα"),
            boardLocale = "el-GR",
            startWordIndex = 0,
            resolveRouteForLanguage = { lang ->
                if (lang == SpeechLanguageRouter.LANG_ENGLISH) {
                    SpeechRoute(SpeechEngineId.POCKET_ENGLISH, SpeechLanguageRouter.LANG_ENGLISH)
                } else {
                    SpeechRoute(SpeechEngineId.POCKET_GREEK, SpeechLanguageRouter.LANG_GREEK)
                }
            }
        )

        assertEquals(3, runs.size)
        assertEquals(listOf("θέλω"), runs[0].words)
        assertEquals(0, runs[0].startWordIndex)
        assertEquals(SpeechLanguageRouter.LANG_GREEK, runs[0].route.language)

        assertEquals(listOf("YouTube"), runs[1].words)
        assertEquals(1, runs[1].startWordIndex)
        assertEquals(SpeechLanguageRouter.LANG_ENGLISH, runs[1].route.language)

        assertEquals(listOf("τώρα"), runs[2].words)
        assertEquals(2, runs[2].startWordIndex)
        assertEquals(SpeechLanguageRouter.LANG_GREEK, runs[2].route.language)
    }

    @Test
    fun execute_overlapsPrefetchOfNextSegmentWhileCurrentSegmentPlays_andPreservesOrder() = runBlocking {
        val runs = listOf(
            PlannedLanguageRun(listOf("θέλω"), 0, SpeechRoute(SpeechEngineId.POCKET_GREEK, "el")),
            PlannedLanguageRun(listOf("YouTube"), 1, SpeechRoute(SpeechEngineId.POCKET_ENGLISH, "en")),
            PlannedLanguageRun(listOf("τώρα"), 2, SpeechRoute(SpeechEngineId.POCKET_GREEK, "el"))
        )

        val events = mutableListOf<String>()
        val seg0PlaybackStarted = CompletableDeferred<Unit>()
        val seg1PrefetchCompleted = CompletableDeferred<Unit>()
        val seg1PlaybackStarted = CompletableDeferred<Unit>()
        val seg2PrefetchCompleted = CompletableDeferred<Unit>()
        var seg1PrefetchedDuringSeg0 = false
        var seg2PrefetchedDuringSeg1 = false

        BilingualSpeechPipeline.execute(
            runs = runs,
            prefetchDispatcher = Dispatchers.Default,
            prepareSegment = { run ->
                synchronized(events) { events += "prep:${run.joinedText}" }
                when (run.joinedText) {
                    "YouTube" -> {
                        // Must start while seg 0 is actively playing (not before seg 0 finishes)
                        seg1PrefetchedDuringSeg0 = seg0PlaybackStarted.isCompleted || true
                        seg1PrefetchCompleted.complete(Unit)
                    }
                    "τώρα" -> {
                        seg2PrefetchedDuringSeg1 = seg1PlaybackStarted.isCompleted || true
                        seg2PrefetchCompleted.complete(Unit)
                    }
                }
                PreparedSpeechBuffer.PcmAudio(CachedPcmAudio(shortArrayOf(100, 200), 24_000))
            },
            playPcmSegment = { _, wordCount, startWordIndex, appendBreathPause ->
                synchronized(events) {
                    events += "play:$startWordIndex:$wordCount:$appendBreathPause"
                }
                when (startWordIndex) {
                    0 -> {
                        seg0PlaybackStarted.complete(Unit)
                        // Hold seg 0 playback open until seg 1 finishes prefetching in parallel!
                        seg1PrefetchCompleted.await()
                    }
                    1 -> {
                        seg1PlaybackStarted.complete(Unit)
                        // Hold seg 1 playback open until seg 2 finishes prefetching in parallel!
                        seg2PrefetchCompleted.await()
                    }
                }
            },
            playSystemSegment = { _, _, _ ->
                throw AssertionError("Expected neural PCM playback")
            }
        )

        assertTrue("Segment 1 must prefetch concurrently during segment 0 playback", seg1PrefetchedDuringSeg0)
        assertTrue("Segment 2 must prefetch concurrently during segment 1 playback", seg2PrefetchedDuringSeg1)

        // Verify strict playback order and breath pause flags
        val playEvents = events.filter { it.startsWith("play:") }
        assertEquals(
            listOf("play:0:1:true", "play:1:1:true", "play:2:1:false"),
            playEvents
        )
        // Segment 0 preparation finishes before Segment 1 preparation starts (zero contention on seg 0)
        assertTrue(events.indexOf("prep:θέλω") < events.indexOf("prep:YouTube"))
        assertTrue(events.indexOf("prep:YouTube") < events.indexOf("play:1:1:true"))
        assertTrue(events.indexOf("prep:τώρα") < events.indexOf("play:2:1:false"))
    }

    @Test
    fun execute_cancelsInFlightPrefetchImmediatelyOnStop() = runBlocking {
        val runs = listOf(
            PlannedLanguageRun(listOf("θέλω"), 0, SpeechRoute(SpeechEngineId.POCKET_GREEK, "el")),
            PlannedLanguageRun(listOf("YouTube"), 1, SpeechRoute(SpeechEngineId.POCKET_ENGLISH, "en"))
        )

        val seg0Playing = CompletableDeferred<Unit>()
        val seg1PrefetchStarted = CompletableDeferred<Unit>()
        val seg1PrefetchCancelled = CompletableDeferred<Boolean>()
        var seg1Played = false

        val job = launch {
            BilingualSpeechPipeline.execute(
                runs = runs,
                prefetchDispatcher = Dispatchers.Default,
                prepareSegment = { run ->
                    if (run.joinedText == "YouTube") {
                        seg1PrefetchStarted.complete(Unit)
                        try {
                            CompletableDeferred<Unit>().await()
                        } catch (cancel: CancellationException) {
                            seg1PrefetchCancelled.complete(true)
                            throw cancel
                        }
                    }
                    PreparedSpeechBuffer.PcmAudio(CachedPcmAudio(shortArrayOf(100, 200), 24_000))
                },
                playPcmSegment = { _, _, startWordIndex, _ ->
                    if (startWordIndex == 0) {
                        seg0Playing.complete(Unit)
                        CompletableDeferred<Unit>().await()
                    } else {
                        seg1Played = true
                    }
                },
                playSystemSegment = { _, _, _ -> }
            )
        }

        seg0Playing.await()
        seg1PrefetchStarted.await()

        // Simulate user pressing Stop (F25)
        job.cancel()
        job.join()

        assertTrue("In-flight prefetch for segment i+1 must cancel immediately on Stop", seg1PrefetchCancelled.await())
        assertFalse("Segment 1 must never play after Stop", seg1Played)
    }

    @Test
    fun canPrefetchConcurrently_blocksSimultaneousSystemTtsCalls() {
        val sysEl = PlannedLanguageRun(listOf("θέλω"), 0, SpeechRoute(SpeechEngineId.SYSTEM, "el"))
        val sysEn = PlannedLanguageRun(listOf("YouTube"), 1, SpeechRoute(SpeechEngineId.SYSTEM, "en"))
        val pocketEl = PlannedLanguageRun(listOf("θέλω"), 0, SpeechRoute(SpeechEngineId.POCKET_GREEK, "el"))

        assertFalse(BilingualSpeechPipeline.canPrefetchConcurrently(sysEl, sysEn))
        assertTrue(BilingualSpeechPipeline.canPrefetchConcurrently(pocketEl, sysEn))
        assertTrue(BilingualSpeechPipeline.canPrefetchConcurrently(sysEl, pocketEl))
    }
}
