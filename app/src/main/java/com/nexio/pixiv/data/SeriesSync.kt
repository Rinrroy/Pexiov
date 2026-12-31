package com.nexio.pixiv.data

import com.nexio.pixiv.R
import com.nexio.pixiv.data.I18n.t
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex

/** 双向同步计划：待从云端导入本地的系列，以及待从本地上传到云端的系列。 */
internal data class SeriesSyncPlan(
    val imports: List<SeriesRef>,
    val uploads: List<SeriesRef>,
)

/**
 * 根据本地已追更列表和两类云端 id 规划同步。
 *
 * 云端集合为 null 表示该类云端列表读取失败：跳过该类的导入与上传，避免把「没读到」当成「云端没有」。
 * 小说与漫画的 id 各自独立，数字相同也按不同类型分别处理；未追更的本地记录不参与上传。
 */
internal fun planSeriesSync(
    local: List<SeriesEntry>,
    cloudNovelIds: Collection<Long>?,
    cloudMangaIds: Collection<Long>?,
): SeriesSyncPlan {
    val followed = local.filter { it.followed }
    val imports = ArrayList<SeriesRef>()
    val uploads = ArrayList<SeriesRef>()
    fun plan(novel: Boolean, cloud: Collection<Long>?) {
        if (cloud == null) return
        val cloudSet = cloud.filter { it > 0L }.toSet()
        val known = followed.filter { it.ref.novel == novel }.map { it.ref.id }.toMutableSet()
        for (id in cloud) {
            if (id > 0L && known.add(id)) imports += SeriesRef(id, "", novel)
        }
        for (entry in followed) {
            if (entry.ref.novel == novel && entry.ref.id !in cloudSet) uploads += entry.ref
        }
    }
    plan(novel = true, cloud = cloudNovelIds)
    plan(novel = false, cloud = cloudMangaIds)
    return SeriesSyncPlan(imports, uploads)
}

/** 追更列表与 pixiv 云端追更（网页「追更列表」）的双向同步。 */
internal object SeriesSync {
    private val mutex = Mutex()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _syncing = MutableStateFlow(false)
    val syncing = _syncing.asStateFlow()

    private val _status = MutableStateFlow<String?>(null)
    val status = _status.asStateFlow()

    /** 追更 \/ 取消追更写入账号（pixiv 云端追更）的结果，给界面弹 Toast 用。 */
    enum class PushOutcome { SYNCED, NEED_WEB_LOGIN, FAILED }

    /**
     * 把一次追更 \/ 取消追更同步到账号。
     *
     * pixiv 的追更写接口是网页接口，必须先在应用内网页登录（WebView Cookie + csrf）；
     * 没有网页登录态时本地照常生效，返回 [PushOutcome.NEED_WEB_LOGIN]。
     */
    suspend fun push(ref: SeriesRef, watched: Boolean): PushOutcome {
        if (ref.id <= 0 || !AuthManager.isLoggedIn || WatchlistApi.webCookie() == null) {
            return PushOutcome.NEED_WEB_LOGIN
        }
        return try {
            WatchlistApi.setWatched(ref, watched)
            PushOutcome.SYNCED
        } catch (cancel: CancellationException) {
            throw cancel
        } catch (_: Exception) {
            PushOutcome.FAILED
        }
    }

    /** 界面提示文案。 */
    fun pushMessage(outcome: PushOutcome, watched: Boolean): String = when (outcome) {
        PushOutcome.SYNCED -> t(if (watched) R.string.series_sync_push_ok else R.string.series_sync_push_unfollowed)
        PushOutcome.NEED_WEB_LOGIN -> t(R.string.series_sync_push_need_web)
        PushOutcome.FAILED -> t(R.string.series_sync_push_failed)
    }

    /**
     * 双向同步（小说系列 + 漫画系列）：
     * 1. 云端有、本地没有的系列 → 拉系列详情并加入本地追更；
     * 2. 本地已追更、云端没有的系列 → 调网页接口写入云端追更。
     *
     * 某一类云端列表读取失败时保留另一类的同步，并把这次失败计入失败数，不把读取失败当成云端为空。
     */
    suspend fun sync(account: Long): Boolean {
        if (account <= 0 || !AuthManager.isLoggedIn) {
            _status.value = t(R.string.sign_pixiv_web_from_profile)
            return false
        }
        if (!mutex.tryLock()) return false
        _syncing.value = true
        _status.value = t(R.string.series_syncing)
        return try {
            var failed = 0
            suspend fun cloudIds(novel: Boolean): List<Long>? = try {
                if (novel) WatchlistApi.watchedSeriesIds() else WatchlistApi.watchedMangaSeriesIds()
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (login: WatchWebLoginError) {
                throw login
            } catch (_: Exception) {
                failed++
                null
            }
            val cloudNovels = cloudIds(novel = true)
            val cloudManga = cloudIds(novel = false)
            val local = SeriesStore.state.value.values.filter { it.owner == account && it.followed }
            val plan = planSeriesSync(local, cloudNovels, cloudManga)
            var imported = 0
            var uploaded = 0
            val filter = SeriesFilter.current()
            for (ref in plan.imports) {
                currentCoroutineContext().ensureActive()
                val page = try {
                    SeriesApi.load(account, ref, filter)
                } catch (cancel: CancellationException) {
                    throw cancel
                } catch (_: Exception) {
                    null
                }
                if (page != null) {
                    SeriesStore.follow(account, page)
                    imported++
                } else {
                    failed++
                }
            }
            for (ref in plan.uploads) {
                currentCoroutineContext().ensureActive()
                val ok = try {
                    WatchlistApi.setWatched(ref, true)
                    true
                } catch (cancel: CancellationException) {
                    throw cancel
                } catch (_: Exception) {
                    false
                }
                if (ok) uploaded++ else failed++
            }
            _status.value = if (failed == 0) {
                t(R.string.series_sync_done).format(imported, uploaded)
            } else {
                t(R.string.series_sync_partial).format(imported, uploaded, failed)
            }
            failed == 0
        } catch (cancel: CancellationException) {
            throw cancel
        } catch (_: WatchWebLoginError) {
            _status.value = t(R.string.series_sync_need_web)
            false
        } catch (_: Exception) {
            _status.value = t(R.string.series_sync_failed)
            false
        } finally {
            _syncing.value = false
            mutex.unlock()
        }
    }
}
