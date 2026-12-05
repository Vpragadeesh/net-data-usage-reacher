package com.example.netdatausage.engine

import android.content.Context
import com.example.netdatausage.SessionStore
import com.example.netdatausage.data.Preferences
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

object SourceHealth {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    fun refresh(context: Context) {
        val appContext = context.applicationContext
        SessionStore.sourceChecking.value = true
        scope.launch {
            val prefs = Preferences.current()
            val urls = (SourceCatalog.DEFAULT_URLS + prefs.customSources)
                .distinct()
                .filterNot { prefs.disabledSources.contains(it) }
            val found = SourceCatalog.validate(urls)
            val foundUrls = found.map { it.url }.toSet()
            val statuses = urls.map { url ->
                SourceStatus(
                    label = SourceCatalog.label(url),
                    state = when {
                        foundUrls.contains(url) -> SourceState.OK
                        SourceCatalog.rateLimitedUrls.contains(url) -> SourceState.RATE_LIMITED
                        else -> SourceState.OFFLINE
                    },
                    threads = 0,
                )
            }
            withContext(Dispatchers.Main) {
                SessionStore.validatedSources.value = found
                SessionStore.sourceStatus.value = statuses
                SessionStore.lastSourceCheck.value = System.currentTimeMillis()
                SessionStore.sourceChecking.value = false
            }
        }
    }
}
