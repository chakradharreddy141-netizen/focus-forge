package com.focusforge.util

import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flow
import java.time.LocalDate
import java.time.ZoneId

/**
 * Emits the current calendar date and rolls over automatically across midnight
 * without waiting for process restart.
 */
fun currentDateFlow(
    zoneId: ZoneId = ZoneId.systemDefault(),
    pollIntervalMs: Long = 30_000L
): Flow<LocalDate> = flow {
    while (true) {
        emit(LocalDate.now(zoneId))
        delay(pollIntervalMs)
    }
}.distinctUntilChanged()
