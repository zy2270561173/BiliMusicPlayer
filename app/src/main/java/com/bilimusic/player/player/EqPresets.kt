package com.bilimusic.player.player

/** 调音预设：5 段 EQ（mB）+ 低音强度 + 响度增益（mB） */
data class EqPreset(
    val id: String,
    val label: String,
    val bands: IntArray,
    val bass: Int,
    val loudness: Int,
)

object EqPresets {

    val all = listOf(
        EqPreset("flat", "默认", intArrayOf(0, 0, 0, 0, 0), 0, 0),
        EqPreset("pop", "流行", intArrayOf(-100, 200, 400, 200, -100), 300, 200),
        EqPreset("rock", "摇滚", intArrayOf(500, 300, -100, 300, 500), 500, 300),
        EqPreset("vocal", "人声", intArrayOf(-200, 200, 600, 300, -100), 100, 300),
        EqPreset("bass", "低音", intArrayOf(600, 400, 0, -100, 0), 800, 200),
        EqPreset("night", "夜间", intArrayOf(-300, -100, 200, 0, -200), 0, 600),
        EqPreset("custom", "自定义", intArrayOf(0, 0, 0, 0, 0), 0, 0),
    )

    fun byId(id: String): EqPreset = all.firstOrNull { it.id == id } ?: all.first()
}
