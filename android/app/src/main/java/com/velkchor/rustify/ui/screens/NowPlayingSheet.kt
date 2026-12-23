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
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Equalizer
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.velkchor.rustify.core.Lyrics
import com.velkchor.rustify.core.PlayerState
import com.velkchor.rustify.core.Track
import com.velkchor.rustify.core.formatMs
import com.velkchor.rustify.ui.theme.EmeraldAccent
import com.velkchor.rustify.ui.theme.GlassBorder
import com.velkchor.rustify.ui.theme.GlassSurface
import com.velkchor.rustify.ui.theme.ObsidianBg
import com.velkchor.rustify.ui.theme.TextPrimary
import com.velkchor.rustify.ui.theme.TextSecondary
import com.velkchor.rustify.ui.theme.spotifyColorOrDefault

@Composable
fun NowPlayingSheet(
    playerState: PlayerState,
    lyrics: Lyrics?,
    lyricsLoading: Boolean,
    isLiked: Boolean,
    onClose: () -> Unit,
    onTogglePause: () -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
    onSeek: (Long) -> Unit,
    onVolumeChange: (Float) -> Unit,
    onToggleShuffle: () -> Unit,
    onCycleRepeat: () -> Unit,
    onToggleLike: (Track) -> Unit,
    onPlayUpcoming: (Int) -> Unit,
    onOpenEq: () -> Unit,
) {
    val track = playerState.nowPlaying
    val tint = spotifyColorOrDefault(track?.color, Color(0xFF1D3527))
    var subTab by remember { mutableIntStateOf(0) } // 0 = Player, 1 = Lyrics, 2 = Queue
    var draggingSeek by remember { mutableStateOf(false) }
    var seekFraction by remember { mutableFloatStateOf(0f) }

    val duration = (playerState.durationMs.takeIf { it > 0L } ?: track?.durationMs ?: 0L)
    val liveFraction = if (duration > 0L) {
        (playerState.positionMs.toFloat() / duration.toFloat()).coerceIn(0f, 1f)
    } else 0f

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(tint.copy(alpha = 0.65f), ObsidianBg, ObsidianBg)
                )
            )
            .padding(horizontal = 20.dp, vertical = 10.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onClose) {
                Icon(
                    Icons.Rounded.KeyboardArrowDown,
                    contentDescription = "Cerrar",
                    tint = TextPrimary,
                    modifier = Modifier.size(30.dp),
                )
            }
            Column(
                modifier = Modifier.weight(1f),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    text = "REPRODUCIENDO DESDE",
                    style = MaterialTheme.typography.labelSmall,
                    color = TextSecondary,
                    letterSpacing = 1.sp,
                )
                Text(
                    text = playerState.contextLabel.ifBlank { "Rustify" },
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.SemiBold,
                    color = TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            IconButton(onClick = {
                onClose()
                onOpenEq()
            }) {
                Icon(Icons.Rounded.Equalizer, contentDescription = "Ecualizador", tint = TextPrimary)
            }
        }

        TabRow(
            selectedTabIndex = subTab,
            containerColor = Color.Transparent,
            contentColor = EmeraldAccent,
            modifier = Modifier.padding(vertical = 4.dp),
        ) {
            Tab(selected = subTab == 0, onClick = { subTab = 0 }, text = { Text("Reproductor") })
            Tab(selected = subTab == 1, onClick = { subTab = 1 }, text = { Text("Letra") })
            Tab(selected = subTab == 2, onClick = { subTab = 2 }, text = { Text("Cola") })
        }

        when (subTab) {
            0 -> {
                Spacer(Modifier.height(14.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentAlignment = Alignment.Center,
                ) {
                    ArtworkImage(
                        url = track?.largeArtUrl ?: track?.artUrl,
                        contentDescription = track?.title,
                        modifier = Modifier
                            .fillMaxWidth(0.88f)
                            .aspectRatio(1f)
                            .border(1.dp, GlassBorder, RoundedCornerShape(22.dp)),
                        shape = RoundedCornerShape(22.dp),
                    )
                }
                Spacer(Modifier.height(18.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = track?.title ?: "Sin reproducción",
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold,
                            color = TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = track?.artistNames ?: "",
                            style = MaterialTheme.typography.bodyLarge,
                            color = TextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (playerState.formatLabel.isNotBlank()) {
                            Spacer(Modifier.height(4.dp))
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(Color.White.copy(alpha = 0.09f))
                                    .padding(horizontal = 8.dp, vertical = 2.dp),
                            ) {
                                Text(
                                    text = playerState.formatLabel,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = EmeraldAccent,
                                )
                            }
                        }
                    }
                    if (track != null) {
                        IconButton(onClick = { onToggleLike(track) }) {
                            Icon(
                                imageVector = if (isLiked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                                contentDescription = "Me gusta",
                                tint = if (isLiked) EmeraldAccent else TextPrimary,
                                modifier = Modifier.size(28.dp),
                            )
                        }
                    }
                }
                Spacer(Modifier.height(12.dp))
                Slider(
                    value = if (draggingSeek) seekFraction else liveFraction,
                    onValueChange = {
                        draggingSeek = true
                        seekFraction = it
                    },
                    onValueChangeFinished = {
                        if (duration > 0L) {
                            onSeek((seekFraction * duration).toLong())
                        }
                        draggingSeek = false
                    },
                    colors = SliderDefaults.colors(
                        thumbColor = TextPrimary,
                        activeTrackColor = EmeraldAccent,
                        inactiveTrackColor = Color.White.copy(alpha = 0.16f),
                    ),
                )
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    val displayedMs = if (draggingSeek) (seekFraction * duration).toLong() else playerState.positionMs
                    Text(formatMs(displayedMs), style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                    Text(formatMs(duration), style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                }
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(onClick = onToggleShuffle) {
                        Icon(
                            Icons.Rounded.Shuffle,
                            contentDescription = "Aleatorio",
                            tint = if (playerState.shuffle) EmeraldAccent else TextSecondary,
                        )
                    }
                    IconButton(onClick = onPrevious, modifier = Modifier.size(48.dp)) {
                        Icon(Icons.Rounded.SkipPrevious, contentDescription = "Anterior", tint = TextPrimary, modifier = Modifier.size(34.dp))
                    }
                    Box(
                        modifier = Modifier
                            .size(68.dp)
                            .clip(CircleShape)
                            .background(EmeraldAccent)
                            .clickable(onClick = onTogglePause),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (playerState.audioLoading) {
                            CircularProgressIndicator(
                                color = Color(0xFF06160B),
                                strokeWidth = 2.5.dp,
                                modifier = Modifier.size(28.dp),
                            )
                        } else {
                            Icon(
                                imageVector = if (playerState.isActivelyPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                contentDescription = "Play/Pausa",
                                tint = Color(0xFF06160B),
                                modifier = Modifier.size(38.dp),
                            )
                        }
                    }
                    IconButton(onClick = onNext, modifier = Modifier.size(48.dp)) {
                        Icon(Icons.Rounded.SkipNext, contentDescription = "Siguiente", tint = TextPrimary, modifier = Modifier.size(34.dp))
                    }
                    IconButton(onClick = onCycleRepeat) {
                        Icon(
                            imageVector = if (playerState.repeat == "track") Icons.Rounded.RepeatOne else Icons.Rounded.Repeat,
                            contentDescription = "Repetir",
                            tint = if (playerState.repeat != "off") EmeraldAccent else TextSecondary,
                        )
                    }
                }
                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Rounded.VolumeUp, contentDescription = null, tint = TextSecondary, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(8.dp))
                    Slider(
                        value = playerState.volume.coerceIn(0f, 1f),
                        onValueChange = onVolumeChange,
                        modifier = Modifier.weight(1f),
                        colors = SliderDefaults.colors(
                            thumbColor = TextPrimary,
                            activeTrackColor = TextPrimary,
                            inactiveTrackColor = Color.White.copy(alpha = 0.16f),
                        ),
                    )
                }
                Spacer(Modifier.height(12.dp))
            }
            1 -> {
                LyricsView(
                    lyrics = lyrics,
                    loading = lyricsLoading,
                    positionMs = playerState.positionMs,
                    onSeek = onSeek,
                    modifier = Modifier.weight(1f),
                )
            }
            2 -> {
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(vertical = 8.dp),
                ) {
                    if (playerState.upcoming.isEmpty()) {
                        item {
                            Text(
                                text = "La cola está vacía",
                                color = TextSecondary,
                                textAlign = TextAlign.Center,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(48.dp),
                            )
                        }
                    } else {
                        itemsIndexed(playerState.upcoming) { idx, item ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable { onPlayUpcoming(idx) }
                                    .padding(vertical = 8.dp, horizontal = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                ArtworkImage(
                                    url = item.track.artUrl,
                                    contentDescription = item.track.title,
                                    modifier = Modifier.size(46.dp),
                                    shape = RoundedCornerShape(8.dp),
                                )
                                Spacer(Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = item.track.title,
                                        color = TextPrimary,
                                        fontWeight = FontWeight.Medium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = "${item.track.artistNames} · ${sourceLabel(item.source)}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = if (item.source == "queue") EmeraldAccent else TextSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                Text(
                                    text = formatMs(item.track.durationMs),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = TextSecondary,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LyricsView(
    lyrics: Lyrics?,
    loading: Boolean,
    positionMs: Long,
    onSeek: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    val listState = rememberLazyListState()
    val activeIndex = remember(lyrics, positionMs) {
        if (lyrics == null || !lyrics.isSynced) -1
        else lyrics.lines.indexOfLast { it.startMs <= positionMs }
    }

    LaunchedEffect(activeIndex) {
        if (activeIndex >= 0) {
            runCatching { listState.animateScrollToItem((activeIndex - 2).coerceAtLeast(0)) }
        }
    }

    Box(modifier = modifier.fillMaxWidth()) {
        when {
            loading -> {
                CircularProgressIndicator(
                    color = EmeraldAccent,
                    modifier = Modifier.align(Alignment.Center),
                )
            }
            lyrics == null || lyrics.lines.isEmpty() -> {
                Text(
                    text = "Letra no disponible para esta canción",
                    color = TextSecondary,
                    modifier = Modifier.align(Alignment.Center),
                )
            }
            else -> {
                LazyColumn(
                    state = listState,
                    contentPadding = PaddingValues(vertical = 24.dp),
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(RoundedCornerShape(16.dp))
                        .background(GlassSurface.copy(alpha = 0.45f))
                        .padding(horizontal = 16.dp),
                ) {
                    itemsIndexed(lyrics.lines) { idx, line ->
                        val isActive = idx == activeIndex
                        Text(
                            text = line.words.ifBlank { "♪" },
                            fontSize = if (isActive) 22.sp else 18.sp,
                            fontWeight = if (isActive) FontWeight.Bold else FontWeight.Medium,
                            color = when {
                                isActive -> EmeraldAccent
                                !lyrics.isSynced -> TextPrimary
                                idx < activeIndex -> TextPrimary.copy(alpha = 0.65f)
                                else -> TextSecondary.copy(alpha = 0.72f)
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable(enabled = lyrics.isSynced) { onSeek(line.startMs) }
                                .padding(vertical = 10.dp),
                        )
                    }
                    if (!lyrics.provider.isNullOrBlank()) {
                        item {
                            Text(
                                text = "Proveedor: ${lyrics.provider}",
                                style = MaterialTheme.typography.labelSmall,
                                color = TextSecondary.copy(alpha = 0.6f),
                                modifier = Modifier.padding(top = 18.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun sourceLabel(source: String): String = when (source) {
    "queue" -> "En cola"
    "autoplay" -> "Autoplay"
    else -> "Lista"
}
