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

class FeaturedLookupTest {
    private fun p(title: String, intent: String? = null) = TvProgram(0, title, null, 1f, intent, "app")

    @Test
    fun wholeTitleIsSearchedBeforeCuttingTheEpisode() {
        assertEquals(listOf("Mission: Impossible - Fallout", "Mission: Impossible", "Mission"), FeaturedRepository.searchTitles("Mission: Impossible - Fallout"))
        assertEquals(listOf("Tulsa King - Go West", "Tulsa King"), FeaturedRepository.searchTitles("Tulsa King - Go West"))
        assertEquals(listOf("Reacher"), FeaturedRepository.searchTitles(" Reacher "))
        assertEquals(emptyList<String>(), FeaturedRepository.searchTitles(""))
    }

    @Test
    fun episodeAndSourceComeFromTheLink() {
        val link = "stremio:///detail/series/tt0903747/tt0903747%3A1%3A"
        assertEquals("S1 E2", FeaturedRepository.episodeOf(p("Breaking Bad", link + "2")))
        assertEquals("S1 E13", FeaturedRepository.episodeOf(p("Breaking Bad", link + "13")))
        assertEquals(null, FeaturedRepository.episodeOf(p("Heat", "stremio:///detail/movie/tt0113277")))
        // The next episode keeps the art; another series with the same name does not.
        assertEquals(FeaturedRepository.sourceOf(p("Breaking Bad", link + "2")), FeaturedRepository.sourceOf(p("Breaking Bad", link + "3")))
        assertEquals("tt0113277", FeaturedRepository.sourceOf(p("Heat", "stremio:///detail/movie/tt0113277")))
        assertEquals("Heat", FeaturedRepository.sourceOf(p("Heat", "app://1")))
    }

    @Test
    fun onlyResumeRowsFeedTheSpotlight() {
        listOf(
            "Stremio: Continue Watching", "Keep watching", "Resume", "Continue where you left off", "Pick up where you left off", "Netflix: Continue",
            "Globoplay: Continuar assistindo", "Continue assistindo", "Continue de onde parou", "Continuar a ver", "Seguir viendo", "Continúa viendo",
            "Continuar viendo", "Continúa donde lo dejaste", "Reprendre", "Reprendre la lecture", "Continuer à regarder", "Continua a guardare",
            "Riprendi la visione", "Weiterschauen", "Weiter ansehen", "CONTINUAR ASSISTINDO",
        ).forEach { assertEquals(it, true, FeaturedRepository.isResumeRow(it)) }
        listOf(
            "Filmes para assistir", "O que assistir hoje", "Assista grátis", "What everyone is watching", "Worth watching", "Canais para seguir",
            "Artistas que você segue", "Discontinued classics", "To be continued", "Weitere Filme", "Presumed Innocent", "Popular",
        ).forEach { assertEquals(it, false, FeaturedRepository.isResumeRow(it)) }
    }

    @Test
    fun largePicturesAreReducedWhileDecoding() {
        assertEquals(1, widthSample(1920, 1080, 1920, 16_000_000))
        assertEquals(1, widthSample(3000, 2000, 1920, 16_000_000))
        assertEquals(2, widthSample(3840, 2160, 1920, 16_000_000))
        // Too many pixels for the memory, even if a little narrower than the screen.
        assertEquals(4, widthSample(6000, 12000, 1920, 8_000_000))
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
