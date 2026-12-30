package com.anmol.voyage.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.withFrameNanos
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/** Calls back once a frame for as long as there is something left to move — iOS's `FrameClock`. */
internal class FrameClock(private val scope: CoroutineScope) {
    private var job: Job? = null
    private var onFrame: (seconds: Float) -> Boolean = { false }

    /** Runs until [onFrame] returns false. Starting again only swaps what is called. */
    fun run(onFrame: (seconds: Float) -> Boolean) {
        this.onFrame = onFrame
        if (job?.isActive == true) return
        job = scope.launch {
            var last = withFrameNanos { it }
            do {
                val now = withFrameNanos { it }
                val seconds = ((now - last) / 1e9f).coerceAtMost(0.1f)
                last = now
            } while (this@FrameClock.onFrame(seconds))
        }
    }

    fun stop() {
        job?.cancel()
        job = null
    }
}

@Composable
internal fun rememberFrameClock(): FrameClock {
    val scope = rememberCoroutineScope()
    return remember(scope) { FrameClock(scope) }
}
