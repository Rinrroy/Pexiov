package com.nexio.pixiv.ui.screens

import com.nexio.pixiv.data.I18n
import com.nexio.pixiv.data.ThemeMode
import com.nexio.pixiv.ui.glass.AppMaterialSettings

/** 跟随应用当前生效的语言，包括系统语言。导航标签仍共用 I18n 的译文。 */
internal object OnboardingText {
    private fun text(hans: String, hant: String, en: String, ja: String): String {
        val locale = I18n.locale
        return when (locale.language) {
            "en" -> en
            "ja" -> ja
            "zh" -> when (locale.country) {
                "TW", "HK", "MO" -> hant
                else -> hans
            }
            else -> hans
        }
    }

    val back get() = text("返回", "返回", "Back", "戻る")
    val next get() = text("继续", "繼續", "Continue", "続ける")
    val start get() = text("完成并开始使用", "完成並開始使用", "Save and get started", "保存して始める")
    val language get() = text("选择语言", "選擇語言", "Choose a language", "言語を選択")
    val system get() = text("跟随系统", "跟隨系統", "Use system language", "システムに合わせる")

    val notice get() = text("使用声明与隐私", "使用聲明與隱私權", "Terms and privacy", "ご利用とプライバシー")
    val rights get() = text(
        "Pexiov 是非官方客户端，与 pixiv 无关联。请遵守 pixiv 使用条款。作品版权归各自权利人所有，未经许可请勿转载。",
        "Pexiov 是非官方用戶端，與 pixiv 無關。請遵守 pixiv 使用條款。作品著作權歸各權利人所有，未經許可請勿轉載。",
        "Pexiov is an unofficial client with no affiliation to pixiv. Follow pixiv’s terms. " +
            "Copyright stays with each rights holder. Please get permission before reposting.",
        "Pexiov は pixiv とは関係のない非公式アプリです。pixiv の利用規約を守ってください。作品の著作権は各権利者に帰属します。無断転載はお控えください。",
    )
    val dataTitle get() = text("联网与本机存储", "網路與本機儲存", "Network and storage", "通信と端末への保存")
    val data get() = text(
        "浏览和搜索会向 pixiv 发送请求。登录后轻点星标会同时在本机和 pixiv 公开收藏，长按可选择私密收藏并编辑标签。手动同步只拉取公开收藏。\n" +
            "图片缓存、浏览和搜索记录、下载、屏蔽和追更数据保存在本机。登录令牌也保存在本机，请勿分享。",
        "瀏覽和搜尋會向 pixiv 傳送請求。登入後輕點星標會同時在本機和 pixiv 公開收藏，" +
            "長按可選擇私人收藏並編輯標籤。手動同步只會取得公開收藏。\n" +
            "圖片快取、瀏覽和搜尋紀錄、下載、封鎖和追更資料保存在本機。登入權杖也保存在本機，請勿分享。",
        "Browsing and searches send requests to pixiv. When signed in, tapping the star saves locally and publicly on pixiv. " +
            "Hold to choose a private bookmark and edit tags. Manual sync imports public bookmarks only.\n" +
            "Image caches, browsing and search history, downloads, block lists and update tracking data stay on this device. " +
            "Keep the sign-in tokens stored here private.",
        "閲覧や検索の際は pixiv にリクエストを送ります。ログイン中にハートをタップすると端末と pixiv に公開で保存します。長押しで非公開を選んだりタグを編集できます。手動同期では公開分だけを取得します。\n" +
            "画像キャッシュ、閲覧・検索履歴、ダウンロード、ブロック、新着チェックのデータは端末に保存します。ログイン用トークンも端末に保存します。共有しないでください。",
    )
    val optionalTitle get() = text("可选功能", "選用功能", "Optional features", "任意の機能")
    val optional get() = text(
        "翻译时，原文会发给你配置的翻译服务，可能由第三方处理。开启 ECH 直连会向阿里 DNS 查询加密握手配置。新作提醒会定期查看关注动态。打开应用时默认向 GitHub 检查更新，可在「版本更新 → 更多 → 更新设置」关闭。\n" +
            "非会员按热度搜索时，会向 pixshaft.com 借用共享会话，仅用于这次搜索请求，失败会自动退回热门预览；应用内反馈会附带应用版本、系统版本和机型。",
        "翻譯時，原文會傳給你設定的翻譯服務，可能由第三方處理。開啟 ECH 直連會向阿里 DNS 查詢加密交握設定。新作提醒會定期查看追蹤動態。開啟應用程式時預設向 GitHub 檢查更新，可在「版本更新 → 更多 → 更新設定」關閉。\n" +
            "非會員按熱度搜尋時，會向 pixshaft.com 借用共享工作階段，僅用於這次搜尋請求，失敗會自動退回熱門預覽；應用內回饋會附帶應用版本、系統版本和機型。",
        "Translations send the original text to your chosen provider, which may be a third party. " +
            "ECH looks up connection settings via AliDNS. New work alerts check your feed periodically. " +
            "GitHub update checks on launch are on by default and can be disabled in App updates → More → Update settings.\n" +
            "When a non-member searches by popularity, the app borrows a shared session from pixshaft.com " +
            "for that search request only, and falls back to a popular preview if it fails. " +
            "In-app feedback includes the app version, OS version and device model.",
        "翻訳時は設定したサービスに原文を送信し、第三者が処理する場合があります。ECH 接続では AliDNS に暗号化設定を問い合わせます。新着通知はフォロー中の新作を定期的に確認します。" +
            "起動時の GitHub 更新チェックは「バージョン更新 → その他 → 更新設定」で無効にできます。\n" +
            "非会員が人気順で検索するときは pixshaft.com から共有セッションを借り、その検索リクエストにだけ使います。失敗した場合は人気プレビューに切り替わります。アプリ内のフィードバックにはバージョン・OS バージョン・機種名が添えられます。",
    )
    val termsLink get() = text("pixiv 使用条款", "pixiv 使用條款", "pixiv Terms of Use", "pixiv 利用規約")
    val privacyLink get() = text("pixiv 隐私政策", "pixiv 隱私權政策", "pixiv Privacy Policy", "pixiv プライバシーポリシー")
    val linkError get() = text("无法打开链接", "無法開啟連結", "Couldn’t open the link", "リンクを開けませんでした")
    val consent get() = text(
        "我已阅读并同意以上使用声明与隐私说明",
        "我已閱讀並同意以上使用聲明與隱私權說明",
        "I have read and agree to the terms and privacy notice above.",
        "上記の利用条件とプライバシーに関する説明を読み、同意します。",
    )

    val privacy get() = text("隐私政策", "隱私權政策", "Privacy policy", "プライバシーポリシー")
    val privacyIntro get() = text(
        "Pexiov 没有账号系统，也没有广告和第三方统计 SDK。下面说明应用会处理哪些数据，以及怎么关掉它。",
        "Pexiov 沒有帳號系統，也沒有廣告和第三方統計 SDK。下面說明應用程式會處理哪些資料，以及怎麼關掉它。",
        "Pexiov has no account system, no ads and no third-party analytics SDK. " +
            "Here is what data the app handles and how to turn it off.",
        "Pexiov にはアカウントの仕組みも広告もサードパーティ製の統計 SDK もありません。" +
            "アプリが扱うデータと、オフにする方法を説明します。",
    )
    val privacyStatsTitle get() = text(
        "匿名使用统计（默认开启）",
        "匿名使用統計（預設開啟）",
        "Anonymous usage analytics (on by default)",
        "匿名利用統計（既定でオン）",
    )
    val privacyStats get() = text(
        "记录随机的设备标识、应用版本、系统版本、机型和界面语言，以及打开应用、搜索、看详情、星标、下载、提交反馈" +
            "这些事件和分类属性（搜索类型、排序、时间范围、作品类型）。这份匿名统计不记录搜索词、账号、具体作品和作者。" +
            "数据发到自建服务器，原始事件保留 90 天；在「设置 → 其他 → 隐私与统计」关掉后会立刻停止并清空待发送队列。",
        "記錄隨機的裝置識別碼、應用程式版本、系統版本、機型和介面語言，以及開啟應用程式、搜尋、看詳情、星標、下載、" +
            "提交回饋這些事件和分類屬性（搜尋類型、排序、時間範圍、作品類型）。這份匿名統計不記錄搜尋詞、帳號、具體作品和作者。" +
            "資料送到自建伺服器，原始事件保留 90 天；在「設定 → 其他 → 隱私與統計」關掉後會立刻停止並清空待傳送佇列。",
        "Records a random device ID, app version, OS version, device model and UI language, plus events such as app open, " +
            "search, detail views, bookmarks, downloads and feedback, with category properties (search type, sort, date range, " +
            "work type). This anonymous analytics never records search terms, accounts, specific works or artists. Data goes " +
            "to our own server and raw events are kept for 90 days. Turning it off in Settings → Other → Privacy & analytics " +
            "stops collection and clears the pending queue.",
        "ランダムな端末識別子、アプリのバージョン、OS バージョン、機種名、表示言語と、アプリ起動・検索・詳細閲覧・" +
            "ブックマーク・ダウンロード・フィードバック送信などのイベントおよび分類属性（検索の種類・並び順・期間・" +
            "作品の種類）を記録します。この匿名統計は検索語、アカウント、個別の作品や作者を記録しません。データは自前のサーバーに送られ、" +
            "生のイベントは 90 日で削除されます。「設定 → その他 → プライバシーと統計」でオフにすると即停止し、未送信分も破棄します。",
    )
    val privacyLocalTitle get() = text(
        "本机数据与联网请求",
        "本機資料與連網請求",
        "On-device data and network requests",
        "端末内のデータと通信",
    )
    val privacyLocal get() = text(
        "登录令牌、浏览和搜索记录、收藏、下载、屏蔽和追更只保存在本机，翻译密钥用系统 Keystore 加密。" +
            "浏览、搜索、收藏会请求 pixiv；非会员按热度搜索会直接向 pixshaft.com 借用共享会话，并发送你的 pixiv 账号 UID 和搜索词；" +
            "翻译会把原文发给你配置的服务；开启 ECH 直连会向阿里 DNS 查询配置；更新检查默认访问 GitHub，可在「版本更新 → 更多 → 更新设置」关闭。详见隐私政策第五节。",
        "登入權杖、瀏覽和搜尋紀錄、收藏、下載、封鎖和追更只保存在本機，翻譯金鑰用系統 Keystore 加密。" +
            "瀏覽、搜尋、收藏會請求 pixiv；非會員按熱度搜尋會直接向 pixshaft.com 借用共享工作階段，並傳送你的 pixiv 帳號 UID 和搜尋詞；" +
            "翻譯會把原文傳給你設定的服務；開啟 ECH 直連會向阿里 DNS 查詢設定；更新檢查預設存取 GitHub，可在「版本更新 → 更多 → 更新設定」關閉。詳見隱私權政策第五節。",
        "Sign-in tokens, browsing and search history, bookmarks, downloads, mutes and update tracking stay on this device; " +
            "the translation key is encrypted with the system Keystore. Browsing, searching and bookmarking talk to pixiv; " +
            "popularity search without a membership borrows a shared session directly from pixshaft.com and sends your pixiv " +
            "account UID and search terms; translation sends the source text to the provider you configured; ECH looks up " +
            "settings via AliDNS; update checks reach GitHub by default and can be turned off in " +
            "App updates → More → Update settings. See section 5 of the privacy policy.",
        "ログイン用トークン、閲覧・検索履歴、ブックマーク、ダウンロード、ミュート、新着チェックは端末内のみに保存し、" +
            "翻訳キーはシステムの Keystore で暗号化します。閲覧・検索・ブックマークは pixiv に問い合わせます。" +
            "非会員の人気順検索は pixshaft.com から共有セッションを直接借り、pixiv アカウント UID と検索語を送信します。" +
            "翻訳は設定したサービスに原文を送ります。ECH 直結では AliDNS に設定を問い合わせます。更新チェックは既定で GitHub に接続し、" +
            "「バージョン更新 → その他 → 更新設定」でオフにできます。詳しくはプライバシーポリシー第 5 節をご覧ください。",
    )
    val privacyFeedbackTitle get() = text(
        "应用内反馈",
        "應用程式內回饋",
        "In-app feedback",
        "アプリ内フィードバック",
    )
    val privacyFeedback get() = text(
        "提交反馈时会附上你填的标题、内容和可选邮箱，以及应用版本、系统版本和机型，保存在自建服务器上用于跟进。" +
            "除此之外不会把数据发给其他第三方，也不会出售。",
        "提交回饋時會附上你填的標題、內容和選填郵箱，以及應用程式版本、系統版本和機型，保存在自建伺服器上用於跟進。" +
            "除此之外不會把資料傳給其他第三方，也不會出售。",
        "Feedback includes the title, content and optional email you enter, plus app version, OS version and device model, " +
            "stored on our own server for follow-up. Nothing else is sent to third parties, and nothing is sold.",
        "フィードバックには入力したタイトル・内容・任意のメールアドレスと、アプリのバージョン・OS バージョン・機種名が添えられ、" +
            "対応のために自前のサーバーに保存されます。それ以外の第三者に送信したり販売したりしません。",
    )
    val privacyConsent get() = text(
        "我已阅读并同意《Pexiov 隐私政策》",
        "我已閱讀並同意《Pexiov 隱私權政策》",
        "I have read and agree to the Pexiov Privacy Policy",
        "Pexiov プライバシーポリシーを読み、同意します",
    )

    val homeHint get() = text(
        "想先看哪一页？选好后，完成引导就会记住啦",
        "想先看哪一頁？選好後，完成引導就會記住啦",
        "Which page should I open first? You can change it later.",
        "最初に開くページを選んでね。あとから変更できるにゃ",
    )
    val gestures get() = text(
        "藏在指尖的小技巧",
        "藏在指尖的小技巧",
        "Handy gestures",
        "指先のちょっとしたコツ",
    )
    val practiceHint get() = text(
        "在下面的爱心上试试，不会影响真实收藏。",
        "在下面的愛心上試試，不會影響真實收藏。",
        "Practice on the heart below. Nothing is saved.",
        "下のハートで試してみよう。実際には保存されないよ。",
    )
    val tryStar get() = text(
        "先轻点爱心，再试试长按",
        "先輕點愛心，再試試長按",
        "Tap the heart, then hold it",
        "まずハートをタップ、次に長押し",
    )
    val practiceStarred get() = text(
        "已点亮，再点取消，长按试试",
        "已點亮，再點取消，長按試試",
        "Lit up. Tap to undo, hold to edit",
        "点灯したよ。タップで解除、長押しで編集",
    )
    val tryVisibility get() = text(
        "切换公开或私密试试",
        "切換公開或私人試試",
        "Try switching public or private",
        "公開・非公開を切り替えてみよう",
    )
    val tapStarTitle get() = text("轻点爱心", "輕點愛心", "Tap the heart", "ハートをタップ")
    val tapStar get() = text(
        "收藏或取消收藏，「我的 → 我的喜欢」里也一样。",
        "收藏或取消收藏，「我的 → 我的喜歡」裡也一樣。",
        "Save or remove the like. Same in Profile → My likes.",
        "タップで保存・解除。「マイページ → お気に入り」でも同じ。",
    )
    val holdStar get() = text("长按爱心", "長按愛心", "Hold the heart", "ハートを長押し")
    val holdStarAction get() = text("编辑公开范围", "編輯公開範圍", "Edit visibility", "公開範囲を編集")
    val visibilityHint get() = text(
        "切换公开或私密，登录后同步到 pixiv。",
        "切換公開或私人，登入後同步到 pixiv。",
        "Switch between public and private. Syncs to pixiv when signed in.",
        "公開・非公開を切り替え。ログイン中は pixiv に同期されるよ。",
    )
    val muteTitle get() = text("屏蔽内容", "屏蔽內容", "Mute", "ミュート")
    val muteTip get() = text(
        "详情页点「屏蔽」，可屏蔽作品、画师或多个标签。",
        "詳情頁點「封鎖」，可封鎖作品、繪師或多個標籤。",
        "Tap Mute on a detail page to mute works, artists or several tags.",
        "詳細ページの「ミュート」で作品・作者・複数のタグを隠せるよ。",
    )
    val tagGestures get() = text(
        "搜索页长按",
        "搜尋頁長按",
        "Long press in Search",
        "検索画面で長押し",
    )
    val tagHint get() = text(
        "长按热门标签可收藏；长按搜索历史只删这一条。",
        "長按熱門標籤可收藏；長按搜尋紀錄只刪這一筆。",
        "Hold a trending tag to save it; hold a history entry to delete just that one.",
        "人気タグは長押しで保存。検索履歴は長押しで一件だけ削除。",
    )
    val readerGestures get() = text(
        "看图与续读",
        "看圖與續讀",
        "Viewing and reading",
        "画像と小説",
    )
    val readerHint get() = text(
        "轻点收起工具栏，双击缩放；小说从「我的 → 浏览历史」续读。",
        "輕點收起工具列，點兩下縮放；小說從「我的 → 瀏覽紀錄」續讀。",
        "Tap to hide controls and double-tap to zoom. Resume novels from Profile → History.",
        "タップでツールバーを隠す、ダブルタップで拡大。小説はマイページの閲覧履歴から続きを読めるよ。",
    )
    val mangaTranslate get() = text(
        "漫画翻译",
        "漫畫翻譯",
        "Manga translation",
        "漫画翻訳",
    )
    val mangaTranslateHint get() = text(
        "详情页点「翻译」，或在阅读页点右上角翻译图标。",
        "詳情頁點「翻譯」，或在閱讀頁點右上角翻譯圖示。",
        "Tap Translate on a manga’s detail page, or the translate icon in the reader.",
        "詳細ページの「翻訳」か、リーダー右上の翻訳アイコンをタップ。",
    )
    val moreTitle get() = text("更多设置", "更多設定", "More settings", "その他の設定")
    val moreHint get() = text(
        "主题、材质等在「设置」里随时可改。",
        "主題、材質等在「設定」裡隨時能改。",
        "Change theme, surface style and more anytime in Settings.",
        "テーマや質感などは設定でいつでも変更できるよ。",
    )

    val setup get() = text("基础设置", "基本設定", "Basic settings", "基本設定")
    val setupHint get() = text(
        "完成引导就会保存，之后也能在设置里改喵",
        "完成引導就會儲存，之後也能在設定裡改喵",
        "Your choices are saved when you finish. You can change them later in Settings.",
        "最後に選択内容を保存します。あとから設定で変更できます。",
    )
    val home get() = text("默认启动页", "預設啟動頁", "Start page", "起動時のページ")
    val columns get() = text("作品列数", "作品欄數", "Grid columns", "作品の表示列数")
    fun columnLabel(count: Int) = text("$count 列", "$count 欄", if (count == 1) "1 column" else "$count columns", "${count}列")
    val theme get() = text("主题模式", "主題模式", "Theme mode", "テーマモード")
    fun themeLabel(mode: ThemeMode) = when (mode) {
        ThemeMode.SYSTEM -> system
        ThemeMode.LIGHT -> text("浅色", "淺色", "Light", "ライト")
        ThemeMode.DARK -> text("深色", "深色", "Dark", "ダーク")
    }
    val feed get() = text("动态", "動態", "Feed", "フィード")
    val feedColumns get() = text("动态页列数", "動態頁列數", "Feed columns", "フィードの列数")
    fun feedColumnLabel(count: Int) = text(
        when (count) {
            1 -> "单列"
            2 -> "两列"
            3 -> "三列"
            else -> "四列"
        },
        when (count) {
            1 -> "單欄"
            2 -> "兩欄"
            3 -> "三欄"
            else -> "四欄"
        },
        if (count == 1) "1 column" else "$count columns",
        "${count}列",
    )
    val feedTabs get() = text("动态页标签", "動態頁標籤", "Feed tabs", "フィードのタブ")
    val feedShelf get() = text("追更列表", "追更列表", "Followed series", "追っている連載")
    val feedUsers get() = text("好P友", "好P友", "My pixiv", "マイピク")
    val feedNew get() = text("最新", "最新", "New", "新着")
    val feedTabsNone get() = text("全部隐藏", "全部隱藏", "All hidden", "すべて非表示")
    fun feedTabsSummary(shelf: Boolean, users: Boolean, fresh: Boolean): String {
        val on = buildList {
            if (shelf) add(feedShelf)
            if (users) add(feedUsers)
            if (fresh) add(feedNew)
        }
        return on.joinToString(" · ").ifEmpty { feedTabsNone }
    }

    val viewingReading get() = text("查看与阅读", "查看與閱讀", "Viewing & reading", "閲覧と読書")
    val viewingMode get() = text("多图查看方式", "多圖查看方式", "Multi-page viewing", "複数ページの表示方式")
    val novelPageMode get() = text("小说阅读方式", "小說閱讀方式", "Novel reading mode", "小説の読書方式")
    fun pageModeLabel(scroll: Boolean) = if (scroll) {
        text("上下滚动（卷轴）", "上下捲動（捲軸）", "Vertical scroll", "縦スクロール")
    } else {
        text("左右翻页", "左右翻頁", "Swipe pages", "左右めくり")
    }

    val browseContent get() = text("浏览与内容", "瀏覽與內容", "Browsing & content", "閲覧とコンテンツ")
    val topBarScrollToTop get() = text(
        "点击顶栏回到顶部",
        "點擊頂欄回到頂部",
        "Tap the top bar to scroll to top",
        "トップバーをタップして先頭へ",
    )
    val aiWorks get() = text("AI 作品", "AI 作品", "AI works", "AI作品")
    val aiWorksHint get() = text(
        "关闭后隐藏 AI 生成作品",
        "關閉後隱藏 AI 生成作品",
        "Turn off to hide AI-generated works",
        "オフにすると AI 生成作品を非表示",
    )
    val localFeatures get() = text("启用本地功能", "啟用本機功能", "Enable local features", "ローカル機能を有効にする")
    val localFeaturesHint get() = text(
        "关闭后不写入本地喜欢与本地历史，「我的喜欢」只显示公开 / 私密",
        "關閉後不寫入本機喜歡與本機歷史，「我的喜歡」只顯示公開 / 私密",
        "When off, local likes and local history are not used and My likes only shows Public / Private",
        "オフにするとローカルのお気に入りとローカル履歴を使わず、「マイいいね」は公開 / 非公開のみ表示",
    )

    val material get() = text("应用材质", "應用程式材質", "Surface style", "質感")
    fun materialLabel(level: String) = when (level) {
        AppMaterialSettings.BEST -> text("柔光玻璃", "柔光玻璃", "Soft glass", "ソフトガラス")
        AppMaterialSettings.LIQUID -> text("液态玻璃", "液態玻璃", "Liquid glass", "リキッドガラス")
        AppMaterialSettings.BALANCED -> text("清透磨砂", "清透磨砂", "Frosted glass", "すりガラス")
        else -> text("无材质", "無材質", "Solid", "効果なし")
    }
    val ech get() = text(
        "免代理直连（ECH / QUIC / DoH）",
        "免代理直連（ECH / QUIC / DoH）",
        "Direct connection (ECH / QUIC / DoH)",
        "直接接続（ECH / QUIC / DoH）",
    )
    val echHint get() = text(
        "用 ECH 加密握手、QUIC/HTTP3 或 DoH 解析 + SNI 绕过直连 pixiv，按延迟自动切换；开着系统 VPN 或代理时会自动走普通连接。网页授权仍使用系统网络。",
        "用 ECH 加密交握、QUIC/HTTP3 或 DoH 解析 + SNI 繞過直連 pixiv，依延遲自動切換；開著系統 VPN 或代理時會自動走普通連線。網頁授權仍使用系統網路。",
        "Connects directly with ECH, QUIC/HTTP3, or DoH resolution with SNI bypass, picking the fastest by latency. " +
            "When a system VPN or proxy is active it automatically uses the normal connection. " +
            "Web sign-in still uses the system network.",
        "ECH 暗号化ハンドシェイク、QUIC/HTTP3、または DoH 解決 + SNI バイパスで pixiv に直接接続し、" +
            "遅延の速い方を自動選択します。システム VPN やプロキシが有効な間は自動的に通常接続になります。" +
            "ウェブ認証にはシステムのネットワークを使います。",
    )
    val echUnsupported get() = text("需要 Android 17 或更高版本", "需要 Android 17 以上版本", "Requires Android 17 or later", "Android 17 以降が必要です")
    val enabled get() = text("开启", "開啟", "On", "オン")
    val disabled get() = text("关闭", "關閉", "Off", "オフ")
    val review get() = text("查看设置", "查看設定", "Review settings", "設定を確認")
    val collapse get() = text("收起设置", "收起設定", "Hide settings", "設定を閉じる")
    val ready get() = text("准备好了", "準備好了", "You’re all set", "準備ができました")
    val readyHint get() = text(
        "走吧，一起找下一幅心动的作品喵",
        "走吧，一起找下一幅心動的作品喵",
        "Discover your next favorite work.",
        "次のお気に入りを見つけましょう。",
    )
}
