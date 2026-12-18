package com.iamasaw.privacy.core.data.repository

import kotlinx.coroutines.sync.Mutex
import javax.inject.Inject
import javax.inject.Singleton

/** Serializes read-receipt setting changes with queue writes and sends. */
@Singleton
internal class ReadReceiptGate
    @Inject
    constructor() {
        val mutex = Mutex()
    }
