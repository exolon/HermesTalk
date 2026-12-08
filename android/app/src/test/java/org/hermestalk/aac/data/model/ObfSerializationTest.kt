package org.hermestalk.aac.data.model

import kotlinx.serialization.encodeToString
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class ObfSerializationTest {

    @Test
    fun obfBoardRoundTripPreservesAllHermesExtensionsAndHiddenSlots() {
        val rawJson = """
            {
              "format": "open-board-0.1",
              "id": "00000000-0000-4000-8000-000000000002",
              "locale": "el",
              "name": "Φαγητό",
              "ext_hermes_board_type": "grid",
              "ext_hermes_pinned_core_board_id": "00000000-0000-4000-8000-000000000001",
              "ext_hermes_paging_mode": "vertical_snap",
              "ext_hermes_page_rows": 2,
              "ext_hermes_auto_return": "always",
              "ext_hermes_context_tags": ["mealtime"],
              "ext_hermes_layout_geometry": {
                "cell_gap_dp": 8,
                "grid_padding_dp": 12
              },
              "grid": {
                "rows": 4,
                "columns": 2,
                "order": [
                  ["b1e7c100-1111-4000-8000-000000000001", "b1e7c100-1111-4000-8000-000000000002"],
                  ["b1e7c100-1111-4000-8000-000000000003", null],
                  ["b1e7c100-1111-4000-8000-000000000004", null],
                  [null, null]
                ]
              },
              "buttons": [
                {
                  "id": "b1e7c100-1111-4000-8000-000000000001",
                  "label": "μήλο",
                  "vocalization": "κόκκινο μήλο",
                  "image_id": "img_apple",
                  "ext_hermes_style_id": "fitzgerald_noun",
                  "ext_hermes_visibility": "visible",
                  "ext_hermes_text_position": "below",
                  "ext_hermes_grammar": {
                    "lemma": "μήλο",
                    "pos": "noun",
                    "gender": "neuter",
                    "number": "singular",
                    "case": "accusative",
                    "person": null,
                    "lock_form": false
                  },
                  "ext_hermes_behavior": {
                    "kind": "word",
                    "speak_on_tap": true,
                    "delay_ms": 0,
                    "modifier_op": null,
                    "sequence_items": [],
                    "countdown_sec": null
                  }
                },
                {
                  "id": "b1e7c100-1111-4000-8000-000000000002",
                  "label": "μπανάνα",
                  "ext_hermes_visibility": "hidden_slot",
                  "ext_hermes_text_position": "inherit"
                },
                {
                  "id": "b1e7c100-1111-4000-8000-000000000003",
                  "label": "Κώστας",
                  "ext_hermes_visibility": "visible",
                  "ext_hermes_grammar": {
                    "lemma": "Κώστας",
                    "pos": "proper_noun",
                    "gender": "masculine",
                    "number": "singular",
                    "case": "nominative",
                    "person": null,
                    "lock_form": true
                  }
                },
                {
                  "id": "b1e7c100-1111-4000-8000-000000000004",
                  "label": "νερό",
                  "ext_hermes_visibility": "visible"
                }
              ],
              "images": [
                {
                  "id": "img_apple",
                  "path": "assets/images/9f86d081884c7d65.webp",
                  "content_type": "image/webp"
                }
              ],
              "sounds": []
            }
        """.trimIndent()

        val decoded = ObfJson.codec.decodeFromString<ObfBoard>(rawJson)
        val reEncoded = ObfJson.codec.encodeToString(decoded)
        val roundTripped = ObfJson.codec.decodeFromString<ObfBoard>(reEncoded)

        assertEquals(decoded, roundTripped)
        assertEquals("vertical_snap", roundTripped.extHermesPagingMode)
        assertEquals(2, roundTripped.extHermesPageRows)
        assertEquals("always", roundTripped.extHermesAutoReturn)

        val buttons = roundTripped.buttonMap()
        val apple = buttons.getValue("b1e7c100-1111-4000-8000-000000000001")
        assertEquals("κόκκινο μήλο", apple.spokenText)
        assertEquals("μήλο", apple.extHermesGrammar?.lemma)

        val hidden = buttons.getValue("b1e7c100-1111-4000-8000-000000000002")
        assertTrue(hidden.isHiddenSlot)
        assertEquals("b1e7c100-1111-4000-8000-000000000002", roundTripped.grid.order[0][1])

        val lockedName = buttons.getValue("b1e7c100-1111-4000-8000-000000000003")
        assertTrue(lockedName.extHermesGrammar?.lockForm == true)
    }

    @Test
    fun userProfileAndTalkbookRoundTripSafely() {
        val profile = UserProfile(
            id = "p0000000-0000-4000-8000-000000000001",
            name = "Test Profile"
        )
        val encodedProfile = ObfJson.codec.encodeToString(profile)
        val decodedProfile = ObfJson.codec.decodeFromString<UserProfile>(encodedProfile)
        assertEquals(profile, decodedProfile)
        assertFalse(decodedProfile.accessFlags.loggingOptIn)
        assertTrue(decodedProfile.accessFlags.highlightSpokenWord)

        val talkbook = Talkbook(
            activeBoardsetId = "dev-boardset-0001",
            boardsets = listOf(
                TalkbookBoardsetEntry(
                    id = "dev-boardset-0001",
                    name = "Dev Greek",
                    path = "boardsets/dev-boardset-0001"
                )
            )
        )
        val encodedTalkbook = ObfJson.codec.encodeToString(talkbook)
        val decodedTalkbook = ObfJson.codec.decodeFromString<Talkbook>(encodedTalkbook)
        assertEquals(talkbook, decodedTalkbook)
    }

    @Test
    fun bundledDevBoardsetAssetsConformToAdr001Schema() {
        val assetRoot = File("src/main/assets/dev_boardset")
        assertTrue("Expected dev_boardset assets at ${assetRoot.absolutePath}", assetRoot.exists())

        val manifest = ObfJson.codec.decodeFromString<BoardManifest>(
            File(assetRoot, "manifest.json").readText(Charsets.UTF_8)
        )
        assertEquals("open-board-manifest-0.1", manifest.format)
        assertEquals(4, manifest.paths.boards.size)
        assertNotNull(manifest.extHermesBoardset)

        val styles = ObfJson.codec.decodeFromString<StyleCatalog>(
            File(assetRoot, "styles.json").readText(Charsets.UTF_8)
        )
        assertTrue(styles.styles.containsKey("fitzgerald_noun"))

        val profile = ObfJson.codec.decodeFromString<UserProfile>(
            File(assetRoot, "profiles/default.json").readText(Charsets.UTF_8)
        )
        assertEquals(2000, profile.lock.holdMs)
        assertNull(profile.ttsVoiceName)

        val homeBoard = ObfJson.codec.decodeFromString<ObfBoard>(
            File(assetRoot, "boards/home.obf").readText(Charsets.UTF_8)
        )
        assertEquals(3, homeBoard.extHermesPageRows)
        assertEquals(6, homeBoard.grid.rows)
        val hiddenCount = homeBoard.buttons.count { it.isHiddenSlot }
        assertEquals(2, hiddenCount)

        val foodBoard = ObfJson.codec.decodeFromString<ObfBoard>(
            File(assetRoot, "boards/food.obf").readText(Charsets.UTF_8)
        )
        assertEquals("always", foodBoard.extHermesAutoReturn)
        assertEquals(6, foodBoard.grid.rows)

        val coreBoard = ObfJson.codec.decodeFromString<ObfBoard>(
            File(assetRoot, "boards/core.obf").readText(Charsets.UTF_8)
        )
        assertEquals(6, coreBoard.buttons.size)
    }

    @Test
    fun userProfilePersistsTtsVoiceNameAndHandlesLegacyProfilesWithoutField() {
        val withVoice = UserProfile(
            id = "p0000000-0000-4000-8000-000000000001",
            name = "Voice Profile",
            ttsVoiceName = "el-gr-x-kaf-local"
        )
        val encoded = ObfJson.codec.encodeToString(withVoice)
        val decoded = ObfJson.codec.decodeFromString<UserProfile>(encoded)
        assertEquals("el-gr-x-kaf-local", decoded.ttsVoiceName)

        val legacyJsonWithoutVoiceName = """
            {
              "schema_version": "0.1",
              "id": "p0000000-0000-4000-8000-000000000099",
              "name": "Legacy Profile"
            }
        """.trimIndent()
        val legacyDecoded = ObfJson.codec.decodeFromString<UserProfile>(legacyJsonWithoutVoiceName)
        assertNull(legacyDecoded.ttsVoiceName)
    }

    @Test
    fun userProfilePersistsSpeechRateAndPitch() {
        val tunedProfile = UserProfile(
            id = "p0000000-0000-4000-8000-000000000002",
            name = "Tuned Voice Profile",
            ttsVoiceName = "el-gr-x-vfz-local",
            tts = TtsConfig(
                engine = "android_system",
                voiceId = "el-GR-default",
                rate = 0.85f,
                pitch = 1.15f
            )
        )

        val encoded = ObfJson.codec.encodeToString(tunedProfile)
        val decoded = ObfJson.codec.decodeFromString<UserProfile>(encoded)

        assertEquals(0.85f, decoded.tts.rate, 0.001f)
        assertEquals(1.15f, decoded.tts.pitch, 0.001f)
        assertEquals("el-gr-x-vfz-local", decoded.ttsVoiceName)
    }

    @Test
    fun userProfilePersistsSpeechEngineIdAndNeuralSpeakerIdWithSafeDefaults() {
        val neuralProfile = UserProfile(
            id = "p0000000-0000-4000-8000-000000000003",
            name = "Neural Voice Profile",
            speechEngineId = "supertonic-3-int8",
            neuralSpeakerId = 6
        )

        val encoded = ObfJson.codec.encodeToString(neuralProfile)
        val decoded = ObfJson.codec.decodeFromString<UserProfile>(encoded)

        assertEquals("supertonic-3-int8", decoded.speechEngineId)
        assertEquals(6, decoded.neuralSpeakerId)

        val legacyJson = """{"schema_version":"0.1","id":"p-legacy","name":"Legacy"}"""
        val legacyDecoded = ObfJson.codec.decodeFromString<UserProfile>(legacyJson)
        assertEquals("system", legacyDecoded.speechEngineId)
        assertEquals(0, legacyDecoded.neuralSpeakerId)
    }
}
