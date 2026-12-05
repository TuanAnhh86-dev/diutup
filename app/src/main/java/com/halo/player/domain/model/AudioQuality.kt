package com.halo.player.domain.model

enum class AudioQuality(val label: String, val targetKbps: Int) {
    LOW_64K("Siêu nhẹ (64kbps)", 64),
    MEDIUM_128K("Chuẩn (128kbps)", 128),
    HIGH_BEST("Cao nhất", Int.MAX_VALUE)
}
