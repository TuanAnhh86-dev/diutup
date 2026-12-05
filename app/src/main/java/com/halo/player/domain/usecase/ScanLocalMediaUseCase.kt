package com.halo.player.domain.usecase

import com.halo.player.common.result.Resource
import com.halo.player.domain.model.Track
import com.halo.player.domain.repository.AudioRepository
import javax.inject.Inject

class ScanLocalMediaUseCase @Inject constructor(
    private val audioRepository: AudioRepository
) {
    suspend operator fun invoke(): Resource<List<Track>> {
        return audioRepository.scanLocalMedia()
    }
}
