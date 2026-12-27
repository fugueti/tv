package app.fugueti.launcher.tv.ui.home

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.snapshots.Snapshot

/**
 * A yes or no that depends on where the grid is ([read] again on every scrolled pixel; null: as before).
 * derivedStateOf would do, but read in a composition it makes the recomposer check that composition on
 * every frame of a scroll, even with nothing to redo: with one per row, a quarter of the frame on a slow TV.
 */
@Composable
internal fun rememberScrollFlag(vararg keys: Any?, read: () -> Boolean?): State<Boolean> {
    val flag = remember(*keys) { mutableStateOf(Snapshot.withoutReadObservation(read) ?: true) }
    LaunchedEffect(flag) { snapshotFlow(read).collect { if (it != null) flag.value = it } }
    return flag
}
