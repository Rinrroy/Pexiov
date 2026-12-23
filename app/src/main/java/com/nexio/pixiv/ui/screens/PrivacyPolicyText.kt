package com.nexio.pixiv.ui.screens

import com.nexio.pixiv.data.I18n

/** 隐私政策的一节：标题 + 若干段正文。 */
internal data class PolicySectionText(val title: String, val paragraphs: List<String>)

/**
 * 隐私政策全文（简体 / 繁體 / English / 日本語）。
 * 与引导页、设置里的隐私页说明保持一致；内容有实质变更时记得同步 PrivacyConsent.CURRENT_VERSION。
 */
internal object PrivacyPolicyText {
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

    val updated get() = text(
        "更新日期：2026 年 12 月 23 日",
        "更新日期：2026 年 12 月 23 日",
        "Last updated: December 23, 2026",
        "最終更新：2026 年 12 月 23 日",
    )

    val sections: List<PolicySectionText>
        get() = listOf(
            PolicySectionText(
                text("一、适用范围", "一、適用範圍", "1. Scope", "1. 適用範囲"),
                listOf(
                    text(
                        "本政策说明 Pexiov（非官方 pixiv 客户端）会处理哪些信息、为什么处理，以及你可以怎样控制。Pexiov 没有账号体系，也没有广告和第三方统计 SDK。",
                        "本政策說明 Pexiov（非官方 pixiv 用戶端）會處理哪些資訊、為什麼處理，以及你可以怎樣控制。Pexiov 沒有帳號體系，也沒有廣告和第三方統計 SDK。",
                        "This policy explains what information Pexiov (an unofficial pixiv client) handles, why, and how you can control it. Pexiov has no account system, no ads and no third-party analytics SDK.",
                        "本ポリシーは、Pexiov（非公式 pixiv クライアント）が扱う情報、その目的、そしてお客様が制御する方法を説明します。Pexiov にはアカウント制度も広告もサードパーティ製の統計 SDK もありません。",
                    ),
                ),
            ),
            PolicySectionText(
                text("二、匿名使用统计（默认开启）", "二、匿名使用統計（預設開啟）", "2. Anonymous usage analytics (on by default)", "2. 匿名利用統計（既定でオン）"),
                listOf(
                    text(
                        "为了了解功能使用情况并改进体验，应用会记录：随机生成的设备标识（UUID，与反馈共用）、应用版本、系统版本、机型和界面语言，以及打开应用、搜索、查看详情、添加或移除星标、下载、提交反馈这些事件和分类属性（搜索类型、排序、时间范围、作品类型）。",
                        "為了了解功能使用情況並改進體驗，應用程式會記錄：隨機產生的裝置識別碼（UUID，與回饋共用）、應用程式版本、系統版本、機型和介面語言，以及開啟應用程式、搜尋、查看詳情、加入或移除星標、下載、提交回饋這些事件和分類屬性（搜尋類型、排序、時間範圍、作品類型）。",
                        "To understand feature usage and improve the experience, the app records: a randomly generated device ID (a UUID, shared with feedback), app version, OS version, device model and UI language, plus events such as app open, search, detail views, adding or removing bookmarks, downloads and feedback, with category properties (search type, sort, date range, work type).",
                        "機能の利用状況を把握して体験を改善するため、アプリは次の情報を記録します：ランダムに生成した端末識別子（UUID、フィードバックと共用）、アプリのバージョン、OS バージョン、機種名、表示言語、およびアプリ起動・検索・詳細閲覧・ブックマークの追加と解除・ダウンロード・フィードバック送信といったイベントと分類属性（検索の種類・並び順・期間・作品の種類）。",
                    ),
                    text(
                        "不记录搜索词、账号、具体作品和作者，也不包含广告标识。数据发送到开发者自建服务器，原始事件保留 90 天。可以在「设置 → 其他 → 隐私与统计」关闭，关掉后立刻停止收集并清空待发送队列。",
                        "不記錄搜尋詞、帳號、具體作品和作者，也不包含廣告標識。資料傳送到開發者自建伺服器，原始事件保留 90 天。可以在「設定 → 其他 → 隱私與統計」關閉，關掉後立刻停止收集並清空待傳送佇列。",
                        "Search terms, accounts, specific works and artists are never recorded, and no advertising IDs are collected. Data is sent to the developer's self-hosted server, and raw events are kept for 90 days. You can turn it off in Settings → Other → Privacy & analytics; doing so stops collection immediately and clears the pending queue.",
                        "検索語、アカウント、個別の作品や作者は記録せず、広告 ID も含みません。データは開発者が運用するサーバーに送られ、生のイベントは 90 日間保存されます。「設定 → その他 → プライバシーと統計」でオフにすると、即座に収集を止め未送信分も破棄します。",
                    ),
                ),
            ),
            PolicySectionText(
                text("三、本机保存的数据", "三、本機儲存的資料", "3. Data stored on this device", "3. 端末内に保存されるデータ"),
                listOf(
                    text(
                        "登录令牌、浏览和搜索记录、收藏、下载记录、屏蔽规则、追更列表和翻译密钥只保存在本机；翻译密钥用系统 Keystore 加密。卸载应用会一并清除。",
                        "登入權杖、瀏覽和搜尋紀錄、收藏、下載紀錄、封鎖規則、追更列表和翻譯金鑰只保存在本機；翻譯金鑰用系統 Keystore 加密。解除安裝應用程式會一併清除。",
                        "Sign-in tokens, browsing and search history, bookmarks, downloads, mute rules, update tracking and the translation key stay on this device only; the translation key is encrypted with the system Keystore. Uninstalling the app removes them.",
                        "ログイン用トークン、閲覧・検索履歴、ブックマーク、ダウンロード履歴、ミュート設定、新着チェック、翻訳キーは端末内にのみ保存され、翻訳キーはシステムの Keystore で暗号化します。アプリをアンインストールするとすべて消去されます。",
                    ),
                ),
            ),
            PolicySectionText(
                text("四、应用内反馈", "四、應用程式內回饋", "4. In-app feedback", "4. アプリ内フィードバック"),
                listOf(
                    text(
                        "提交反馈时会附带你填写的标题、内容和可选邮箱，以及应用版本、系统版本和机型，保存在自建服务器上用于跟进。邮箱可留空；留空时反馈只关联设备标识。",
                        "提交回饋時會附上你填寫的標題、內容和選填郵箱，以及應用程式版本、系統版本和機型，保存在自建伺服器上用於跟進。郵箱可留空；留空時回饋只關聯裝置識別碼。",
                        "Feedback includes the title, content and optional email you enter, plus app version, OS version and device model, stored on the developer's self-hosted server for follow-up. Email can be left blank; without it, feedback is only linked to the device ID.",
                        "フィードバックには入力したタイトル・内容・任意のメールアドレスと、アプリのバージョン・OS バージョン・機種名が添えられ、対応のために開発者のサーバーに保存されます。メールアドレスは空欄でも構いません（その場合は端末識別子のみに関連付けられます）。",
                    ),
                ),
            ),
            PolicySectionText(
                text("五、联网请求与第三方服务", "五、連網請求與第三方服務", "5. Network requests and third-party services", "5. 通信とサードパーティサービス"),
                listOf(
                    text(
                        "浏览、搜索和收藏会向 pixiv（pixiv.net）发送请求；非会员按热度搜索时，会通过开发者自建中转向 pixshaft.com 借用共享会话，仅用于该次搜索；翻译时原文会发给你配置的翻译服务；开启 ECH 直连会向阿里 DNS（223.5.5.5）查询加密配置；自动检查更新默认访问 GitHub，可在设置中关闭。",
                        "瀏覽、搜尋和收藏會向 pixiv（pixiv.net）傳送請求；非會員按熱度搜尋時，會透過開發者自建中轉向 pixshaft.com 借用共享工作階段，僅用於該次搜尋；翻譯時原文會傳給你設定的翻譯服務；開啟 ECH 直連會向阿里 DNS（223.5.5.5）查詢加密設定；自動檢查更新預設存取 GitHub，可在設定中關閉。",
                        "Browsing, searching and bookmarking send requests to pixiv (pixiv.net); popularity search without a membership borrows a shared session from pixshaft.com through the developer's relay for that search only; translation sends the source text to the provider you configured; ECH looks up encryption settings via AliDNS (223.5.5.5); automatic update checks reach GitHub by default and can be turned off in Settings.",
                        "閲覧・検索・ブックマークは pixiv（pixiv.net）にリクエストを送ります。非会員の人気順検索では、開発者が運用する中継を介して pixshaft.com から共有セッションを借り、その検索のみに使用します。翻訳では設定したサービスに原文を送ります。ECH 直結では AliDNS（223.5.5.5）に暗号化設定を問い合わせます。自動更新チェックは既定で GitHub に接続し、設定でオフにできます。",
                    ),
                ),
            ),
            PolicySectionText(
                text("六、你的选择", "六、你的選擇", "6. Your choices", "6. お客様の選択"),
                listOf(
                    text(
                        "可以随时在「设置 → 其他 → 隐私与统计」关闭匿名使用统计，或撤回隐私政策同意。撤回后会停止统计、清空待发送数据，需要重新同意隐私政策才能继续使用。",
                        "可以隨時在「設定 → 其他 → 隱私與統計」關閉匿名使用統計，或撤回隱私政策同意。撤回後會停止統計、清空待傳送資料，需要重新同意隱私政策才能繼續使用。",
                        "You can turn off anonymous analytics or revoke your consent to this policy at any time in Settings → Other → Privacy & analytics. Revoking stops analytics, clears unsent data, and requires you to accept the policy again before continuing.",
                        "「設定 → その他 → プライバシーと統計」からいつでも匿名利用統計をオフにしたり、プライバシーポリシーへの同意を取り消したりできます。取り消すと統計を停止し未送信データを破棄し、続けて利用するには再度同意が必要です。",
                    ),
                ),
            ),
            PolicySectionText(
                text("七、联系我们", "七、聯絡我們", "7. Contact", "7. お問い合わせ"),
                listOf(
                    text(
                        "对隐私政策或数据处理有疑问，可以在应用内「问题反馈」提交，或在 GitHub（github.com/Rinrroy/Pexiov）提 issue。",
                        "對隱私政策或資料處理有疑問，可以在應用程式內「問題回饋」提交，或在 GitHub（github.com/Rinrroy/Pexiov）提 issue。",
                        "If you have questions about this policy or how data is handled, send in-app feedback or open an issue on GitHub (github.com/Rinrroy/Pexiov).",
                        "本ポリシーやデータの取り扱いについてご質問がある場合は、アプリ内の「フィードバック」から送信するか、GitHub（github.com/Rinrroy/Pexiov）で issue を作成してください。",
                    ),
                ),
            ),
        )
}
