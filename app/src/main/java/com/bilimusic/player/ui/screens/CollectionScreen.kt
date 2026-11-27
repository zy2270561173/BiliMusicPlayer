package com.bilimusic.player.ui.screens

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.bilimusic.player.ui.AppViewModel
import com.bilimusic.player.ui.CollectionUiState
import com.bilimusic.player.ui.EmptyState
import com.bilimusic.player.ui.LoadingRow
import com.bilimusic.player.ui.TrackRow

@Composable
fun CollectionScreen(vm: AppViewModel, collection: CollectionUiState, favorites: Set<String>) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = { vm.back() }) {
                Icon(Icons.Rounded.ArrowBack, contentDescription = "返回")
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = collection.title.ifBlank { "歌单" },
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1
                )
                if (!collection.loading && collection.tracks.isNotEmpty()) {
                    Text(
                        text = "${collection.tracks.size} 首",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            if (collection.tracks.isNotEmpty()) {
                TextButton(onClick = { vm.playCollection(0) }) {
                    Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(2.dp))
                    Text("播放全部", style = MaterialTheme.typography.labelSmall)
                }
            }
        }

        when {
            collection.loading -> LoadingRow("加载曲目…")
            collection.error != null -> EmptyState(collection.error, "重试", { vm.retryCollection() })
            collection.tracks.isEmpty() -> EmptyState("这个歌单还没有内容")
            else -> LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 4.dp, bottom = 176.dp)
            ) {
                item {
                    val settings = vm.currentSettings()
                    if (settings.lastPlayListId == collection.listId &&
                        settings.lastPlayTrackTitle.isNotBlank() &&
                        settings.lastPlayIndex in collection.tracks.indices
                    ) {
                        val resumeIndex = settings.lastPlayIndex
                        com.bilimusic.player.ui.GlassCard(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 8.dp),
                            onClick = { vm.playCollection(resumeIndex) }
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        "继续上次播放",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.secondary
                                    )
                                    Text(
                                        "第 ${resumeIndex + 1} 首 · ${settings.lastPlayTrackTitle}",
                                        style = MaterialTheme.typography.bodyLarge,
                                        maxLines = 1,
                                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                                    )
                                    Text(
                                        "停在 ${com.bilimusic.player.util.fmtDuration((settings.lastPlayPositionMs / 1000).toInt())}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Icon(
                                    Icons.Rounded.PlayArrow,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }
                }
                itemsIndexed(collection.tracks) { index, track ->
                    TrackRow(
                        track = track,
                        index = index + 1,
                        isFavorite = track.bvid in favorites,
                        onClick = { vm.playCollection(index) },
                        onFavorite = { vm.toggleFavorite(track) },
                        showBadge = !collection.listId.startsWith("video:")
                    )
                }
                item { Spacer(Modifier.height(24.dp)) }
            }
        }
    }
}
