package com.nexio.pixiv.ui.data

import androidx.annotation.ArrayRes
import com.nexio.pixiv.R

/**
 * 更新日志条目：版本号、发布日期、逐条说明。
 * 发新版本时在 [changelogData] 顶部追加一条；逐条说明放在 values/changelog.xml。
 */
internal data class ChangelogEntry(
    val version: String,
    val date: String,
    @ArrayRes val changes: Int,
)

internal val changelogData: List<ChangelogEntry> = listOf(
    ChangelogEntry(
        version = "v1.7.2.1",
        date = "2027-01-02",
        changes = R.array.changelog_1_7_2_1,
    ),
    ChangelogEntry(
        version = "v1.7.2",
        date = "2027-01-02",
        changes = R.array.changelog_1_7_2,
    ),
    ChangelogEntry(
        version = "v1.7.1.6",
        date = "2027-01-02",
        changes = R.array.changelog_1_7_1_6,
    ),
    ChangelogEntry(
        version = "v1.7.1.5",
        date = "2027-01-02",
        changes = R.array.changelog_1_7_1_5,
    ),
    ChangelogEntry(
        version = "v1.7.1.4",
        date = "2027-01-01",
        changes = R.array.changelog_1_7_1_4,
    ),
    ChangelogEntry(
        version = "v1.7.1.3",
        date = "2027-01-01",
        changes = R.array.changelog_1_7_1_3,
    ),
    ChangelogEntry(
        version = "v1.7.1.2",
        date = "2026-12-31",
        changes = R.array.changelog_1_7_1_2,
    ),
    ChangelogEntry(
        version = "v1.7.1",
        date = "2026-12-31",
        changes = R.array.changelog_1_7_1,
    ),
    ChangelogEntry(
        version = "v1.7.0.1",
        date = "2026-12-29",
        changes = R.array.changelog_1_7_0_1,
    ),
    ChangelogEntry(
        version = "v1.7.0",
        date = "2026-12-29",
        changes = R.array.changelog_1_7_0,
    ),
    ChangelogEntry(
        version = "v1.6.137",
        date = "2026-12-28",
        changes = R.array.changelog_1_6_137,
    ),
    ChangelogEntry(
        version = "v1.6.136",
        date = "2026-12-27",
        changes = R.array.changelog_1_6_136,
    ),
    ChangelogEntry(
        version = "v1.6.135",
        date = "2026-12-26",
        changes = R.array.changelog_1_6_135,
    ),
    ChangelogEntry(
        version = "v1.6.134",
        date = "2026-12-26",
        changes = R.array.changelog_1_6_134,
    ),
    ChangelogEntry(
        version = "v1.6.133",
        date = "2026-12-25",
        changes = R.array.changelog_1_6_133,
    ),
    ChangelogEntry(
        version = "v1.6.132",
        date = "2026-12-25",
        changes = R.array.changelog_1_6_132,
    ),
    ChangelogEntry(
        version = "v1.6.131",
        date = "2026-12-25",
        changes = R.array.changelog_1_6_131,
    ),
    ChangelogEntry(
        version = "v1.6.130",
        date = "2026-12-25",
        changes = R.array.changelog_1_6_130,
    ),
    ChangelogEntry(
        version = "v1.6.129",
        date = "2026-12-24",
        changes = R.array.changelog_1_6_129,
    ),
    ChangelogEntry(
        version = "v1.6.128",
        date = "2026-12-24",
        changes = R.array.changelog_1_6_128,
    ),
    ChangelogEntry(
        version = "v1.6.127",
        date = "2026-12-23",
        changes = R.array.changelog_1_6_127,
    ),
    ChangelogEntry(
        version = "v1.6.126",
        date = "2026-12-23",
        changes = R.array.changelog_1_6_126,
    ),
    ChangelogEntry(
        version = "v1.6.125",
        date = "2026-12-23",
        changes = R.array.changelog_1_6_125,
    ),
    ChangelogEntry(
        version = "v1.6.124",
        date = "2026-12-23",
        changes = R.array.changelog_1_6_124,
    ),
    ChangelogEntry(
        version = "v1.6.123",
        date = "2026-12-23",
        changes = R.array.changelog_1_6_123,
    ),
    ChangelogEntry(
        version = "v1.6.122",
        date = "2026-12-22",
        changes = R.array.changelog_1_6_122,
    ),
    ChangelogEntry(
        version = "v1.6.121",
        date = "2026-12-21",
        changes = R.array.changelog_1_6_121,
    ),
    ChangelogEntry(
        version = "v1.6.120",
        date = "2026-12-21",
        changes = R.array.changelog_1_6_120,
    ),
    ChangelogEntry(
        version = "v1.6.119",
        date = "2026-12-21",
        changes = R.array.changelog_1_6_119,
    ),
    ChangelogEntry(
        version = "v1.6.116",
        date = "2026-12-21",
        changes = R.array.changelog_1_6_116,
    ),
    ChangelogEntry(
        version = "v1.6.107",
        date = "2026-12-20",
        changes = R.array.changelog_1_6_107,
    ),
    ChangelogEntry(
        version = "v1.6.106",
        date = "2026-12-20",
        changes = R.array.changelog_1_6_106,
    ),
    ChangelogEntry(
        version = "v1.6.105",
        date = "2026-12-20",
        changes = R.array.changelog_1_6_105,
    ),
    ChangelogEntry(
        version = "v1.6.103",
        date = "2026-12-20",
        changes = R.array.changelog_1_6_103,
    ),
    ChangelogEntry(
        version = "v1.6.102",
        date = "2026-12-20",
        changes = R.array.changelog_1_6_102,
    ),
    ChangelogEntry(
        version = "v1.6.99",
        date = "2026-12-19",
        changes = R.array.changelog_1_6_99,
    ),
    ChangelogEntry(
        version = "v1.6.98",
        date = "2026-12-19",
        changes = R.array.changelog_1_6_98,
    ),
    ChangelogEntry(
        version = "v1.6.97",
        date = "2026-12-19",
        changes = R.array.changelog_1_6_97,
    ),
)
