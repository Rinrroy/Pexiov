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
            "settings via AliDNS; update checks reach GitHub by default and can be turned off in App updates → More → Update settings. See section 5 of the privacy policy.",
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
        "拿下面的爱心练练手吧，不会改动真实的喜欢喵",
        "拿下面的愛心練練手吧，不會改動真實的喜歡喵",
        "Try the heart below. This demo won’t save or sync anything.",
        "下のハートで練習してみてね。実際には保存も同期もしないにゃ",
    )
    val tryStar get() = text(
        "轻点一下，再试试长按",
        "輕點一下，再試試長按",
        "Tap the heart, then press and hold",
        "ハートをタップしてから長押ししてみよう",
    )
    val practiceStarred get() = text(
        "爱心亮啦，长按试试，或再点一次移除",
        "愛心亮啦，長按試試，或再點一次移除",
        "Hold to edit, or tap again to remove.",
        "ハートが光ったにゃ。長押しで編集、もう一度タップで解除",
    )
    val tryVisibility get() = text(
        "试着切换公开和私密",
        "試著切換公開和私人",
        "Try switching visibility",
        "公開・非公開を切り替えてみよう",
    )
    val tapStar get() = text(
        "在「我的 → 我的喜欢」里，作品左上角也有爱心。轻点空心加到本地并同步为 pixiv 公开喜欢，长按爱心可选择私密喜欢；点实心只移除本地记录。",
        "在「我的 → 我的喜歡」裡，作品左上角也有愛心。輕點空心加入本機並同步為 pixiv 公開喜歡，長按愛心可選擇私人喜歡；點實心只移除本機紀錄。",
        "In Profile → My likes, tap the heart to save locally and publicly on pixiv. Hold for private bookmarks. " +
            "Tap a filled heart to remove only the local copy.",
        "「マイページ → お気に入り」でハートをタップすると端末と pixiv に公開で保存。ハートを長押しすると非公開も選べるよ。もう一度タップすると端末からだけ外れるにゃ",
    )
    val holdStar get() = text(
        "长按爱心，编辑公开范围",
        "長按愛心，編輯公開範圍",
        "Hold the heart to edit a bookmark",
        "ハートを長押しして公開範囲を選択",
    )
    val visibilityHint get() = text(
        "在本地、公开或私密栏，登录后长按爱心就能改公开范围和标签。取消 pixiv 喜欢要另行确认。爱心有橙点时，长按可重试同步喵",
        "在本機、公開或私人欄，登入後長按愛心就能改公開範圍和標籤。取消 pixiv 喜歡要另外確認。愛心有橘點時，長按可重試同步喵",
        "In Local, Public or Private, hold the heart to edit visibility and tags after signing in. Removing a pixiv bookmark requires confirmation. Hold an orange-dotted heart to retry sync.",
        "ブックマークの各一覧でも、ログイン後にハートを長押しして公開範囲とタグを編集できます。pixiv 側の削除には確認が必要です。オレンジの点があれば長押しで同期を再試行できます。",
    )
    val muteTip get() = text(
        "想隐藏作品、画师或标签？在详情页点「屏蔽」，选好后点「完成」。标签可以多选喵",
        "想隱藏作品、繪師或標籤？在詳情頁點「封鎖」，選好後點「完成」。標籤可以複選喵",
        "Choose Mute on a work’s detail page, select the work, artist or several tags, then tap Done.",
        "作品詳細の「ミュート」で作品・作者・複数のタグを選び、「完了」をタップしてね。",
    )
    val tagGestures get() = text(
        "搜索页也能长按",
        "搜尋頁也能長按",
        "Long press in Search",
        "検索画面でも長押し",
    )
    val tagHint get() = text(
        "长按热门标签就能收藏，在「我的标签」里轻点可叠加搜索。长按一条搜索历史，只删这一条喵",
        "長按熱門標籤就能收藏，在「我的標籤」裡輕點可疊加搜尋。長按一筆搜尋紀錄，只刪這一筆喵",
        "Hold a trending tag to save it. Tap saved tags to combine them. Hold a search history entry to remove just that one.",
        "人気タグは長押しで保存。保存したタグをタップすると組み合わせて検索できるよ。検索履歴は長押しで一件だけ削除できます。",
    )
    val readerGestures get() = text(
        "看图和续读",
        "看圖與續讀",
        "Viewing and reading",
        "画像と小説の操作",
    )
    val moreTitle get() = text("还有这些", "還有這些", "More to explore", "そのほかにも")
    val moreHint get() = text(
        "小说阅读页可调字号、行距和翻页方式；系列追更、下载队列、珍藏册和问题反馈都在「我的」里，外观主题与材质在设置里随时能改喵",
        "小說閱讀頁可調字級、行距和翻頁方式；系列追更、下載佇列、珍藏冊和問題回饋都在「我的」裡，外觀主題與材質在設定裡隨時能改喵",
        "The novel reader has its own text size, line spacing and paging controls. Series updates, downloads, collections and feedback live in Profile; theme and material can change anytime in Settings.",
        "小説リーダーでは文字サイズ・行間・ページ送りを調整できます。シリーズの新着チェック、ダウンロード、コレクション、フィードバックはマイページに。テーマと質感は設定でいつでも変更できます。",
    )
    val readerHint get() = text(
        "看大图时轻点收起工具栏，横向翻页时双击缩放。小说读到一半，从「我的 → 浏览历史」接着读喵",
        "看大圖時輕點收起工具列，橫向翻頁時點兩下縮放。小說讀到一半，從「我的 → 瀏覽紀錄」接著讀喵",
        "Tap an image to hide controls. Double-tap to zoom in horizontal mode. Resume novels from Profile → History.",
        "大きな画像はタップでツールバーを隠せます。横読みではダブルタップで拡大。小説の続きはマイページの閲覧履歴から読めるにゃ",
    )

    val mangaTranslate get() = text(
        "漫画翻译",
        "漫畫翻譯",
        "Manga translation",
        "漫画翻訳",
    )
    val mangaTranslateHint get() = text(
        "打开漫画作品，点详情页右下角的「翻译」按钮，或在阅读页右上角点翻译图标，就能自动翻译漫画里的文字喵",
        "打開漫畫作品，點詳情頁右下角的「翻譯」按鈕，或在閱讀頁右上角點翻譯圖示，就能自動翻譯漫畫裡的文字喵",
        "Open a manga work and tap the Translate button at the bottom of its detail page, or the translate icon at the top right of the reader, to translate the manga text automatically.",
        "漫画作品を開き、詳細ページ右下の翻訳ボタンか、リーダー右上の翻訳アイコンをタップすると、漫画の文字を自動翻訳できます。",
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

    val material get() = text("应用材质", "應用程式材質", "Surface style", "質感")
    fun materialLabel(level: String) = when (level) {
        AppMaterialSettings.BEST -> text("柔光玻璃", "柔光玻璃", "Soft glass", "ソフトガラス")
        AppMaterialSettings.LIQUID -> text("液态玻璃", "液態玻璃", "Liquid glass", "リキッドガラス")
        AppMaterialSettings.BALANCED -> text("清透磨砂", "清透磨砂", "Frosted glass", "すりガラス")
        else -> text("无材质", "無材質", "Solid", "効果なし")
    }
    val ech get() = text("免代理直连（ECH）", "免代理直連（ECH）", "Direct connection (ECH)", "直接接続（ECH）")
    val echHint get() = text(
        "为 pixiv 接口和图片连接加密握手信息；开着系统 VPN 或代理时会自动走普通连接。网页授权仍使用系统网络。",
        "為 pixiv 介面和圖片連線加密交握資訊；開著系統 VPN 或代理時會自動走普通連線。網頁授權仍使用系統網路。",
        "Encrypts the client hello for pixiv API and image connections. When a system VPN or proxy is active it automatically uses the normal connection. Web sign-in still uses the system network.",
        "pixiv の API と画像の接続時にハンドシェイク情報を暗号化します。システム VPN やプロキシが有効な間は自動的に通常接続になります。ウェブ認証にはシステムのネットワークを使います。",
    )
    val echUnsupported get() = text("需要 Android 17 或更高版本", "需要 Android 17 以上版本", "Requires Android 17 or later", "Android 17 以降が必要です")
    val enabled get() = text("开启", "開啟", "On", "オン")
    val disabled get() = text("关闭", "關閉", "Off", "オフ")
    val ready get() = text("准备好了", "準備好了", "You’re all set", "準備ができました")
    val readyHint get() = text(
        "走吧，一起找下一幅心动的作品喵",
        "走吧，一起找下一幅心動的作品喵",
        "Discover your next favorite work.",
        "次のお気に入りを見つけましょう。",
    )
}
