package com.nexio.pixiv.widget

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class WidgetInstanceConfigTest {
    private fun config(vararg pairs: Pair<Int, Long>): WidgetInstanceConfig =
        WidgetInstanceConfig(linkedMapOf(*pairs))

    @Test
    fun widgetWithoutOverrideFollowsLegacyDefaultPidAndDefaultSnapshot() {
        val target = resolveWidgetCover(11, WidgetInstanceConfig(), defaultPid = 12345L)

        assertEquals(11, target.widgetId)
        assertEquals(12345L, target.pid)
        assertFalse(target.hasOverride)
        assertTrue(target.followsDefault)
        assertTrue(target.custom)
        assertEquals(WIDGET_DEFAULT_SNAPSHOT_PATH, target.snapshotPath)
    }

    @Test
    fun widgetWithoutOverrideFollowsDailyRankingWhenDefaultPidIsZeroOrNegative() {
        listOf(0L, -7L).forEach { defaultPid ->
            val target = resolveWidgetCover(11, WidgetInstanceConfig(), defaultPid)

            assertEquals(0L, target.pid)
            assertFalse(target.hasOverride)
            assertTrue(target.followsDefault)
            assertFalse(target.custom)
            assertEquals(WIDGET_DEFAULT_SNAPSHOT_PATH, target.snapshotPath)
        }
    }

    @Test
    fun overrideWinsForItsOwnWidgetOnlyAndUsesItsOwnSnapshot() {
        val config = config(11 to 900L, 22 to 901L)

        val first = resolveWidgetCover(11, config, defaultPid = 12345L)
        val second = resolveWidgetCover(22, config, defaultPid = 12345L)
        val follower = resolveWidgetCover(33, config, defaultPid = 12345L)

        assertEquals(900L, first.pid)
        assertTrue(first.hasOverride)
        assertFalse(first.followsDefault)
        assertTrue(first.custom)
        assertEquals(widgetInstanceSnapshotPath(11), first.snapshotPath)
        assertEquals(901L, second.pid)
        assertEquals(widgetInstanceSnapshotPath(22), second.snapshotPath)
        assertNotEquals(first.snapshotPath, second.snapshotPath)
        assertEquals(12345L, follower.pid)
        assertFalse(follower.hasOverride)
        assertEquals(WIDGET_DEFAULT_SNAPSHOT_PATH, follower.snapshotPath)
    }

    @Test
    fun invalidWidgetIdsAndPidsCannotCreateOverrides() {
        val base = WidgetInstanceConfig()

        assertEquals(base, base.withOverride(0, 10L))
        assertEquals(base, base.withOverride(-3, 10L))
        assertEquals(base, base.withOverride(4, 0L))
        assertEquals(base, base.withOverride(4, -8L))
        assertFalse(base.withOverride(4, 10L).hasOverride(0))
        assertFalse(base.withOverride(4, 10L).hasOverride(-4))
    }

    @Test
    fun withOverrideReplacesOnlyTheTargetWidget() {
        val config = config(1 to 100L, 2 to 200L).withOverride(1, 300L)

        assertEquals(mapOf(1 to 300L, 2 to 200L), config.overrides)
    }

    @Test
    fun withoutOverrideClearsOnlyTheTargetWidget() {
        val config = config(1 to 100L, 2 to 200L).withoutOverride(1)

        assertEquals(mapOf(2 to 200L), config.overrides)
        assertNull(config.pidFor(1))
        assertEquals(200L, config.pidFor(2))
    }

    @Test
    fun withoutWidgetsRemovesOnlyDeletedInstances() {
        val config = config(1 to 100L, 2 to 200L, 3 to 300L).withoutWidgets(listOf(2, 99, 0, -1))

        assertEquals(mapOf(1 to 100L, 3 to 300L), config.overrides)
        val restored = resolveWidgetCover(2, config, defaultPid = 555L)
        assertEquals(555L, restored.pid)
        assertTrue(restored.followsDefault)
        assertTrue(config.withoutWidgets(emptyList()).overrides.isNotEmpty())
        assertTrue(config.withoutWidgets(listOf(1, 3)).overrides.isEmpty())
    }

    @Test
    fun persistedEntriesRoundTripTheOverrides() {
        val config = config(1 to 100L, 2 to 200L)

        assertEquals(setOf("1:100", "2:200"), config.persistedEntries())
        assertEquals(config, WidgetInstanceConfig.parse(config.persistedEntries()))
        assertEquals(config, WidgetInstanceConfig.parse(config.persistedEntries().reversed().toSet()))
    }

    @Test
    fun persistedEntriesSkipInvalidValues() {
        val config = config(0 to 5L, -1 to 6L, 7 to 0L, 8 to -9L)

        assertTrue(config.persistedEntries().isEmpty())
        assertTrue(WidgetInstanceConfig(linkedMapOf(9 to 1L, 10 to 2L)).persistedEntries().containsAll(listOf("9:1", "10:2")))
    }

    @Test
    fun parseIgnoresMalformedNonPositiveAndBrokenEntries() {
        val parsed = WidgetInstanceConfig.parse(
            setOf(
                "12:345",
                "5:99",
                "bad",
                "7:0",
                "0:10",
                "-3:50",
                "9:-1",
                "3:abc",
                "4:",
                " :5",
                "6:7:8",
                "2147483648:1",
                "1:9223372036854775808",
                "",
            ),
        )

        assertEquals(mapOf(5 to 99L, 12 to 345L), parsed.overrides)
        assertEquals(WidgetInstanceConfig(), WidgetInstanceConfig.parse(null))
        assertEquals(WidgetInstanceConfig(), WidgetInstanceConfig.parse(emptySet()))
    }

    @Test
    fun instanceSnapshotPathsAreUniquePerWidgetAndRequirePositiveIds() {
        assertEquals("widget/ranking_widget_42.bin", widgetInstanceSnapshotPath(42))
        assertNotEquals(widgetInstanceSnapshotPath(1), widgetInstanceSnapshotPath(11))

        listOf(0, -5).forEach { id ->
            val error = assertThrows(IllegalArgumentException::class.java) { widgetInstanceSnapshotPath(id) }
            assertTrue(error.message.orEmpty().contains("widgetId"))
        }
    }

    @Test
    fun configLinkParsesWidgetAndXiaomiTargets() {
        assertEquals(42, widgetConfigLinkId("pexiov://widgets?widgetId=42"))
        assertEquals(7, widgetConfigLinkId("pexiov://widgets?from=home&widgetId=7&ref=1"))
        assertEquals(1, widgetConfigLinkId("pexiov://widgets?widgetId=1"))
        assertEquals(108, widgetConfigLinkId("pexiov://xiaomi-widgets?widgetId=108"))
    }

    @Test
    fun configLinkRejectsMissingInvalidOrForeignTargets() {
        assertNull(widgetConfigLinkId("pexiov://widgets"))
        assertNull(widgetConfigLinkId("pexiov://widgets?widgetId=0"))
        assertNull(widgetConfigLinkId("pexiov://widgets?widgetId=-3"))
        assertNull(widgetConfigLinkId("pexiov://widgets?widgetId=abc"))
        assertNull(widgetConfigLinkId("pexiov://widgets?widgetId=4.5"))
        assertNull(widgetConfigLinkId("pexiov://widgets?widgetId="))
        assertNull(widgetConfigLinkId("pexiov://widgets?other=1"))
        assertNull(widgetConfigLinkId("pexiov://widgets?widget=42"))
        assertNull(widgetConfigLinkId("pexiov://xiaomi-widgets"))
        assertNull(widgetConfigLinkId("pexiov://downloads?widgetId=42"))
        assertNull(widgetConfigLinkId("https://app.pexio.v/widgets?widgetId=42"))
    }

    @Test
    fun changingDefaultPidDoesNotAffectWidgetsWithOverrides() {
        val config = config(2 to 200L)

        val follower = resolveWidgetCover(1, config, defaultPid = 100L)
        assertEquals(100L, follower.pid)
        val overridden = resolveWidgetCover(2, config, defaultPid = 100L)
        assertEquals(200L, overridden.pid)

        val switched = resolveWidgetCover(1, config, defaultPid = 500L)
        assertEquals(500L, switched.pid)
        assertEquals(200L, resolveWidgetCover(2, config, defaultPid = 500L).pid)

        val daily = resolveWidgetCover(1, config, defaultPid = 0L)
        assertEquals(0L, daily.pid)
        assertFalse(daily.custom)
        assertEquals(200L, resolveWidgetCover(2, config, defaultPid = 0L).pid)
    }

    @Test
    fun removingOverrideReturnsWidgetToTheCurrentDefaultCover() {
        val config = config(2 to 200L).withoutOverride(2)

        val target = resolveWidgetCover(2, config, defaultPid = 100L)

        assertEquals(100L, target.pid)
        assertFalse(target.hasOverride)
        assertTrue(target.followsDefault)
        assertTrue(target.custom)
        assertEquals(WIDGET_DEFAULT_SNAPSHOT_PATH, target.snapshotPath)
    }
}
