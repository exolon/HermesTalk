package org.hermestalk.aac.security

import org.hermestalk.aac.data.model.AppChangelog
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.io.IOException

/**
 * Pure JVM unit tests for Build 26 (`v1.2.1`):
 * - Multi-level Hugging Face CDN / Xet subdomain allowlisting with strict anti-spoofing guards
 * - Build 26 changelog & Voices & Speech bilingual copy verification
 */
class Build26FixesTest {

    @Test
    fun safeDownloadPolicyAcceptsMultiLevelHuggingFaceCdnAndXetHttpsHosts() {
        val allowedUrls = listOf(
            "https://us.aws.cdn.hf.co/repos/supertonic/model.onnx",
            "https://us.gcp.cdn.hf.co/repos/supertonic/model.onnx",
            "https://cas-server.xethub.hf.co/reconstruction/abc123",
            "https://transfer.xethub.hf.co/blobs/def456",
            "https://xethub-eu.hf.co/blobs/xyz789",
            "https://cdn-lfs-us-1.hf.co/repos/supertonic/vocoder.int8.onnx",
            "https://hf.co/csukuangfj2/file.bin",
            "https://huggingface.co/csukuangfj2/sherpa-onnx-supertonic-3-tts-int8-2026-05-11/resolve/cca5a0e6c96e1d2c720986bf7e75fcc81dee3ae4/tts.json",
            "https://cdn.huggingface.co/models/file.onnx"
        )

        allowedUrls.forEach { targetUrl ->
            val validated = SafeDownloadPolicy.validateHttpsUrl(targetUrl)
            assertEquals("https", validated.protocol)
            assertTrue("Expected allowed host for $targetUrl", SafeDownloadPolicy.isAllowedHost(validated.host))

            val redirected = SafeDownloadPolicy.resolveAndValidateRedirect(
                currentUrl = "https://huggingface.co/csukuangfj2/file.onnx",
                locationHeader = targetUrl
            )
            assertEquals(validated.host, redirected.host)
        }
    }

    @Test
    fun safeDownloadPolicyRejectsHttpDowngradesAndSuffixSpoofedHosts() {
        val blockedUrls = listOf(
            "http://us.aws.cdn.hf.co/repos/supertonic/model.onnx",
            "http://huggingface.co/csukuangfj2/file.onnx",
            "https://evil-hf.co/repos/supertonic/model.onnx",
            "https://hf.co.attacker.com/repos/supertonic/model.onnx",
            "https://hf.co.evil.com/repos/supertonic/model.onnx",
            "https://not-huggingface.co/repos/supertonic/model.onnx",
            "https://huggingface.co.evil.org/repos/supertonic/model.onnx",
            "https://user:pass@us.aws.cdn.hf.co/repos/supertonic/model.onnx"
        )

        blockedUrls.forEach { badUrl ->
            val err = runCatching {
                SafeDownloadPolicy.validateHttpsUrl(badUrl)
            }.exceptionOrNull() as? IOException
            assertNotNull("Expected IOException rejecting $badUrl", err)
        }

        // Direct host validator edge checks
        assertFalse(SafeDownloadPolicy.isAllowedHost(""))
        assertFalse(SafeDownloadPolicy.isAllowedHost(".hf.co"))
        assertFalse(SafeDownloadPolicy.isAllowedHost("evil-hf.co"))
        assertFalse(SafeDownloadPolicy.isAllowedHost("not-huggingface.co"))
        assertFalse(SafeDownloadPolicy.isAllowedHost("hf.co.attacker.com"))
    }

    @Test
    fun build26ChangelogAndBilingualVoicesCopyAreSynchronized() {
        val build26 = AppChangelog.entries.first { it.buildNumber == 26 }
        assertEquals("1.2.1", build26.version)
        assertEquals(26, build26.buildNumber)

        val resDir = listOf(
            File("src/main/res"),
            File("app/src/main/res"),
            File("android/app/src/main/res")
        ).first { it.isDirectory }
        val enStrings = File(resDir, "values/strings.xml").readText(Charsets.UTF_8)
        val elStrings = File(resDir, "values-el/strings.xml").readText(Charsets.UTF_8)

        assertTrue(enStrings.contains("""name="changelog_v121""""))
        assertTrue(elStrings.contains("""name="changelog_v121""""))
        assertTrue(enStrings.contains("""<string name="settings_group_voice_engine">Voice Engine</string>"""))
        assertTrue(elStrings.contains("""<string name="settings_group_voice_engine">Μηχανή φωνής</string>"""))
        assertFalse(enStrings.contains("generate AI-synthesized Greek speech"))
        assertFalse(elStrings.contains("παράγουν συνθετική ελληνική ομιλία"))
    }
}
