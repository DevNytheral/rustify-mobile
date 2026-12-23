package com.velkchor.rustify.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.velkchor.rustify.core.AlbumPage
import com.velkchor.rustify.core.ArtistPage
import com.velkchor.rustify.core.Card
import com.velkchor.rustify.core.PlaylistPage
import com.velkchor.rustify.core.Track
import com.velkchor.rustify.core.formatCount
import com.velkchor.rustify.core.formatMs
import com.velkchor.rustify.ui.theme.EmeraldAccent
import com.velkchor.rustify.ui.theme.ErrorCoral
import com.velkchor.rustify.ui.theme.ObsidianBg
import com.velkchor.rustify.ui.theme.TextPrimary
import com.velkchor.rustify.ui.theme.TextSecondary
import com.velkchor.rustify.ui.theme.spotifyColorOrDefault

@Composable
fun DetailTopBar(title: String, onBack: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = onBack) {
            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Volver", tint = TextPrimary)
        }
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            color = TextPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
fun DetailLoadingOrError(loading: Boolean, error: String?, onBack: () -> Unit, fallbackTitle: String) {
    Column(modifier = Modifier.fillMaxSize()) {
        DetailTopBar(title = fallbackTitle, onBack = onBack)
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            if (loading) {
                CircularProgressIndicator(color = EmeraldAccent)
            } else if (!error.isNullOrBlank()) {
                Text(text = error, color = ErrorCoral, modifier = Modifier.padding(24.dp))
            }
        }
    }
}

@Composable
fun PlaylistScreen(
    page: PlaylistPage,
    currentTrackUri: String?,
    likedMap: Map<String, Boolean>,
    onBack: () -> Unit,
    onPlayTracks: (String, String, List<Track>, Int) -> Unit,
    onShufflePlay: (String, String, List<Track>) -> Unit,
    onPlayNext: (Track) -> Unit,
    onAddToQueue: (Track) -> Unit,
    onToggleLike: (Track) -> Unit,
) {
    val tint = spotifyColorOrDefault(page.color, Color(0xFF1E3264))
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 110.dp),
    ) {
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Brush.verticalGradient(listOf(tint.copy(alpha = 0.55f), ObsidianBg)))
                    .padding(bottom = 16.dp),
            ) {
                DetailTopBar(title = "", onBack = onBack)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    ArtworkImage(
                        url = page.artUrl,
                        contentDescription = page.title,
                        modifier = Modifier.size(190.dp),
                        shape = RoundedCornerShape(16.dp),
                    )
                    Spacer(Modifier.height(16.dp))
                    Text(
                        text = page.title,
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = TextPrimary,
                    )
                    if (page.description.isNotBlank()) {
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = page.description,
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Spacer(Modifier.height(6.dp))
                    val meta = buildString {
                        if (page.owner.isNotBlank()) append(page.owner).append(" · ")
                        append("${page.tracks.size} canciones")
                        if (page.totalMs > 0) append(" · ").append(formatMs(page.totalMs))
                    }
                    Text(text = meta, style = MaterialTheme.typography.labelMedium, color = TextSecondary)
                    Spacer(Modifier.height(14.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Button(
                            onClick = { onPlayTracks(page.title, page.uri, page.tracks, 0) },
                            enabled = page.tracks.isNotEmpty(),
                            colors = ButtonDefaults.buttonColors(containerColor = EmeraldAccent),
                            shape = RoundedCornerShape(50),
                        ) {
                            Icon(Icons.Rounded.PlayArrow, contentDescription = null, tint = Color(0xFF06160B))
                            Spacer(Modifier.width(6.dp))
                            Text("Reproducir", color = Color(0xFF06160B), fontWeight = FontWeight.Bold)
                        }
                        OutlinedButton(
                            onClick = { onShufflePlay(page.title, page.uri, page.tracks) },
                            enabled = page.tracks.isNotEmpty(),
                            shape = RoundedCornerShape(50),
                        ) {
                            Icon(Icons.Rounded.Shuffle, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Aleatorio")
                        }
                    }
                }
            }
        }
        itemsIndexed(page.tracks) { idx, track ->
            TrackRow(
                track = track,
                isCurrent = track.uri == currentTrackUri,
                isLiked = likedMap[track.uri] ?: false,
                onClick = { onPlayTracks(page.title, page.uri, page.tracks, idx) },
                onPlayNext = { onPlayNext(track) },
                onAddToQueue = { onAddToQueue(track) },
                onToggleLike = { onToggleLike(track) },
            )
        }
    }
}

@Composable
fun AlbumScreen(
    page: AlbumPage,
    currentTrackUri: String?,
    likedMap: Map<String, Boolean>,
    onBack: () -> Unit,
    onPlayTracks: (String, String, List<Track>, Int) -> Unit,
    onShufflePlay: (String, String, List<Track>) -> Unit,
    onPlayNext: (Track) -> Unit,
    onAddToQueue: (Track) -> Unit,
    onToggleLike: (Track) -> Unit,
) {
    val tint = spotifyColorOrDefault(page.color, Color(0xFF282828))
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 110.dp),
    ) {
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Brush.verticalGradient(listOf(tint.copy(alpha = 0.55f), ObsidianBg)))
                    .padding(bottom = 16.dp),
            ) {
                DetailTopBar(title = "", onBack = onBack)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    ArtworkImage(
                        url = page.artUrl,
                        contentDescription = page.title,
                        modifier = Modifier.size(195.dp),
                        shape = RoundedCornerShape(16.dp),
                    )
                    Spacer(Modifier.height(16.dp))
                    Text(
                        text = page.title,
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = TextPrimary,
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = page.artistNames,
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextPrimary.copy(alpha = 0.85f),
                    )
                    val meta = listOf(page.albumType, page.year, "${page.tracks.size} pistas")
                        .filter { it.isNotBlank() }
                        .joinToString(" · ")
                    Text(text = meta, style = MaterialTheme.typography.labelMedium, color = TextSecondary)
                    Spacer(Modifier.height(14.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Button(
                            onClick = { onPlayTracks(page.title, page.uri, page.tracks, 0) },
                            enabled = page.tracks.isNotEmpty(),
                            colors = ButtonDefaults.buttonColors(containerColor = EmeraldAccent),
                            shape = RoundedCornerShape(50),
                        ) {
                            Icon(Icons.Rounded.PlayArrow, contentDescription = null, tint = Color(0xFF06160B))
                            Spacer(Modifier.width(6.dp))
                            Text("Reproducir", color = Color(0xFF06160B), fontWeight = FontWeight.Bold)
                        }
                        OutlinedButton(
                            onClick = { onShufflePlay(page.title, page.uri, page.tracks) },
                            enabled = page.tracks.isNotEmpty(),
                            shape = RoundedCornerShape(50),
                        ) {
                            Icon(Icons.Rounded.Shuffle, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Aleatorio")
                        }
                    }
                }
            }
        }
        itemsIndexed(page.tracks) { idx, track ->
            TrackRow(
                track = track,
                indexLabel = "${idx + 1}",
                isCurrent = track.uri == currentTrackUri,
                isLiked = likedMap[track.uri] ?: false,
                onClick = { onPlayTracks(page.title, page.uri, page.tracks, idx) },
                onPlayNext = { onPlayNext(track) },
                onAddToQueue = { onAddToQueue(track) },
                onToggleLike = { onToggleLike(track) },
            )
        }
    }
}

@Composable
fun ArtistScreen(
    page: ArtistPage,
    currentTrackUri: String?,
    likedMap: Map<String, Boolean>,
    onBack: () -> Unit,
    onPlayTracks: (String, String, List<Track>, Int) -> Unit,
    onPlayNext: (Track) -> Unit,
    onAddToQueue: (Track) -> Unit,
    onToggleLike: (Track) -> Unit,
    onCardClick: (Card) -> Unit,
) {
    val tint = spotifyColorOrDefault(page.color, Color(0xFF202530))
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 110.dp),
    ) {
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Brush.verticalGradient(listOf(tint.copy(alpha = 0.6f), ObsidianBg)))
                    .padding(bottom = 12.dp),
            ) {
                DetailTopBar(title = "", onBack = onBack)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    ArtworkImage(
                        url = page.artUrl ?: page.headerArtUrl,
                        contentDescription = page.name,
                        modifier = Modifier.size(160.dp),
                        circular = true,
                    )
                    Spacer(Modifier.height(14.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = page.name,
                            style = MaterialTheme.typography.headlineMedium,
                            fontWeight = FontWeight.Bold,
                            color = TextPrimary,
                        )
                        if (page.verified) {
                            Spacer(Modifier.width(6.dp))
                            Icon(
                                Icons.Rounded.Verified,
                                contentDescription = "Verificado",
                                tint = Color(0xFF3D91F4),
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                    if (page.monthlyListeners > 0) {
                        Text(
                            text = "${formatCount(page.monthlyListeners)} oyentes mensuales",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary,
                        )
                    }
                    Spacer(Modifier.height(12.dp))
                    Button(
                        onClick = { onPlayTracks(page.name, page.uri, page.topTracks, 0) },
                        enabled = page.topTracks.isNotEmpty(),
                        colors = ButtonDefaults.buttonColors(containerColor = EmeraldAccent),
                        shape = RoundedCornerShape(50),
                    ) {
                        Icon(Icons.Rounded.PlayArrow, contentDescription = null, tint = Color(0xFF06160B))
                        Spacer(Modifier.width(6.dp))
                        Text("Populares", color = Color(0xFF06160B), fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
        if (page.topTracks.isNotEmpty()) {
            item {
                Text(
                    text = "Populares",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = TextPrimary,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                )
            }
            itemsIndexed(page.topTracks) { idx, track ->
                TrackRow(
                    track = track,
                    indexLabel = "${idx + 1}",
                    isCurrent = track.uri == currentTrackUri,
                    isLiked = likedMap[track.uri] ?: false,
                    onClick = { onPlayTracks(page.name, page.uri, page.topTracks, idx) },
                    onPlayNext = { onPlayNext(track) },
                    onAddToQueue = { onAddToQueue(track) },
                    onToggleLike = { onToggleLike(track) },
                )
            }
        }
        if (page.albums.isNotEmpty()) {
            item {
                Text(
                    text = "Álbumes",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = TextPrimary,
                    modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 18.dp, bottom = 10.dp),
                )
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    items(page.albums) { card ->
                        MediaCard(card = card, onClick = { onCardClick(card) })
                    }
                }
            }
        }
        if (page.singles.isNotEmpty()) {
            item {
                Text(
                    text = "Sencillos y EP",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = TextPrimary,
                    modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 18.dp, bottom = 10.dp),
                )
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    items(page.singles) { card ->
                        MediaCard(card = card, onClick = { onCardClick(card) })
                    }
                }
            }
        }
        if (page.bio.isNotBlank()) {
            item {
                Text(
                    text = "Acerca de",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = TextPrimary,
                    modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 18.dp, bottom = 6.dp),
                )
                Text(
                    text = page.bio,
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                    modifier = Modifier.padding(horizontal = 16.dp),
                )
            }
        }
    }
}
