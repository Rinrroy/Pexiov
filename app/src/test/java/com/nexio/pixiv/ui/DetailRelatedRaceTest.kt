package com.nexio.pixiv.ui

import android.app.Application
import android.os.Looper
import com.nexio.pixiv.data.Illust
import com.nexio.pixiv.data.RecommendBatch
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [34])
class DetailRelatedRaceTest {
    private fun illust(id: Long) = Illust(
        rank = 0,
        id = id,
        title = "work-$id",
        userName = "author",
        userId = 0L,
        thumbUrl = "",
        tags = emptyList(),
        width = 800,
        height = 600,
        viewCount = 0,
    )

    private fun pumpUntil(condition: () -> Boolean) {
        repeat(200) {
            shadowOf(Looper.getMainLooper()).idle()
            if (condition()) return
            Thread.sleep(15)
        }
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals(true, condition())
    }

    @Test
    fun staleLoadMoreCannotPolluteNewBatchAfterRefresh() {
        val enteredLoadMore = CountDownLatch(1)
        val releaseLoadMore = CountDownLatch(1)
        var firstPageCalls = 0
        val vm = DetailViewModel(
            initial = illust(10L),
            relatedRequest = { _, cursor ->
                when (cursor) {
                    null -> {
                        firstPageCalls++
                        if (firstPageCalls == 1) {
                            RecommendBatch(listOf(illust(1), illust(2)), "cursor-1")
                        } else {
                            RecommendBatch(listOf(illust(1), illust(1), illust(3)), "cursor-2")
                        }
                    }
                    "cursor-1" -> withContext(NonCancellable + Dispatchers.IO) {
                        enteredLoadMore.countDown()
                        releaseLoadMore.await(5, TimeUnit.SECONDS)
                        RecommendBatch(listOf(illust(1), illust(99)), "cursor-stale")
                    }
                    "cursor-2" -> RecommendBatch(listOf(illust(1), illust(3), illust(4)), null)
                    else -> error("unexpected cursor $cursor")
                }
            },
        )
        try {
            vm.startLoadingExtras()
            pumpUntil { vm.recommendations.map { it.id } == listOf(1L, 2L) && !vm.relatedLoading }

            vm.loadMoreRelated()
            assertEquals(true, enteredLoadMore.await(3, TimeUnit.SECONDS))
            assertEquals(true, vm.relatedLoadingMore)

            vm.refreshRelated()
            assertFalse(vm.relatedLoadingMore)
            pumpUntil { !vm.relatedLoading && vm.recommendations.map { it.id } == listOf(1L, 3L) }

            releaseLoadMore.countDown()
            Thread.sleep(100)
            pumpUntil { !vm.relatedLoadingMore }
            assertEquals(listOf(1L, 3L), vm.recommendations.map { it.id })

            vm.loadMoreRelated()
            pumpUntil { vm.recommendations.map { it.id } == listOf(1L, 3L, 4L) }
            assertFalse(vm.relatedLoadingMore)
        } finally {
            releaseLoadMore.countDown()
        }
    }
}
