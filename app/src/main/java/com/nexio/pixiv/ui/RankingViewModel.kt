package com.nexio.pixiv.ui

import androidx.annotation.StringRes
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nexio.pixiv.R
import com.nexio.pixiv.data.ErrorText
import com.nexio.pixiv.data.Illust
import com.nexio.pixiv.data.Novel
import com.nexio.pixiv.data.NovelRankingMode
import com.nexio.pixiv.data.NovelRankingPage
import com.nexio.pixiv.data.PixShaftApi
import com.nexio.pixiv.data.PixShaftArtistRank
import com.nexio.pixiv.data.PixivRepository
import com.nexio.pixiv.data.RankingMode
import com.nexio.pixiv.data.RankingPage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * PixShaft 专题榜，各自拥有独立的筛选项。
 * [options] 的顺序就是筛选下标（见 [RankingViewModel.selectFeatureFilter]）。
 */
internal enum class FeaturedRanking(@StringRes val label: Int, val options: List<Int>) {
    CONVERSION(R.string.instant_love, listOf(R.string.all, R.string.hidden_gems)),
    CONSISTENT(R.string.no_duds, listOf(R.string.median, R.string.hit_rate, R.string.p25)),
    WALLPAPER(R.string.wallpapers, listOf(R.string.phone, R.string.desktop)),
    SINGLE(R.string.single_image, listOf(R.string.all, R.string.original, R.string.last_180_days)),
    GALLERY(R.string.multi_image, listOf(R.string.label_8_pages, R.string.label_15_pages, R.string.story)),
}

/** 一级分段只切换作品类型。合榜和画师榜在菜单内另列。 */
internal enum class RankingKind(@StringRes val label: Int, val topics: List<FeaturedRanking>) {
    ILLUST(
        R.string.illustration,
        listOf(FeaturedRanking.CONVERSION, FeaturedRanking.WALLPAPER, FeaturedRanking.SINGLE, FeaturedRanking.GALLERY),
    ),
    MANGA(R.string.manga, listOf(FeaturedRanking.GALLERY, FeaturedRanking.CONVERSION)),
    NOVEL(R.string.novel, emptyList()),
}

internal enum class RankingScrollReset { PAGE, RESULTS }

/** 各类型只记选择，不保留两份分页作品。 */
private class ImageRankingSelection {
    var mode by mutableStateOf(RankingMode.DAILY)
    var period = RankingMode.DAILY
    var featured by mutableStateOf<FeaturedRanking?>(null)
    val filters = mutableStateMapOf<FeaturedRanking, Int>()
    val dates = mutableStateMapOf<RankingMode, String?>()
}

class RankingViewModel internal constructor(
    repository: PixivRepository,
    private val novelRanking: suspend (NovelRankingMode, Int, String?) -> NovelRankingPage,
    scope: CoroutineScope?,
    private val imageRanking: suspend (RankingMode, String?, Boolean) -> RankingPage = { mode, date, manga ->
        if (mode.r18) RankingPage(repository.rankingR18(mode, date = date)) else repository.rankingPage(mode, date = date, manga = manga)
    },
    /** R-18 榜（app-api，30 条/页）续页。 */
    private val r18RankingPage: suspend (RankingMode, Int, String?) -> List<Illust> = { mode, page, date ->
        repository.rankingR18(mode, page = page, date = date)
    },
) : ViewModel() {
    constructor() : this(PixivRepository())

    constructor(repository: PixivRepository) : this(
        repository = repository,
        novelRanking = repository::novelRankingPage,
        scope = null,
    )

    private val requests = scope ?: viewModelScope

    internal var kind by mutableStateOf(RankingKind.ILLUST)
        private set

    private val illustration = ImageRankingSelection()
    private val manga = ImageRankingSelection()
    private var image by mutableStateOf(illustration)
    private var novelPeriod = NovelRankingMode.DAILY
    private val novelDates = mutableStateMapOf<NovelRankingMode, String?>()

    val mode: RankingMode get() = image.mode
    val date: String? get() = image.dates[mode]

    /** pixiv 接口返回的最新一期日期（YYYYMMDD）；未加载时界面按东京时间中午规则兜底。 */
    var latestDate by mutableStateOf<String?>(null)
        private set

    var items by mutableStateOf<List<Illust>>(emptyList())
        private set
    var isLoading by mutableStateOf(false)
        private set
    var error by mutableStateOf<String?>(null)
        private set
    /** R-18 榜（app-api 分页）是否还有下一页；普通网页榜一次就是整榜，恒为 false。 */
    var imageHasMore by mutableStateOf(false)
        private set
    var imageLoadingMore by mutableStateOf(false)
        private set
    var imageMoreFailed by mutableStateOf(false)
        private set
    private var imagePage = 1
    private var imageGeneration = 0
    private var imageMoreJob: Job? = null

    // ── 特色榜（PixShaft）────────────────────────────────────

    /** 非 null 时列表显示 PixShaft 的特色榜，而不是 pixiv 排行。 */
    internal val featured: FeaturedRanking? get() = if (kind == RankingKind.NOVEL) null else image.featured
    val featuredFilter: Int get() = featured?.let { image.filters[it] } ?: 0
    var featuredItems by mutableStateOf<List<Illust>>(emptyList())
        private set
    internal var featuredArtists by mutableStateOf<List<PixShaftArtistRank>>(emptyList())
        private set
    var featuredLoading by mutableStateOf(false)
        private set
    var featuredLoadingMore by mutableStateOf(false)
        private set
    var featuredError by mutableStateOf<String?>(null)
        private set
    var featuredEndReached by mutableStateOf(false)
        private set
    private val seenWorks = HashSet<Long>()
    private val seenArtists = HashSet<Long>()
    private var featuredCursor: String? = null
    private var featuredJob: Job? = null

    /** 当前显示的作品（pixiv 排行 or 特色榜作品）。 */
    val shownItems: List<Illust>
        get() = if (featured == null) items else featuredItems

    /** 当前显示的无废片画师（只有特色榜「无废片」有）。 */
    internal val shownArtists: List<PixShaftArtistRank>
        get() = if (featured == FeaturedRanking.CONSISTENT) featuredArtists else emptyList()

    val shownLoading: Boolean
        get() = if (featured == null) isLoading else featuredLoading

    val shownError: String?
        get() = if (featured == null) error else featuredError

    val shownLoadingMore: Boolean
        get() = featured != null && featuredLoadingMore

    private var job: Job? = null

    // ── 小说排行 ──────────────────────────────────────────────

    var novelMode by mutableStateOf(NovelRankingMode.DAILY)
        private set
    val novelDate: String? get() = novelDates[novelMode]
    var novelLatestDate by mutableStateOf<String?>(null)
        private set
    var novelItems by mutableStateOf<List<Novel>>(emptyList())
        private set
    var novelLoading by mutableStateOf(false)
        private set
    var novelError by mutableStateOf<String?>(null)
        private set
    var novelHasMore by mutableStateOf(false)
        private set
    var novelLoadingMore by mutableStateOf(false)
        private set
    var novelMoreFailed by mutableStateOf(false)
        private set

    /** 小说榜是否成功加载过一次（没加载时界面按加载中显示骨架，不显示空态）。 */
    var novelLoadedOnce by mutableStateOf(false)
        private set
    private var novelPage = 1
    private var novelJob: Job? = null
    private var novelGeneration = 0
    private val novelIds = HashSet<Long>()

    /** 首屏是否已成功加载过：排行页在滑向它的途中就会预组合，未加载时界面要显示骨架，不能显示成「被设置过滤」。 */
    var loadedOnce by mutableStateOf(false)
        private set

    /** 换周期只重置榜单内容，保留页头的折叠进度。 */
    internal var pendingScrollReset by mutableStateOf<RankingScrollReset?>(null)
        private set

    fun consumeScrollReset() {
        pendingScrollReset = null
    }

    /** 首屏加载：第一次真正切到排行页时才请求，冷启动停在推荐页时不再提前拉榜单。 */
    fun ensureLoaded() {
        if (kind == RankingKind.NOVEL) {
            if (novelLoadedOnce || novelLoading || novelJob?.isActive == true) return
            refreshNovel()
            return
        }
        if (featured != null || loadedOnce || isLoading || job?.isActive == true) return
        refresh()
    }

    internal fun selectKind(value: RankingKind) {
        if (kind == value) return
        kind = value
        pendingScrollReset = RankingScrollReset.PAGE
        if (value != RankingKind.NOVEL) {
            val target = if (value == RankingKind.MANGA) manga else illustration
            if (target != image) {
                job?.cancel()
                featuredJob?.cancel()
                image = target
                latestDate = null
                items = emptyList()
                isLoading = false
                loadedOnce = false
                error = null
                resetImagePaging()
                refresh()
                return
            }
        }
        ensureLoaded()
    }

    internal fun selectOverall() {
        if (kind == RankingKind.NOVEL) selectNovelMode(novelPeriod) else selectMode(image.period)
    }

    fun selectNovelMode(mode: NovelRankingMode) {
        if (kind == RankingKind.NOVEL && mode == novelMode && (novelLoading || novelLoadedOnce)) return
        val periodChange = kind == RankingKind.NOVEL && novelMode in MainNovelRankingModes && mode in MainNovelRankingModes
        kind = RankingKind.NOVEL
        if (mode in MainNovelRankingModes) novelPeriod = mode
        novelJob?.cancel()
        novelMode = mode
        novelItems = emptyList()
        novelLoadedOnce = false
        novelPage = 1
        novelHasMore = false
        novelError = null
        novelMoreFailed = false
        pendingScrollReset = if (periodChange) RankingScrollReset.RESULTS else RankingScrollReset.PAGE
        refreshNovel()
    }

    fun selectNovelDate(date: String?) {
        if (date == novelDate) return
        novelItems = emptyList()
        novelDates[novelMode] = date
        novelLoadedOnce = false
        novelPage = 1
        novelHasMore = false
        novelError = null
        novelMoreFailed = false
        pendingScrollReset = RankingScrollReset.PAGE
        refreshNovel()
    }

    /** 小说榜首屏：成功才更新最新期号，失败保留旧列表清空后的错误态给重试。 */
    fun refreshNovel() {
        novelGeneration++
        val generation = novelGeneration
        novelJob?.cancel()
        // 取消在途续页时它不会执行收尾；不清这里，新榜单会被 loadMoreNovel 的 guard 永久挡住。
        novelLoadingMore = false
        novelIds.clear()
        novelLoading = true
        novelError = null
        novelMoreFailed = false
        novelJob = requests.launch {
            try {
                val page = novelRanking(novelMode, 1, novelDate)
                if (!isActive || generation != novelGeneration) return@launch
                // R-18 榜走 app-api 没有期号元数据，最新一期沿用普通榜拿到的日期
                if (!novelMode.r18 && page.date != null && (novelDate == null || page.nextDate == null)) {
                    novelLatestDate = page.date
                }
                novelItems = page.items.filter { novelIds.add(it.id) }
                novelPage = 1
                novelHasMore = page.hasNextPage
                novelLoadedOnce = true
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (failure: Exception) {
                if (!isActive || generation != novelGeneration) return@launch
                novelError = ErrorText.of(failure)
            } finally {
                if (generation == novelGeneration) novelLoading = false
            }
        }
    }

    /** 小说榜触底续页（网页每页 50 条，R-18 app-api 每页 30 条）。 */
    fun loadMoreNovel() {
        if (novelLoading || novelLoadingMore || !novelHasMore) return
        val nextPage = novelPage + 1
        val generation = novelGeneration
        novelLoadingMore = true
        novelMoreFailed = false
        novelJob = requests.launch {
            try {
                val page = novelRanking(novelMode, nextPage, novelDate)
                if (!isActive || generation != novelGeneration) return@launch
                novelItems = novelItems + page.items.filter { novelIds.add(it.id) }
                novelPage = nextPage
                novelHasMore = page.hasNextPage
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (_: Exception) {
                if (!isActive || generation != novelGeneration) return@launch
                novelMoreFailed = true
            } finally {
                if (generation == novelGeneration) novelLoadingMore = false
            }
        }
    }

    fun selectMode(mode: RankingMode) {
        if (kind == RankingKind.NOVEL || (featured == null && this.mode == mode)) return
        val periodChange = featured == null && this.mode in MainRankingNormalModes && mode in MainRankingNormalModes
        featuredJob?.cancel()
        image.featured = null
        if (mode in MainRankingNormalModes) image.period = mode
        image.mode = mode
        items = emptyList()
        loadedOnce = false
        resetImagePaging()
        pendingScrollReset = if (periodChange) RankingScrollReset.RESULTS else RankingScrollReset.PAGE
        refresh()
    }

    fun selectDate(date: String?) {
        if (featured != null || date == this.date) return
        items = emptyList()
        image.dates[mode] = date
        loadedOnce = false
        resetImagePaging()
        pendingScrollReset = RankingScrollReset.PAGE
        refresh()
    }

    /** 选特色榜；重复点同一个且已有数据时不动。 */
    internal fun selectFeatured(ranking: FeaturedRanking) {
        if (ranking !in kind.topics && !(kind == RankingKind.ILLUST && ranking == FeaturedRanking.CONSISTENT)) return
        if (featured == ranking && (featuredLoading || featuredItems.isNotEmpty() || featuredArtists.isNotEmpty())) return
        job?.cancel()
        isLoading = false
        resetImagePaging()
        image.featured = ranking
        pendingScrollReset = RankingScrollReset.PAGE
        loadFeatured(reset = true)
    }

    /** 切当前特色榜的筛选（全部 / 小众佳作这类）。 */
    fun selectFeatureFilter(index: Int) {
        val ranking = featured ?: return
        if (index == featuredFilter || index !in ranking.options.indices) return
        image.filters[ranking] = index
        pendingScrollReset = RankingScrollReset.PAGE
        loadFeatured(reset = true)
    }

    fun refresh() {
        val ranking = featured
        if (ranking != null) {
            loadFeatured(reset = true)
            return
        }
        val generation = ++imageGeneration
        imageMoreJob?.cancel()
        imageLoadingMore = false
        imageMoreFailed = false
        job?.cancel()
        job = requests.launch {
            isLoading = true
            error = null
            val result = runCatching { imageRanking(mode, date, image === manga) }
            if (!isActive) return@launch
            result.onSuccess { page ->
                page.date?.let { fetchedDate ->
                    // 最新一期请求，或接口明确没有下一期时，同步最新期号。
                    if (date == null || page.nextDate == null) latestDate = fetchedDate
                }
                items = page.items
                imagePage = 1
                imageHasMore = mode.r18 && page.items.size >= R18_RANKING_PAGE_SIZE
                loadedOnce = true
            }.onFailure { error = ErrorText.of(it) }
            if (generation == imageGeneration) isLoading = false
        }
    }

    private fun resetImagePaging() {
        imageGeneration++
        imageMoreJob?.cancel()
        imagePage = 1
        imageHasMore = false
        imageLoadingMore = false
        imageMoreFailed = false
    }

    /** 图片榜触底续页：只对 app-api 的 R-18 榜有效（网页榜一次给整榜）。 */
    fun loadMoreImage() {
        if (featured != null) {
            loadMoreFeatured()
            return
        }
        if (kind == RankingKind.NOVEL || !mode.r18 || !imageHasMore) return
        if (isLoading || imageLoadingMore || imageMoreJob?.isActive == true) return
        val generation = imageGeneration
        val nextPage = imagePage + 1
        imageMoreFailed = false
        imageLoadingMore = true
        imageMoreJob = requests.launch {
            val result = runCatching { r18RankingPage(mode, nextPage, date) }
            if (!isActive || generation != imageGeneration) return@launch
            result.onSuccess { page ->
                val seen = items.mapTo(HashSet(items.size)) { it.id }
                val base = items.size
                val fresh = page.filter { seen.add(it.id) }.mapIndexed { index, item ->
                    if (item.rank == base + index + 1) item else item.copy(rank = base + index + 1)
                }
                if (fresh.isNotEmpty()) items = items + fresh
                imagePage = nextPage
                imageHasMore = page.size >= R18_RANKING_PAGE_SIZE
            }.onFailure { imageMoreFailed = true }
            imageLoadingMore = false
        }
    }

    /** 特色榜触底续页。 */
    fun loadMoreFeatured() {
        if (featured == null || featuredLoading || featuredLoadingMore || featuredEndReached) return
        loadFeatured(reset = false)
    }

    private fun loadFeatured(reset: Boolean) {
        val ranking = featured ?: return
        if (reset) {
            featuredJob?.cancel()
            featuredLoading = true
            featuredLoadingMore = false
            featuredError = null
            featuredEndReached = false
            featuredCursor = null
            seenWorks.clear()
            seenArtists.clear()
            featuredItems = emptyList()
            featuredArtists = emptyList()
        } else {
            featuredLoadingMore = true
        }
        val filter = featuredFilter
        val cursor = if (reset) null else featuredCursor
        val base = if (ranking == FeaturedRanking.CONSISTENT) featuredArtists.size else featuredItems.size
        featuredJob = requests.launch {
            val result = runCatching { fetchFeatured(ranking, filter, cursor, base) }
            if (!isActive) return@launch
            result.onSuccess { page ->
                if (reset) {
                    featuredItems = page.works
                    featuredArtists = page.artists
                    page.works.mapTo(seenWorks) { it.id }
                    page.artists.mapTo(seenArtists) { it.artistId ?: 0L }
                } else {
                    featuredItems = featuredItems + page.works.filter { it.id == 0L || seenWorks.add(it.id) }
                    featuredArtists = featuredArtists + page.artists.filter { seenArtists.add(it.artistId ?: 0L) }
                }
                featuredCursor = page.cursor
                featuredEndReached = !page.more
                featuredError = null
            }.onFailure { e ->
                // 刚进页面 / 换筛选失败：清空过的列表配上错误态；续页失败只影响底部重试
                featuredError = ErrorText.of(e)
            }
            featuredLoading = false
            featuredLoadingMore = false
        }
    }

    private data class FeaturedPage(
        val works: List<Illust> = emptyList(),
        val artists: List<PixShaftArtistRank> = emptyList(),
        val cursor: String? = null,
        val more: Boolean = false,
    )

    private suspend fun fetchFeatured(
        ranking: FeaturedRanking,
        filter: Int,
        cursor: String?,
        base: Int,
    ): FeaturedPage = when (ranking) {
        FeaturedRanking.CONVERSION -> {
            val scope = if (filter == 1) "gem" else "all"
            val feed = PixShaftApi.conversionWorks(scope = scope, cursor = cursor)
            FeaturedPage(works = feed.works.toIllusts(base), cursor = feed.nextCursor, more = feed.more)
        }
        FeaturedRanking.CONSISTENT -> {
            val sort = listOf("p50", "hit_rate", "p25").getOrElse(filter) { "p50" }
            val feed = PixShaftApi.consistentArtists(sort = sort, cursor = cursor)
            FeaturedPage(artists = feed.artists, cursor = feed.nextCursor, more = feed.more)
        }
        FeaturedRanking.WALLPAPER -> {
            val screen = if (filter == 1) "desktop" else "phone"
            val feed = PixShaftApi.wallpapers(screen = screen, cursor = cursor)
            FeaturedPage(works = feed.works.toIllusts(base), cursor = feed.nextCursor, more = feed.more)
        }
        FeaturedRanking.SINGLE -> {
            val scope = listOf("all", "original", "recent").getOrElse(filter) { "all" }
            val feed = PixShaftApi.singleWorks(scope = scope, cursor = cursor)
            FeaturedPage(works = feed.works.toIllusts(base), cursor = feed.nextCursor, more = feed.more)
        }
        FeaturedRanking.GALLERY -> {
            val tier = listOf("8p", "15p", "story").getOrElse(filter) { "8p" }
            val feed = PixShaftApi.galleryWorks(tier = tier, cursor = cursor)
            FeaturedPage(works = feed.works.toIllusts(base), cursor = feed.nextCursor, more = feed.more)
        }
    }

    private fun List<com.nexio.pixiv.data.PixShaftWork>.toIllusts(base: Int): List<Illust> =
        mapIndexed { index, work -> work.toIllust(work.rank ?: (base + index + 1)) }
}

/** app-api R-18 排行每页条数（不足一页即到底）。 */
private const val R18_RANKING_PAGE_SIZE = 30
