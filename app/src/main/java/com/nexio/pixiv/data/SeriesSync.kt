package com.nexio.pixiv.data

import com.nexio.pixiv.R
import com.nexio.pixiv.data.I18n.t
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex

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
     * 双向同步：
     * 1. 云端有、本地没有的小说系列 → 拉系列详情并加入本地追更；
     * 2. 本地已追更、云端没有的小说系列 → 调网页接口写入云端追更。
     *
     * 漫画系列目前只保存在本地（pixiv 网页追更列表接口只对小说开放）。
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
            val cloud = WatchlistApi.watchedSeriesIds()
            val cloudSet = cloud.toSet()
            val local = SeriesStore.state.value.values.filter { it.owner == account && it.followed }
            val localNovelIds = local.filter { it.ref.novel }.map { it.ref.id }.toSet()
            var imported = 0
            var uploaded = 0
            var failed = 0
            val filter = SeriesFilter.current()
            for (id in cloud) {
                if (id in localNovelIds) continue
                val page = runCatching { SeriesApi.load(account, SeriesRef(id, "", novel = true), filter) }.getOrNull()
                if (page != null) {
                    SeriesStore.follow(account, page)
                    imported++
                } else {
                    failed++
                }
            }
            for (entry in local) {
                if (!entry.ref.novel || entry.ref.id in cloudSet) continue
                val ok = runCatching { WatchlistApi.setWatched(entry.ref, true) }.isSuccess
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
