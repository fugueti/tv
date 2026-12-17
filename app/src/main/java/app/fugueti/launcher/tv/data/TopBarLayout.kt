package app.fugueti.launcher.tv.data

/** What the top bar can show. Fugueti always stays: it is the way into these settings. */
enum class TopBarItem {
    PROFILE, INPUTS, SLEEP, SCREENSAVER, WIFI, BLUETOOTH, SOUND, DISPLAY, FUGUETI, SETTINGS, SEARCH, OPEN_TITLE;

    val canHide: Boolean get() = this != FUGUETI
}

/** The pills of the top bar, left to right by default. Only the shortcuts pill holds several items. */
enum class TopBarPill(val items: List<TopBarItem>) {
    PROFILE(listOf(TopBarItem.PROFILE)),
    SHORTCUTS(listOf(TopBarItem.INPUTS, TopBarItem.SLEEP, TopBarItem.SCREENSAVER, TopBarItem.WIFI, TopBarItem.BLUETOOTH,
        TopBarItem.SOUND, TopBarItem.DISPLAY, TopBarItem.FUGUETI, TopBarItem.SETTINGS)),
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
    /**
     * The shortcuts pill, in order: shortcut names ([TopBarItem.name]) and pinned apps ([APP] +
     * package), so an app can sit anywhere among the shortcuts.
     */
    val entries: List<String> = TopBarPill.SHORTCUTS.items.map { it.name },
    val hidden: Set<TopBarItem> = DEFAULT_HIDDEN,
    /** Index into [SIZES]. */
    val size: Int = DEFAULT_SIZE,
    /** Index into [OPACITIES]. */
    val opacity: Int = DEFAULT_OPACITY,
    val tint: PillTint = PillTint.FROST,
    /** Clock and weather on the left, the pills on the right (mirrored bar). */
    val clockLeft: Boolean = false,
) {
    val shortcuts: List<TopBarItem> get() = entries.mapNotNull(::itemOf)

    /** Apps pinned to the bar (app menu > Add to top bar), at most [MAX_APPS]. */
    val apps: List<String> get() = entries.filter { it.startsWith(APP) }.map { it.removePrefix(APP) }

    /** Pins [pkg] at the end of the shortcuts (no-op once [MAX_APPS] are pinned) or unpins it. */
    fun withApp(pkg: String, pinned: Boolean): TopBarLayout = when {
        !pinned -> copy(entries = entries - (APP + pkg))
        pkg in apps || apps.size >= MAX_APPS -> this
        else -> copy(entries = entries + (APP + pkg))
    }

    /** Moves pinned app [pkg] one place among the shown entries ([visible] says which apps are). */
    fun moveApp(pkg: String, delta: Int, visible: (String) -> Boolean): TopBarLayout =
        copy(entries = entries.shifted(APP + pkg, delta) { shownEntry(it, visible) })

    private fun shownEntry(key: String, appVisible: (String) -> Boolean): Boolean =
        itemOf(key)?.let(::isShown) ?: appVisible(key.removePrefix(APP))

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
        if (item != null && item in shortcuts) copy(entries = entries.cycled(item.name))
        else copy(pills = pills.cycled(item?.let(TopBarPill::of) ?: TopBarPill.SHORTCUTS))

    /**
     * Moves [item] one place left (-1) or right (+1) among the entries [visible] says are on screen,
     * without wrapping: a shortcut inside its pill, anything else with its pill (long-press Move).
     */
    fun moveBy(item: TopBarItem, delta: Int, visible: (TopBarItem) -> Boolean, appVisible: (String) -> Boolean = { true }): TopBarLayout =
        if (item in TopBarPill.SHORTCUTS.items) copy(entries = entries.shifted(item.name, delta) { key ->
            itemOf(key)?.let(visible) ?: appVisible(key.removePrefix(APP))
        })
        else copy(pills = pills.shifted(TopBarPill.of(item), delta) { p -> p == TopBarPill.SHORTCUTS || visible(p.items.single()) })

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
        const val MAX_APPS = 3
        const val APP = "app:"

        private fun itemOf(key: String): TopBarItem? =
            if (key.startsWith(APP)) null else runCatching { TopBarItem.valueOf(key) }.getOrNull()?.takeIf { it in TopBarPill.SHORTCUTS.items }
        /** Opt-in shortcuts: off until the user turns them on. */
        val DEFAULT_HIDDEN = setOf(TopBarItem.SCREENSAVER, TopBarItem.WIFI, TopBarItem.BLUETOOTH, TopBarItem.SOUND, TopBarItem.DISPLAY)

        /** From the saved names; unknown names dropped, missing ones added back in default order. */
        fun decode(
            pills: List<String>, shortcuts: List<String>, hidden: Set<String>,
            size: Int?, opacity: Int?, tint: String?, clockLeft: Boolean? = null,
        ): TopBarLayout = TopBarLayout(
            pills = complete(pills, TopBarPill.entries) { TopBarPill.valueOf(it) },
            entries = completeEntries(shortcuts),
            hidden = hidden.mapNotNull { runCatching { TopBarItem.valueOf(it) }.getOrNull() }.toSet() +
                // Nothing saved, or saved before an opt-in shortcut existed: it starts hidden.
                DEFAULT_HIDDEN.filter { it.name !in shortcuts },
            size = size?.coerceIn(SIZES.indices) ?: DEFAULT_SIZE,
            opacity = opacity?.coerceIn(OPACITIES.indices) ?: DEFAULT_OPACITY,
            tint = tint?.let { runCatching { PillTint.valueOf(it) }.getOrNull() } ?: PillTint.FROST,
            clockLeft = clockLeft ?: false,
        )

        /** Saved shortcuts with the missing ones added back (like [complete]); pinned apps keep their place. */
        private fun completeEntries(saved: List<String>): List<String> {
            val apps = saved.filter { it.startsWith(APP) }.distinct().take(MAX_APPS)
            val kept = saved.filter { it in apps || itemOf(it) != null }.distinct().toMutableList()
            val all = TopBarPill.SHORTCUTS.items.map { it.name }
            all.forEachIndexed { i, x ->
                if (x !in kept) kept.add(all.subList(0, i).lastOrNull { it in kept }?.let { kept.indexOf(it) + 1 } ?: 0, x)
            }
            return kept
        }

        private fun <T : Any> complete(saved: List<String>, all: List<T>, parse: (String) -> T): List<T> {
            val known = saved.mapNotNull { runCatching { parse(it) }.getOrNull() }.filter { it in all }.distinct()
            // A new entry goes right after the one before it in the default order, not at the end.
            val out = known.toMutableList()
            all.forEachIndexed { i, x ->
                if (x !in out) out.add(all.subList(0, i).lastOrNull { it in out }?.let { out.indexOf(it) + 1 } ?: 0, x)
            }
            return out
        }

        /** [x] swapped past its next shown neighbor in [delta]'s direction (hidden ones stay put). */
        private fun <T> List<T>.shifted(x: T, delta: Int, shown: (T) -> Boolean): List<T> {
            val from = indexOf(x)
            if (from < 0) return this
            val to = (if (delta < 0) (from - 1 downTo 0) else (from + 1 until size)).firstOrNull { shown(this[it]) } ?: return this
            return toMutableList().apply { add(to, removeAt(from)) }
        }

        private fun <T> List<T>.cycled(x: T): List<T> {
            val from = indexOf(x)
            if (from < 0) return this
            return toMutableList().apply { add((from + 1) % size, removeAt(from)) }
        }
    }
}
