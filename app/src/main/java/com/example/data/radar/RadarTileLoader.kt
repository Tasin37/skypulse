package com.example.data.radar

import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.ConcurrentHashMap

class RadarTileLoader(
    private val okHttpClient: OkHttpClient
) {
    private val memoryCache = object : LruCache<String, ImageBitmap>(220) {}
    private val inFlight = ConcurrentHashMap<String, Mutex>()

    fun getCached(url: String): ImageBitmap? = memoryCache.get(url)

    suspend fun loadTile(url: String): ImageBitmap? {
        memoryCache.get(url)?.let { return it }

        val mutex = inFlight.getOrPut(url) { Mutex() }
        return mutex.withLock {
            memoryCache.get(url)?.let { return@withLock it }
            val loaded = withContext(Dispatchers.IO) {
                runCatching {
                    val request = Request.Builder().url(url).build()
                    okHttpClient.newCall(request).execute().use { response ->
                        if (!response.isSuccessful) return@use null
                        val bytes = response.body?.bytes() ?: return@use null
                        val bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: return@use null
                        bitmap.asImageBitmap()
                    }
                }.getOrNull()
            }
            if (loaded != null) {
                memoryCache.put(url, loaded)
            }
            inFlight.remove(url)
            loaded
        }
    }

    companion object {
        const val MAX_RADAR_TILE_ZOOM = 7
        const val MAX_SATELLITE_TILE_ZOOM = 6

        fun baseMapTileUrl(z: Int, x: Int, y: Int, isDark: Boolean): String {
            val style = if (isDark) "dark_all" else "rastertiles/voyager"
            val subdomain = listOf("a", "b", "c", "d")[(x + y).and(3)]
            return "https://$subdomain.basemaps.cartocdn.com/$style/$z/$x/$y.png"
        }

        fun radarTileUrl(host: String, framePath: String, z: Int, x: Int, y: Int): String {
            return "$host$framePath/256/$z/$x/$y/2/1_1.png"
        }

        fun satelliteTileUrl(host: String, framePath: String, z: Int, x: Int, y: Int): String {
            return "$host$framePath/256/$z/$x/$y/0/0_0.png"
        }
    }
}
