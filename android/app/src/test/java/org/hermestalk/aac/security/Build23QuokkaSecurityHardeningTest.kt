package org.hermestalk.aac.security

import org.hermestalk.aac.audio.VoicePackCatalog
import org.hermestalk.aac.data.model.AppChangelog
import org.hermestalk.aac.data.model.ObfBoard
import org.hermestalk.aac.data.model.ObfButton
import org.hermestalk.aac.data.model.ObfGrid
import org.hermestalk.aac.data.model.ObfJson
import org.hermestalk.aac.data.repository.HistoryPhraseEntry
import org.hermestalk.aac.data.repository.ObzArchiveManager
import org.hermestalk.aac.data.repository.ObzImportErrorReason
import org.hermestalk.aac.data.repository.ObzImportException
import org.hermestalk.aac.data.repository.SentenceHistoryData
import org.hermestalk.aac.data.repository.SentenceHistoryStore
import org.hermestalk.aac.data.repository.SpokenToken
import org.hermestalk.aac.export.BoardPdfExporter
import org.hermestalk.aac.symbols.GreekQueryNormalizer
import org.hermestalk.aac.symbols.SymbolSearchSql
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.security.MessageDigest
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import javax.crypto.KeyGenerator

class Build23QuokkaSecurityHardeningTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private fun generateTestAes256Cipher(): SecureStorageCipher {
        val generator = KeyGenerator.getInstance("AES").apply { init(256) }
        return SecureStorageCipher.forTesting(generator.generateKey())
    }

    @Test
    fun secureStorageCipherRoundTripAndRandomIvDistinctness() {
        val cipher = generateTestAes256Cipher()
        val plaintext = """{"phrase":"θέλω νερό μαμά"}""".toByteArray(Charsets.UTF_8)

        val enc1 = cipher.encrypt(plaintext)
        val enc2 = cipher.encrypt(plaintext)

        assertTrue(SecureStorageCipher.isEncryptedEnvelope(enc1))
        assertTrue(SecureStorageCipher.isEncryptedEnvelope(enc2))
        assertFalse(enc1.contentEquals(enc2))
        assertFalse(enc1.toString(Charsets.UTF_8).contains("θέλω νερό"))

        assertArrayEquals(plaintext, cipher.decrypt(enc1))
        assertArrayEquals(plaintext, cipher.decrypt(enc2))
    }

    @Test
    fun sentenceHistoryStoreMigratesPlaintextAndRecoversFromTamperedCiphertext() {
        val historyFile = File(tempFolder.root, "history/say_again.json")
        historyFile.parentFile?.mkdirs()

        val legacyData = SentenceHistoryData(
            recent = listOf(
                HistoryPhraseEntry(
                    id = "r1",
                    text = "θέλω νερό",
                    timestampMs = 12345L,
                    tokens = listOf(SpokenToken("θέλω", "θέλω"), SpokenToken("νερό", "νερό"))
                )
            ),
            favorites = listOf(
                HistoryPhraseEntry(id = "f1", text = "βοήθεια", timestampMs = 12300L, isFavorite = true)
            )
        )

        // 1. Seed pre-v0.9.12 plaintext file
        historyFile.writeText(ObfJson.codec.encodeToString(SentenceHistoryData.serializer(), legacyData), Charsets.UTF_8)
        assertFalse(SecureStorageCipher.isEncryptedEnvelope(historyFile.readBytes()))

        // 2. First load under encrypted store reads legacy data and migrates file to AES-256-GCM at rest
        val warnings = mutableListOf<String>()
        val cipher = generateTestAes256Cipher()
        val encryptedStore = SentenceHistoryStore(historyFile, cipher) { warnings += it }
        val loaded = encryptedStore.load()

        assertEquals(listOf("θέλω νερό"), loaded.recent.map { it.text })
        assertEquals(listOf("βοήθεια"), loaded.favorites.map { it.text })
        assertTrue(SecureStorageCipher.isEncryptedEnvelope(historyFile.readBytes()))
        assertFalse(historyFile.readBytes().toString(Charsets.UTF_8).contains("βοήθεια"))
        assertTrue(warnings.isEmpty())

        // 3. Re-read encrypted file normally
        val reloaded = encryptedStore.load()
        assertEquals(loaded, reloaded)

        // 4. Tamper with ciphertext -> graceful recovery to empty history without crash or phrase leak
        val tampered = historyFile.readBytes().copyOf()
        tampered[tampered.lastIndex] = (tampered.last().toInt() xor 0xFF).toByte()
        historyFile.writeBytes(tampered)

        val recovered = encryptedStore.load()
        assertTrue(recovered.recent.isEmpty())
        assertTrue(recovered.favorites.isEmpty())
        assertEquals(1, warnings.size)
        assertFalse(warnings.first().contains("θέλω"))
        assertFalse(warnings.first().contains("βοήθεια"))
    }

    @Test
    fun safeDownloadPolicyAllowsPinnedHostsRejectsDowngradesAndEnforcesSha256() {
        val allowedHosts = listOf(
            "github.com",
            "objects.githubusercontent.com",
            "release-assets.githubusercontent.com",
            "huggingface.co",
            "cdn-lfs.hf.co",
            "cdn-lfs-us-1.hf.co",
            "cas-bridge.xethub.hf.co"
        )
        allowedHosts.forEach { host ->
            val resolved = SafeDownloadPolicy.resolveAndValidateRedirect(
                currentUrl = "https://huggingface.co/model/file.onnx",
                locationHeader = "https://$host/assets/file.onnx"
            )
            assertEquals("https", resolved.protocol)
            assertEquals(host, resolved.host)
        }

        // Reject http:// scheme downgrade
        assertNotNull(
            runCatching {
                SafeDownloadPolicy.resolveAndValidateRedirect(
                    currentUrl = "https://github.com/exolon/hermestalk-assets/releases/download/v1/pack.sqlite",
                    locationHeader = "http://objects.githubusercontent.com/pack.sqlite"
                )
            }.exceptionOrNull() as? IOException
        )

        // Reject unapproved redirect host
        assertNotNull(
            runCatching {
                SafeDownloadPolicy.resolveAndValidateRedirect(
                    currentUrl = "https://huggingface.co/model/file.onnx",
                    locationHeader = "https://evil.example.org/payload.onnx"
                )
            }.exceptionOrNull() as? IOException
        )

        // Verify Supertonic uses immutable commit SHA, never /resolve/main, and every VoicePack file has 64-hex SHA-256
        assertFalse(VoicePackCatalog.SUPERTONIC_BASE_URL.contains("/resolve/main"))
        assertTrue(VoicePackCatalog.SUPERTONIC_BASE_URL.contains("/resolve/${VoicePackCatalog.SUPERTONIC_COMMIT_SHA}"))
        val shaRegex = Regex("^[0-9a-f]{64}$")
        (VoicePackCatalog.SUPERTONIC_PACK.files + VoicePackCatalog.POCKET_GREEK_PACK.files).forEach { spec ->
            assertTrue("Expected valid SHA-256 for ${spec.remoteFileName}", shaRegex.matches(spec.expectedSha256))
        }

        // Verify staged promotion deletes .part on mismatch and moves on match
        val staged = File(tempFolder.root, "model.onnx.part").apply { writeText("verified-payload") }
        val target = File(tempFolder.root, "active/model.onnx")
        val actualSha = MessageDigest.getInstance("SHA-256")
            .digest(staged.readBytes())
            .joinToString("") { "%02x".format(it) }

        val badSha = "0".repeat(64)
        val mismatchErr = runCatching {
            SafeDownloadPolicy.verifyAndPromoteStagedFile(staged, target, badSha)
        }.exceptionOrNull() as? IOException
        assertNotNull(mismatchErr)
        assertFalse(staged.exists())
        assertFalse(target.exists())

        staged.writeText("verified-payload")
        SafeDownloadPolicy.verifyAndPromoteStagedFile(staged, target, actualSha)
        assertFalse(staged.exists())
        assertTrue(target.isFile)
        assertEquals("verified-payload", target.readText())
    }

    @Test
    fun zipSecurityGuardAndObzArchiveRejectTraversalAndLimitsWhileAllowingNestedAssets() {
        val sandbox = File(tempFolder.root, "obz_extract").apply { mkdirs() }

        listOf("../evil.json", "boards/../../evil.obf", "/etc/passwd", "C:\\evil.obf", "bad\u0000.obf").forEach { bad ->
            assertFalse("Expected unsafe entry rejection for $bad", ObzArchiveManager.isSafeZipEntryName(bad, sandbox))
            assertNotNull(runCatching { ZipSecurityGuard.resolveSafeZipEntryFile(sandbox, bad) }.exceptionOrNull())
        }

        listOf("manifest.json", "boards/home.obf", "images/sym_apple.webp", "sounds/mom.m4a").forEach { ok ->
            assertTrue("Expected safe entry acceptance for $ok", ObzArchiveManager.isSafeZipEntryName(ok, sandbox))
            val resolved = ZipSecurityGuard.resolveSafeZipEntryFile(sandbox, ok)
            assertTrue(resolved.canonicalPath.startsWith(sandbox.canonicalPath + File.separator))
        }

        assertEquals(2_000, ZipSecurityGuard.MAX_ZIP_ENTRIES)
        assertEquals(250L * 1024L * 1024L, ZipSecurityGuard.MAX_UNCOMPRESSED_BYTES)

        val validBoardJson = ObfJson.codec.encodeToString(
            ObfBoard.serializer(),
            ObfBoard(
                id = "home",
                name = "Αρχική",
                buttons = listOf(ObfButton(id = "b1", label = "Νερό")),
                grid = ObfGrid(rows = 1, columns = 1, order = listOf(listOf("b1")))
            )
        )
        val validZipBytes = ByteArrayOutputStream().apply {
            ZipOutputStream(this).use { zos ->
                zos.putNextEntry(ZipEntry("boards/home.obf"))
                zos.write(validBoardJson.toByteArray(Charsets.UTF_8))
                zos.closeEntry()
                zos.putNextEntry(ZipEntry("images/water.webp"))
                zos.write(byteArrayOf(1, 2, 3))
                zos.closeEntry()
            }
        }.toByteArray()
        val preview = ObzArchiveManager.inspectImportStream(ByteArrayInputStream(validZipBytes))
        assertEquals(1, preview.boardCount)
        assertTrue("images/water.webp" in preview.payload.embeddedImages)

        val traversalZipBytes = ByteArrayOutputStream().apply {
            ZipOutputStream(this).use { zos ->
                zos.putNextEntry(ZipEntry("a/../../evil.json"))
                zos.write("{}".toByteArray())
                zos.closeEntry()
            }
        }.toByteArray()
        val slipErr = runCatching {
            ObzArchiveManager.inspectImportStream(ByteArrayInputStream(traversalZipBytes))
        }.exceptionOrNull() as? ObzImportException
        assertNotNull(slipErr)
        assertEquals(ObzImportErrorReason.ZIP_SLIP, slipErr!!.reason)
    }

    @Test
    fun symbolSearchSqlIsFixedParameterizedAndHandlesSqlMetacharactersSafely() {
        assertFalse(SymbolSearchSql.LIKE_FALLBACK_QUERY.contains("\$"))
        assertTrue(SymbolSearchSql.LIKE_FALLBACK_QUERY.contains("WHERE normalized_search LIKE ? ESCAPE '\\'"))
        assertTrue(SymbolSearchSql.FTS5_QUERY.contains("WHERE symbols_fts MATCH ?"))

        assertEquals("a\\%b\\_c\\\\d", SymbolSearchSql.escapeLikePattern("a%b_c\\d"))

        listOf("'", "%", "_", "\"", "'; DROP TABLE symbols; --", "νερό%_\"'").forEach { hostile ->
            val fts = GreekQueryNormalizer.buildFtsPrefixMatch(hostile)
            assertFalse(fts.contains("'"))
            assertFalse(fts.contains(";"))
            // Only balanced token quotes like `"τοκεν"*` remain, never raw injection characters
            val selection = SymbolSearchSql.buildLikeFallbackSelection(hostile, 40)
            if (selection != null) {
                val (args, _) = selection
                assertEquals(2, args.size)
                assertFalse(args[0].contains("'"))
                assertFalse(args[0].contains(";"))
            }
        }
    }

    @Test
    fun sensitiveClipboardPdfPruneChangelogAndClinicalCreditMatchBuild23Spec() {
        assertFalse(SensitiveClipboardHelper.shouldMarkSensitive(32))
        assertTrue(SensitiveClipboardHelper.shouldMarkSensitive(33))

        val cacheDir = File(tempFolder.root, "cache").apply { mkdirs() }
        val exportsDir = File(cacheDir, "exports").apply { mkdirs() }
        val stalePdf = File(exportsDir, "old.pdf").apply {
            writeText("old")
            setLastModified(1_000L)
        }
        val freshPdf = File(exportsDir, "new.pdf").apply {
            writeText("new")
            setLastModified(BoardPdfExporter.STALE_EXPORT_MAX_AGE_MS + 10_000L)
        }
        BoardPdfExporter.pruneStaleExports(
            cacheDir = cacheDir,
            nowMs = BoardPdfExporter.STALE_EXPORT_MAX_AGE_MS + 50_000L
        )
        assertFalse(stalePdf.exists())
        assertTrue(freshPdf.exists())

        val latest = AppChangelog.entries.first()
        assertEquals("0.9.12", latest.version)
        assertEquals(23, latest.buildNumber)

        val resDir = listOf(
            File("src/main/res"),
            File("app/src/main/res"),
            File("android/app/src/main/res")
        ).first { it.isDirectory }
        val enStrings = File(resDir, "values/strings.xml").readText(Charsets.UTF_8)
        val elStrings = File(resDir, "values-el/strings.xml").readText(Charsets.UTF_8)

        assertTrue(enStrings.contains("""name="changelog_v0912""""))
        assertTrue(elStrings.contains("""name="changelog_v0912""""))
        assertTrue(enStrings.contains("Athena Kakoyianni, SLP"))
        assertTrue(elStrings.contains("Αθηνά Κακογιάννη, Λογοθεραπεύτρια"))
        assertTrue(File(resDir, "xml/data_extraction_rules.xml").isFile)
        assertTrue(File(resDir, "xml/backup_rules.xml").isFile)
    }
}
