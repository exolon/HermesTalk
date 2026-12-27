package org.hermestalk.aac.drive

import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class DriveRestClientTest {

    private class FakeDriveTransport(
        private val handler: (DriveHttpRequest) -> DriveHttpResponse
    ) : DriveHttpTransport {
        val requests = mutableListOf<DriveHttpRequest>()
        override suspend fun execute(request: DriveHttpRequest): DriveHttpResponse {
            DriveUrlValidator.validate(request.url)
            requests += request
            return handler(request)
        }
    }

    @Test
    fun t01_urlValidatorAllowsOnlyHttpsGoogleApisHosts() {
        DriveUrlValidator.validate("https://www.googleapis.com/drive/v3/files/abc")
        DriveUrlValidator.validate("https://oauth2.googleapis.com/revoke")

        val blocked = listOf(
            "http://www.googleapis.com/drive/v3/files/abc",
            "https://evil.example.com/drive/v3/files/abc",
            "https://www.googleapis.com.evil.com/drive/v3/files/abc",
            "https://user:pass@www.googleapis.com/drive/v3/files/abc"
        )
        for (url in blocked) {
            try {
                DriveUrlValidator.validate(url)
                fail("Expected DriveUrlValidator to reject $url")
            } catch (_: DriveSyncError.NetworkError) {
                // expected
            }
        }
    }

    @Test
    fun t02_getFileMetadataParsesFieldsAndSendsBearerHeader() = runTest {
        val transport = FakeDriveTransport {
            DriveHttpResponse(
                statusCode = 200,
                body = """
                    {
                      "id": "file-42",
                      "name": "CommBoard.obz",
                      "mimeType": "application/vnd.openboard.obz",
                      "headRevisionId": "rev-9",
                      "modifiedTime": "2026-12-27T10:00:00Z",
                      "md5Checksum": "deadbeef",
                      "size": "12345",
                      "trashed": false
                    }
                """.trimIndent().toByteArray(Charsets.UTF_8)
            )
        }
        val client = DriveRestClient(transport)

        val meta = client.getFileMetadata("tok-123", "file-42")
        assertEquals("file-42", meta.id)
        assertEquals("CommBoard.obz", meta.name)
        assertEquals("rev-9", meta.headRevisionId)
        assertEquals(12345L, meta.sizeBytes)
        assertEquals("Bearer tok-123", transport.requests.single().headers["Authorization"])
        assertTrue(transport.requests.single().url.contains("supportsAllDrives=true"))
    }

    @Test
    fun t03_createAndUpdateObzFileSendMultipartAndPatchOverride() = runTest {
        val payload = byteArrayOf(0x50, 0x4B, 0x03, 0x04, 0x01, 0x02)
        val transport = FakeDriveTransport {
            DriveHttpResponse(
                statusCode = 200,
                body = """{"id":"file-new","name":"Board.obz","headRevisionId":"rev-1"}""".toByteArray(Charsets.UTF_8)
            )
        }
        val client = DriveRestClient(transport)

        val created = client.createObzFile("tok-1", "Board", payload)
        assertEquals("file-new", created.id)
        val createReq = transport.requests[0]
        assertEquals("POST", createReq.method)
        assertTrue(createReq.url.startsWith("https://www.googleapis.com/upload/drive/v3/files?uploadType=multipart"))
        assertTrue(createReq.headers["Content-Type"].orEmpty().startsWith("multipart/related; boundary="))
        val createBodyText = createReq.body!!.toString(Charsets.UTF_8)
        assertTrue(createBodyText.contains("\"name\": \"Board.obz\"") || createBodyText.contains("\"name\":\"Board.obz\""))
        assertTrue(createBodyText.contains("\"mimeType\": \"application/zip\"") || createBodyText.contains("\"mimeType\":\"application/zip\""))
        assertTrue(createBodyText.contains("Content-Type: application/zip\r\n\r\n"))

        client.updateObzFile("tok-1", "file-new", "Board.obz", payload)
        val updateReq = transport.requests[1]
        assertEquals("POST", updateReq.method)
        assertEquals("PATCH", updateReq.headers["X-HTTP-Method-Override"])
        assertTrue(updateReq.url.contains("/upload/drive/v3/files/file-new?"))
        val updateBodyText = updateReq.body!!.toString(Charsets.UTF_8)
        assertTrue(updateBodyText.contains("\"mimeType\": \"application/zip\"") || updateBodyText.contains("\"mimeType\":\"application/zip\""))
        assertTrue(updateBodyText.contains("Content-Type: application/zip\r\n\r\n"))
    }

    @Test
    fun t04_maxDriveFileBytesGuardRejectsOversizedDownloadAndRevision() = runTest {
        val transport = FakeDriveTransport {
            fail("Transport should not be invoked when expectedSize exceeds MAX_DRIVE_FILE_BYTES")
            DriveHttpResponse(200, ByteArray(0))
        }
        val client = DriveRestClient(transport)

        try {
            client.downloadFileBytes("tok-1", "file-huge", expectedSize = DriveConstants.MAX_DRIVE_FILE_BYTES + 1L)
            fail("Expected FileTooLarge")
        } catch (_: DriveSyncError.FileTooLarge) {
            // expected
        }

        try {
            client.downloadRevisionBytes("tok-1", "file-huge", "rev-1", expectedSize = DriveConstants.MAX_DRIVE_FILE_BYTES + 1L)
            fail("Expected FileTooLarge")
        } catch (_: DriveSyncError.FileTooLarge) {
            // expected
        }
        assertTrue(transport.requests.isEmpty())
    }

    @Test
    fun t05_httpErrorStatusMapping() = runTest {
        val cases = listOf(
            401 to DriveSyncError.TokenExpired::class.java,
            403 to DriveSyncError.Forbidden::class.java,
            404 to DriveSyncError.NotFound::class.java,
            409 to DriveSyncError.Conflict::class.java,
            413 to DriveSyncError.FileTooLarge::class.java,
            500 to DriveSyncError.NetworkError::class.java
        )
        for ((status, expectedClass) in cases) {
            val client = DriveRestClient(FakeDriveTransport { DriveHttpResponse(status, "err".toByteArray()) })
            try {
                client.getFileMetadata("tok-1", "file-1")
                fail("Expected $expectedClass for HTTP $status")
            } catch (err: Throwable) {
                assertTrue("HTTP $status mapped to ${err.javaClass}, expected $expectedClass", expectedClass.isInstance(err))
            }
        }
    }

    @Test
    fun t06_revisionsSortedNewestFirstPinKeepForeverAndRevokeToken() = runTest {
        val rawRevBytes = byteArrayOf(1, 2, 3, 4)
        val transport = FakeDriveTransport { req ->
            when {
                req.url.contains("/revisions?") -> DriveHttpResponse(
                    200,
                    """
                        {
                          "revisions": [
                            {"id": "rev-1", "modifiedTime": "2026-12-20T10:00:00Z", "keepForever": false},
                            {"id": "rev-3", "modifiedTime": "2026-12-27T10:00:00Z", "keepForever": false},
                            {"id": "rev-2", "modifiedTime": "2026-12-24T10:00:00Z", "keepForever": true}
                          ]
                        }
                    """.trimIndent().toByteArray(Charsets.UTF_8)
                )
                req.url.contains("/revisions/rev-1?fields=") -> DriveHttpResponse(
                    200,
                    """{"id":"rev-1","modifiedTime":"2026-12-20T10:00:00Z","keepForever":true}""".toByteArray(Charsets.UTF_8)
                )
                req.url.contains("/revisions/rev-1?alt=media") -> DriveHttpResponse(200, rawRevBytes)
                req.url == DriveConstants.OAUTH_REVOKE_URL -> DriveHttpResponse(200, ByteArray(0))
                else -> DriveHttpResponse(404, ByteArray(0))
            }
        }
        val client = DriveRestClient(transport)

        val revisions = client.listFileRevisions("tok-1", "file-1")
        assertEquals(listOf("rev-3", "rev-2", "rev-1"), revisions.map { it.id })

        val pinned = client.pinRevisionKeepForever("tok-1", "file-1", "rev-1")
        assertTrue(pinned.keepForever)
        assertEquals("PATCH", transport.requests[1].headers["X-HTTP-Method-Override"])

        val downloaded = client.downloadRevisionBytes("tok-1", "file-1", "rev-1")
        assertArrayEquals(rawRevBytes, downloaded)

        assertTrue(client.revokeToken("tok-1"))
    }

    @Test
    fun t07_parsePickedFileIdsSplitsTrimsAndDeduplicates() {
        assertEquals(
            listOf("abc", "def", "ghi"),
            AndroidDriveAuthManager.parsePickedFileIds(" abc , def,abc , , ghi ")
        )
        assertEquals(emptyList<String>(), AndroidDriveAuthManager.parsePickedFileIds(null))
    }
}
