package com.halo.player.domain.model

enum class OverlayDisplayMode(val label: String, val description: String) {
    ORIGIN_ISLAND(
        label = "Đảo Origin",
        description = "Viên thuốc trên đỉnh màn hình"
    ),
    BUBBLE(
        label = "Bong bóng nổi",
        description = "Nút tròn kéo thả tự do"
    )
}
