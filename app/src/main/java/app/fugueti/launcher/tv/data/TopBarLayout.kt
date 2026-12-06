package app.fugueti.launcher.tv.data

/** What the top bar can show. Fugueti always stays: it is the way into these settings. */
enum class TopBarItem {
    PROFILE, INPUTS, SLEEP, FUGUETI, SETTINGS, SEARCH, OPEN_TITLE;

    val canHide: Boolean get() = this != FUGUETI
}

/** The pills of the top bar, left to right by default. Only the shortcuts pill holds several items. */
enum class TopBarPill(val items: List<TopBarItem>) {
    PROFILE(listOf(TopBarItem.PROFILE)),
    SHORTCUTS(listOf(TopBarItem.INPUTS, TopBarItem.SLEEP, TopBarItem.FUGUETI, TopBarItem.SETTINGS)),
    SEARCH(listOf(TopBarItem.SEARCH)),
    OPEN_TITLE(listOf(TopBarItem.OPEN_TITLE));

    companion object {
        fun of(item: TopBarItem): TopBarPill = entries.first { item in it.items }
    }
}

/** Pill background colors (ARGB without alpha); FROST is the original Google TV grey. */
enum class PillTint(val rgb: Long) {
    FROST(0xFFB4BCC4), BLACK(0xFF000000), WHITE(0xFFFFFFFF), OCEAN(0xFF2F6FDB), PLUM(0xFF7B4FD6), PINE(0xFF2E9E62), WINE(0xFFB03A48)
}

/** Order of the pills, order of the shortcuts inside their pill, what is hidden, and the pills' look. */
data class TopBarLayout(
    val pills: List<TopBarPill> = TopBarPill.entries,
    val shortcuts: List<TopBarItem> = TopBarPill.SHORTCUTS.items,
    val hidden: Set<TopBarItem> = emptySet(),
    /** Index into [SIZES]. */
    val size: Int = DEFAULT_SIZE,
    /** Index into [OPACITIES]. */
    val opacity: Int = DEFAULT_OPACITY,
    val tint: PillTint = PillTint.FROST,
) {
    val scale: Float get() = SIZES[size.coerceIn(SIZES.indices)]
    val alpha: Float get() = OPACITIES[opacity.coerceIn(OPACITIES.indices)]

    /** Next size / opacity, wrapping around (settings rows cycle on OK, like the clock style). */
    fun nextSize() = copy(size = (size + 1) % SIZES.size)
    fun nextOpacity() = copy(opacity = (opacity + 1) % OPACITIES.size)

    /** 1-based position of [item] (null: the shortcuts pill) among its siblings, and their count. */
    fun position(item: TopBarItem?): Pair<Int, Int> =
        if (item != null && item in shortcuts) shortcuts.indexOf(item) + 1 to shortcuts.size
        else pills.indexOf(item?.let(TopBarPill::of) ?: TopBarPill.SHORTCUTS) + 1 to pills.size

    /** Moves [item] (null: the shortcuts pill) one step right; from the last place back to the first. */
    fun nextPosition(item: TopBarItem?): TopBarLayout =
        if (item != null && item in shortcuts) copy(shortcuts = shortcuts.cycled(item))
        else copy(pills = pills.cycled(item?.let(TopBarPill::of) ?: TopBarPill.SHORTCUTS))

    fun isShown(item: TopBarItem): Boolean = !item.canHide || item !in hidden

    /** Shortcuts shown, in order (never empty: Fugueti stays). */
    val shownShortcuts: List<TopBarItem> get() = shortcuts.filter(::isShown)

    fun withShown(item: TopBarItem, shown: Boolean): TopBarLayout =
        if (!item.canHide) this else copy(hidden = if (shown) hidden - item else hidden + item)

    companion object {
        /** Pill size: 25% steps around the original. */
        val SIZES = listOf(0.75f, 1f, 1.25f)
        const val DEFAULT_SIZE = 1
        /** Pill background opacity; 10% is the original frosted look. */
        val OPACITIES = listOf(0f, 0.05f, 0.10f, 0.20f, 0.35f, 0.50f, 0.70f, 0.90f)
        const val DEFAULT_OPACITY = 2

        /** From the saved names; unknown names dropped, missing ones added back in default order. */
        fun decode(
            pills: List<String>, shortcuts: List<String>, hidden: Set<String>,
            size: Int?, opacity: Int?, tint: String?,
        ): TopBarLayout = TopBarLayout(
            pills = complete(pills, TopBarPill.entries) { TopBarPill.valueOf(it) },
            shortcuts = complete(shortcuts, TopBarPill.SHORTCUTS.items) { TopBarItem.valueOf(it) },
            hidden = hidden.mapNotNull { runCatching { TopBarItem.valueOf(it) }.getOrNull() }.toSet(),
            size = size?.coerceIn(SIZES.indices) ?: DEFAULT_SIZE,
            opacity = opacity?.coerceIn(OPACITIES.indices) ?: DEFAULT_OPACITY,
            tint = tint?.let { runCatching { PillTint.valueOf(it) }.getOrNull() } ?: PillTint.FROST,
        )

        private fun <T> complete(saved: List<String>, all: List<T>, parse: (String) -> T): List<T> {
            val known = saved.mapNotNull { runCatching { parse(it) }.getOrNull() }.filter { it in all }.distinct()
            return known + (all - known.toSet())
        }

        private fun <T> List<T>.cycled(x: T): List<T> {
            val from = indexOf(x)
            if (from < 0) return this
            return toMutableList().apply { add((from + 1) % size, removeAt(from)) }
        }
    }
}
