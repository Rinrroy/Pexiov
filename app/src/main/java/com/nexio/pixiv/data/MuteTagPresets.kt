package com.nexio.pixiv.data

/**
 * 一键屏蔽标签预设：一组标签名（支持 `*` 通配符），点一下整组加入本地屏蔽。
 *
 * @property id 预设标识，界面按它取四语标题 / 说明
 * @property tags 标签名（原文）；不含「同性愛 / 同性恋」这类泛指
 */
internal data class MuteTagPreset(
    val id: String,
    val tags: List<String>,
)

/** 内置的一键屏蔽标签预设。 */
internal object MuteTagPresets {
    /** 耽美 / BL：此前手动整理过的腐向、BL 与耽美标签，一键恢复。 */
    val BL = MuteTagPreset(
        id = "bl",
        tags = listOf(
            "勝デク", "カイ潔", "一護受け", "腐ゼロ", "銀土", "男監督生",
            "夏五", "腐ルーロック1000users入り", "腐ルーロック", "hrak【腐】500users入り", "藍一", "FGO(腐)",
            "dcst腐向け", "雄っぱい", "原神BL", "腐向け100m。", "忍玉-腐", "腐",
            "hrak【腐】", "腐向けHSR", "あんさん腐るスターズ!", "腐向け", "腐術廻戦", "♂と♂を預けた結果",
            "腐向けHQ", "カントボーイ", "創作BL", "BL", "耽美", "腐向けタグ",
            "腐女子", "腐向け1000users入り", "腐向け500users入り", "腐向け10000users入り", "腐向け5000users入り", "腐向け100users入り",
            "ボーイズラブ", "やおい", "やおい1000users入り", "やおい500users入り", "ホモ", "ホモ漫画",
            "ホモ1000users入り", "男受け", "男攻め", "男×男", "男x男", "男どうし",
            "男の子×男の子", "リバ", "ゲイ", "少年愛", "お耽美", "腐向",
            "腐女", "腐男", "腐向创作", "男男", "男男恋", "男男向",
            "搞基", "基情", "耽美向", "耽美向け", "耽美bl", "yaoi",
            "boys love", "boyslove", "boy's love", "shounen ai", "shounen-ai", "male x male",
            "malexmale", "腐向け*", "腐*", "*腐*", "*BL", "BL*", "gay",
        ),
    )

    /** 扶她 / 伪娘一类；不含同性爱等泛指词。 */
    val FUTANARI = MuteTagPreset(
        id = "futanari",
        tags = listOf(
            "ふたなり", "ふたなり*", "扶她", "扶他", "扶她向", "扶他向",
            "雙性", "双性", "双性人", "futanari", "futanari*", "futa",
            "男の娘", "男の娘*", "オトコノコ", "オトコノコ*", "オトコの娘", "オトコの娘*",
            "偽娘", "伪娘", "伪娘向", "女装", "女装*", "女装男子",
            "女装少年", "女装っ子", "otokonoko", "otokonoko*", "crossdressing",
        ),
    )

    /** GL / 女女 / 百合类；不含同性恋等泛指词。 */
    val YURI = MuteTagPreset(
        id = "yuri",
        tags = listOf(
            "百合", "百合*", "yuri", "yuri*", "レズ", "レズビアン",
            "ガールズラブ", "girls love", "girl's love", "girls' love", "shoujo ai", "shoujo-ai",
            "女×女", "女×女*", "女女", "女女*", "女子×女子", "女の子×女の子",
            "女の子×女の子*", "女の子どうし", "女の子どうし*", "女性×女性", "gl",
        ),
    )

    val all: List<MuteTagPreset> = listOf(BL, FUTANARI, YURI)
}
