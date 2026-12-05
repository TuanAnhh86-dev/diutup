package com.halo.player.playback.service

object PlayItNotificationHelper {

    fun formatTitle(title: String?): String = (if (title.isNullOrBlank()) "Play It" else title).uppercase()

    fun formatArtist(artist: String?): String = artist ?: "Sẵn sàng phát nhạc"

    fun cleanDisplayTitle(raw: String?): String {
        if (raw.isNullOrBlank()) return "Play It"
        var title = raw.trim()

        val bracketRegex = Regex("\\[.*?(official|mv|video|audio|lyrics|4k|hd|remix|full).*?\\]", RegexOption.IGNORE_CASE)
        title = bracketRegex.replace(title, "")

        val parenRegex = Regex("\\((official music video|official video|official audio|lyric video|official visualizer|mv chính thức|video ca khúc).*?\\)", RegexOption.IGNORE_CASE)
        title = parenRegex.replace(title, "")

        val pipeRegex = Regex("\\|\\s*(official|mv|video|audio|lyrics|4k|hd).*$", RegexOption.IGNORE_CASE)
        title = pipeRegex.replace(title, "")

        val trailingPunct = Regex("\\s+[-|/]\\s*$")
        title = trailingPunct.replace(title, "")

        val clean = title.replace(Regex("\\s+"), " ").trim()
        return if (clean.length > 1) clean else raw.trim()
    }
}
