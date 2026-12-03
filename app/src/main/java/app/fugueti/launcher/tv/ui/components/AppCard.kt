package app.fugueti.launcher.tv.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Border
import androidx.tv.material3.Card
import androidx.tv.material3.CardDefaults
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import app.fugueti.launcher.tv.data.AppImage
import app.fugueti.launcher.tv.data.AppImageLoader
import app.fugueti.launcher.tv.data.InstalledApp

val LocalAppImageLoader = compositionLocalOf<AppImageLoader?> { null }

private val TileShape = RoundedCornerShape(6.dp)

/** An app's image (banner or icon), loaded on demand. */
@Composable
fun rememberAppImage(app: InstalledApp): AppImage? {
    val loader = LocalAppImageLoader.current
    val image by produceState(initialValue = loader?.cached(app), app.key, app.lastUpdateTime) {
        value = loader?.load(app)
    }
    return image
}

/** 16:9 card with the shared look of every grid tile (zoom and border on focus). */
@Composable
fun TileCard(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    onLongClick: (() -> Unit)? = null,
    containerColor: Color = MaterialTheme.colorScheme.surfaceVariant,
    lifted: Boolean = false,
    content: @Composable BoxScope.() -> Unit,
) {
    Card(
        onClick = onClick,
        onLongClick = onLongClick,
        modifier = modifier.aspectRatio(16f / 9f),
        shape = CardDefaults.shape(TileShape),
        // Google TV style: small banners that grow a lot on focus.
        scale = CardDefaults.scale(focusedScale = if (lifted) 1.28f else 1.2f),
        border = CardDefaults.border(
            focusedBorder = Border(
                BorderStroke(if (lifted) 3.dp else 2.dp, if (lifted) MaterialTheme.colorScheme.primary else Color.White),
                shape = TileShape,
            ),
        ),
        colors = CardDefaults.colors(containerColor = containerColor, focusedContainerColor = containerColor),
    ) {
        Box(Modifier.fillMaxSize(), content = content)
    }
}

/** Round app tile (Google TV style): the circle is baked into the bitmap, the card adds zoom and ring. */
@Composable
fun RoundTileCard(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    onLongClick: (() -> Unit)? = null,
    containerColor: Color = MaterialTheme.colorScheme.surfaceVariant,
    lifted: Boolean = false,
    content: @Composable BoxScope.() -> Unit,
) {
    Card(
        onClick = onClick,
        onLongClick = onLongClick,
        modifier = modifier.aspectRatio(1f),
        shape = CardDefaults.shape(CircleShape),
        scale = CardDefaults.scale(focusedScale = if (lifted) 1.18f else 1.1f),
        border = CardDefaults.border(
            focusedBorder = Border(
                BorderStroke(if (lifted) 4.dp else 3.dp, if (lifted) MaterialTheme.colorScheme.primary else Color.White),
                shape = CircleShape,
            ),
        ),
        colors = CardDefaults.colors(containerColor = containerColor, focusedContainerColor = containerColor),
    ) {
        Box(Modifier.fillMaxSize(), content = content)
    }
}

/** The app's icon as a circle (see AppImageLoader.loadRound); its name until it loads. */
@Composable
fun RoundAppContent(app: InstalledApp) {
    val loader = LocalAppImageLoader.current
    val px = with(LocalDensity.current) { RoundTileSize.roundToPx() }
    val image by produceState(initialValue = loader?.cachedRound(app), app.key, app.lastUpdateTime) {
        value = loader?.loadRound(app, px)
    }
    val img = image
    if (img != null) {
        Image(bitmap = img.bitmap, contentDescription = app.label, modifier = Modifier.fillMaxSize())
    } else Box(Modifier.fillMaxSize().padding(6.dp), contentAlignment = Alignment.Center) {
        Text(
            text = app.label,
            style = MaterialTheme.typography.labelSmall,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
        )
    }
}

/** Rendered size of a round tile (9 columns on the 960 dp grid, with the focus zoom). */
val RoundTileSize = 88.dp

/** The app's TV banner or, when missing, its icon and name. */
@Composable
fun AppTileContent(app: InstalledApp) {
    val image = rememberAppImage(app)
    if (image != null && image.isBanner) {
        Image(
            bitmap = image.bitmap,
            contentDescription = app.label,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
        )
    } else {
        Column(
            modifier = Modifier.fillMaxSize().padding(4.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterVertically),
        ) {
            // Sized for the 8-column banner grid (~98 x 55 dp).
            image?.let { Image(bitmap = it.bitmap, contentDescription = null, modifier = Modifier.size(24.dp)) }
            Text(
                text = app.label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
            )
        }
    }
}
