package com.example.netdatausage

import com.example.netdatausage.engine.SessionSnapshot
import com.example.netdatausage.engine.SourceStatus
import com.example.netdatausage.engine.ValidatedSource
import kotlinx.coroutines.flow.MutableStateFlow

object SessionStore {
    val state = MutableStateFlow(SessionSnapshot())
    val historyVersion = MutableStateFlow(0)
    val activeSessionId = MutableStateFlow(-1L)
    val speedHistory = MutableStateFlow<List<Double>>(emptyList())
    val sourceStatus = MutableStateFlow<List<SourceStatus>>(emptyList())
    val sourceChecking = MutableStateFlow(false)
    val lastSourceCheck = MutableStateFlow(0L)
    val validatedSources = MutableStateFlow<List<ValidatedSource>>(emptyList())
}
