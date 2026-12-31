package com.nexio.pixiv.data

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.edit
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * 本地保存当前登录账号已关注画师的 ID 集合，供浏览列表离线过滤。
 *
 * 缓存按账号隔离：退出登录、换号或清数据时立即清空；同步失败保留上次完整快照。
 */
internal object FollowedArtistsStore {
    private lateinit var prefs: SharedPreferences
    private val syncLock = Mutex()
    private var session = 0L
    private var syncAccount = 0L
    /** 同步分页期间成功完成的关注变更，提交完整快照时覆盖可能已过期的服务端页面。 */
    private val localChangesDuringSync = mutableMapOf<Long, Boolean>()

    /** 缓存所属账号；0 表示尚无可用缓存。 */
    var owner by mutableLongStateOf(0L)
        private set
    var ids by mutableStateOf<Set<Long>>(emptySet())
        private set
    /** 仅用于通知列表过滤缓存失效。 */
    var revision by mutableIntStateOf(0)
        private set
    var syncing by mutableStateOf(false)
        private set
    var failed by mutableStateOf(false)
        private set
    var syncedAt by mutableLongStateOf(0L)
        private set

    @Synchronized
    fun init(context: Context) {
        if (::prefs.isInitialized) return
        prefs = context.applicationContext.getSharedPreferences(PrefsKeys.FILE_FOLLOWED, Context.MODE_PRIVATE)
        val account = if (AuthManager.isLoggedIn) AuthManager.userId else 0L
        val storedOwner = prefs.getLong(PrefsKeys.FOLLOWED_OWNER, 0L)
        if (account > 0L && storedOwner == account) {
            owner = storedOwner
            ids = decodeFollowedIds(prefs.getString(PrefsKeys.FOLLOWED_IDS, null))
            syncedAt = prefs.getLong(PrefsKeys.FOLLOWED_SYNCED_AT, 0L)
        } else {
            prefs.edit { clear() }
            owner = 0L
            ids = emptySet()
            syncedAt = 0L
        }
        failed = false
        revision++
    }

    /** 退出登录 / 换号时调用：清内存与磁盘缓存，并让在途同步失效。 */
    @Synchronized
    fun clear() {
        session++
        syncAccount = 0L
        localChangesDuringSync.clear()
        val hadData = owner != 0L || ids.isNotEmpty() || syncedAt != 0L || failed
        owner = 0L
        ids = emptySet()
        syncedAt = 0L
        failed = false
        if (::prefs.isInitialized) prefs.edit { clear() }
        if (hadData) revision++
    }

    /** 用户在详情页关注 / 取关成功后，同步更新当前账号缓存的已关注画师集合。 */
    @Synchronized
    fun applyLocal(artistId: Long, following: Boolean) {
        val account = if (AuthManager.isLoggedIn) AuthManager.userId else 0L
        if (artistId <= 0L || account <= 0L) return
        if (syncing && syncAccount == account) localChangesDuringSync[artistId] = following
        if (owner != account) return
        val next = if (following) ids + artistId else ids - artistId
        if (next == ids) return
        write(account, next, syncedAt)
        failed = false
    }

    /** 拉取当前登录账号的关注画师；失败或未拉完整时保留旧的完整快照。 */
    suspend fun sync(repository: PixivRepository = PixivRepository()) {
        syncLock.withLock {
            val (requestSession, account) = synchronized(this) {
                syncAccount = if (AuthManager.isLoggedIn) AuthManager.userId else 0L
                localChangesDuringSync.clear()
                syncing = true
                session to syncAccount
            }
            try {
                if (account <= 0L) {
                    synchronized(this) { if (session == requestSession) clear() }
                    return
                }
                val fetched = collectFollowedIds { visibility, offset ->
                    val page = repository.following(account, visibility, offset)
                    FollowedIdPage(
                        ids = page.authors.mapNotNull { author -> author.user.userId.takeIf { it > 0L } },
                        nextOffset = page.nextOffset,
                        invalidCursor = page.invalidNextCursor,
                    )
                }
                synchronized(this) {
                    if (session != requestSession) return@synchronized
                    if (!AuthManager.isLoggedIn || AuthManager.userId != account) {
                        clear()
                    } else if (fetched.complete) {
                        val merged = overlayFollowedChanges(fetched.ids, localChangesDuringSync)
                        localChangesDuringSync.clear()
                        write(account, merged, System.currentTimeMillis())
                        failed = false
                    } else {
                        localChangesDuringSync.clear()
                        failed = true
                    }
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Throwable) {
                synchronized(this) {
                    if (session != requestSession) return@synchronized
                    if (AuthManager.isLoggedIn && AuthManager.userId > 0L) failed = true else clear()
                }
            } finally {
                synchronized(this) {
                    syncAccount = 0L
                    localChangesDuringSync.clear()
                    syncing = false
                }
            }
        }
    }

    private fun write(account: Long, nextIds: Set<Long>, at: Long) {
        owner = account
        ids = nextIds
        syncedAt = at
        revision++
        if (::prefs.isInitialized) {
            prefs.edit {
                putLong(PrefsKeys.FOLLOWED_OWNER, account)
                putString(PrefsKeys.FOLLOWED_IDS, encodeFollowedIds(nextIds))
                putLong(PrefsKeys.FOLLOWED_SYNCED_AT, at)
            }
        }
    }
}
