package com.bilimusic.player.ui.screens

import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.bilimusic.player.ui.AppViewModel
import com.bilimusic.player.ui.EmptyState
import com.bilimusic.player.ui.GlassCard
import com.bilimusic.player.ui.GlassFilterChip
import com.bilimusic.player.ui.HomeUiState
import com.bilimusic.player.ui.LoadingRow
import com.bilimusic.player.ui.SectionTitle
import com.bilimusic.player.ui.SongListCard
import com.bilimusic.player.ui.TrackRow
import coil.compose.AsyncImage

@Composable
fun HomeScreen(
    vm: AppViewModel,
    home: HomeUiState,
    favorites: Set<String>,
    quote: String,
    quoteFrom: String,
    homeTab: Int
) {
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 6.dp, bottom = 176.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("哔哩音乐", style = MaterialTheme.typography.headlineMedium, color = com.bilimusic.player.ui.theme.AccentPurple)
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "把 B 站公开视频合集听成歌单",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(onClick = { vm.refreshHome() }) {
                    Icon(
                        Icons.Rounded.Refresh,
                        contentDescription = "刷新",
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
        }

        if (quote.isNotBlank()) {
            item {
                GlassCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 12.dp),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                    onClick = { vm.refreshQuote() }
                ) {
                    Column {
                        Text(
                            text = "「$quote」",
                            style = MaterialTheme.typography.bodyMedium,
                            maxLines = 2,
                            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "— ${quoteFrom.ifBlank { "一言" }} · 点击换一句",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        if (home.data.recent.isNotEmpty()) {
            item {
                val last = home.data.recent.first()
                GlassCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 12.dp),
                    onClick = { vm.openVideoOrPlay(home.data.recent, 0) }
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        AsyncImage(
                            model = last.cover,
                            contentDescription = null,
                            modifier = Modifier
                                .size(56.dp)
                                .clip(RoundedCornerShape(16.dp))
                        )
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                "继续播放",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.secondary
                            )
                            Text(
                                last.title,
                                style = MaterialTheme.typography.bodyLarge,
                                maxLines = 1,
                                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                            )
                            Text(
                                last.owner,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1
                            )
                        }
                        Text(
                            "▶",
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
        }

        if (home.loading) {
            item { LoadingRow("正在拉取推荐…") }
        }

        if (home.error != null) {
            item {
                EmptyState(text = home.error, action = "重试", onAction = { vm.refreshHome() })
            }
        }

        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                GlassFilterChip(homeTab == 0, { vm.setHomeTab(0) }, "推荐歌单")
                GlassFilterChip(homeTab == 1, { vm.setHomeTab(1) }, "最近播放")
            }
        }

        if (homeTab == 0) {
            if (home.data.playlists.isNotEmpty()) {
                item {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        items(home.data.playlists) { list ->
                            SongListCard(list = list, onClick = { vm.openList(list.id, list.title) })
                        }
                    }
                }
            }
        } else {
            if (home.data.recent.isNotEmpty()) {
                item { SectionTitle("最近播放", "清空", { vm.clearRecent() }) }
                itemsIndexed(home.data.recent) { index, track ->
                    TrackRow(
                        track = track,
                        index = index + 1,
                        isFavorite = track.bvid in favorites,
                        onClick = { vm.openVideoOrPlay(home.data.recent, index) },
                        onFavorite = { vm.toggleFavorite(track) }
                    )
                }
            } else {
                item { EmptyState(text = "还没有最近播放") }
            }
        }

        if (home.data.hot.isNotEmpty()) {
            item { SectionTitle("热门 MV") }
            itemsIndexed(home.data.hot) { index, track ->
                TrackRow(
                    track = track,
                    index = index + 1,
                    isFavorite = track.bvid in favorites,
                    onClick = { vm.openVideoOrPlay(home.data.hot, index) },
                    onFavorite = { vm.toggleFavorite(track) }
                )
            }
        }

        if (!home.loading && home.error == null && home.data.hot.isEmpty()) {
            item { EmptyState("暂时没有内容，点右上角刷新试试") }
        }
    }
}
