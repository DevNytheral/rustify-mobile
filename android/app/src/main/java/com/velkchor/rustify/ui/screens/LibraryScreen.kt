package com.velkchor.rustify.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.velkchor.rustify.core.LibraryItem
import com.velkchor.rustify.ui.theme.EmeraldAccent
import com.velkchor.rustify.ui.theme.ErrorCoral
import com.velkchor.rustify.ui.theme.GlassBorder
import com.velkchor.rustify.ui.theme.GlassSurface
import com.velkchor.rustify.ui.theme.TextPrimary
import com.velkchor.rustify.ui.theme.TextSecondary

@Composable
fun LibraryScreen(
    items: List<LibraryItem>,
    loading: Boolean,
    error: String?,
    onItemClick: (LibraryItem) -> Unit,
    onOpenLiked: () -> Unit,
    onRefresh: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    val hasLikedEntry = items.any { it.kind == "liked_songs" }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 110.dp),
    ) {
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 8.dp, top = 16.dp, bottom = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Tu biblioteca",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = TextPrimary,
                    modifier = Modifier.weight(1f),
                )
                IconButton(onClick = onRefresh) {
                    Icon(Icons.Rounded.Refresh, contentDescription = "Recargar", tint = TextSecondary)
                }
                IconButton(onClick = onOpenSettings) {
                    Icon(Icons.Rounded.Settings, contentDescription = "Ajustes", tint = TextPrimary)
                }
            }
        }

        if (!hasLikedEntry) {
            item {
                LikedSongsHeroRow(onClick = onOpenLiked)
            }
        }

        if (loading && items.isEmpty()) {
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 48.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    CircularProgressIndicator(color = EmeraldAccent, modifier = Modifier.size(30.dp))
                }
            }
        }

        if (!error.isNullOrBlank() && items.isEmpty()) {
            item {
                Text(
                    text = "Error cargando biblioteca: $error",
                    color = ErrorCoral,
                    modifier = Modifier.padding(16.dp),
                )
            }
        }

        items(items) { item ->
            if (item.kind == "liked_songs") {
                LikedSongsHeroRow(
                    subtitle = item.count?.let { "$it canciones" } ?: item.subtitle,
                    onClick = onOpenLiked,
                )
            } else {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onItemClick(item) }
                        .padding(horizontal = 16.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    ArtworkImage(
                        url = item.artUrl,
                        contentDescription = item.name,
                        modifier = Modifier.size(54.dp),
                        circular = item.kind == "artist",
                        shape = RoundedCornerShape(10.dp),
                    )
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = item.name,
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        val meta = buildString {
                            if (item.subtitle.isNotBlank()) append(item.subtitle)
                            else append(kindLabel(item.kind))
                            if (item.count != null && item.count > 0) append(" · ${item.count}")
                        }
                        Text(
                            text = meta,
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun LikedSongsHeroRow(
    subtitle: String = "Tus canciones guardadas",
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(
                Brush.horizontalGradient(
                    listOf(Color(0xFF281F6C), GlassSurface)
                )
            )
            .border(1.dp, GlassBorder, RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            modifier = Modifier
                .size(52.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(Brush.linearGradient(listOf(Color(0xFF4B2DFF), Color(0xFF1DB954)))),
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Rounded.Favorite, contentDescription = null, tint = Color.White)
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = "Canciones que te gustan",
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Bold,
                color = TextPrimary,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary,
            )
        }
    }
}

private fun kindLabel(kind: String): String = when (kind) {
    "playlist" -> "Playlist"
    "album" -> "Álbum"
    "artist" -> "Artista"
    "show" -> "Pódcast"
    "audiobook" -> "Audiolibro"
    "folder" -> "Carpeta"
    else -> "Elemento"
}
