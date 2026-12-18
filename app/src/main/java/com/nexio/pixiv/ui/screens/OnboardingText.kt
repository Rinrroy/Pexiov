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
    val welcome get() = text("欢迎使用", "歡迎使用", "Welcome to", "ようこそ")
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
        "浏览和搜索会向 pixiv 发送请求。图片缓存和浏览、搜索记录保存在本机。登录令牌保存在本机，请勿分享。登录后加星会同步为公开收藏，手动同步也可能上传本地星标。",
        "瀏覽和搜尋會向 pixiv 傳送請求。圖片快取、瀏覽和搜尋紀錄會留在本機。登入權杖保存在本機，請勿分享。登入後加星會同步為公開收藏，手動同步也可能上傳本機星標。",
        "Browsing and searches send requests to pixiv. Image caches, browsing and search history stay on this device. " +
            "Keep local sign-in tokens private. Stars added while signed in are public bookmarks. " +
            "Manual sync may also publish local favorites.",
        "閲覧や検索の際は pixiv にリクエストを送ります。端末には画像キャッシュと閲覧・検索履歴を保存します。トークンは端末に保存されます。共有しないでください。" +
            "ログイン中のお気に入りは公開ブックマークになります。手動同期で端末のお気に入りも公開される場合があります。",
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

    val setup get() = text("基础设置", "基本設定", "Basic settings", "基本設定")
    val setupHint get() = text(
        "完成引导时保存，之后可以在设置里修改。",
        "完成引導時儲存，之後可在設定中更改。",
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
        "去发现下一幅喜欢的作品吧。",
        "去發現下一幅喜歡的作品吧。",
        "Discover your next favorite work.",
        "次のお気に入りを見つけましょう。",
    )
}
