package com.example.util

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.atomic.AtomicLong

enum class AppToastType {
    SUCCESS,
    ERROR,
    INFO
}

data class AppToastMessage(
    val id: Long,
    val message: String,
    val type: AppToastType = AppToastType.INFO,
    val durationMs: Long = AppToastManager.SHORT_DURATION_MS
)

/**
 * Centralized in-app floating toast controller.
 * Replaces bottom OS Toast calls so notifications float cleanly above AdmobBanner
 * without overlapping ad boundaries or causing accidental clicks.
 */
object AppToastManager {
    const val SHORT_DURATION_MS = 2400L
    const val LONG_DURATION_MS = 3800L

    private val nextId = AtomicLong(0L)
    private val _currentToast = MutableStateFlow<AppToastMessage?>(null)
    val currentToast: StateFlow<AppToastMessage?> = _currentToast.asStateFlow()

    fun show(
        message: String,
        type: AppToastType = AppToastType.INFO,
        isLong: Boolean = false
    ) {
        val clean = message.trim()
        if (clean.isEmpty()) return
        val duration = if (isLong) LONG_DURATION_MS else SHORT_DURATION_MS
        _currentToast.value = AppToastMessage(
            id = nextId.incrementAndGet(),
            message = clean,
            type = type,
            durationMs = duration
        )
    }

    fun showSuccess(message: String, isLong: Boolean = false) {
        show(message = message, type = AppToastType.SUCCESS, isLong = isLong)
    }

    fun showError(message: String, isLong: Boolean = false) {
        show(message = message, type = AppToastType.ERROR, isLong = isLong)
    }

    fun showInfo(message: String, isLong: Boolean = false) {
        show(message = message, type = AppToastType.INFO, isLong = isLong)
    }

    fun dismiss(id: Long? = null) {
        val current = _currentToast.value ?: return
        if (id == null || current.id == id) {
            _currentToast.value = null
        }
    }
}
