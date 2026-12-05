package com.halo.player.domain.model

enum class AudioQuality(val label: String, val targetKbps: Int) {
    ULTRA_LIGHT("Siêu nhẹ (Opus 48–64kbps)", 64),
    MEDIUM_128K("Chuẩn (128kbps)", 128),
    HIGH_BEST("Cao nhất", Int.MAX_VALUE)
}
