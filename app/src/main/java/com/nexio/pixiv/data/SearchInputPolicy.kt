package com.nexio.pixiv.data

internal object SearchInputPolicy {
    private const val MIN_PID_LENGTH = 6

    /** 保留全角数字和前导零。零或超出 Long 范围的输入仍按关键词搜索。 */
    fun pidSearchId(input: SearchInput): Long? {
        if (!input.isKeywordOnly) return null
        val word = input.keywords.singleOrNull() ?: return null
        if (word.length < MIN_PID_LENGTH || !word.all { it.isDigit() }) return null
        return word.toLongOrNull()?.takeIf { it > 0L }
    }
}
