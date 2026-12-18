package com.nexio.pixiv.ui.screens

import com.nexio.pixiv.data.I18n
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
        "浏览和搜索会向 pixiv 发送请求。登录后轻点星标会同时在本机和 pixiv 收藏，新建默认私密。长按可修改公开范围和标签。手动同步只拉取公开收藏。\n" +
            "图片缓存、浏览和搜索记录、下载、屏蔽和追更数据保存在本机。登录令牌也保存在本机，请勿分享。",
        "瀏覽和搜尋會向 pixiv 傳送請求。登入後輕點星標會同時在本機和 pixiv 收藏，新建預設為私人。長按可修改公開範圍和標籤。手動同步只會取得公開收藏。\n" +
            "圖片快取、瀏覽和搜尋紀錄、下載、封鎖和追更資料保存在本機。登入權杖也保存在本機，請勿分享。",
        "Browsing and searches send requests to pixiv. When signed in, tapping the star saves locally and on pixiv. New bookmarks are private by default. Hold to edit visibility and tags. " +
            "Manual sync imports public bookmarks only.\n" +
            "Image caches, browsing and search history, downloads, block lists and update tracking data stay on this device. " +
            "Keep the sign-in tokens stored here private.",
        "閲覧や検索の際は pixiv にリクエストを送ります。ログイン中に星をタップすると端末と pixiv に保存します。新規は非公開です。長押しで公開範囲とタグを変更できます。手動同期では公開分だけを取得します。\n" +
            "画像キャッシュ、閲覧・検索履歴、ダウンロード、ブロック、新着チェックのデータは端末に保存します。ログイン用トークンも端末に保存します。共有しないでください。",
    )
    val optionalTitle get() = text("可选功能", "選用功能", "Optional features", "任意の機能")
    val optional get() = text(
        "翻译时，原文会发给你配置的翻译服务，可能由第三方处理。开启 ECH 直连会向阿里 DNS 查询加密握手配置。开启新作提醒后，应用会在后台定期查看关注动态。",
        "翻譯時，原文會傳給你設定的翻譯服務，可能由第三方處理。開啟 ECH 直連會向阿里 DNS 查詢加密交握設定。開啟新作提醒後，應用程式會在背景定期查看追蹤動態。",
        "Translations send the original text to your chosen provider, which may be a third party. " +
            "ECH looks up connection settings via AliDNS. New work alerts check your feed periodically in the background.",
        "翻訳時は設定したサービスに原文を送信し、第三者が処理する場合があります。ECH 接続では AliDNS に暗号化設定を問い合わせます。新着通知を有効にすると、バックグラウンドでフォロー中の新作を定期的に確認します。",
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

    val homeHint get() = text(
        "打开应用先看哪一页？完成引导，猫猫就记住啦",
        "開啟應用程式先看哪一頁？完成引導，貓貓就記住啦",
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
        "拿下面的星星练练手吧。这里只是演示，不会真的收藏喵",
        "拿下面的星星練練手吧。這裡只是示範，不會真的收藏喵",
        "Try the star below. This demo won’t save or sync anything.",
        "下の星で練習してみてね。実際には保存も同期もしないにゃ",
    )
    val tryStar get() = text(
        "轻点一下，再试试长按",
        "輕點一下，再試試長按",
        "Tap the star, then press and hold",
        "星をタップしてから長押ししてみよう",
    )
    val practiceStarred get() = text(
        "星星亮了喵，再长按看看",
        "星星亮了喵，再長按看看",
        "You lit it up! Now press and hold.",
        "星が光ったにゃ。次は長押ししよう",
    )
    val tryVisibility get() = text(
        "试着切换公开和私密",
        "試著切換公開和私人",
        "Try switching visibility",
        "公開・非公開を切り替えてみよう",
    )
    val tapStar get() = text(
        "轻点作品上的星标，先存到本地。已登录时也会同步到 pixiv，新收藏默认私密。再点只移除本地星标。",
        "輕點作品上的星標，先存到本機。已登入時也會同步到 pixiv，新收藏預設為私人。再點只移除本機星標。",
        "Tap a work’s star to save locally. When signed in, new pixiv bookmarks are private. Tap again to remove only the local star.",
        "作品の星をタップすると端末に保存。ログイン中は pixiv にも非公開で新規保存するよ。もう一度タップすると端末からだけ外れるにゃ",
    )
    val holdStar get() = text(
        "长按星标，选公开或私密",
        "長按星標，選公開或私人",
        "Hold the star for privacy options",
        "星を長押しして公開範囲を選択",
    )
    val visibilityHint get() = text(
        "登录后还能加标签、删除账号收藏。已有收藏的公开范围和标签，轻点时都不会改。",
        "登入後還能加標籤、刪除帳號收藏。輕點不會更改已有收藏的公開範圍和標籤。",
        "Sign in to edit tags or delete a pixiv bookmark. A tap never changes existing visibility or tags.",
        "ログイン後はタグの編集や削除もできるよ。タップだけでは既存の公開範囲やタグは変わりません。",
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
    val readerHint get() = text(
        "看大图时轻点收起工具栏，横向翻页时双击缩放。小说读到一半，从「我的 → 浏览历史」接着读喵",
        "看大圖時輕點收起工具列，橫向翻頁時點兩下縮放。小說讀到一半，從「我的 → 瀏覽紀錄」接著讀喵",
        "Tap an image to hide controls. Double-tap to zoom in horizontal mode. Resume novels from Profile → History.",
        "大きな画像はタップでツールバーを隠せます。横読みではダブルタップで拡大。小説の続きはマイページの閲覧履歴から読めるにゃ",
    )

    val setup get() = text("基础设置", "基本設定", "Basic settings", "基本設定")
    val setupHint get() = text(
        "完成引导时猫猫会记下这些选择，之后还能在设置里改喵",
        "完成引導時貓貓會記下這些選擇，之後還能在設定裡改喵",
        "Your choices are saved when you finish. You can change them later in Settings.",
        "最後に選択内容を保存します。あとから設定で変更できます。",
    )
    val home get() = text("默认启动页", "預設啟動頁", "Start page", "起動時のページ")
    val columns get() = text("作品列数", "作品欄數", "Grid columns", "作品の表示列数")
    fun columnLabel(count: Int) = text("$count 列", "$count 欄", if (count == 1) "1 column" else "$count columns", "${count}列")
    val material get() = text("应用材质", "應用程式材質", "Surface style", "質感")
    fun materialLabel(level: String) = when (level) {
        AppMaterialSettings.BEST -> text("柔光玻璃", "柔光玻璃", "Soft glass", "ソフトガラス")
        AppMaterialSettings.LIQUID -> text("液态玻璃", "液態玻璃", "Liquid glass", "リキッドガラス")
        AppMaterialSettings.BALANCED -> text("清透磨砂", "清透磨砂", "Frosted glass", "すりガラス")
        else -> text("无材质", "無材質", "Solid", "効果なし")
    }
    val ech get() = text("免代理直连（ECH）", "免代理直連（ECH）", "Direct connection (ECH)", "直接接続（ECH）")
    val echHint get() = text(
        "为 pixiv 接口和图片连接加密握手信息。网页授权仍使用系统网络。",
        "為 pixiv 介面和圖片連線加密交握資訊。網頁授權仍使用系統網路。",
        "Encrypts the client hello for pixiv API and image connections. Web sign-in still uses the system network.",
        "pixiv の API と画像の接続時にハンドシェイク情報を暗号化します。ウェブ認証にはシステムのネットワークを使います。",
    )
    val echUnsupported get() = text("需要 Android 17 或更高版本", "需要 Android 17 以上版本", "Requires Android 17 or later", "Android 17 以降が必要です")
    val enabled get() = text("开启", "開啟", "On", "オン")
    val disabled get() = text("关闭", "關閉", "Off", "オフ")
    val ready get() = text("准备好了", "準備好了", "You’re all set", "準備ができました")
    val readyHint get() = text(
        "走吧，猫猫陪你找下一幅心动的作品喵",
        "走吧，貓貓陪你找下一幅心動的作品喵",
        "Discover your next favorite work.",
        "次のお気に入りを見つけましょう。",
    )
}
