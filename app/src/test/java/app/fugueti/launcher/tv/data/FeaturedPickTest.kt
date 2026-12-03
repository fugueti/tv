package app.fugueti.launcher.tv.data

import org.junit.Assert.assertEquals
import org.junit.Test

class FeaturedPickTest {
    private fun p(title: String, pkg: String, intent: String? = null) = TvProgram(0, title, null, 1f, intent, pkg)
    private fun row(key: String, vararg programs: TvProgram) = TvRow(key, key, null, programs.toList())

    @Test
    fun skipsYoutubeAndSpreadsAcrossApps() {
        val rows = listOf(
            row("Stremio: Continue Watching", p("Tulsa King", "com.stremio.one"), p("Billions", "com.stremio.one"), p("Your Honor", "com.stremio.one")),
            row(
                ChannelRepository.WATCH_NEXT_KEY,
                p("Video", "com.google.android.youtube.tv"),
                p("Clip", "other.app", "https://www.youtube.com/watch?v=abcdefgh"),
                p("Tulsa King - Go West", "com.stremio.one"),
                p("Reacher", "com.amazon.amazonvideo.livingroom"),
            ),
        )
        // Promo rows are left out.
        val promo = row("Netflix", p("Join Netflix", "com.netflix.ninja"))
        assertEquals(listOf("Tulsa King - Go West", "Reacher", "Billions"), FeaturedRepository.pick(rows + promo).map { it.title })
        // Continue watching first, one per app, duplicates by series name dropped.
        assertEquals(listOf("Tulsa King - Go West", "Reacher", "Billions"), FeaturedRepository.pick(rows).map { it.title })
    }

    @Test
    fun clearedSeriesStaysOutFromAnyAppAndEpisode() {
        val rows = listOf(
            row(ChannelRepository.WATCH_NEXT_KEY, p("Tulsa King - Go West", "com.stremio.one"), p("Reacher", "com.amazon.amazonvideo.livingroom")),
            row("Paramount+: Continue Watching", p("Tulsa King", "com.cbs.ott")),
        )
        val dismissed = setOf(FeaturedRepository.seriesKey(p("Tulsa King - Blood and Bourbon", "com.stremio.one")))
        assertEquals(listOf("Reacher"), FeaturedRepository.pick(rows, dismissed).map { it.title })
    }
}

class DismissedTest {
    @Test
    fun clearedSeriesComeBackAfter30Days() {
        val entries = setOf("tulsa king|100", "reacher|70", "old-hash-key")
        assertEquals(setOf("tulsa king"), activeDismissed(entries, today = 100))
        assertEquals(setOf("tulsa king"), activeDismissed(entries, today = 129))
        assertEquals(emptySet<String>(), activeDismissed(entries, today = 130))
    }
}
