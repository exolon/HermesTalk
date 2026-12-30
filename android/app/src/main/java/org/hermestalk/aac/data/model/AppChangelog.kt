package org.hermestalk.aac.data.model

import androidx.annotation.StringRes
import org.hermestalk.aac.R

data class ChangelogEntry(
    val version: String,
    val buildNumber: Int,
    val date: String,
    @StringRes val summaryRes: Int
)

object AppChangelog {
    val entries: List<ChangelogEntry> = listOf(
        ChangelogEntry(
            version = "1.11.1",
            buildNumber = 49,
            date = "2026-12-30",
            summaryRes = R.string.changelog_v1111
        ),
        ChangelogEntry(
            version = "1.11.0",
            buildNumber = 48,
            date = "2026-12-29",
            summaryRes = R.string.changelog_v1110
        ),
        ChangelogEntry(
            version = "1.10.0",
            buildNumber = 47,
            date = "2026-12-28",
            summaryRes = R.string.changelog_v1100
        ),
        ChangelogEntry(
            version = "1.9.3",
            buildNumber = 46,
            date = "2026-12-26",
            summaryRes = R.string.changelog_v193
        ),
        ChangelogEntry(
            version = "1.9.2",
            buildNumber = 45,
            date = "2026-12-23",
            summaryRes = R.string.changelog_v192
        ),
        ChangelogEntry(
            version = "1.9.1",
            buildNumber = 44,
            date = "2026-12-23",
            summaryRes = R.string.changelog_v191
        ),
        ChangelogEntry(
            version = "1.9.0",
            buildNumber = 43,
            date = "2026-12-23",
            summaryRes = R.string.changelog_v190
        ),
        ChangelogEntry(
            version = "1.8.3",
            buildNumber = 42,
            date = "2026-12-22",
            summaryRes = R.string.changelog_v183
        ),
        ChangelogEntry(
            version = "1.8.2",
            buildNumber = 41,
            date = "2026-12-21",
            summaryRes = R.string.changelog_v182
        ),
        ChangelogEntry(
            version = "1.8.1",
            buildNumber = 40,
            date = "2026-12-21",
            summaryRes = R.string.changelog_v181
        ),
        ChangelogEntry(
            version = "1.8.0",
            buildNumber = 39,
            date = "2026-12-21",
            summaryRes = R.string.changelog_v180
        ),
        ChangelogEntry(
            version = "1.7.2",
            buildNumber = 37,
            date = "2026-12-19",
            summaryRes = R.string.changelog_v172
        ),
        ChangelogEntry(
            version = "1.7.1",
            buildNumber = 36,
            date = "2026-12-18",
            summaryRes = R.string.changelog_v171
        ),
        ChangelogEntry(
            version = "1.7.0",
            buildNumber = 35,
            date = "2026-12-16",
            summaryRes = R.string.changelog_v170
        ),
        ChangelogEntry(
            version = "1.6.4",
            buildNumber = 34,
            date = "2026-12-16",
            summaryRes = R.string.changelog_v164
        ),
        ChangelogEntry(
            version = "1.6.3",
            buildNumber = 33,
            date = "2026-12-15",
            summaryRes = R.string.changelog_v163
        ),
        ChangelogEntry(
            version = "1.6.2",
            buildNumber = 32,
            date = "2026-12-15",
            summaryRes = R.string.changelog_v162
        ),
        ChangelogEntry(
            version = "1.6.1",
            buildNumber = 31,
            date = "2026-12-15",
            summaryRes = R.string.changelog_v161
        ),
        ChangelogEntry(
            version = "1.6.0",
            buildNumber = 30,
            date = "2026-12-15",
            summaryRes = R.string.changelog_v160
        ),
        ChangelogEntry(
            version = "1.5.0",
            buildNumber = 29,
            date = "2026-12-14",
            summaryRes = R.string.changelog_v150
        ),
        ChangelogEntry(
            version = "1.4.0",
            buildNumber = 28,
            date = "2026-12-14",
            summaryRes = R.string.changelog_v140
        ),
        ChangelogEntry(
            version = "1.3.0",
            buildNumber = 27,
            date = "2026-12-14",
            summaryRes = R.string.changelog_v130
        ),
        ChangelogEntry(
            version = "1.2.1",
            buildNumber = 26,
            date = "2026-12-13",
            summaryRes = R.string.changelog_v121
        ),
        ChangelogEntry(
            version = "1.2.0",
            buildNumber = 25,
            date = "2026-12-12",
            summaryRes = R.string.changelog_v120
        ),
        ChangelogEntry(
            version = "1.1.0",
            buildNumber = 24,
            date = "2026-12-12",
            summaryRes = R.string.changelog_v110
        ),
        ChangelogEntry(
            version = "0.9.12",
            buildNumber = 23,
            date = "2026-12-12",
            summaryRes = R.string.changelog_v0912
        ),
        ChangelogEntry(
            version = "0.9.11",
            buildNumber = 22,
            date = "2026-12-11",
            summaryRes = R.string.changelog_v0911
        ),
        ChangelogEntry(
            version = "0.9.10",
            buildNumber = 21,
            date = "2026-12-11",
            summaryRes = R.string.changelog_v0910
        ),
        ChangelogEntry(
            version = "0.9.9",
            buildNumber = 20,
            date = "2026-12-11",
            summaryRes = R.string.changelog_v099
        ),
        ChangelogEntry(
            version = "0.9.8",
            buildNumber = 19,
            date = "2026-12-10",
            summaryRes = R.string.changelog_v098
        ),
        ChangelogEntry(
            version = "0.9.7",
            buildNumber = 18,
            date = "2026-12-10",
            summaryRes = R.string.changelog_v097
        ),
        ChangelogEntry(
            version = "0.9.6",
            buildNumber = 17,
            date = "2026-12-10",
            summaryRes = R.string.changelog_v096
        ),
        ChangelogEntry(
            version = "0.9.5",
            buildNumber = 16,
            date = "2026-12-10",
            summaryRes = R.string.changelog_v095
        ),
        ChangelogEntry(
            version = "0.9.4",
            buildNumber = 15,
            date = "2026-12-10",
            summaryRes = R.string.changelog_v094
        ),
        ChangelogEntry(
            version = "0.9.3",
            buildNumber = 14,
            date = "2026-12-10",
            summaryRes = R.string.changelog_v093
        ),
        ChangelogEntry(
            version = "0.9.2",
            buildNumber = 13,
            date = "2026-12-10",
            summaryRes = R.string.changelog_v092
        ),
        ChangelogEntry(
            version = "0.9.1",
            buildNumber = 12,
            date = "2026-12-10",
            summaryRes = R.string.changelog_v091
        ),
        ChangelogEntry(
            version = "0.9.0",
            buildNumber = 11,
            date = "2026-12-09",
            summaryRes = R.string.changelog_v090
        ),
        ChangelogEntry(
            version = "0.8.0",
            buildNumber = 10,
            date = "2026-12-09",
            summaryRes = R.string.changelog_v080
        ),
        ChangelogEntry(
            version = "0.7.0",
            buildNumber = 9,
            date = "2026-12-09",
            summaryRes = R.string.changelog_v070
        ),
        ChangelogEntry(
            version = "0.6.0",
            buildNumber = 8,
            date = "2026-12-09",
            summaryRes = R.string.changelog_v060
        ),
        ChangelogEntry(
            version = "0.5.0",
            buildNumber = 7,
            date = "2026-12-09",
            summaryRes = R.string.changelog_v050
        ),
        ChangelogEntry(
            version = "0.4.0",
            buildNumber = 6,
            date = "2026-12-09",
            summaryRes = R.string.changelog_v040
        ),
        ChangelogEntry(
            version = "0.3.0",
            buildNumber = 5,
            date = "2026-12-08",
            summaryRes = R.string.changelog_v030
        ),
        ChangelogEntry(
            version = "0.2.0",
            buildNumber = 4,
            date = "2026-12-08",
            summaryRes = R.string.changelog_v020
        ),
        ChangelogEntry(
            version = "0.1.1",
            buildNumber = 3,
            date = "2026-12-08",
            summaryRes = R.string.changelog_v011
        ),
        ChangelogEntry(
            version = "0.1.0",
            buildNumber = 1,
            date = "2026-12-07",
            summaryRes = R.string.changelog_v010
        )
    )
}
