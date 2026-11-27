package com.bilimusic.player.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.bilimusic.player.ui.theme.BiliBlue
import com.bilimusic.player.ui.theme.BiliPink
import com.bilimusic.player.ui.theme.TextSecondary

private data class TabItem(val screen: Screen, val label: String, val icon: ImageVector)

@Composable
fun FloatingTabBar(current: Screen, onSelect: (Screen) -> Unit) {
    val tabs = listOf(
        TabItem(Screen.Home, "首页", Icons.Rounded.Home),
        TabItem(Screen.Search, "搜索", Icons.Rounded.Search),
        TabItem(Screen.Library, "我的", Icons.Rounded.LibraryMusic)
    )
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 52.dp, vertical = 12.dp)
    ) {
        GlassCard(modifier = Modifier.fillMaxWidth(), corner = 30, contentPadding = PaddingValues(6.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                tabs.forEach { tab ->
                    val selected = current == tab.screen
                    Column(
                        modifier = Modifier
                            .clip(RoundedCornerShape(28.dp))
                            .then(
                                if (selected) {
                                    Modifier.background(
                                        Brush.linearGradient(
                                            listOf(BiliBlue.copy(alpha = 0.55f), BiliPink.copy(alpha = 0.45f))
                                        )
                                    )
                                } else Modifier
                            )
                            .clickable { onSelect(tab.screen) }
                            .padding(horizontal = 18.dp, vertical = 8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(
                            imageVector = tab.icon,
                            contentDescription = tab.label,
                            tint = if (selected) Color.White else TextSecondary,
                            modifier = Modifier.size(21.dp)
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = tab.label,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (selected) Color.White else TextSecondary
                        )
                    }
                }
            }
        }
    }
}
