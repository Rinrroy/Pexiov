package com.nexio.pixiv.ui

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nexio.pixiv.data.CacheKind
import com.nexio.pixiv.data.CacheReport
import com.nexio.pixiv.data.CacheStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** 缓存管理页：统计与清理都在 IO 线程，页面出栈时随 ViewModel 一起清掉。 */
internal class CacheViewModel(private val appContext: Context) : ViewModel() {

    /** null 表示还在统计。 */
    var report by mutableStateOf<CacheReport?>(null)
        private set
    var clearing by mutableStateOf(false)
        private set

    init {
        refresh()
    }

    fun refresh() {
        if (clearing) return
        viewModelScope.launch {
            val next = withContext(Dispatchers.IO) { CacheStore.scan(appContext) }
            report = next
        }
    }

    /** [kind] 为 null 清全部。 */
    fun clear(kind: CacheKind?) {
        if (clearing) return
        clearing = true
        viewModelScope.launch {
            val next = withContext(Dispatchers.IO) {
                CacheStore.clear(appContext, kind)
                CacheStore.scan(appContext)
            }
            report = next
            clearing = false
        }
    }
}
