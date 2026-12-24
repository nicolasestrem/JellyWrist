package com.example.jellywrist.data.net

import okhttp3.Interceptor
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody

/**
 * Reads the whole response body on OkHttp's own thread, before the caller resumes.
 *
 * The Jellyfin SDK awaits the response headers, then reads the body on the **caller's**
 * thread. View models call from the main thread, where a debug build only logs the network
 * access but a release build throws `NetworkOnMainThreadException`, which then looks like an
 * unreachable server. Installed on the SDK's client only ([com.example.jellywrist.di.JellyfinModule]):
 * audio downloads must keep streaming to disk.
 */
object BufferedBodyInterceptor : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val response = chain.proceed(chain.request())
        // A WebSocket upgrade has no finite body to read.
        if (response.code == HTTP_SWITCHING_PROTOCOLS) return response
        val contentType = response.body.contentType()
        return response.newBuilder()
            .body(response.body.bytes().toResponseBody(contentType))
            .build()
    }

    private const val HTTP_SWITCHING_PROTOCOLS = 101
}
