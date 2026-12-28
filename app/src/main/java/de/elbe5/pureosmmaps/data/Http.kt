/*
 Pure OSM Maps
 Display and use of OSM maps
 Copyright: Michael Rönnau
 */

package de.elbe5.pureosmmaps.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/** Minimal HTTP GET on top of `HttpURLConnection`, without extra libraries. */
object Http {

    /**
     * Identifies the app to tile servers and Nominatim. The OpenStreetMap
     * tile usage policy blocks requests without a valid User-Agent.
     */
    const val USER_AGENT = "Pure OSM Maps/1.0 (Android)"

    class Response(val statusCode: Int, val body: ByteArray)

    /**
     * Sends a GET request on the IO dispatcher.
     *
     * @throws IOException on network errors or timeouts.
     */
    suspend fun get(url: String, timeoutMillis: Int): Response =
        withContext(Dispatchers.IO) {
            val connection = URL(url).openConnection() as HttpURLConnection
            try {
                connection.connectTimeout = timeoutMillis
                connection.readTimeout = timeoutMillis
                connection.useCaches = false
                connection.setRequestProperty("User-Agent", USER_AGENT)
                val code = connection.responseCode
                val stream = if (code in 200..299) connection.inputStream else connection.errorStream
                val body = stream?.use { it.readBytes() } ?: ByteArray(0)
                Response(code, body)
            } finally {
                connection.disconnect()
            }
        }
}
