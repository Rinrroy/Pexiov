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
        Script.Hant -> hant[zh] ?: toTraditional(zh)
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

    private val hant = mapOf(
        "登录凭证" to "登入憑證",
        "导出 Refresh Token，换个设备也能把猫猫带走喵" to "匯出 Refresh Token，換台裝置也能把貓貓帶走喵",
        "使用 Refresh Token 登录" to "使用 Refresh Token 登入",
        "手里有令牌就直接进，不用开网页喵" to "手上有令牌就直接進，不用開網頁喵",
        "同步失败，已保留原有资料" to "同步失敗，已保留原有資料",
        "正在同步账号资料…" to "正在同步帳號資料…",
        "看一眼或者复制走，只给自己的设备用喵" to "看一眼或複製走，只給自己的裝置用喵",
        "换一枚新凭证" to "換一枚新憑證",
        "觉得令牌旧了、不太好使，就点这里重拿一枚喵" to "覺得令牌舊了、不太管用，就點這裡再拿一枚喵",
        "换好了，新凭证收着" to "換好了，新憑證收好",
        "没换成，旧的还能用" to "沒換成，舊的還能用",
        "猫猫去换凭证了…" to "貓貓去換憑證了…",
        "导出 Token" to "匯出 Token",
        "查看或复制 Refresh Token，仅用于自己的设备" to "查看或複製 Refresh Token，僅供自己的裝置使用",
        "令牌不可用，请重新登录" to "權杖無法使用，請重新登入",
        "复制好了，收好别弄丢喵" to "複製好了，收好別弄丟喵",
        "拿着这枚令牌就能进，别给陌生人，也别粘到可疑的地方喵" to "拿著這枚令牌就能進，別給陌生人，也別貼到可疑的地方喵",
        "把令牌贴进来就行，不用开网页喵" to "把令牌貼進來就行，不用開網頁喵",
        "隐藏" to "隱藏",
        "查看" to "查看",
        "复制" to "複製",
        "登录中…" to "登入中…",
        "登录" to "登入",
        "请输入完整的 Refresh Token" to "請輸入完整的 Refresh Token",
        "登录失败，请检查令牌和网络" to "登入失敗，請檢查權杖和網路",
        "网络" to "網路",
        "ECH 直连已开启 · 网络自检" to "ECH 直連已開啟 · 網路自我檢測",
        "免代理直连与网络自检" to "免代理直連與網路自我檢測",
        "连接方式" to "連線方式",
        "免代理直连（ECH）" to "免代理直連（ECH）",
        "给 pixiv 的接口和图片套上加密握手，换完只对新请求生效喵" to "為 pixiv 的介面和圖片套上加密交握，切換後只對新請求生效喵",
        "要 Android 17 以上才给开喵" to "要 Android 17 以上才給開喵",
        "网页授权走系统 WebView。网络卡住时，能到「我的」用 Refresh Token 进喵" to "網頁授權走系統 WebView。網路卡住時，可到「我的」用 Refresh Token 進去喵",
        "网络自检" to "網路自我檢測",
        "检查中…" to "檢查中…",
        "检查当前网络" to "檢查目前網路",
        "按现在的开关试试连接、排行、搜索和图片，登录了还顺手看看个人推荐喵" to "依現在的設定試試連線、排行、搜尋和圖片，登入了還順手看看個人推薦喵",
        "仅用 Wi-Fi 对照" to "僅使用 Wi-Fi 比對",
        "绕开系统 VPN，只走 Wi-Fi 试一次，发匿名请求，不动开关喵" to "繞開系統 VPN，只走 Wi-Fi 試一次，發匿名請求，不動開關喵",
        "检查结果" to "檢查結果",
        "检查中断，请重试" to "檢查中斷，請重試",
        "本地握手" to "本機交握",
        "登录站点" to "登入網站",
        "作品详情" to "作品詳情",
        "搜索" to "搜尋",
        "图片下载" to "圖片下載",
        "个人推荐" to "個人推薦",
        "推荐接口" to "推薦介面",
        "授权接口" to "授權介面",
        "无结果，未确认" to "沒有結果，尚未確認",
        "已解析" to "已解析",
        "失败" to "失敗",
        "件" to "件",
        "解码失败" to "解碼失敗",
        "已隐藏目标域名" to "已隱藏目標網域",
        "无法判断" to "無法判斷",
        "没有有效作品" to "無有效作品",
        "系统模式" to "系統模式",
        "系统 VPN · 无法判定直连" to "系統 VPN · 無法確認直連",
        "离线" to "離線",
        "移动网络" to "行動網路",
        "系统网络" to "系統網路",
        "没有可用的独立 Wi-Fi 网络" to "沒有可用的獨立 Wi-Fi 網路",
        "Wi-Fi 直连对照 · 仅匿名请求" to "Wi-Fi 直連比對 · 僅匿名請求",
        "匿名检查完成。400 / 404 仅表示接口有响应，未验证登录。" to "匿名檢查完成。400 / 404 僅代表介面有回應，尚未驗證登入。",
        "域名明文 · ECH 未生效" to "網域明文 · ECH 未生效",
    )

    private val en = mapOf(
        "登录凭证" to "Sign-in credentials",
        "导出 Refresh Token，换个设备也能把猫猫带走喵" to "Export the refresh token to bring things over to a new device",
        "使用 Refresh Token 登录" to "Sign in with a refresh token",
        "手里有令牌就直接进，不用开网页喵" to "Got a token? Paste it and step in — no browser needed",
        "同步失败，已保留原有资料" to "Sync failed. Previous details kept.",
        "正在同步账号资料…" to "Syncing account…",
        "看一眼或者复制走，只给自己的设备用喵" to "Peek or copy it — for your own devices only",
        "换一枚新凭证" to "Fetch a fresh credential",
        "觉得令牌旧了、不太好使，就点这里重拿一枚喵" to "If the token feels stale, grab a new one here",
        "换好了，新凭证收着" to "Swapped. New credential in place.",
        "没换成，旧的还能用" to "Swap failed, the old one still works",
        "猫猫去换凭证了…" to "Swapping the credential…",
        "导出 Token" to "Export token",
        "查看或复制 Refresh Token，仅用于自己的设备" to "View or copy your refresh token for your own devices",
        "令牌不可用，请重新登录" to "Token unavailable. Sign in again.",
        "复制好了，收好别弄丢喵" to "Copied. Put it somewhere safe",
        "拿着这枚令牌就能进，别给陌生人，也别粘到可疑的地方喵" to "This token gets you in. Never hand it out or paste it somewhere shady.",
        "把令牌贴进来就行，不用开网页喵" to "Just paste the token — no browser needed",
        "隐藏" to "Hide",
        "查看" to "Show",
        "复制" to "Copy",
        "登录中…" to "Signing in…",
        "登录" to "Sign in",
        "请输入完整的 Refresh Token" to "Enter the complete refresh token.",
        "登录失败，请检查令牌和网络" to "Sign-in failed. Check your token and network.",
        "网络" to "Network",
        "ECH 直连已开启 · 网络自检" to "ECH enabled · Diagnostics",
        "免代理直连与网络自检" to "Direct connection and diagnostics",
        "连接方式" to "Connection",
        "免代理直连（ECH）" to "Direct connection (ECH)",
        "给 pixiv 的接口和图片套上加密握手，换完只对新请求生效喵" to
            "Wrap pixiv APIs and images in encrypted handshakes. New requests only after switching.",
        "要 Android 17 以上才给开喵" to "Only Android 17 or later can be switched on",
        "网页授权走系统 WebView。网络卡住时，能到「我的」用 Refresh Token 进喵" to
            "Web sign-in goes through the system WebView. If the network balks, use a refresh token under Profile.",
        "网络自检" to "Diagnostics",
        "检查中…" to "Checking…",
        "检查当前网络" to "Test current network",
        "按现在的开关试试连接、排行、搜索和图片，登录了还顺手看看个人推荐喵" to
            "Try connection, ranking, search and images; recommendations when signed in",
        "仅用 Wi-Fi 对照" to "Test over Wi-Fi only",
        "绕开系统 VPN，只走 Wi-Fi 试一次，发匿名请求，不动开关喵" to "Skip the system VPN for one Wi-Fi-only ECH run. Anonymous requests, switch untouched.",
        "检查结果" to "Results",
        "检查中断，请重试" to "Check interrupted. Try again.",
        "本地握手" to "Local handshake",
        "登录站点" to "Login site",
        "作品详情" to "Artwork details",
        "搜索" to "Search",
        "图片下载" to "Image download",
        "个人推荐" to "For you",
        "推荐接口" to "Feed API",
        "授权接口" to "OAuth API",
        "无结果，未确认" to "No results, unconfirmed",
        "已解析" to "Loaded",
        "失败" to "Failed",
        "件" to "items",
        "解码失败" to "Decode failed",
        "已隐藏目标域名" to "Hostname hidden",
        "无法判断" to "Unknown",
        "没有有效作品" to "No valid artwork",
        "系统模式" to "System",
        "系统 VPN · 无法判定直连" to "VPN active · Direct path unconfirmed",
        "离线" to "Offline",
        "移动网络" to "Cellular",
        "系统网络" to "System network",
        "没有可用的独立 Wi-Fi 网络" to "No available Wi-Fi network",
        "Wi-Fi 直连对照 · 仅匿名请求" to "Wi-Fi only · Anonymous",
        "匿名检查完成。400 / 404 仅表示接口有响应，未验证登录。" to "Anonymous test complete. HTTP 400 / 404 confirms a response only, not sign-in.",
        "域名明文 · ECH 未生效" to "Hostname exposed · ECH inactive",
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
        "登录凭证" to "ログイン資格情報",
        "导出 Refresh Token，换个设备也能把猫猫带走喵" to "Refresh Token を書き出せば、別の端末にも連れて行けますにゃ",
        "使用 Refresh Token 登录" to "リフレッシュトークンでログイン",
        "手里有令牌就直接进，不用开网页喵" to "トークンがあればそのまま入れます。ブラウザは要りませんにゃ",
        "同步失败，已保留原有资料" to "同期できませんでした。以前の情報を保持しています",
        "正在同步账号资料…" to "同期中…",
        "看一眼或者复制走，只给自己的设备用喵" to "見るかコピーするだけ。自分の端末のためだけにゃ",
        "换一枚新凭证" to "新しい資格情報を取り直す",
        "觉得令牌旧了、不太好使，就点这里重拿一枚喵" to "トークンが古いと感じたら、ここで取り直せますにゃ",
        "换好了，新凭证收着" to "入れ替えました。新しい資格情報はしまっておきますにゃ",
        "没换成，旧的还能用" to "交換できませんでした。古いのはまだ使えます",
        "猫猫去换凭证了…" to "資格情報を取り替えてきます…",
        "导出 Token" to "トークンのエクスポート",
        "查看或复制 Refresh Token，仅用于自己的设备" to "自分の端末用にトークンを表示・コピーします",
        "令牌不可用，请重新登录" to "トークンを取得できません。再ログインしてください",
        "复制好了，收好别弄丢喵" to "コピーしました。なくさないようににゃ",
        "拿着这枚令牌就能进，别给陌生人，也别粘到可疑的地方喵" to "このトークンがあれば入れます。他人に渡したり、怪しい場所に貼らないでにゃ",
        "把令牌贴进来就行，不用开网页喵" to "トークンを貼るだけで入れます。ブラウザ不要にゃ",
        "隐藏" to "隠す",
        "查看" to "表示",
        "复制" to "コピー",
        "登录中…" to "ログイン中…",
        "登录" to "ログイン",
        "请输入完整的 Refresh Token" to "トークンをすべて入力してください",
        "登录失败，请检查令牌和网络" to "トークンと通信環境を確認してください",
        "网络" to "ネットワーク",
        "ECH 直连已开启 · 网络自检" to "ECH 有効 · 接続診断",
        "免代理直连与网络自检" to "直接接続と通信診断",
        "连接方式" to "接続方法",
        "免代理直连（ECH）" to "直接接続（ECH）",
        "给 pixiv 的接口和图片套上加密握手，换完只对新请求生效喵" to "pixiv の API と画像に暗号化ハンドシェイクをかけます。切り替え後は新しい通信だけに効きますにゃ",
        "要 Android 17 以上才给开喵" to "Android 17 以上でないと開けませんにゃ",
        "网页授权走系统 WebView。网络卡住时，能到「我的」用 Refresh Token 进喵" to "Web 認証はシステムの WebView 経由です。ネットワークが詰まったら、マイページからトークンで入れますにゃ",
        "网络自检" to "接続診断",
        "检查中…" to "確認中…",
        "检查当前网络" to "現在のネットワークを確認",
        "按现在的开关试试连接、排行、搜索和图片，登录了还顺手看看个人推荐喵" to "今の設定で接続・ランキング・検索・画像を試します。ログイン中はおすすめも見てみますにゃ",
        "仅用 Wi-Fi 对照" to "Wi-Fi のみで比較",
        "绕开系统 VPN，只走 Wi-Fi 试一次，发匿名请求，不动开关喵" to "システム VPN を避けて Wi-Fi だけで一回試します。匿名リクエストのみ、設定は変えませんにゃ",
        "检查结果" to "診断結果",
        "检查中断，请重试" to "中断しました。もう一度お試しください",
        "本地握手" to "端末のハンドシェイク",
        "登录站点" to "ログインサイト",
        "作品详情" to "作品詳細",
        "搜索" to "検索",
        "图片下载" to "画像取得",
        "个人推荐" to "おすすめ",
        "推荐接口" to "おすすめ API",
        "授权接口" to "認証 API",
        "无结果，未确认" to "結果なし・未確認",
        "已解析" to "取得済み",
        "失败" to "失敗",
        "件" to "件",
        "解码失败" to "デコード失敗",
        "已隐藏目标域名" to "ホスト名を暗号化",
        "无法判断" to "判定不能",
        "没有有效作品" to "有効な作品なし",
        "系统模式" to "システム",
        "系统 VPN · 无法判定直连" to "VPN 使用中・直接接続は未確認",
        "离线" to "オフライン",
        "移动网络" to "モバイル",
        "系统网络" to "システム回線",
        "没有可用的独立 Wi-Fi 网络" to "Wi-Fi が利用できません",
        "Wi-Fi 直连对照 · 仅匿名请求" to "Wi-Fi 直接接続・匿名",
        "匿名检查完成。400 / 404 仅表示接口有响应，未验证登录。" to "匿名テスト完了。400 / 404 は応答のみを示し、ログインは未確認です。",
        "域名明文 · ECH 未生效" to "ホスト名が平文・ECH 無効",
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
