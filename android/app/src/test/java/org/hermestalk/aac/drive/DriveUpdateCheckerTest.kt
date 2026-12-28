package org.hermestalk.aac.drive

import android.content.Intent
import kotlinx.coroutines.test.runTest
import org.hermestalk.aac.data.repository.BoardDriveSyncLink
import org.hermestalk.aac.data.repository.UserBoardRecord
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DriveUpdateCheckerTest {

    private class FakeAuthProvider(
        private val silentTokens: ArrayDeque<String?> = ArrayDeque()
    ) : DriveAuthProvider {
        var silentCalls = 0
        var clearCacheCalls = 0
        override val hasCachedSession: Boolean get() = true

        override suspend fun requestAccessToken(forceRefresh: Boolean): DriveAuthOutcome =
            DriveAuthOutcome.Authorized("interactive-tok")

        override suspend fun getSilentAccessTokenOrNull(): String? {
            silentCalls += 1
            return if (silentTokens.isEmpty()) null else silentTokens.removeFirst()
        }

        override suspend fun requestPickerAuthorization(): DriveAuthOutcome =
            DriveAuthOutcome.Authorized("interactive-tok")

        override fun parseAuthorizationIntent(data: Intent?): DriveAuthOutcome.Authorized =
            DriveAuthOutcome.Authorized("interactive-tok")

        override suspend fun clearCachedToken() {
            clearCacheCalls += 1
        }

        override suspend fun disconnect() {}
    }

    private class FakeConnectivity(
        var online: Boolean = true,
        var unmeteredWifi: Boolean = true
    ) : NetworkConnectivityChecker {
        override fun isOnline(): Boolean = online
        override fun isUnmeteredWifi(): Boolean = unmeteredWifi
    }

    private fun linkedBoard(
        id: String,
        fileId: String,
        headRev: String
    ): UserBoardRecord = UserBoardRecord(
        id = id,
        name = "Board $id",
        language = "el",
        gridRows = 4,
        gridColumns = 4,
        tileCount = 10,
        createdAtEpochMs = 1L,
        updatedAtEpochMs = 1L,
        driveSync = BoardDriveSyncLink(
            fileId = fileId,
            fileName = "$id.obz",
            headRevisionId = headRev
        )
    )

    private fun unlinkedBoard(id: String): UserBoardRecord = UserBoardRecord(
        id = id,
        name = "Local $id",
        language = "el",
        gridRows = 4,
        gridColumns = 4,
        tileCount = 10,
        createdAtEpochMs = 1L,
        updatedAtEpochMs = 1L,
        driveSync = null
    )

    @Test
    fun t01_skipsWhenNoLinkedBoards() = runTest {
        var httpCalls = 0
        val transport = object : DriveHttpTransport {
            override suspend fun execute(request: DriveHttpRequest): DriveHttpResponse {
                httpCalls += 1
                return DriveHttpResponse(200, "{}".toByteArray())
            }
        }
        val checker = DriveUpdateChecker(
            restClient = DriveRestClient(transport),
            authProvider = FakeAuthProvider(ArrayDeque(listOf("tok"))),
            connectivityChecker = FakeConnectivity()
        )

        val result = checker.checkForUpdates(
            boards = listOf(unlinkedBoard("b1")),
            manual = false,
            wifiOnly = true
        )
        assertEquals(DriveUpdateCheckResult.Skipped, result)
        assertEquals(0, httpCalls)
    }

    @Test
    fun t02_respectsWifiOnlyAndOfflineGates_andManualBypassesGates() = runTest {
        var httpCalls = 0
        val transport = object : DriveHttpTransport {
            override suspend fun execute(request: DriveHttpRequest): DriveHttpResponse {
                httpCalls += 1
                return DriveHttpResponse(
                    200,
                    """{"id":"f1","name":"b1.obz","headRevisionId":"rev-1","modifiedTime":"2026-12-27T10:00:00Z","trashed":false}"""
                        .toByteArray()
                )
            }
        }
        val connectivity = FakeConnectivity(online = true, unmeteredWifi = false)
        val auth = FakeAuthProvider(ArrayDeque(listOf("tok-1", "tok-2", "tok-3")))
        val checker = DriveUpdateChecker(
            restClient = DriveRestClient(transport),
            authProvider = auth,
            connectivityChecker = connectivity,
            clock = { 10_000L }
        )
        val boards = listOf(linkedBoard("b1", "f1", "rev-1"))

        // Auto check on metered cellular with wifiOnly=true -> skipped
        assertEquals(
            DriveUpdateCheckResult.Skipped,
            checker.checkForUpdates(boards, manual = false, wifiOnly = true)
        )
        assertEquals(0, httpCalls)

        // Auto check when completely offline with wifiOnly=false -> skipped
        connectivity.online = false
        assertEquals(
            DriveUpdateCheckResult.Skipped,
            checker.checkForUpdates(boards, manual = false, wifiOnly = false)
        )
        assertEquals(0, httpCalls)

        // Auto check when online on mobile data with wifiOnly=false -> runs
        connectivity.online = true
        val mobileAuto = checker.checkForUpdates(boards, manual = false, wifiOnly = false)
        assertTrue(mobileAuto is DriveUpdateCheckResult.Completed)
        assertEquals(1, httpCalls)

        // Manual check inside throttle window AND with wifiOnly=true on cellular -> bypasses both
        val manualRes = checker.checkForUpdates(boards, manual = true, wifiOnly = true, explicitToken = "tok-manual")
        assertTrue(manualRes is DriveUpdateCheckResult.Completed)
        assertEquals(2, httpCalls)
    }

    @Test
    fun t03_enforces15MinuteThrottleWindowWithInjectableClock() = runTest {
        var now = 1_000_000L
        var httpCalls = 0
        val transport = object : DriveHttpTransport {
            override suspend fun execute(request: DriveHttpRequest): DriveHttpResponse {
                httpCalls += 1
                return DriveHttpResponse(
                    200,
                    """{"id":"f1","name":"b1.obz","headRevisionId":"rev-1","trashed":false}""".toByteArray()
                )
            }
        }
        val checker = DriveUpdateChecker(
            restClient = DriveRestClient(transport),
            authProvider = FakeAuthProvider(ArrayDeque(listOf("t1", "t2", "t3"))),
            connectivityChecker = FakeConnectivity(),
            clock = { now }
        )
        val boards = listOf(linkedBoard("b1", "f1", "rev-1"))

        assertTrue(checker.checkForUpdates(boards, manual = false, wifiOnly = true) is DriveUpdateCheckResult.Completed)
        assertEquals(1, httpCalls)

        // 14m 59s later -> throttled
        now += DriveUpdateChecker.DEFAULT_THROTTLE_MS - 1_000L
        assertEquals(
            DriveUpdateCheckResult.Skipped,
            checker.checkForUpdates(boards, manual = false, wifiOnly = true)
        )
        assertEquals(1, httpCalls)

        // Exactly 15m later -> allowed
        now += 1_000L
        assertTrue(checker.checkForUpdates(boards, manual = false, wifiOnly = true) is DriveUpdateCheckResult.Completed)
        assertEquals(2, httpCalls)
    }

    @Test
    fun t04_headRevisionMismatchMatchAndTrashedClassification() = runTest {
        val transport = object : DriveHttpTransport {
            override suspend fun execute(request: DriveHttpRequest): DriveHttpResponse = when {
                request.url.contains("/files/file-updated?") -> DriveHttpResponse(
                    200,
                    """{"id":"file-updated","name":"a.obz","headRevisionId":"rev-2","modifiedTime":"2026-12-27T12:00:00Z","trashed":false}"""
                        .toByteArray()
                )
                request.url.contains("/files/file-same?") -> DriveHttpResponse(
                    200,
                    """{"id":"file-same","name":"b.obz","headRevisionId":"rev-1","modifiedTime":"2026-12-27T11:00:00Z","trashed":false}"""
                        .toByteArray()
                )
                request.url.contains("/files/file-trashed?") -> DriveHttpResponse(
                    200,
                    """{"id":"file-trashed","name":"c.obz","headRevisionId":"rev-9","modifiedTime":"2026-12-27T13:00:00Z","trashed":true}"""
                        .toByteArray()
                )
                else -> DriveHttpResponse(404, ByteArray(0))
            }
        }
        val checker = DriveUpdateChecker(
            restClient = DriveRestClient(transport),
            authProvider = FakeAuthProvider(ArrayDeque(listOf("tok"))),
            connectivityChecker = FakeConnectivity()
        )
        val boards = listOf(
            linkedBoard("b-updated", "file-updated", "rev-1"),
            linkedBoard("b-same", "file-same", "rev-1"),
            linkedBoard("b-trashed", "file-trashed", "rev-1")
        )

        val result = checker.checkForUpdates(boards, manual = false, wifiOnly = true)
        assertTrue(result is DriveUpdateCheckResult.Completed)
        val map = (result as DriveUpdateCheckResult.Completed).updatesByBoardId

        val updated = map["b-updated"]!!
        assertTrue(updated.hasNewerRemoteVersion)
        assertFalse(updated.isTrashed)
        assertEquals("rev-2", updated.remoteHeadRevisionId)
        assertEquals("2026-12-27T12:00:00Z", updated.remoteModifiedTime)

        val same = map["b-same"]!!
        assertFalse(same.hasNewerRemoteVersion)
        assertFalse(same.isTrashed)

        val trashed = map["b-trashed"]!!
        assertTrue(trashed.isTrashed)
        assertFalse(trashed.hasNewerRemoteVersion)
    }

    @Test
    fun t05_silentAuthNullExitsQuietlyWithoutErrors() = runTest {
        var httpCalls = 0
        val transport = object : DriveHttpTransport {
            override suspend fun execute(request: DriveHttpRequest): DriveHttpResponse {
                httpCalls += 1
                return DriveHttpResponse(200, "{}".toByteArray())
            }
        }
        val auth = FakeAuthProvider(ArrayDeque(listOf(null)))
        val checker = DriveUpdateChecker(
            restClient = DriveRestClient(transport),
            authProvider = auth,
            connectivityChecker = FakeConnectivity()
        )

        val result = checker.checkForUpdates(
            boards = listOf(linkedBoard("b1", "f1", "rev-1")),
            manual = false,
            wifiOnly = true
        )
        assertEquals(DriveUpdateCheckResult.Skipped, result)
        assertEquals(1, auth.silentCalls)
        assertEquals(0, httpCalls)
    }

    @Test
    fun t06_retriesOnceSilentlyOn401TokenExpired() = runTest {
        var attempt = 0
        val transport = object : DriveHttpTransport {
            override suspend fun execute(request: DriveHttpRequest): DriveHttpResponse {
                attempt += 1
                return if (attempt == 1) {
                    DriveHttpResponse(401, """{"error":"expired"}""".toByteArray())
                } else {
                    assertEquals("Bearer fresh-tok", request.headers["Authorization"])
                    DriveHttpResponse(
                        200,
                        """{"id":"f1","name":"b1.obz","headRevisionId":"rev-2","trashed":false}""".toByteArray()
                    )
                }
            }
        }
        val auth = FakeAuthProvider(ArrayDeque(listOf("stale-tok", "fresh-tok")))
        val checker = DriveUpdateChecker(
            restClient = DriveRestClient(transport),
            authProvider = auth,
            connectivityChecker = FakeConnectivity()
        )

        val result = checker.checkForUpdates(
            boards = listOf(linkedBoard("b1", "f1", "rev-1")),
            manual = false,
            wifiOnly = true
        )
        assertTrue(result is DriveUpdateCheckResult.Completed)
        assertEquals(1, auth.clearCacheCalls)
        assertEquals(2, auth.silentCalls)
        assertTrue((result as DriveUpdateCheckResult.Completed).updatesByBoardId["b1"]!!.hasNewerRemoteVersion)
    }
}
