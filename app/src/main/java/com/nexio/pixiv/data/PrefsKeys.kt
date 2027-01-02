package com.nexio.pixiv.data

/**
 * 全部 SharedPreferences 文件名与键名的唯一出处（L1-1）。
 *
 * 业务代码一律引用这里的常量，不再直接写字符串字面量；
 * 新增偏好键时先在此登记，键名只出现一次。
 */
object PrefsKeys {
    // ── prefs 文件名 ──────────────────────────────────────────
    const val FILE_SETTINGS = "app_settings"
    const val FILE_AUTH = "pixiv_auth"
    const val FILE_BOOKMARKS = "pixiv_bookmark_imports"
    const val FILE_MUTES = "local_mutes"
    const val FILE_FAVORITES = "pixiv_favorites"
    const val FILE_TAG_FAVORITES = "tag_favorites"
    const val FILE_SEARCH_HISTORY = "search_history"
    const val FILE_NOTIFY = "pixiv_notify"
    /** 当前登录账号已关注画师的本地快照（按 owner 隔离）。 */
    const val FILE_FOLLOWED = "followed_artists"
    /** 标签词条简介的译文缓存（键为 语言 + 原文 的摘要）。 */
    const val FILE_TAG_TRANSLATION = "tag_translations"
    /** 标签原文 ↔ 译文对照表（屏蔽标签手动输入时把译文反查回原标签）。 */
    const val FILE_TAG_GLOSSARY = "tag_glossary"
    const val TAG_GLOSSARY_ENTRIES = "entries"
    const val FILE_HISTORY = "browse_history"
    /** 小说阅读器自己的数据：书签等。 */
    const val FILE_NOVEL_READER = "novel_reader"
    /** 小说阅读器书签（JSON 数组，按 novelId 区分）。 */
    const val NOVEL_BOOKMARKS = "novel_bookmarks"
    /** 喜欢的小说（本地列表，JSON 数组；登录后同时同步到 pixiv 小说收藏）。 */
    const val FILE_NOVEL_FAVORITES = "novel_favorites"
    const val NOVEL_FAVORITES = "novel_favorites"
    /** 桌面小组件缓存：上次成功拿到的日榜第一。 */
    const val FILE_WIDGET = "widget_ranking"
    /** 功能日志录制：录制状态 / 成品文件指针（跟崩溃日志共用一套状态）。 */
    const val FILE_FEATURE_LOG = "feature_log_prefs"
    const val FEATURE_RECORDING_ACTIVE = "recording_active"
    const val FEATURE_RECORDING_FILE = "recording_file"
    const val FEATURE_RECORDING_STARTED = "recording_started"
    const val FEATURE_READY_FILE = "ready_file"
    const val FEATURE_READY_REASON = "ready_reason"

    // ── widget_ranking ────────────────────────────────────────
    const val WIDGET_ILLUST_ID = "illust_id"
    const val WIDGET_TITLE = "title"
    const val WIDGET_AUTHOR = "author"
    const val WIDGET_UPDATED_AT = "updated_at"
    const val WIDGET_CARD_COLOR = "card_color"

    /** 小米小部件一键添加待确认记录：`过期时间戳|原有 widget id 列表`。 */
    const val XIAOMI_PIN_COMPACT = "xiaomi_pin_compact"
    const val XIAOMI_PIN_WIDE = "xiaomi_pin_wide"
    const val XIAOMI_PIN_LARGE = "xiaomi_pin_large"
    /** 标准安卓小组件三尺寸的待确认记录（小米桌面一键添加后由 onUpdate 确认）。 */
    const val STANDARD_PIN_COMPACT = "standard_pin_compact"
    const val STANDARD_PIN_WIDE = "standard_pin_wide"
    const val STANDARD_PIN_LARGE = "standard_pin_large"

    /** 应用级默认主图 PID（旧版全局设置原位兼容；> 0 时未单独设置的组件不再被日榜刷新覆盖）。 */
    const val WIDGET_CUSTOM_PID = "custom_pid"

    /** 按 appWidgetId 保存的实例覆盖，集合元素格式为 "widgetId:pid"。 */
    const val WIDGET_INSTANCE_PIDS = "instance_custom_pids"

    /** 全局浏览历史（作品 / 画师 / 特辑 / 珍藏册 共用一份列表）。 */
    const val HISTORY_ENTRIES = "history_entries"

    // ── app_settings ──────────────────────────────────────────
    const val APP_LANGUAGE = "app_language"
    /** 应用内反馈用的匿名设备标识（随机 UUID，只用来认「我提交过的反馈」）。 */
    const val FEEDBACK_DEVICE_ID = "feedback_device_id"
    /** 已确认过的公告 id 集合（每条公告只弹一次）。 */
    const val ANNOUNCEMENT_SEEN = "announcement_seen_ids"
    const val AUTO_UPDATE_CHECK = "auto_update_check"
    const val UPDATE_REMINDER = "update_reminder"
    /** 更新包下载是否按延迟自动走 GitHub 镜像（默认开）。 */
    const val UPDATE_MIRROR = "update_mirror"
    /** 最近一次成功检查更新的日期（yyyy-MM-dd），同一天只自动查一次。 */
    const val UPDATE_LAST_CHECK_DATE = "update_last_check_date"
    /** 最近一次查到的 Release 缓存（更新页与启动提醒共用同一份）。 */
    const val UPDATE_LATEST_TAG = "update_latest_tag"
    const val UPDATE_LATEST_NOTES = "update_latest_notes"
    const val UPDATE_LATEST_ASSET_URL = "update_latest_asset_url"
    const val UPDATE_LATEST_ASSET_SIZE = "update_latest_asset_size"
    const val UPDATE_LATEST_ASSET_SHA = "update_latest_asset_sha"
    /** 用户点过「忽略本次」的版本 tag；出现更新的版本会重新提醒。 */
    const val UPDATE_IGNORED_VERSION = "update_ignored_version"
    const val START_TAB = "home_start_tab"
    const val GUIDE_INSTALL = "initial_guide_install"
    const val GUIDE_STATE = "initial_guide_state"
    const val GUIDE_VERSION = "initial_guide_version"
    const val DIRECT_ECH = "direct_ech"
    const val DIRECT_MODE = "direct_mode"
    const val DIRECT_DOH_PROVIDER = "direct_doh_provider"
    const val DIRECT_DOH_URL = "direct_doh_url"
    const val DIRECT_MIRROR_HOST = "direct_mirror_host"
    const val DIRECT_HOSTS = "direct_hosts"
    const val AI_ENABLED = "ai_translate_enabled"
    const val AI_TARGET = "ai_translate_target"
    const val AI_NO_THINKING = "ai_translate_no_thinking"
    const val AI_ENGINE = "ai_translate_engine"
    const val AI_PROVIDER = "ai_translate_provider"
    // 连接配置继续沿用旧版主服务 keys。
    const val AI_ENDPOINT = "ai_translate_endpoint"
    const val AI_KEY = "ai_translate_key"
    const val AI_MODEL = "ai_translate_model"
    const val AI_SECOND_ENDPOINT = "ai_translate_second_endpoint"
    const val AI_SECOND_KEY = "ai_translate_second_key"
    const val AI_SECOND_MODEL = "ai_translate_second_model"
    const val TRANSLATION_RULES = "translation_rules"
    const val TRANSLATION_RULES_ENABLED = "translation_rules_enabled"
    const val MASTER_IMAGE = "master_image"
    const val HAPTIC = "haptic"
    const val R18_ENABLED = "r18_enabled"
    /** 点按收藏按钮的快捷动作：0 默认切换星标 / 1 公开收藏 / 2 私密收藏 / 3 取消收藏。 */
    const val BOOKMARK_QUICK_ACTION = "bookmark_quick_action"
    /** 较轻点爱心设为公开 / 私密时只同步账号，不写入本地喜欢。 */
    const val BOOKMARK_SKIP_LOCAL = "bookmark_skip_local"
    /** 「我的喜欢」隐藏「本地」页签，只留公开 / 私密。 */
    const val FAVORITES_HIDE_LOCAL = "favorites_hide_local"
    /** 隐藏「同步公开收藏」按键（「我的」页账号区）。 */
    const val BOOKMARK_HIDE_SYNC_LOCAL = "bookmark_hide_sync_local"
    /** 隐藏本地浏览历史入口。 */
    const val HIDE_LOCAL_HISTORY = "hide_local_history"
    /** 本地功能总开关：关掉后本地相关的收藏与历史设置都不生效。 */
    const val LOCAL_FEATURES_ENABLED = "local_features_enabled"
    /** 本地追更：关掉后追更列表只读 pixiv 云端追更，不再写本地追更架。 */
    const val LOCAL_SERIES_ENABLED = "local_series_enabled"
    const val GRID_COLUMNS = "grid_columns"
    const val GRID_ROW_SCALE = "grid_row_scale"
    /** 动态页自己的列数：1 = 单列，2–4 = 多列。 */
    const val FEED_COLUMNS = "feed_columns"

    /** 详情页底栏长按收藏格是否打开标签编辑弹层；关掉后底栏长按无动作。 */
    const val LONG_PRESS_BOOKMARK = "long_press_bookmark"
    /** 动态页是否显示「好P友」标签。 */
    const val FEED_SHOW_USERS = "feed_show_users"
    /** 动态页是否显示「最新」标签。 */
    const val FEED_SHOW_NEW = "feed_show_new"
    /** 动态页是否显示「追更列表」标签。 */
    const val FEED_SHOW_SHELF = "feed_show_shelf"
    /** 动态页「关注者」分类顺序：true = 小说 · 插画 · 漫画，false = 插画 · 漫画 · 小说。 */
    const val FEED_NOVEL_FIRST = "feed_novel_first"
    const val MIN_BOOKMARKS = "min_bookmarks"
    const val MIN_VIEWS = "min_views"
    const val SEARCH_SORT = "search_sort"
    const val SEARCH_PERIOD = "search_period"
    const val SEARCH_TARGET = "search_target"
    const val SERIES_ASCENDING = "series_ascending"
    /** 全局「R-18 限制」档位：0 跟随开关 / 1 仅安全 / 2 仅 R-18，见 R18Scope。 */
    const val R18_SCOPE = "r18_scope"
    const val RENAME_ON_SAVE = "rename_on_save"

    /** 允许应用接管外部 pixiv 链接（关掉就交给浏览器）。 */
    const val LINK_HANDLE = "link_handle"

    /** 划词菜单里显示「用 Pexiov 打开」。 */
    const val LINK_PROCESS_TEXT = "link_process_text"

    /** 匿名使用统计开关（默认开；关掉后停止记录并清空待发送队列）。 */
    const val ANALYTICS_ENABLED = "analytics_enabled"

    /** 还没发出去的匿名统计事件（JSON 数组，落盘防丢）。 */
    const val ANALYTICS_PENDING = "analytics_pending"

    /** 已同意的隐私政策版本号；0 或低于当前版本表示需要重新同意。 */
    const val PRIVACY_CONSENT_VERSION = "privacy_consent_version"

    /** 保存时按类型分目录：插画 / 漫画 / 动图 / 小说。 */
    const val SAVE_BY_TYPE = "save_by_type"

    /** 保存到相册后的页序：0 = 正序（和软件页序一致），1 = 倒序。 */
    const val SAVE_ORDER = "save_order"

    /** 相册保存位置：Pictures 下的自定义根目录。 */
    const val GALLERY_FOLDER = "gallery_folder"

    /** 喜欢后自动关注画师。 */
    const val AUTO_FOLLOW_ON_LIKE = "auto_follow_on_like"

    /** 喜欢时自动下载作品原图。 */
    const val AUTO_DOWNLOAD_ON_LIKE = "auto_download_on_like"

    /** 下载作品时自动喜欢。 */
    const val AUTO_LIKE_ON_DOWNLOAD = "auto_like_on_download"
    const val R18G_ENABLED = "r18g_enabled"
    const val SHOW_AI = "show_ai"
    const val FOLLOWED_OWNER = "owner"
    const val FOLLOWED_IDS = "ids"
    const val FOLLOWED_SYNCED_AT = "synced_at"
    const val APP_MATERIAL = "app_material"
    const val TRUE_PROGRESSIVE_BLUR = "true_progressive_blur"

    /** 莫奈取色：跟随系统壁纸给应用配色（Android 12+）。 */
    const val MONET_COLOR = "monet_color"

    /** 主题模式：system / light / dark。 */
    const val THEME_MODE = "theme_mode"

    /** 作品详情默认展开说明和标签，点击标题可切换。 */
    const val DETAIL_DEFAULT_EXPANDED = "detail_default_expanded"

    /** 作品详情页评论区默认折叠（先收起，点评论标题行的按钮再摊开）。 */
    const val TOP_BAR_SCROLL_TO_TOP = "top_bar_scroll_to_top"
    const val DETAIL_COMMENTS_COLLAPSED = "detail_comments_collapsed"

    /** 漫画阅读方向：0 = 横向翻页，1 = 纵向连续滚动。 */
    const val READ_MODE = "read_mode"

    /** 桌面应用图标的 [AppIconStyle.id]。 */
    const val APP_ICON = "app_icon"
    const val SPRING_ICON_APPLIED = "spring_icon_applied"

    /** 关闭预测性返回：全局不再跟手预览（页面转场、弹层、形变详情页都直接返回）。 */
    const val DISABLE_PREDICTIVE_BACK = "disable_predictive_back"

    /** 搜索页有结果时按返回先清空搜索、回到搜索首页（不直接退出搜索页）。 */
    const val SEARCH_BACK_TO_HOME = "search_back_to_home"

    // ── 小说阅读器排版（app_settings）──────────────────────────
    const val READER_FONT_SIZE = "reader_font_size"
    const val READER_LINE_SPACING_LEVEL = "reader_line_spacing_level"
    const val READER_WEIGHT = "reader_weight"
    const val READER_FONT = "reader_font"
    const val READER_PAPER = "reader_paper"
    const val READER_PAGED = "reader_paged"
    /** 翻页动画：slide / simulation / wave / cover。 */
    const val READER_PAGE_ANIM = "reader_page_anim"
    /** 小说阅读器上次选的翻译显示模式（off / translated / bilingual）；没选过则没有这个键。 */
    const val READER_TRANSLATION = "reader_translation_mode"
    /** 左右 / 上下边距档位（small / smaller / medium / larger / large）。 */
    const val READER_H_MARGIN_LEVEL = "reader_h_margin_level"
    const val READER_V_MARGIN_LEVEL = "reader_v_margin_level"
    const val READER_PARAGRAPH_GAP_LEVEL = "reader_paragraph_gap_level"
    const val READER_INDENT = "reader_indent"
    const val READER_RUBY = "reader_ruby"
    const val READER_KEEP_ON = "reader_keep_on"
    const val READER_VOLUME_KEY = "reader_volume_key"
    // ── pixiv_notify ──────────────────────────────────────────
    /** 关注画师新作提醒总开关。 */
    const val FOLLOW_NOTIFY = "follow_notify"

    /** 按账号保存，最新作品排在前面。 */
    fun followSeen(owner: Long) = "follow_seen_$owner"

    /** 上次检查时间（毫秒）。 */
    fun followLastCheck(owner: Long) = "follow_last_check_$owner"

    /** 追更连载更新提醒开关。 */
    const val SERIES_NOTIFY = "series_notify"

    /** 追更系列上次通知时的最新篇 id（"key=id" 集合）。 */
    const val SERIES_SEEN = "series_seen"

    /** 追更上次检查时间（毫秒）。 */
    fun seriesLastCheck(owner: Long) = "series_last_check_$owner"

    /** Pixivision 特辑更新提醒开关。 */
    const val PIXIVISION_NOTIFY = "pixivision_notify"

    /** 已见过的特辑 id 集合。 */
    const val PIXIVISION_SEEN = "pixivision_seen"
    const val PIXIVISION_RECENT = "pixivision_recent"

    /** Pixivision 上次检查时间（毫秒）。 */
    const val PIXIVISION_LAST_CHECK = "pixivision_last_check"

    /** 下载进度与完成 / 失败通知开关。 */
    const val DOWNLOAD_NOTIFY = "download_notify"

    /** 后台检查到新版本时提醒的开关。 */
    const val UPDATE_NOTIFY = "update_notify"

    /** 后台版本检查上次检查时间（毫秒）。 */
    const val UPDATE_LAST_CHECK = "update_last_check"

    /** 已经提醒过的版本 tag，避免同一个版本反复提醒。 */
    const val UPDATE_NOTIFIED_TAG = "update_notified_tag"

    /** 仅在 Wi-Fi 下做后台检查。 */
    const val NOTIFY_WIFI_ONLY = "notify_wifi_only"

    /** 夜间静默时段（23:00–07:00）暂停后台检查。 */
    const val NOTIFY_QUIET_HOURS = "notify_quiet_hours"

    /** 后台检查间隔（分钟）。 */
    const val NOTIFY_INTERVAL = "notify_interval_minutes"

    /** 旧版材质档序号键（仅迁移读取用）。 */
    const val LEGACY_MATERIAL_LEVEL = "material_level"
    const val TABLET_SIDEBAR_EXPANDED = "tablet_nav_sidebar_expanded"
    const val TABLET_TOP_BAR_MODE = "tablet_nav_top_bar_mode"

    // ── 旧版借号凭据缓存键（改走 VPS 中转后仅用于升级清理）─────
    const val BORROW_CLIENT_ID = "borrow_client_id"
    const val BORROW_CLIENT_SECRET = "borrow_client_secret"
    const val BORROW_FETCH_AT = "borrow_fetch_at"

    // ── pixiv_auth ────────────────────────────────────────────
    const val ACCESS_TOKEN = "access_token"
    const val REFRESH_TOKEN = "refresh_token"
    const val EXPIRES_AT = "expires_at"
    const val ACCOUNT_HANDLE = "account_handle"
    const val ACCOUNT_MAIL = "account_mail"
    const val ACCOUNT_VERIFIED = "account_verified"
    const val ACCOUNT_RATING = "account_rating"
    const val ACCOUNT_LOGIN = "account_login"
    const val USER_NAME = "user_name"
    const val USER_AVATAR = "user_avatar"
    const val USER_ID = "user_id"
    const val IS_PREMIUM = "is_premium"
    /** 正在进行的 PKCE code_verifier：浏览器登录时进程被回收也能接着换令牌。 */
    const val LOGIN_CODE_VERIFIER = "login_code_verifier"

    // ── pixiv_favorites / search_history ──────────────────────
    const val BOOKMARK_UNCONFIRMED = "unconfirmed_quick_stars"
    /** 只同步账号、不写本地的收藏（`uid:id` 字符串集合），只用来点亮爱心。 */
    const val BOOKMARK_ACCOUNT_LIKED = "bookmark_account_liked"
    const val ITEMS = "items"
}
