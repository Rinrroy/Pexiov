package com.nexio.pixiv.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nexio.pixiv.data.ErrorText
import com.nexio.pixiv.data.Illust
import com.nexio.pixiv.data.PixivRepository
import com.nexio.pixiv.data.RankingMode
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

class RankingViewModel(
    private val repository: PixivRepository = PixivRepository(),
) : ViewModel() {

    var mode by mutableStateOf(RankingMode.DAILY)
        private set
    /** null = 最新一期；否则 YYYYMMDD。 */
    var date by mutableStateOf<String?>(null)
        private set
    var items by mutableStateOf<List<Illust>>(emptyList())
        private set
    var isLoading by mutableStateOf(false)
        private set
    var error by mutableStateOf<String?>(null)
        private set

    private var job: Job? = null

    init {
        refresh()
    }

    fun selectMode(mode: RankingMode) {
        if (mode == this.mode) return
        this.mode = mode
        refresh()
    }

    fun selectDate(date: String?) {
        if (date == this.date) return
        this.date = date
        refresh()
    }

    fun refresh() {
        job?.cancel()
        job = viewModelScope.launch {
            isLoading = true
            error = null
            runCatching {
                if (mode.r18) repository.rankingR18(mode, date = date) else repository.ranking(mode, date = date)
            }
                .onSuccess { items = it }
                .onFailure { error = ErrorText.of(it) }
            isLoading = false
        }
    }
}
