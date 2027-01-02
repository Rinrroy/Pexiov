package com.nexio.pixiv.ui.morph

import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.unit.IntSize
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import com.nexio.pixiv.data.Illust
import com.nexio.pixiv.ui.Page
import com.nexio.pixiv.ui.RetainedViewModelStores
import com.nexio.pixiv.ui.isRouteBuried
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class DetailMorphWindowTest {

    class TrackedViewModel : ViewModel() {
        var cleared = false
            private set

        override fun onCleared() {
            cleared = true
        }
    }

    private fun testEntry(id: Long): DetailMorphEntry {
        val illust = Illust(
            rank = 0,
            id = id,
            title = "Work $id",
            userName = "Artist",
            userId = 1L,
            tags = emptyList(),
            width = 800,
            height = 1000,
            viewCount = 0,
            thumbUrl = "",
        )
        val source = MorphSource(
            rect = Rect(0f, 0f, 200f, 300f),
            layerKey = MAIN_MORPH_LAYER_KEY,
            inOverlay = id > 1L,
        )
        return DetailMorphEntry(
            id = id,
            stateKey = "morph-main-$id",
            sourceIds = setOf(id),
            page = Page.Detail(illust),
            source = source,
        )
    }

    @Test
    fun returnFollowsLiveSourceExceptWhenViewingAnotherWork() {
        val entry = testEntry(1L)
        val window = IntSize(1080, 2400)
        val original = entry.source
        assertNull(entry.sourceBoundsOverride)
        assertEquals(setOf(1L), entry.sourceIds)

        entry.retarget(2L, window)
        assertEquals(Rect(1080f, 0f, 2160f, 2400f), entry.sourceBoundsOverride)
        assertTrue(entry.sourceIds.isEmpty())

        entry.retarget(1L, window)
        assertNull(entry.sourceBoundsOverride)
        assertEquals(setOf(1L), entry.sourceIds)
        assertSame(original, entry.source)
    }

    @Test
    fun latePageChangeCannotRedirectAnOngoingReturn() {
        val entry = testEntry(1L)
        entry.exiting = true
        entry.retarget(2L, IntSize(1080, 2400))
        assertNull(entry.sourceBoundsOverride)
        assertEquals(setOf(1L), entry.sourceIds)
    }

    @Test
    fun deepNestingUnmountsBuriedEntriesAndDemotesPrevToUnderlay() {
        val entries = (1L..12L).map { id ->
            testEntry(id).also { it.settledOnce = true }
        }

        reconcileMorphWindow(
            entries = entries,
            idleSettleReady = true,
            allowMountUnderlay = true,
        )

        // 深层埋栈（#1..#10）全部卸载并释放 snapshot（且 source 不残留强引用）
        for (i in 0..9) {
            assertEquals("entry ${i + 1} should be Buried", MorphSlotRole.Buried, entries[i].role)
            assertFalse(entries[i].mounted)
            assertNull(entries[i].snapshot)
            assertNull(entries[i].source.snapshot)
        }
        // 次顶层（#11）降级为轻量 Underlay（不注册 MorphParticipant）
        assertEquals(MorphSlotRole.Underlay, entries[10].role)
        assertTrue(entries[10].mounted)
        assertTrue(entries[10].demotedToUnderlay)
        // 仅栈顶（#12）保持 ActiveMorph
        assertEquals(MorphSlotRole.ActiveMorph, entries[11].role)
        assertTrue(entries[11].mounted)
        assertFalse(entries[11].demotedToUnderlay)
        assertEquals(2, entries.count { it.mounted })
        assertEquals(1, entries.count { it.role == MorphSlotRole.ActiveMorph })
    }

    @Test
    fun poppingTopPromotesUnderlayAndRestoresNextBuriedUnderlayOnIdle() {
        val entries = (1L..5L).map { id ->
            testEntry(id).also { it.settledOnce = true }
        }.toMutableList()
        reconcileMorphWindow(entries, idleSettleReady = true, allowMountUnderlay = true)

        // #5 开始退场：#4 在退场动画期间保持 Underlay，#3 暂不挂载以免抢动画帧
        entries[4].exiting = true
        reconcileMorphWindow(entries, idleSettleReady = false, allowMountUnderlay = false)
        assertEquals(MorphSlotRole.ActiveMorph, entries[4].role)
        assertEquals(MorphSlotRole.Underlay, entries[3].role)
        assertEquals(MorphSlotRole.Buried, entries[2].role)

        // #5 退场完成并移除：#4 立刻升格为 ActiveMorph，随后空闲帧预挂 #3 为 Underlay
        entries.removeAt(4)
        reconcileMorphWindow(entries, idleSettleReady = false, allowMountUnderlay = false)
        assertEquals(MorphSlotRole.ActiveMorph, entries[3].role)
        assertEquals(MorphSlotRole.Buried, entries[2].role)

        reconcileMorphWindow(entries, idleSettleReady = true, allowMountUnderlay = true)
        assertEquals(MorphSlotRole.ActiveMorph, entries[3].role)
        assertEquals(MorphSlotRole.Underlay, entries[2].role)
        assertEquals(MorphSlotRole.Buried, entries[1].role)
        assertEquals(MorphSlotRole.Buried, entries[0].role)
    }

    @Test
    fun rapidBackMountsBuriedTargetImmediatelyAsUnderlay() {
        val entries = (1L..4L).map { id ->
            testEntry(id).also { it.settledOnce = true }
        }.toMutableList()
        reconcileMorphWindow(entries, idleSettleReady = true, allowMountUnderlay = true)

        // #4 退场结束，#3 升格但 #2 尚未等到空闲 2 帧预挂，用户立刻连按返回让 #3 也开始退场
        entries.removeAt(3)
        reconcileMorphWindow(entries, idleSettleReady = false, allowMountUnderlay = false)
        assertEquals(MorphSlotRole.Buried, entries[1].role)

        entries[2].exiting = true
        reconcileMorphWindow(entries, idleSettleReady = false, allowMountUnderlay = true)
        assertEquals(MorphSlotRole.ActiveMorph, entries[2].role)
        assertEquals(MorphSlotRole.Underlay, entries[1].role)
        assertTrue(entries[1].mounted)
    }

    @Test
    fun retainedViewModelStoresPreservesBuriedAndEvictsLruBeyondLimit() {
        val stores = RetainedViewModelStores(maxRetained = 3)
        val vm1 = ViewModelProvider(stores.ownerFor("k1"))[TrackedViewModel::class.java]
        val vm2 = ViewModelProvider(stores.ownerFor("k2"))[TrackedViewModel::class.java]
        val vm3 = ViewModelProvider(stores.ownerFor("k3"))[TrackedViewModel::class.java]
        val vm4 = ViewModelProvider(stores.ownerFor("k4"))[TrackedViewModel::class.java]

        // 活跃窗口仅固定 k3、k4，最老的 k1 被 LRU 清理，k2 保留
        stores.trimBuried(pinnedKeys = setOf("k3", "k4"))
        assertEquals(3, stores.size)
        assertTrue(vm1.cleared)
        assertFalse(vm2.cleared)
        assertFalse(vm3.cleared)
        assertFalse(vm4.cleared)

        // 再次取 k2 复用原实例；取已淘汰的 k1 会安全新建
        assertSame(vm2, ViewModelProvider(stores.ownerFor("k2"))[TrackedViewModel::class.java])
        val vm1New = ViewModelProvider(stores.ownerFor("k1"))[TrackedViewModel::class.java]
        assertNotSame(vm1, vm1New)

        // 永久出栈 k4 立即清理其 ViewModel
        stores.remove("k4")
        assertTrue(vm4.cleared)
        assertFalse(stores.contains("k4"))

        // retainOnly 清理不在有效栈中的孤立仓
        stores.retainOnly(setOf("k2"))
        assertTrue(vm3.cleared)
        assertTrue(vm1New.cleared)
        assertFalse(vm2.cleared)
        assertEquals(1, stores.size)

        stores.clearAll()
        assertTrue(vm2.cleared)
        assertEquals(0, stores.size)
    }

    @Test
    fun unmountedTopWhileUpperExitingMountsAsUnderlayAndPromotesAfterExit() {
        val entries = (1L..3L).map { id ->
            testEntry(id).also { it.settledOnce = true }
        }.toMutableList()
        reconcileMorphWindow(entries, idleSettleReady = true, allowMountUnderlay = true)
        assertEquals(MorphSlotRole.Buried, entries[0].role)

        // #3 正在退场时，用户直接关掉了底页 #2：此时栈内只剩 [#1(Buried), #3(exiting)]
        entries[2].exiting = true
        entries.removeAt(1)

        // 即使 hasExitingAboveTop 为 true，#1 作为新的 topActive 也必须立刻挂载为 Underlay 承接退场露底
        reconcileMorphWindow(entries, idleSettleReady = false, allowMountUnderlay = false)
        assertTrue(entries[0].mounted)
        assertEquals(MorphSlotRole.Underlay, entries[0].role)

        // #3 退场完成后，#1 立刻升格为 ActiveMorph
        entries.removeAt(1)
        reconcileMorphWindow(entries, idleSettleReady = false, allowMountUnderlay = false)
        assertEquals(MorphSlotRole.ActiveMorph, entries[0].role)
        assertFalse(entries[0].demotedToUnderlay)
    }

    @Test
    fun coversScreenOpaqueStaysTrueDuringSettledPromotionHandoff() {
        val fresh = testEntry(1L)
        assertFalse("new unsettled entry must not claim opaque cover before morph attaches", fresh.coversScreenOpaque())

        val promoted = testEntry(2L).apply {
            settledOnce = true
            mounted = true
            demotedToUnderlay = false
            morph = null
        }
        assertTrue("settled entry in promotion handoff frame stays opaque", promoted.coversScreenOpaque())

        promoted.exiting = true
        assertFalse("exiting entry must not claim opaque cover", promoted.coversScreenOpaque())

        promoted.exiting = false
        promoted.mounted = false
        assertFalse("buried unmounted entry must not claim opaque cover", promoted.coversScreenOpaque())
    }

    @Test
    fun routeBurialStateRemainsStableWhileInactiveAndRestoresImmediatelyWhenActive() {
        // 离开活跃窗口但转场尚未落定：暂不埋层，避免压栈动画中触发 onForgotten
        assertFalse(isRouteBuried(inActiveWindow = false, buriedWhenInactive = false))
        // 转场落定进入埋层后，持续保持埋层（不再依赖转场进度）
        assertTrue(isRouteBuried(inActiveWindow = false, buriedWhenInactive = true))
        // 一旦重新回到活跃窗口（栈顶 2 层或退场中），即使 buriedWhenInactive 尚未异步清零也立刻恢复挂载
        assertFalse(isRouteBuried(inActiveWindow = true, buriedWhenInactive = true))
    }
}
