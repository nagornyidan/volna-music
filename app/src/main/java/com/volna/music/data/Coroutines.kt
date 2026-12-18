package com.volna.music.data

import kotlinx.coroutines.CancellationException

/** Like runCatching, but never swallows coroutine cancellation. */
suspend fun <T> runCatchingCancellable(block: suspend () -> T): Result<T> = try {
    Result.success(block())
} catch (e: CancellationException) {
    throw e
} catch (t: Throwable) {
    Result.failure(t)
}
