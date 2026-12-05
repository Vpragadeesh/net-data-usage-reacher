package com.example.netdatausage.engine

import android.util.Log
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL
import java.util.Collections
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.Semaphore
import java.util.concurrent.ThreadFactory
import java.util.concurrent.TimeUnit

data class ValidatedSource(
    val url: String,
    val label: String,
    val length: Long?,
)

object SourceCatalog {
    const val USER_AGENT =
        "Mozilla/5.0 (Linux; Android 15) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"
    private const val TAG = "SourceCatalog"

    @Volatile
    var rateLimitedUrls: Set<String> = emptySet()
        private set

    // Regional Anycast/CDN + speedtest endpoints. Prefer distinct hosts so validation
    // runs in parallel and fast CDNs saturate 4G/5G links.
    val DEFAULT_URLS = listOf(
        "https://speed.cloudflare.com/__down?bytes=100000000",
        "https://bom-in-ping.vultr.com/vultr.com.1000MB.bin",
        "https://sgp-ping.vultr.com/vultr.com.1000MB.bin",
        "https://proof.ovh.net/files/1Gb.dat",
        "http://speedtest.belwue.net/100M",
    )

    fun applyHeaders(connection: HttpURLConnection, url: String) {
        connection.setRequestProperty("User-Agent", USER_AGENT)
        connection.setRequestProperty("Accept-Encoding", "identity")
        val host = runCatching { URI(url).host }.getOrNull()
        if (host == "speed.cloudflare.com") {
            connection.setRequestProperty("Referer", "https://speed.cloudflare.com/")
            connection.setRequestProperty("Origin", "https://speed.cloudflare.com")
        }
    }

    fun label(url: String): String = runCatching {
        val uri = URI(url)
        val host = uri.host ?: url
        val file = uri.path?.substringAfterLast('/')?.takeIf { it.isNotBlank() }
        if (file != null) "$host/$file" else host
    }.getOrDefault(url)

    fun validate(urls: List<String> = DEFAULT_URLS): List<ValidatedSource> {
        val started = System.currentTimeMillis()
        val found = Collections.synchronizedList(mutableListOf<ValidatedSource>())
        val rateLimited = Collections.synchronizedSet(mutableSetOf<String>())
        val hostLocks = ConcurrentHashMap<String, Semaphore>()
        val latch = CountDownLatch(urls.size)
        val threads = ThreadFactory { runnable ->
            Thread(runnable, "source-check").apply { isDaemon = true }
        }
        val executor = Executors.newFixedThreadPool(urls.size.coerceIn(1, 8), threads)

        urls.forEach { url ->
            executor.execute {
                val host = runCatching { URI(url).host ?: url }.getOrDefault(url)
                val lock = hostLocks.computeIfAbsent(host) { Semaphore(1) }
                try {
                    lock.acquire()
                    try {
                        val result = checkSource(url)
                        result.source?.let { found.add(it) }
                        if (result.rateLimited) rateLimited.add(url)
                    } finally {
                        lock.release()
                    }
                } catch (e: Exception) {
                    Log.d(TAG, "check failed $url: ${e.message}")
                } finally {
                    latch.countDown()
                }
            }
        }

        latch.await(30, TimeUnit.SECONDS)
        executor.shutdown()

        val result = found.toList()
        rateLimitedUrls = rateLimited.toSet()
        Log.d(
            TAG,
            "validated ${result.size}/${urls.size} sources in ${System.currentTimeMillis() - started}ms; " +
                "rate-limited=${rateLimitedUrls.map { label(it) }}; ok=${result.map { label(it.url) }}",
        )
        return result
    }

    private fun checkSource(url: String, allowDnsRetry: Boolean = true): SourceCheckResult {
        var connection: HttpURLConnection? = null
        try {
            var code = -1
            var length: Long? = null
            val headOutcome = runCatching {
                val headConn = (URL(url).openConnection() as HttpURLConnection).also { connection = it }
                headConn.connectTimeout = 4500
                headConn.readTimeout = 4500
                headConn.instanceFollowRedirects = true
                applyHeaders(headConn, url)
                headConn.requestMethod = "HEAD"
                val headCode = headConn.responseCode
                val headLen = headConn.getHeaderFieldLong("Content-Length", -1L).takeIf { it > 0 }
                headConn.disconnect()
                headCode to headLen
            }
            if (headOutcome.isSuccess) {
                val (headCode, headLen) = headOutcome.getOrThrow()
                if (headCode == 429) {
                    Log.d(TAG, "check $url HEAD 429 (rate limited)")
                    return SourceCheckResult(null, true)
                }
                if (headCode in 200..299) {
                    code = headCode
                    length = headLen
                } else {
                    Log.d(TAG, "check $url HEAD $headCode; trying GET range")
                }
            } else {
                val err = headOutcome.exceptionOrNull()
                if (err is java.net.UnknownHostException) throw err
                Log.d(TAG, "check $url HEAD failed (${err?.message}); trying GET range")
                runCatching { connection?.disconnect() }
            }

            if (code !in 200..299) {
                val retry = (URL(url).openConnection() as HttpURLConnection).also { connection = it }
                retry.connectTimeout = 4500
                retry.readTimeout = 4500
                retry.instanceFollowRedirects = true
                applyHeaders(retry, url)
                retry.setRequestProperty("Range", "bytes=0-0")
                code = retry.responseCode
                val contentRange = retry.getHeaderField("Content-Range")
                length = contentRange?.substringAfter('/')?.toLongOrNull()
                    ?: if (code == 200) {
                        retry.getHeaderFieldLong("Content-Length", -1L).takeIf { it > 0 }
                    } else null
                retry.disconnect()
            }

            if (code == 429) {
                Log.d(TAG, "check $url GET 429 (rate limited)")
                return SourceCheckResult(null, true)
            }
            Log.d(TAG, "check $url -> $code (len=$length)")
            return if (code in 200..299) {
                SourceCheckResult(ValidatedSource(url, label(url), length), false)
            } else {
                Log.d(TAG, "check $url rejected with $code")
                SourceCheckResult(null, false)
            }
        } catch (e: java.net.UnknownHostException) {
            runCatching { connection?.disconnect() }
            if (allowDnsRetry) {
                Log.d(TAG, "check DNS retry $url: ${e.message}")
                runCatching { Thread.sleep(350) }
                return checkSource(url, allowDnsRetry = false)
            }
            Log.d(TAG, "check error $url: ${e.message}")
            return SourceCheckResult(null, false)
        } catch (e: Exception) {
            Log.d(TAG, "check error $url: ${e.message}")
            runCatching { connection?.disconnect() }
            return SourceCheckResult(null, false)
        }
    }

    private data class SourceCheckResult(
        val source: ValidatedSource?,
        val rateLimited: Boolean,
    )
}
