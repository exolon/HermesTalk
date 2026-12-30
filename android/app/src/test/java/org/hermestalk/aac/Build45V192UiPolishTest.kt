package org.hermestalk.aac

import org.hermestalk.aac.audio.SpeechEngineId
import org.hermestalk.aac.audio.SpeechLanguageRouter
import org.hermestalk.aac.data.model.AppChangelog
import org.hermestalk.aac.keyboard.KeyboardLanguage
import org.hermestalk.aac.ui.components.keyboardDraftPlaceholderRes
import org.hermestalk.aac.ui.state.CaregiverExperienceTier
import org.hermestalk.aac.ui.state.CaregiverTierPolicy
import org.hermestalk.aac.ui.state.SettingsLayoutPolicy
import org.hermestalk.aac.ui.theme.ScreenFeelPreset
import org.hermestalk.aac.ui.theme.ThemeMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

class Build45V192UiPolishTest {

    @Test
    fun keyboardDraftPlaceholderMatchesActiveKeyboardLanguageAndExistsInEnAndEl() {
        assertEquals(
            R.string.keyboard_draft_placeholder,
            keyboardDraftPlaceholderRes(KeyboardLanguage.GREEK)
        )
        assertEquals(
            R.string.keyboard_draft_placeholder_en,
            keyboardDraftPlaceholderRes(KeyboardLanguage.ENGLISH)
        )

        val enStrings = loadStringsMap(
            "src/main/res/values/strings.xml",
            "app/src/main/res/values/strings.xml",
            "android/app/src/main/res/values/strings.xml"
        )
        val elStrings = loadStringsMap(
            "src/main/res/values-el/strings.xml",
            "app/src/main/res/values-el/strings.xml",
            "android/app/src/main/res/values-el/strings.xml"
        )

        assertTrue(enStrings["keyboard_draft_placeholder_en"]?.contains("English") == true)
        assertTrue(elStrings["keyboard_draft_placeholder_en"]?.contains("αγγλικά") == true)
        assertFalse(enStrings["strip_undo_clear_cd"].isNullOrBlank())
        assertFalse(elStrings["strip_undo_clear_cd"].isNullOrBlank())
        assertFalse(enStrings["changelog_v192"].isNullOrBlank())
        assertFalse(elStrings["changelog_v192"].isNullOrBlank())
    }

    @Test
    fun twoPaneTabletHidesDuplicateSlimTierPillAndOuterTopBarBackArrow() {
        // Two-pane tablet: full 3-button Caregiver Experience Level bar is always visible in the left rail,
        // so the right-pane slim filter pill must stay hidden across all tiers.
        for (tier in CaregiverExperienceTier.entries) {
            assertFalse(
                "Slim pill must be hidden in two-pane mode for $tier",
                CaregiverTierPolicy.shouldShowSlimTierFilterPill(
                    activeTier = tier,
                    isInSubView = false,
                    useTwoPane = true
                )
            )
        }

        // Single-pane phone / narrow portrait: slim filter pill shows on category detail screens when filtered.
        assertTrue(
            CaregiverTierPolicy.shouldShowSlimTierFilterPill(
                activeTier = CaregiverExperienceTier.FIRST_TIME,
                isInSubView = false,
                useTwoPane = false
            )
        )
        assertTrue(
            CaregiverTierPolicy.shouldShowSlimTierFilterPill(
                activeTier = CaregiverExperienceTier.SOME_EXPERIENCE,
                isInSubView = false,
                useTwoPane = false
            )
        )
        assertFalse(
            CaregiverTierPolicy.shouldShowSlimTierFilterPill(
                activeTier = CaregiverExperienceTier.EXPERIENCED,
                isInSubView = false,
                useTwoPane = false
            )
        )
        assertFalse(
            CaregiverTierPolicy.shouldShowSlimTierFilterPill(
                activeTier = CaregiverExperienceTier.SOME_EXPERIENCE,
                isInSubView = true,
                useTwoPane = false
            )
        )

        // Two-pane sub-views (`Changelog`, `Credits & Licenses`, `Help & Guide`, `Boards`, `Symbols`)
        // keep a single breadcrumb back arrow in the right pane and omit the duplicate outer TopAppBar arrow/title.
        assertFalse(
            SettingsLayoutPolicy.shouldShowOuterTopBarBackArrow(
                useTwoPane = true,
                isCompactDetailOpen = true,
                isInSubView = true
            )
        )
        assertFalse(SettingsLayoutPolicy.shouldShowSubViewTitleInOuterTopBar(useTwoPane = true))

        // Single-pane preserves outer TopAppBar back navigation & sub-view title.
        assertTrue(
            SettingsLayoutPolicy.shouldShowOuterTopBarBackArrow(
                useTwoPane = false,
                isCompactDetailOpen = true,
                isInSubView = false
            )
        )
        assertTrue(
            SettingsLayoutPolicy.shouldShowOuterTopBarBackArrow(
                useTwoPane = false,
                isCompactDetailOpen = false,
                isInSubView = true
            )
        )
        assertFalse(
            SettingsLayoutPolicy.shouldShowOuterTopBarBackArrow(
                useTwoPane = false,
                isCompactDetailOpen = false,
                isInSubView = false
            )
        )
        assertTrue(SettingsLayoutPolicy.shouldShowSubViewTitleInOuterTopBar(useTwoPane = false))
        assertEquals(680, SettingsLayoutPolicy.WIDE_MODAL_MAX_WIDTH_DP)
    }

    @Test
    fun appearanceChipsHaveMutuallyExclusiveSingleActiveSelection() {
        val states = listOf(
            ThemeMode.AUTO to false,
            ThemeMode.AUTO to true,
            ThemeMode.LIGHT to false,
            ThemeMode.SOFT_LIGHT to false,
            ThemeMode.DARK to false,
            ThemeMode.DARK to true
        )
        for ((mode, oled) in states) {
            val activeFeel = ScreenFeelPreset.fromSettings(mode, oled)
            val selectedCount = listOf(
                mode == ThemeMode.AUTO,
                activeFeel == ScreenFeelPreset.CRISP_WHITE,
                activeFeel == ScreenFeelPreset.SOFT_OFF_WHITE,
                activeFeel == ScreenFeelPreset.DARK,
                activeFeel == ScreenFeelPreset.OLED_BLACK
            ).count { it }
            assertEquals("Expected exactly 1 checked Appearance chip for ($mode, oled=$oled)", 1, selectedCount)
        }
    }

    @Test
    fun supertonic3RoutesEnglishTestPhraseToSupertonicEnglish() {
        val detectedLang = SpeechLanguageRouter.detectLanguage("Hello, I am ready to talk.", boardLocale = "el-GR")
        assertEquals(SpeechLanguageRouter.LANG_ENGLISH, detectedLang)
        val route = SpeechLanguageRouter.resolveRoute(
            requestedEngineId = SpeechEngineId.SUPERTONIC,
            language = detectedLang,
            isSupertonicInstalled = true,
            isPocketInstalled = false
        )
        assertEquals(SpeechEngineId.SUPERTONIC, route.engineId)
        assertEquals(SpeechLanguageRouter.LANG_ENGLISH, route.language)
    }

    @Test
    fun version192Build45ChangelogIsPresentAndBuild49IsAtHead() {
        val enStrings = loadStringsMap(
            "app/src/main/res/values/strings.xml",
            "src/main/res/values/strings.xml"
        )
        val elStrings = loadStringsMap(
            "app/src/main/res/values-el/strings.xml",
            "src/main/res/values-el/strings.xml"
        )
        assertFalse(enStrings["changelog_v1111"].isNullOrBlank())
        assertFalse(elStrings["changelog_v1111"].isNullOrBlank())
        assertFalse(enStrings["changelog_v1110"].isNullOrBlank())
        assertFalse(elStrings["changelog_v1110"].isNullOrBlank())
        assertFalse(enStrings["changelog_v1100"].isNullOrBlank())
        assertFalse(elStrings["changelog_v1100"].isNullOrBlank())
        assertFalse(enStrings["changelog_v193"].isNullOrBlank())
        assertFalse(elStrings["changelog_v193"].isNullOrBlank())

        val latest = AppChangelog.entries.first()
        assertEquals("1.11.1", latest.version)
        assertEquals(49, latest.buildNumber)
        assertEquals("2026-12-30", latest.date)
        assertEquals(R.string.changelog_v1111, latest.summaryRes)

        val build48 = AppChangelog.entries.first { it.buildNumber == 48 }
        assertEquals("1.11.0", build48.version)
        assertEquals("2026-12-29", build48.date)
        assertEquals(R.string.changelog_v1110, build48.summaryRes)

        val build47 = AppChangelog.entries.first { it.buildNumber == 47 }
        assertEquals("1.10.0", build47.version)
        assertEquals("2026-12-28", build47.date)
        assertEquals(R.string.changelog_v1100, build47.summaryRes)

        val build46 = AppChangelog.entries.first { it.buildNumber == 46 }
        assertEquals("1.9.3", build46.version)
        assertEquals("2026-12-26", build46.date)
        assertEquals(R.string.changelog_v193, build46.summaryRes)

        val build45 = AppChangelog.entries.first { it.buildNumber == 45 }
        assertEquals("1.9.2", build45.version)
        assertEquals("2026-12-23", build45.date)
        assertEquals(R.string.changelog_v192, build45.summaryRes)
        assertTrue(AppChangelog.entries.any { it.version == "1.9.1" && it.buildNumber == 44 })
        assertTrue(AppChangelog.entries.any { it.version == "1.9.0" && it.buildNumber == 43 })
    }

    private fun loadStringsMap(vararg pathCandidates: String): Map<String, String> {
        val xmlFile = pathCandidates.map(::File).firstOrNull { it.isFile }
            ?: error("strings.xml not found in ${pathCandidates.toList()}")
        val doc = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(xmlFile)
        val nodes = doc.getElementsByTagName("string")
        val map = mutableMapOf<String, String>()
        for (i in 0 until nodes.length) {
            val node = nodes.item(i)
            val name = node.attributes?.getNamedItem("name")?.nodeValue ?: continue
            map[name] = node.textContent
        }
        return map
    }
}
