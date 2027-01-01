package com.cyberbits.defcon.pipeline

import com.cyberbits.defcon.model.FeedSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.util.concurrent.TimeUnit

/** Upper bound on what we buffer from a feed; the largest live feed is ~3 MB. */
private const val MAX_BODY_BYTES = 16L * 1024 * 1024

open class FeedFetcher(
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        // Never follow an https → http downgrade: API 26–27 would accept the cleartext hop.
        .followSslRedirects(false)
        .build(),
) {
    data class FetchResult(val source: FeedSource, val body: String?, val error: Throwable?)

    open suspend fun fetch(source: FeedSource): FetchResult = withContext(Dispatchers.IO) {
        try {
            val req = Request.Builder()
                .url(source.feedUrl)
                .header("User-Agent", "CyberbitsDefcon/1.0 (Android)")
                .header("Accept", "application/rss+xml, application/atom+xml, application/json;q=0.9, */*;q=0.1")
                .build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use FetchResult(source, null, IOException("HTTP ${resp.code}"))
                // Bodies are third-party input: buffer at most the cap, never the whole stream.
                val body = resp.peekBody(MAX_BODY_BYTES + 1)
                if (body.contentLength() > MAX_BODY_BYTES) {
                    FetchResult(source, null, IOException("body exceeds $MAX_BODY_BYTES bytes"))
                } else {
                    FetchResult(source, body.string(), null)
                }
            }
        } catch (e: Exception) {
            FetchResult(source, null, e)
        }
    }
}
