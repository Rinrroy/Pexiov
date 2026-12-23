package com.nexio.pixiv.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nexio.pixiv.data.ErrorText
import com.nexio.pixiv.data.I18n
import com.nexio.pixiv.data.Illust
import com.nexio.pixiv.data.PixShaftApi
import com.nexio.pixiv.data.PixShaftArtist
import com.nexio.pixiv.data.PixShaftTags
import kotlinx.coroutines.launch

/**
 * PixShaft 发现页：一眼沦陷 / 题材画师 / 混搭推荐 三个分段的状态与取数。
 *
 * 每次请求带一个自增的 generation，返回时对不上就丢掉，避免慢响应盖掉新结果。
 */
internal class PixShaftViewModel : ViewModel() {

    /** 当前分段：0 一眼沦陷、1 题材画师、2 混搭推荐。 */
    var tab by mutableStateOf(0)
        private set

    // ── 一眼沦陷（conversion-works）────────────────────────────

    var gemOnly by mutableStateOf(false)
        private set
    var works by mutableStateOf<List<Illust>>(emptyList())
        private set
    var worksLoading by mutableStateOf(false)
        private set
    var worksLoadingMore by mutableStateOf(false)
        private set
    var worksLoaded by mutableStateOf(false)
        private set
    var worksError by mutableStateOf<String?>(null)
        private set
    var worksHasMore by mutableStateOf(false)
        private set
    private var worksCursor: String? = null
    private var worksGeneration = 0

    fun selectTab(index: Int) {
        if (index == tab) return
        tab = index
        if (index == 0 && !worksLoaded && !worksLoading) loadWorks(reset = true)
    }

    fun selectGem(value: Boolean) {
        if (gemOnly == value) return
        gemOnly = value
        loadWorks(reset = true)
    }

    fun loadWorks(reset: Boolean) {
        if (!reset && (worksLoading || worksLoadingMore || !worksHasMore)) return
        if (reset) {
            worksGeneration++
            worksLoading = true
            worksLoadingMore = false
            worksError = null
        } else {
            worksLoadingMore = true
        }
        val generation = worksGeneration
        val scope = if (gemOnly) "gem" else "all"
        val cursor = if (reset) null else worksCursor
        viewModelScope.launch {
            val result = runCatching { PixShaftApi.conversionWorks(scope = scope, cursor = cursor) }
            if (generation != worksGeneration) return@launch
            result.onSuccess { feed ->
                val base = if (reset) emptyList() else works
                val seen = base.mapTo(HashSet()) { it.id }
                val mapped = feed.works.mapIndexedNotNull { index, work ->
                    val illust = work.toIllust(work.rank ?: (base.size + index + 1))
                    if (illust.id != 0L && !seen.add(illust.id)) null else illust
                }
                works = base + mapped
                worksCursor = feed.nextCursor
                worksHasMore = feed.more
                worksLoaded = true
                worksError = null
            }.onFailure { error ->
                if (reset || works.isEmpty()) worksError = ErrorText.of(error)
            }
            worksLoading = false
            worksLoadingMore = false
        }
    }

    // ── 题材画师（topic-authors）──────────────────────────────

    var artistQuery by mutableStateOf("")
    var artists by mutableStateOf<List<PixShaftArtist>>(emptyList())
        private set
    var artistsLoading by mutableStateOf(false)
        private set
    var artistsLoaded by mutableStateOf(false)
        private set
    var artistsError by mutableStateOf<String?>(null)
        private set
    var artistsGenerating by mutableStateOf(false)
        private set
    var artistsTag by mutableStateOf("")
        private set
    private var artistsGeneration = 0

    fun searchArtists() {
        val tag = PixShaftTags.parse(artistQuery).firstOrNull().orEmpty()
        if (tag.isEmpty()) {
            artistsTag = ""
            artistsError = I18n.t("先写一个题材标签喵")
            return
        }
        artistsGeneration++
        val generation = artistsGeneration
        artistsLoading = true
        artistsError = null
        artistsTag = tag
        viewModelScope.launch {
            val result = runCatching { PixShaftApi.topicAuthors(tag) }
            if (generation != artistsGeneration) return@launch
            result.onSuccess { found ->
                artists = found.artists
                artistsGenerating = found.generating
                artistsLoaded = true
            }.onFailure { error ->
                artistsError = ErrorText.of(error)
            }
            artistsLoading = false
        }
    }

    // ── 混搭推荐（topic-updates）──────────────────────────────

    var tagsInput by mutableStateOf("")
    var recWorks by mutableStateOf<List<Illust>>(emptyList())
        private set
    var recLoading by mutableStateOf(false)
        private set
    var recLoaded by mutableStateOf(false)
        private set
    var recError by mutableStateOf<String?>(null)
        private set
    var recGenerating by mutableStateOf(false)
        private set
    var recTags by mutableStateOf<List<String>>(emptyList())
        private set
    private var recGeneration = 0

    fun recommend() {
        val tags = PixShaftTags.parse(tagsInput)
        if (tags.isEmpty()) {
            recTags = emptyList()
            recError = I18n.t("先写 1–12 个标签，用空格隔开喵")
            return
        }
        recGeneration++
        val generation = recGeneration
        recLoading = true
        recError = null
        recTags = tags
        viewModelScope.launch {
            val result = runCatching { PixShaftApi.topicUpdates(tags) }
            if (generation != recGeneration) return@launch
            result.onSuccess { feed ->
                recWorks = feed.works.mapIndexed { index, work -> work.toIllust(work.rank ?: (index + 1)) }
                recGenerating = feed.generating
                recLoaded = true
            }.onFailure { error ->
                recError = ErrorText.of(error)
            }
            recLoading = false
        }
    }
}
