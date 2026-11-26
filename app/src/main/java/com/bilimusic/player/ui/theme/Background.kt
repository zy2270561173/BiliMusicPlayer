package com.bilimusic.player.ui.theme

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.bilimusic.player.R
import java.io.File

/**
 * 背景层：支持主题渐变 / 本地图片 / Bing / 随机壁纸，可调模糊与暗化。
 */
@Composable
fun AnimeNightBackground(
    imagePath: String? = null,
    blurDp: Int = 18,
    dimPercent: Int = 35,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit
) {
    val palette = LocalPalette.current
    val context = androidx.compose.ui.platform.LocalContext.current
    val file = remember(imagePath) { imagePath?.takeIf { it.isNotBlank() }?.let { File(it) } }
    val hasImage = file != null && file.exists() && file.length() > 0
    val model = remember(file?.absolutePath, file?.lastModified()) {
        file?.let {
            coil.request.ImageRequest.Builder(context)
                .data(it)
                .memoryCacheKey("bg-${it.absolutePath}-${it.lastModified()}")
                .diskCacheKey("bg-${it.absolutePath}-${it.lastModified()}")
                .build()
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
        if (hasImage && model != null) {
            AsyncImage(
                model = model,
                contentDescription = null,
                modifier = Modifier
                    .fillMaxSize()
                    .blur(blurDp.dp),
                contentScale = ContentScale.Crop
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = dimPercent / 100f))
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            listOf(
                                palette.bgTop.copy(alpha = 0.18f),
                                palette.bgDeep.copy(alpha = 0.72f)
                            )
                        )
                    )
            )
        } else {
            Canvas(modifier = Modifier.fillMaxSize()) {
                drawRect(
                    Brush.radialGradient(
                        colors = listOf(palette.bgTop, palette.bgMid, palette.bgDeep),
                        center = Offset(size.width * 0.30f, size.height * 0.12f),
                        radius = size.maxDimension * 1.05f
                    )
                )
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(palette.accent.copy(alpha = 0.30f), Color.Transparent),
                        center = Offset(size.width * 0.12f, size.height * 0.92f),
                        radius = size.width * 0.8f
                    ),
                    radius = size.width * 0.8f,
                    center = Offset(size.width * 0.12f, size.height * 0.92f)
                )
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(palette.ice.copy(alpha = 0.20f), Color.Transparent),
                        center = Offset(size.width * 0.92f, size.height * 0.10f),
                        radius = size.width * 0.6f
                    ),
                    radius = size.width * 0.6f,
                    center = Offset(size.width * 0.92f, size.height * 0.10f)
                )
                val stars = floatArrayOf(
                    0.08f, 0.06f, 0.22f, 0.12f, 0.37f, 0.05f, 0.55f, 0.09f, 0.71f, 0.04f,
                    0.83f, 0.15f, 0.94f, 0.06f, 0.12f, 0.24f, 0.47f, 0.18f, 0.66f, 0.22f,
                    0.88f, 0.29f, 0.05f, 0.38f, 0.29f, 0.33f, 0.59f, 0.36f, 0.78f, 0.42f
                )
                var i = 0
                while (i < stars.size - 1) {
                    drawCircle(
                        color = Color.White.copy(alpha = if (i % 4 == 0) 0.30f else 0.16f),
                        radius = if (i % 6 == 0) 1.8f else 1.1f,
                        center = Offset(size.width * stars[i], size.height * stars[i + 1])
                    )
                    i += 2
                }
            }
            Image(
                painter = painterResource(R.drawable.bg_silhouette),
                contentDescription = null,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .fillMaxWidth(0.62f)
                    .offset(x = 40.dp, y = (-20).dp)
                    .alpha(0.14f)
                    .blur(30.dp)
            )
            Image(
                painter = painterResource(R.drawable.bg_silhouette),
                contentDescription = null,
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .fillMaxWidth(0.85f)
                    .offset(x = (-120).dp, y = 90.dp)
                    .alpha(0.07f)
                    .blur(42.dp)
            )
        }

        content()
    }
}
