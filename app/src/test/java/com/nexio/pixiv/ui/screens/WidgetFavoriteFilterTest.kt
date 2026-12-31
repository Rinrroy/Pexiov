package com.nexio.pixiv.ui.screens

import com.nexio.pixiv.data.BookmarkVisibility
import com.nexio.pixiv.data.Illust
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WidgetFavoriteFilterTest {
    private fun work(
        id: Long,
        title: String = "Artwork $id",
        userName: String = "Artist",
        type: Int = 0,
        tags: List<String> = emptyList(),
        titleTranslation: String = "",
        tagTranslations: Map<String, String> = emptyMap(),
        seriesTitle: String = "",
    ): Illust = Illust(
        rank = 0,
        id = id,
        title = title,
        userName = userName,
        userId = 1L,
        tags = tags,
        width = 100,
        height = 80,
        viewCount = 0,
        thumbUrl = "",
        type = type,
        titleTranslation = titleTranslation,
        tagTranslations = tagTranslations,
        seriesTitle = seriesTitle,
    )

    @Test
    fun queryTokensAreTrimmedLowercasedAndWhitespaceSplit() {
        assertEquals(listOf("blue", "sky"), widgetFavoriteQueryTokens("  Blue\tSKY  "))
        assertTrue(widgetFavoriteQueryTokens("   \n ").isEmpty())
    }

    @Test
    fun searchMatchesTitleArtistTagTranslationAndSeries() {
        val artwork = work(
            id = 9001L,
            title = "Blue Sky",
            userName = "Neko Painter",
            tags = listOf("Original"),
            titleTranslation = "蓝色天空",
            tagTranslations = mapOf("Original" to "原创"),
            seriesTitle = "Season One",
        )
        assertTrue(matchesWidgetFavoriteQuery(artwork, "blue"))
        assertTrue(matchesWidgetFavoriteQuery(artwork, "NEKO"))
        assertTrue(matchesWidgetFavoriteQuery(artwork, "original"))
        assertTrue(matchesWidgetFavoriteQuery(artwork, "原创"))
        assertTrue(matchesWidgetFavoriteQuery(artwork, "蓝色"))
        assertTrue(matchesWidgetFavoriteQuery(artwork, "season"))
        assertTrue(matchesWidgetFavoriteQuery(artwork, "blue neko"))
        assertFalse(matchesWidgetFavoriteQuery(artwork, "blue missing"))
        assertTrue(matchesWidgetFavoriteQuery(artwork, "   "))
    }

    @Test
    fun searchMatchesExactPidOnly() {
        val artwork = work(id = 12345678L, title = "Sunset")
        assertTrue(matchesWidgetFavoriteQuery(artwork, "12345678"))
        assertTrue(matchesWidgetFavoriteQuery(artwork, "sunset 12345678"))
        assertFalse(matchesWidgetFavoriteQuery(artwork, "1234"))
        assertFalse(matchesWidgetFavoriteQuery(artwork, "123456789"))
    }

    @Test
    fun kindFilterExcludesMangaFromIllustrationAndIncludesUgoira() {
        val illust = work(id = 1L, type = 0)
        val manga = work(id = 2L, type = 1)
        val ugoira = work(id = 3L, type = 2)
        val all = listOf(illust, manga, ugoira)

        assertEquals(listOf(1L, 2L, 3L), filterWidgetFavoriteWorks(all, "", WidgetFavoriteKind.ALL).map { it.id })
        assertEquals(
            listOf(1L, 3L),
            filterWidgetFavoriteWorks(all, "", WidgetFavoriteKind.ILLUSTRATION).map { it.id },
        )
        assertEquals(
            listOf(2L),
            filterWidgetFavoriteWorks(all, "", WidgetFavoriteKind.MANGA).map { it.id },
        )
    }

    @Test
    fun filterCombinesKindAndQueryWithoutReordering() {
        val works = listOf(
            work(id = 11L, title = "Blue Manga", type = 1),
            work(id = 12L, title = "Blue Illust", type = 0),
            work(id = 13L, title = "Red Illust", type = 0),
            work(id = 14L, title = "Blue Ugoira", type = 2),
        )
        val filtered = filterWidgetFavoriteWorks(works, "blue", WidgetFavoriteKind.ILLUSTRATION)
        assertEquals(listOf(12L, 14L), filtered.map { it.id })
        assertEquals(4, works.size)
    }

    @Test
    fun sourceAndKindIndicesFallbackSafely() {
        assertEquals(WidgetFavoriteSource.LOCAL, widgetFavoriteSource(0))
        assertEquals(WidgetFavoriteSource.PUBLIC, widgetFavoriteSource(1))
        assertEquals(WidgetFavoriteSource.PRIVATE, widgetFavoriteSource(2))
        assertEquals(WidgetFavoriteSource.LOCAL, widgetFavoriteSource(-1))
        assertEquals(WidgetFavoriteSource.LOCAL, widgetFavoriteSource(99))
        assertEquals(WidgetFavoriteKind.ALL, widgetFavoriteKind(-1))
        assertEquals(WidgetFavoriteKind.ILLUSTRATION, widgetFavoriteKind(1))
        assertEquals(WidgetFavoriteKind.MANGA, widgetFavoriteKind(2))
        assertEquals(WidgetFavoriteKind.ALL, widgetFavoriteKind(3))
    }

    @Test
    fun sourceMapsToAccountBookmarkVisibility() {
        assertNull(WidgetFavoriteSource.LOCAL.bookmarkVisibility())
        assertEquals(BookmarkVisibility.PUBLIC, WidgetFavoriteSource.PUBLIC.bookmarkVisibility())
        assertEquals(BookmarkVisibility.PRIVATE, WidgetFavoriteSource.PRIVATE.bookmarkVisibility())
    }

    @Test
    fun localSourceShowsContentEmptyOrFilteredWithoutLogin() {
        assertEquals(
            WidgetFavoriteListState.EMPTY_SOURCE,
            widgetFavoriteListState(
                source = WidgetFavoriteSource.LOCAL,
                loggedIn = false,
                pageLoaded = false,
                failed = false,
                rawCount = 0,
                visibleCount = 0,
            ),
        )
        assertEquals(
            WidgetFavoriteListState.EMPTY_FILTERED,
            widgetFavoriteListState(
                source = WidgetFavoriteSource.LOCAL,
                loggedIn = false,
                pageLoaded = true,
                failed = false,
                rawCount = 3,
                visibleCount = 0,
            ),
        )
        assertEquals(
            WidgetFavoriteListState.CONTENT,
            widgetFavoriteListState(
                source = WidgetFavoriteSource.LOCAL,
                loggedIn = false,
                pageLoaded = true,
                failed = false,
                rawCount = 3,
                visibleCount = 1,
            ),
        )
    }

    @Test
    fun accountSourceRequiresLoginBeforeLoadingOrEmpty() {
        for (source in listOf(WidgetFavoriteSource.PUBLIC, WidgetFavoriteSource.PRIVATE)) {
            assertEquals(
                WidgetFavoriteListState.LOGIN_REQUIRED,
                widgetFavoriteListState(
                    source = source,
                    loggedIn = false,
                    pageLoaded = true,
                    failed = true,
                    rawCount = 0,
                    visibleCount = 0,
                ),
            )
        }
    }

    @Test
    fun accountSourceDistinguishesLoadingAndFirstPageFailure() {
        assertEquals(
            WidgetFavoriteListState.LOADING,
            widgetFavoriteListState(
                source = WidgetFavoriteSource.PUBLIC,
                loggedIn = true,
                pageLoaded = false,
                failed = false,
                rawCount = 0,
                visibleCount = 0,
            ),
        )
        assertEquals(
            WidgetFavoriteListState.FAILED,
            widgetFavoriteListState(
                source = WidgetFavoriteSource.PUBLIC,
                loggedIn = true,
                pageLoaded = false,
                failed = true,
                rawCount = 0,
                visibleCount = 0,
            ),
        )
        assertEquals(
            WidgetFavoriteListState.FAILED,
            widgetFavoriteListState(
                source = WidgetFavoriteSource.PRIVATE,
                loggedIn = true,
                pageLoaded = true,
                failed = true,
                rawCount = 0,
                visibleCount = 0,
            ),
        )
    }

    @Test
    fun accountSourceDistinguishesEmptySourceFromEmptyFiltered() {
        assertEquals(
            WidgetFavoriteListState.EMPTY_SOURCE,
            widgetFavoriteListState(
                source = WidgetFavoriteSource.PUBLIC,
                loggedIn = true,
                pageLoaded = true,
                failed = false,
                rawCount = 0,
                visibleCount = 0,
            ),
        )
        assertEquals(
            WidgetFavoriteListState.EMPTY_FILTERED,
            widgetFavoriteListState(
                source = WidgetFavoriteSource.PUBLIC,
                loggedIn = true,
                pageLoaded = true,
                failed = false,
                rawCount = 20,
                visibleCount = 0,
            ),
        )
        assertEquals(
            WidgetFavoriteListState.CONTENT,
            widgetFavoriteListState(
                source = WidgetFavoriteSource.PUBLIC,
                loggedIn = true,
                pageLoaded = true,
                failed = true,
                rawCount = 20,
                visibleCount = 2,
            ),
        )
    }

    @Test
    fun autoLoadOnlyRunsWhenContentIsVisibleAndIdleWithNextPage() {
        for (hasVisible in listOf(false, true)) {
            for (hasNext in listOf(false, true)) {
                for (loading in listOf(false, true)) {
                    for (failed in listOf(false, true)) {
                        val expected = hasVisible && hasNext && !loading && !failed
                        assertEquals(
                            "visible=$hasVisible next=$hasNext loading=$loading failed=$failed",
                            expected,
                            canAutoLoadMoreWidgetFavorites(hasVisible, hasNext, loading, failed),
                        )
                    }
                }
            }
        }
    }
}
