package com.nexio.pixiv.data

import java.time.LocalDate
import java.time.format.DateTimeFormatter

/**
 * 搜索时间范围 → `start_date` / `end_date`（yyyy-MM-dd）。
 *
 * pixiv 的 app-api 与网页搜索都接受这一对参数，且只认最近一年内的区间；
 * 传「全部时间」时返回 null，不往 URL 里塞日期。
 */
internal object SearchPeriod {
    const val ALL = 0
    const val WEEK = 1
    const val MONTH = 2
    const val YEAR = 3

    private val Iso: DateTimeFormatter = DateTimeFormatter.ISO_LOCAL_DATE

    /** 全部时间返回 null，其余返回 (起, 止) 两个 yyyy-MM-dd 字符串。 */
    fun range(period: Int, today: LocalDate = LocalDate.now()): Pair<String, String>? {
        val start = when (period) {
            WEEK -> today.minusWeeks(1)
            MONTH -> today.minusMonths(1)
            YEAR -> today.minusYears(1)
            else -> return null
        }
        return start.format(Iso) to today.format(Iso)
    }
}
