package com.nexio.pixiv.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp

/** 底栏用实心剪影，页内操作用同一套圆头线条。颜色交给所在控件和主题。 */
internal object PexiovIcons {
    private fun glyph(name: String, data: String, filled: Boolean = false): ImageVector {
        val ink = SolidColor(Color.Black)
        return ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f).addPath(
            pathData = addPathNodes(data),
            pathFillType = PathFillType.EvenOdd,
            fill = if (filled) ink else null,
            stroke = if (filled) null else ink,
            strokeLineWidth = 1.9f,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round,
        ).build()
    }

    private const val Disc = "M12 2a10 10 0 1 0 0 20a10 10 0 1 0 0-20Z"

    val Discover = glyph(
        "Discover",
        Disc + "M17.75 7.05Q18.08 5.92 16.95 6.25L9.9 9.05Q9.3 9.3 9.05 9.9L6.25 16.95Q5.92 18.08 7.05 17.75" +
            "L14.1 14.95Q14.7 14.7 14.95 14.1ZM12 10.4a1.6 1.6 0 1 0 0 3.2a1.6 1.6 0 1 0 0-3.2Z",
        filled = true,
    )
    val Ranking = glyph(
        "Ranking",
        "M2 10Q2 8 4 8H5.3Q7.3 8 7.3 10V18.5Q7.3 20.5 5.3 20.5H4Q2 20.5 2 18.5Z" +
            "M9.35 5Q9.35 3 11.35 3H12.65Q14.65 3 14.65 5V18.5Q14.65 20.5 12.65 20.5H11.35Q9.35 20.5 9.35 18.5Z" +
            "M16.7 13Q16.7 11 18.7 11H20Q22 11 22 13V18.5Q22 20.5 20 20.5H18.7Q16.7 20.5 16.7 18.5Z",
        filled = true,
    )
    val Feed = glyph(
        "Feed",
        "M2 9Q2 3 8 3H16Q22 3 22 9V13Q22 19 16 19H11L6.7 21.5Q5.5 22.2 5.5 20.7V18.6Q2 17.4 2 13Z" +
            " M7.5 8a1 1 0 0 0 0 2h9a1 1 0 0 0 0-2ZM7.5 12.4a1 1 0 0 0 0 2h5.6a1 1 0 0 0 0-2Z",
        filled = true,
    )
    val Profile = glyph(
        "Profile",
        Disc + "M12 5.6a3.35 3.35 0 1 0 0 6.7a3.35 3.35 0 1 0 0-6.7Z" +
            "M5.9 17.1C7.7 12.8 16.3 12.8 18.1 17.1C15 20.9 9 20.9 5.9 17.1Z",
        filled = true,
    )

    private const val HeartPath =
        "M12 20.8C10.6 20.8 2 15.2 2 8.85C2 5.45 4.4 3.2 7.5 3.2" +
            "C9.2 3.2 10.4 3.9 11.4 5Q12 5.7 12.6 5C13.6 3.9 14.8 3.2 16.5 3.2" +
            "C19.6 3.2 22 5.45 22 8.85C22 15.2 13.4 20.8 12 20.8Z"
    val Heart = glyph("Heart", HeartPath)
    val HeartFilled = glyph("HeartFilled", HeartPath, filled = true)
    val Comment = glyph(
        "Comment",
        "M12 3C24 3 25 19 12 19H10L4 21L5 16C0 11 3 3 12 3ZM8 11H8.1M12 11H12.1M16 11H16.1",
    )
    val Share = glyph(
        "Share",
        "M2.7 19.4C3 12 6 7.8 13.5 7.5V3.8Q13.5 2.8 14.3 3.5L21.4 10.1Q22 10.7 21.4 11.3" +
            "L14.3 17.9Q13.5 18.6 13.5 17.6V14C8.9 14 5.9 15.8 3.3 19.6Q2.7 20.4 2.7 19.4Z",
    )
    val Write = glyph("Write", "M4 15L15.5 3.5Q17 2 18.5 3.5L20.5 5.5Q22 7 20.5 8.5L9 20L3 21ZM14 5L19 10M14 21H21")
    val ToTop = glyph("ToTop", "M5 3H19M12 21V7M6 13L12 7L18 13")
    val Close = glyph("Close", "M6 6L18 18M18 6L6 18")
    val Reset = glyph(
        "Reset",
        "M3 12A9 9 0 1 0 12 3A9.75 9.75 0 0 0 5.26 5.74L3 8M3 3V8H8",
    )
    val GridView = glyph(
        "GridView",
        "M5.5 3.5H7.5Q9.5 3.5 9.5 5.5V7.5Q9.5 9.5 7.5 9.5H5.5Q3.5 9.5 3.5 7.5V5.5Q3.5 3.5 5.5 3.5Z" +
            "M16.5 3.5H18.5Q20.5 3.5 20.5 5.5V7.5Q20.5 9.5 18.5 9.5H16.5Q14.5 9.5 14.5 7.5V5.5Q14.5 3.5 16.5 3.5Z" +
            "M5.5 14.5H7.5Q9.5 14.5 9.5 16.5V18.5Q9.5 20.5 7.5 20.5H5.5Q3.5 20.5 3.5 18.5V16.5Q3.5 14.5 5.5 14.5Z" +
            "M16.5 14.5H18.5Q20.5 14.5 20.5 16.5V18.5Q20.5 20.5 18.5 20.5H16.5Q14.5 20.5 14.5 18.5V16.5Q14.5 14.5 16.5 14.5Z",
    )
    val SwapHoriz = glyph("SwapHoriz", "M4 8H20M16 4L20 8L16 12M20 16H4M8 12L4 16L8 20")
    val Landscape = glyph(
        "Landscape",
        "M7 2H17Q20 2 20 5V19Q20 22 17 22H7Q4 22 4 19V5Q4 2 7 2Z " +
            "M9 19.5H15M3.5 8.5Q1.5 12 3.5 15.5",
    )
    val SwapVert = glyph("SwapVert", "M8 4V20M4 16L8 20L12 16M16 20V4M12 8L16 4L20 8")
    val Like = glyph(
        "Like",
        "M3 10H7V21H3ZM7 10L11 5V2C14 2 15 4 14 9H19Q22 9 21.5 12L20 19Q19.5 21 17 21H7",
    )
    val LikeFilled = glyph(
        "LikeFilled",
        "M2.2 10Q2.2 9.2 3 9.2H6.3V21.8H3Q2.2 21.8 2.2 21ZM7.9 9.5L11 4.8V2.7Q11 1.3 12.3 1.6" +
            "C15.8 2.4 15.5 5.6 15 8.2H19C21.2 8.2 22.5 9.9 22 12.1L20.4 19Q19.8 21.8 17 21.8H7.9Z",
        filled = true,
    )
    val Album = glyph(
        "Album",
        "M7 3H17Q20 3 20 6V18Q20 21 17 21H7Q4 21 4 18V6Q4 3 7 3ZM4 17H20M10 3V12L13 10L16 12V3",
    )
    val CloudAlert = glyph(
        "CloudAlert",
        "M7 18.5H6.5A4.5 4.5 0 0 1 5.9 9.55A6.4 6.4 0 0 1 18.4 9A4.8 4.8 0 0 1 18 18.5H17" +
            "M12 10.5V15M12 18.5V18.6",
    )
    val Calendar = glyph(
        "Calendar",
        "M7 3V7M17 3V7M3 10H21M7 5H17Q21 5 21 9V17Q21 21 17 21H7Q3 21 3 17V9Q3 5 7 5Z" +
            " M7.5 14H9M12 14H13.5M7.5 17.5H9",
    )
    val History = glyph(
        "History",
        "M3.4 8.6A9 9 0 1 1 3.2 14M3 4.2V9H7.8M12 7.5V12L15.5 14.2",
    )
    val Series = glyph(
        "Series",
        "M12 6Q8 3.5 3.4 4.5Q2.5 4.7 2.5 5.7V18Q2.5 19 3.6 18.8Q8 18 12 20.2Q16 18 20.4 18.8" +
            "Q21.5 19 21.5 18V5.7Q21.5 4.7 20.6 4.5Q16 3.5 12 6V20M15.5 9L18.3 8.5M15.5 13L18.3 12.5",
    )
    val Downloads = glyph(
        "Downloads",
        "M12 3V14.6M7.4 10.2L12 14.8L16.6 10.2M3.5 14.5V17.5Q3.5 20.5 6.5 20.5H17.5Q20.5 20.5 20.5 17.5V14.5",
    )
    val Paperclip = glyph(
        "Paperclip",
        "M17 7.5V16.5A5 5 0 0 1 7 16.5V6.5A3.5 3.5 0 0 1 14 6.5V15.5A2 2 0 0 1 10 15.5V7.5",
    )
    /** 小说字数：圆角文本页 + 三行文字（与同排线形图标同粗细、圆头收笔）。 */
    val WordCount = glyph(
        "WordCount",
        "M7 3.5H17Q20.5 3.5 20.5 7V17Q20.5 20.5 17 20.5H7Q3.5 20.5 3.5 17V7Q3.5 3.5 7 3.5Z" +
            "M7.8 8.2H16.2M7.8 12H16.2M7.8 15.8H12.4",
    )
    /** 小说阅读时间：线形时钟 + 指针。 */
    val ReadingTime = glyph(
        "ReadingTime",
        "M12 3.3a8.7 8.7 0 1 0 0 17.4a8.7 8.7 0 1 0 0-17.4ZM12 7.4V12.2L15.2 14.1",
    )
    val Following = glyph(
        "Following",
        "M9 3.5A3.6 3.6 0 1 1 9 10.7A3.6 3.6 0 1 1 9 3.5ZM2.5 20V19C2.5 12.2 15.5 12.2 15.5 19V20Z" +
            " M15.5 4A3.6 3.6 0 0 1 15.5 10.5M17.5 14Q21.5 15 21.5 19V20H19.5",
    )
    val Fanbox = glyph(
        "Fanbox",
        "M3 10H21V8Q21 7 20 7H4Q3 7 3 8ZM4.5 10V18Q4.5 21 7.5 21H16.5Q19.5 21 19.5 18V10M12 7V21" +
            "M12 7C4 7 5 2.5 7.9 2.5Q10.5 2.5 12 7C20 7 19 2.5 16.1 2.5Q13.5 2.5 12 7",
    )
    val Mutes = glyph(
        "Mutes",
        "M12 2.8A9.2 9.2 0 1 1 12 21.2A9.2 9.2 0 1 1 12 2.8ZM5.5 5.5L18.5 18.5",
    )
    val Cache = glyph(
        "Cache",
        "M3 7C3 2 21 2 21 7C21 12 3 12 3 7ZM3 7V17C3 22 21 22 21 17V7M3 12C3 17 21 17 21 12",
    )
    val Feedback = glyph(
        "Feedback",
        "M3 8.5Q3 4 7.5 4H16.5Q21 4 21 8.5V13Q21 17.5 16.5 17.5H11L6.5 20.5V17.4Q3 16.7 3 13ZM7.5 9H16.5M7.5 12.8H13",
    )
    val Support = glyph(
        "Support",
        "M4 8H17V13Q17 19 11 19H10Q4 19 4 13ZM17 9H18.5A3 3 0 0 1 18.5 15H17M8 3V4.5M12.5 3V4.5M3 21H18",
    )

    val Appearance = glyph(
        "Appearance",
        "M12 2.5A9.5 9.5 0 0 0 12 21.5C16 21.5 12 16 15.7 16H17C24 16 22.8 2.5 12 2.5Z" +
            "M7 11.5h.2M10.2 7.6h.2M15.4 8.1h.2",
    )
    val Startup = glyph("Startup", "M12 2V11M7 5.5A8.8 8.8 0 1 0 17 5.5")
    val Widgets = glyph(
        "Widgets",
        "M5 3H19Q21 3 21 5V8Q21 10 19 10H5Q3 10 3 8V5Q3 3 5 3Z" +
            " M5 14H8Q10 14 10 16V19Q10 21 8 21H5Q3 21 3 19V16Q3 14 5 14ZM14 17.5H21M17.5 14V21",
    )
    val Browse = glyph("Browse", "M2 12C7 2 17 2 22 12C17 22 7 22 2 12ZM12 9A3 3 0 1 1 12 15A3 3 0 0 1 12 9Z")
    val FeedSettings = glyph(
        "FeedSettings",
        "M3 7H6M12 7H21M3 17H12M18 17H21M9 4a3 3 0 1 0 0 6a3 3 0 1 0 0-6ZM15 14a3 3 0 1 0 0 6a3 3 0 1 0 0-6Z",
    )
    val Translate = glyph("Translate", "M3 6H15M9 3V6M12 6Q11 14 3 18M6 9Q7 13 11 15M12 21L17 9L22 21M14 17H20")
    val Sticker = glyph(
        "Sticker",
        "M5 3H19Q21 3 21 5V14L14 21H5Q3 21 3 19V5Q3 3 5 3ZM14 21V16Q14 14 16 14H21" +
            "M8 9.2H8.2M16 9.2H16.2M8.3 13.5Q12 16.8 15.7 13.5",
    )
    val Network = glyph(
        "Network",
        "M12 2.5A9.5 9.5 0 1 1 12 21.5A9.5 9.5 0 1 1 12 2.5ZM2.5 12H21.5M12 2.5C6 7 6 17 12 21.5C18 17 18 7 12 2.5",
    )
    val Links = glyph("Links", "M9 8L13 4A5 5 0 0 1 20 11L16 15M8 9L4 13A5 5 0 0 0 11 20L15 16M9 15L15 9")
    val Telegram = glyph("Telegram", "M21 4L3 11L9.5 13.5L11.5 20L15 16L20 6L9.5 13.5")
    val Notifications = glyph(
        "Notifications",
        "M5.5 10C5.5 1 18.5 1 18.5 10Q18.5 13 20.5 15.8Q21.5 17.5 19 17.5H5Q2.5 17.5 3.5 15.8Q5.5 13 5.5 10ZM10 20.5Q12 22.5 14 20.5",
    )
    val Storage = glyph(
        "Storage",
        "M3 7Q3 4 6 4H9L12 7H18Q21 7 21 10V17Q21 20 18 20H6Q3 20 3 17ZM3 11H21",
    )
    val Privacy = glyph("Privacy", "M12 2L20 5V11Q20 18 12 22Q4 18 4 11V5ZM9 11.8L11.2 14L15.5 9.7")
    val About = glyph("About", "M12 2.6A9.4 9.4 0 1 0 12 21.4A9.4 9.4 0 1 0 12 2.6ZM12 11V16.5M12 7.4V7.6")

    // 作者资料字段与创作环境图标（统一线形圆头，与上面图标同粗细）
    val Work = glyph(
        "Work",
        "M9 7V5.5Q9 4 10.5 4H13.5Q15 4 15 5.5V7M4 7.5H20Q21.5 7.5 21.5 9V17.5Q21.5 19 20 19H4Q2.5 19 2.5 17.5V9Q2.5 7.5 4 7.5ZM2.5 12H21.5M10.5 12V14H13.5V12",
    )
    val Display = glyph(
        "Display",
        "M4 4.5H20Q21.5 4.5 21.5 6V15Q21.5 16.5 20 16.5H4Q2.5 16.5 2.5 15V6Q2.5 4.5 4 4.5ZM8 20.5H16M12 16.5V20.5",
    )
    val PcTower = glyph(
        "PcTower",
        "M7 3H17Q19 3 19 5V19Q19 21 17 21H7Q5 21 5 19V5Q5 3 7 3ZM9 7H15M9 11H15M12 16.5H12.1",
    )
    val Tablet = glyph(
        "Tablet",
        "M6.5 3H17.5Q20 3 20 5.5V18.5Q20 21 17.5 21H6.5Q4 21 4 18.5V5.5Q4 3 6.5 3ZM11 17.8H13",
    )
    val Mouse = glyph(
        "Mouse",
        "M12 3A6 6 0 0 0 6 9V15A6 6 0 0 0 18 15V9A6 6 0 0 0 12 3ZM12 3V8M12 8H12.1",
    )
    val Pen = glyph(
        "Pen",
        "M4 20L5 15L15.5 4.5Q16.7 3.3 18 4.5L19.5 6Q20.7 7.3 19.5 8.5L9 19ZM14 6L18 10",
    )
    val Scan = glyph(
        "Scan",
        "M4 9V5Q4 4 5 4H9M15 4H19Q20 4 20 5V9M20 15V19Q20 20 19 20H15M9 20H5Q4 20 4 19V15M4 12H20",
    )
    val Printer = glyph(
        "Printer",
        "M7 8V4H17V8M6 17H4Q3 17 3 16V10Q3 9 4 9H20Q21 9 21 10V16Q21 17 20 17H18M7 14H17V20H7ZM17 12H17.2",
    )
    val Music = glyph(
        "Music",
        "M9 18V5L19 3V16M9 18A2.5 2.5 0 1 1 4 18A2.5 2.5 0 1 1 9 18ZM19 16A2.5 2.5 0 1 1 14 16A2.5 2.5 0 1 1 19 16Z",
    )
    val Desk = glyph("Desk", "M3 8H21M5 8V19M19 8V19M5 14H19M10 4H14V8H10Z")
    val Chair = glyph("Chair", "M7 4V12H17V4M7 12H17M9 12V21M15 12V21M5 21H19M7 8H17")
}
