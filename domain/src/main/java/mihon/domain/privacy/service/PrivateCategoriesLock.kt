package mihon.domain.privacy.service

import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes

/** Whether private categories are open. Only kept in memory, so they are closed after the app was killed. */
@Inject
@SingleIn(AppScope::class)
class PrivateCategoriesLock {
    private val _isUnlocked = MutableStateFlow(false)
    val isUnlocked: StateFlow<Boolean> = _isUnlocked.asStateFlow()

    /** Only call this after the user has confirmed who they are. */
    fun unlock() {
        _isUnlocked.value = true
    }

    fun lock() {
        _isUnlocked.value = false
    }

    private var expectsReturn = false
    private var leftAt: Duration? = null

    /** Call this before opening another app for something this one waits for, like picking an image. */
    fun expectReturn() {
        expectsReturn = true
    }

    /** [now] is a time that also passes while the device sleeps. */
    fun onAppHidden(now: Duration) {
        if (expectsReturn) leftAt = now else lock()
        expectsReturn = false
    }

    fun onAppShown(now: Duration) {
        val away = leftAt?.let { now - it }
        if (away != null && away > MAX_TIME_AWAY) lock()
        leftAt = null
        expectsReturn = false
    }
}

private val MAX_TIME_AWAY = 2.minutes
