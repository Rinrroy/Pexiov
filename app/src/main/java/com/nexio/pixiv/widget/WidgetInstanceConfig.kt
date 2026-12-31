package com.nexio.pixiv.widget

internal const val WIDGET_DEFAULT_ID = 0
internal const val WIDGET_DEFAULT_SNAPSHOT_PATH = "widget/ranking-v3.bin"
private const val WIDGET_INSTANCE_SNAPSHOT_PREFIX = "widget/ranking_widget_"
private const val WIDGET_INSTANCE_PID_SEPARATOR = ":"

/**
 * 每个桌面小组件实例的主图覆盖（appWidgetId -> PID）。
 * 没有覆盖记录的组件跟随应用级默认主图（旧版全局 WIDGET_CUSTOM_PID 原位兼容为默认值）。
 */
internal data class WidgetInstanceConfig(
    val overrides: Map<Int, Long> = emptyMap(),
) {
    fun pidFor(widgetId: Int): Long? = if (widgetId > 0) overrides[widgetId]?.takeIf { it > 0L } else null

    fun hasOverride(widgetId: Int): Boolean = pidFor(widgetId) != null

    fun withOverride(widgetId: Int, pid: Long): WidgetInstanceConfig =
        if (widgetId <= 0 || pid <= 0L) {
            this
        } else {
            copy(overrides = overrides + (widgetId to pid))
        }

    fun withoutOverride(widgetId: Int): WidgetInstanceConfig =
        if (widgetId <= 0 || widgetId !in overrides) {
            this
        } else {
            copy(overrides = overrides - widgetId)
        }

    fun withoutWidgets(widgetIds: Collection<Int>): WidgetInstanceConfig {
        val removed = widgetIds.filterTo(HashSet()) { it > 0 && it in overrides }
        return if (removed.isEmpty()) this else copy(overrides = overrides.filterKeys { it !in removed })
    }

    fun persistedEntries(): Set<String> =
        overrides.entries
            .filter { it.key > 0 && it.value > 0L }
            .map { "${it.key}$WIDGET_INSTANCE_PID_SEPARATOR${it.value}" }
            .toSet()

    companion object {
        /** 容错解析持久化的 "widgetId:pid" 集合；损坏、越界或非正数的条目直接忽略。 */
        fun parse(entries: Set<String>?): WidgetInstanceConfig {
            if (entries.isNullOrEmpty()) return WidgetInstanceConfig()
            val parsed = LinkedHashMap<Int, Long>()
            entries.sorted().forEach { entry ->
                val pieces = entry.split(WIDGET_INSTANCE_PID_SEPARATOR, limit = 2)
                if (pieces.size != 2) return@forEach
                val widgetId = pieces[0].toIntOrNull() ?: return@forEach
                val pid = pieces[1].toLongOrNull() ?: return@forEach
                if (widgetId > 0 && pid > 0L) parsed[widgetId] = pid
            }
            return WidgetInstanceConfig(parsed)
        }
    }
}

/** 渲染某个组件时实际采用的主图来源：实例覆盖优先，其次跟随应用级默认。 */
internal data class WidgetCoverTarget(
    val widgetId: Int,
    val pid: Long,
    val hasOverride: Boolean,
) {
    /** PID > 0 表示指定作品，0 表示每日排行榜第一。 */
    val custom: Boolean get() = pid > 0L
    val followsDefault: Boolean get() = !hasOverride
    val snapshotPath: String
        get() = if (hasOverride) widgetInstanceSnapshotPath(widgetId) else WIDGET_DEFAULT_SNAPSHOT_PATH
}

internal fun resolveWidgetCover(
    widgetId: Int,
    config: WidgetInstanceConfig,
    defaultPid: Long,
): WidgetCoverTarget {
    val overridePid = config.pidFor(widgetId)
    if (overridePid != null) return WidgetCoverTarget(widgetId, overridePid, hasOverride = true)
    return WidgetCoverTarget(widgetId, defaultPid.takeIf { it > 0L } ?: 0L, hasOverride = false)
}

internal fun widgetInstanceSnapshotPath(widgetId: Int): String {
    require(widgetId > 0) { "widgetId must be positive" }
    return "$WIDGET_INSTANCE_SNAPSHOT_PREFIX$widgetId.bin"
}

/** 从桌面组件的 pexiov://widgets?widgetId=… 配置链接解析目标实例；无/非法 ID 返回 null。 */
internal fun widgetConfigLinkId(raw: String): Int? {
    val route = raw.substringBefore('?')
    if (route != "pexiov://widgets" && route != "pexiov://xiaomi-widgets") return null
    val query = raw.substringAfter('?', "")
    if (query.isEmpty()) return null
    return query.split('&').firstNotNullOfOrNull { part ->
        val pieces = part.split('=', limit = 2)
        if (pieces.size != 2 || pieces[0] != "widgetId") {
            null
        } else {
            pieces[1].toIntOrNull()?.takeIf { it > 0 }
        }
    }
}
