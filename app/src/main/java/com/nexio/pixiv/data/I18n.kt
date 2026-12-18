package com.nexio.pixiv.data

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.util.Locale

/**
 * 界面文案的多语言查表。
 *
 * 以简体中文原文为 key：`I18n.t("推荐")`。
 * - 繁體：按常用字表做简繁转换，不逐条翻译，漏字就原样保留；
 * - English / 日本語：查表，缺条目回落简体中文，不会显示空白。
 */
object I18n {
    /** 当前语言；是 Compose 状态，改了会让界面直接重组，不需要重建 Activity。 */
    var locale: Locale by mutableStateOf(Locale.getDefault())
        private set

    fun applyLocale(value: Locale) {
        locale = value
    }

    fun t(zh: String): String = when (script()) {
        Script.Hant -> toTraditional(zh)
        Script.Ja -> ja[zh] ?: zh
        Script.En -> en[zh] ?: zh
        Script.Hans -> zh
    }

    private enum class Script { Hans, Hant, Ja, En }

    private fun script(): Script = when {
        locale.language == "ja" -> Script.Ja
        locale.language == "en" -> Script.En
        locale.language == "zh" && (locale.country == "TW" || locale.country == "HK" || locale.country == "MO") ->
            Script.Hant

        else -> Script.Hans
    }

    /** 简繁常用字表（两字一组：简 繁），只收界面里会出现的字。 */
    private val hanMap: Map<Char, Char> = run {
        val pairs = (
            "这這 个個 来來 说說 时時 间間 问問 题題 为為 对對 们們 吗嗎 样樣 么麼 还還 " +
                "实實 现現 网網 络絡 设設 备備 开開 关關 点點 与與 并並 后後 里裡 发發 图圖 " +
                "书書 读讀 线線 让讓 两兩 边邊 无無 视視 应應 该該 会會 过過 经經 软軟 显顯 " +
                "单單 双雙 于於 荐薦 标標 号號 览覽 观觀 据據 语語 現現 關關 錄錄 页頁 质質 " +
                "缓緩 译譯 检檢 题題 夹夾 类類 画畫 动動 说說 载載 图圖 缩縮 紧緊 凑湊 准準 " +
                "宽寬 闭閉 启啓 源來源來 词詞 单單 响響 认認 链鏈 历歷 录錄 师師 删刪 确確 " +
                "败敗 暂暫 辑輯 这這 篇篇 没沒 试試 关關 标签標籤 简簡 下载載 选選 统統 随隨 " +
                "频頻 隔隔 後後 時時 许許 过濾濾 锁鎖 级級 档檔 顺順 钻鑽 瀏瀏 記記 还還 註註 " +
                "侧側 栏欄 钮鈕 弹彈 层層 图圖 镜鏡 转轉 录錄 画畫 册冊 帐帳 户戶 讯訊 结結 " +
                "论論 获獲 数數 额額 页頁 项項 类類 属屬 遗遺 侦偵 测測 谈談 请請 谢謝 赞讚"
            ).split(' ').mapNotNull { if (it.length >= 2) it[0] to it[1] else null }
        pairs.toMap()
    }

    /** 逐字转换；不在表里的字原样保留。 */
    private fun toTraditional(text: String): String =
        buildString(text.length) { text.forEach { append(hanMap[it] ?: it) } }

    private val en = mapOf(
        "推荐" to "For you",
        "排行" to "Ranking",
        "星标" to "Saved",
        "我的" to "Profile",
        "账号" to "Account",
        "浏览" to "Browse",
        "设置" to "Settings",
        "外观" to "Appearance",
        "数据" to "Data",
        "外部链接与跳转" to "Links & opening",
        "语言" to "Language",
        "跟随系统" to "Follow system",
        "关于 Pexiov" to "About Pexiov",
        "珍藏册" to "Collections",
        "浏览历史" to "History",
        "退出登录" to "Sign out",
        "登录 pixiv" to "Sign in to pixiv",
        "打开 pixiv 账号主页 · R18 已经解锁喵" to "Open pixiv profile · R-18 unlocked",
        "把账号里的公开收藏并进本地星标喵" to "Merge public bookmarks into local saves",
        "网页端的收藏集，插画小说都能装喵" to "Web collections, art and novels",
        "看过哪些作品和画师，都记着" to "Works and artists you've viewed",
        "材质、缓存、翻译和提醒，都在里面喵" to "Materials, cache, translation and alerts",
        "同步收藏、解锁 R18 排行喵" to "Sync bookmarks, unlock R-18 ranking",
        "返回" to "Back",
        "历史" to "History",
        "清空" to "Clear",
        "取消" to "Cancel",
        "清空历史" to "Clear history",
        "清空浏览历史？" to "Clear history?",
        "看过的作品和画师都会被忘掉喵，删了找不回来哦" to "Works and artists you've viewed will be gone for good.",
        "还没有记录喵" to "Nothing here yet",
        "作品" to "Artwork",
        "画师" to "Artist",
        "特辑" to "Features",
        "这篇没有附作品图" to "No works attached to this article",
        "正文没拿到，稍后重试" to "Couldn't load the article, try again later",
        "加载中…" to "Loading…",
        "到底了" to "End of list",
        "暂时没有拿到珍藏册，下拉刷新试试" to "No collections yet, pull to refresh",
        "这一册没拿到内容，去浏览器里看吧" to "Couldn't load this collection, open it in a browser",
        "划词菜单显示「用 Pexiov 打开」" to "Show \u201cOpen with Pexiov\u201d in text menu",
        "响应外部 pixiv 链接" to "Handle external pixiv links",
        "默认打开 pixiv 链接" to "Default app for pixiv links",
        "白也喜欢你哟！" to "Shiro likes you too!",
        "监控」" to "monitor",
    )

    private val ja = mapOf(
        "推荐" to "おすすめ",
        "排行" to "ランキング",
        "星标" to "ブックマーク",
        "我的" to "マイページ",
        "账号" to "アカウント",
        "浏览" to "ブラウズ",
        "设置" to "設定",
        "外观" to "外観",
        "数据" to "データ",
        "外部链接与跳转" to "リンクと開き方",
        "语言" to "言語",
        "跟随系统" to "システムに合わせる",
        "关于 Pexiov" to "Pexiov について",
        "珍藏册" to "コレクション",
        "浏览历史" to "閲覧履歴",
        "退出登录" to "ログアウト",
        "登录 pixiv" to "pixiv にログイン",
        "打开 pixiv 账号主页 · R18 已经解锁喵" to "pixiv プロフィールを開く · R-18 解放済み",
        "把账号里的公开收藏并进本地星标喵" to "公開ブックマークをローカルに統合",
        "网页端的收藏集，插画小说都能装喵" to "Web のコレクション。イラストも小説も",
        "看过哪些作品和画师，都记着" to "見た作品と絵師の記録",
        "材质、缓存、翻译和提醒，都在里面喵" to "マテリアル・キャッシュ・翻訳・通知",
        "同步收藏、解锁 R18 排行喵" to "ブックマーク同期・R-18 ランキング解放",
        "返回" to "戻る",
        "历史" to "履歴",
        "清空" to "消去",
        "取消" to "キャンセル",
        "清空历史" to "履歴を消去",
        "清空浏览历史？" to "閲覧履歴を消しますか？",
        "看过的作品和画师都会被忘掉喵，删了找不回来哦" to "見た作品と絵師の記録が消えます。元に戻せません。",
        "还没有记录喵" to "まだ記録がありません",
        "作品" to "作品",
        "画师" to "絵師",
        "特辑" to "特集",
        "这篇没有附作品图" to "この記事には作品が付いていません",
        "正文没拿到，稍后重试" to "本文を取得できませんでした",
        "加载中…" to "読み込み中…",
        "到底了" to "最後まで表示しました",
        "暂时没有拿到珍藏册，下拉刷新试试" to "コレクションを取得できません。引いて更新してください",
        "这一册没拿到内容，去浏览器里看吧" to "このコレクションを取得できません。ブラウザで開いてください",
        "划词菜单显示「用 Pexiov 打开」" to "テキストメニューに「Pexiov で開く」を表示",
        "响应外部 pixiv 链接" to "外部の pixiv リンクを開く",
        "默认打开 pixiv 链接" to "pixiv リンクの既定アプリ",
        "白也喜欢你哟！" to "しろもあなたのことが好きだよ！",
    )
}
