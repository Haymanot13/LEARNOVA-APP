package com.example.focus

import kotlinx.coroutines.sync.Mutex

internal object FocusTimerTransitionLock {
    val mutex = Mutex()
}
