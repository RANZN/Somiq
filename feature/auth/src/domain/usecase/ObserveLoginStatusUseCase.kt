package com.ranjan.somiq.auth.domain.usecase

import com.ranjan.somiq.auth.domain.repository.AuthRepository
import kotlinx.coroutines.flow.Flow

class ObserveLoginStatusUseCase(
    private val authRepository: AuthRepository,
) {
    operator fun invoke(): Flow<Boolean> = authRepository.observeLoginStatus()
}
