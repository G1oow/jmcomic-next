package com.par9uet.jm.store

import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow

class ToastManager {
    private val _message = MutableSharedFlow<String>(
        extraBufferCapacity = 16,
        onBufferOverflow = BufferOverflow.DROP_OLDEST,
    )
    val message = _message.asSharedFlow()

    fun showAsync(text: String) {
        val normalized = text.trim()
        if (normalized.isEmpty()) return
        _message.tryEmit(normalized)
    }
}