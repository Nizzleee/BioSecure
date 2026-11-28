package com.biosecure.app.data.network

import android.content.Context
import android.util.Base64
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.util.concurrent.TimeUnit

/**
 * URL del backend. Se lee del repositorio para que un reinicio del túnel no
 * obligue a recompilar la app.
 *
 * Para funcionar en cualquier red (datos móviles, WiFi de casa, WiFi de un
 * centro con filtros) se consultan varias fuentes en paralelo:
 *   1. API de GitHub (sin caché CDN)
 *   2. raw.githubusercontent.com
 *   3. espejo CDN jsDelivr
 *   4. la última URL guardada en el teléfono
 * y se elige la primera que responda de verdad a /api/health. Si ninguna
 * responde (por ejemplo el PC está apagado), se conserva la mejor candidata.
 */
object ApiConfig {

    const val DEFAULT_BASE_URL =
        "https://lancaster-preservation-strings-actually.trycloudflare.com/"

    private const val CONFIG_API =
        "https://api.github.com/repos/Nizzleee/BioSecure/contents/api-url.txt?ref=merge/beta03-app"
    private const val CONFIG_RAW =
        "https://raw.githubusercontent.com/Nizzleee/BioSecure/merge/beta03-app/api-url.txt"
    private const val CONFIG_CDN =
        "https://cdn.jsdelivr.net/gh/Nizzleee/BioSecure@merge/beta03-app/api-url.txt"

    private const val PREFS_NAME = "biosecure_api_config"
    private const val KEY_BASE_URL = "base_url"

    @Volatile
    var baseUrl: String = DEFAULT_BASE_URL
        private set

    @Volatile
    private var appContext: Context? = null

    @Volatile
    private var inFlight: CompletableDeferred<String?>? = null

    private val refreshLock = Any()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val client = OkHttpClient.Builder()
        .connectTimeout(6, TimeUnit.SECONDS)
        .readTimeout(8, TimeUnit.SECONDS)
        .callTimeout(10, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .build()

    /**
     * Carga la URL guardada al instante y actualiza en segundo plano.
     * No bloquea el arranque aunque la red esté lenta o sin internet.
     */
    fun init(context: Context) {
        val app = context.applicationContext
        appContext = app
        prefs(app).getString(KEY_BASE_URL, null)?.let { cached ->
            if (isValid(cached)) baseUrl = normalize(cached)
        }
        scope.launch { refresh() }
    }

    /** Re-resuelve la URL pública y verifica que el backend responda. */
    suspend fun refresh(): String? = withContext(Dispatchers.IO) {
        // Si ya hay una actualización en curso, esperarla en vez de devolver
        // una URL vieja (importante al reintentar una petición fallida).
        synchronized(refreshLock) { inFlight }?.let { return@withContext it.await() }

        val deferred = CompletableDeferred<String?>()
        synchronized(refreshLock) { inFlight = deferred }
        try {
            val fetched = fetchAll()
            val candidates = (fetched + baseUrl).filter { isValid(it) }.distinct()
            val chosen = candidates.firstOrNull { healthy(it) } ?: fetched.firstOrNull()
            if (chosen != null) {
                baseUrl = normalize(chosen)
                appContext?.let { ctx ->
                    prefs(ctx).edit().putString(KEY_BASE_URL, baseUrl).apply()
                }
            }
            deferred.complete(baseUrl)
            baseUrl
        } catch (_: Exception) {
            deferred.complete(baseUrl)
            baseUrl
        } finally {
            synchronized(refreshLock) { inFlight = null }
        }
    }

    private suspend fun fetchAll(): List<String> = coroutineScope {
        val sources = listOf(
            async(Dispatchers.IO) { fetchFromApi() },
            async(Dispatchers.IO) { fetchFromRaw() },
            async(Dispatchers.IO) { fetchFromCdn() }
        )
        sources.awaitAll()
            .filterNotNull()
            .map { normalize(it) }
            .filter { isValid(it) }
            .distinct()
    }

    private fun fetchFromApi(): String? = try {
        val request = Request.Builder().url(CONFIG_API).build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) null else {
                val body = response.body?.string().orEmpty()
                val encoded = JSONObject(body).optString("content").replace("\n", "")
                if (encoded.isBlank()) null
                else String(Base64.decode(encoded, Base64.DEFAULT)).trim()
            }
        }
    } catch (_: Exception) {
        null
    }

    private fun fetchFromRaw(): String? = try {
        val request = Request.Builder()
            .url("$CONFIG_RAW?t=${System.currentTimeMillis()}")
            .build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) null else response.body?.string()?.trim()
        }
    } catch (_: Exception) {
        null
    }

    private fun fetchFromCdn(): String? = try {
        val request = Request.Builder()
            .url("$CONFIG_CDN?t=${System.currentTimeMillis()}")
            .build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) null else response.body?.string()?.trim()
        }
    } catch (_: Exception) {
        null
    }

    /** Comprueba que la URL apunte a nuestro backend y no a un portal cautivo. */
    private fun healthy(base: String): Boolean = try {
        val request = Request.Builder().url(normalize(base) + "api/health").build()
        client.newCall(request).execute().use { response ->
            val body = response.body?.string().orEmpty()
            response.isSuccessful &&
                (body.contains("\"ok\":true") || body.contains("\"status\":\"ok\""))
        }
    } catch (_: Exception) {
        false
    }

    private fun prefs(context: Context) =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private fun normalize(url: String): String {
        val trimmed = url.trim().trimEnd('/')
        return "$trimmed/"
    }

    private fun isValid(url: String?): Boolean =
        !url.isNullOrBlank() && url.startsWith("https://") && url.contains(".")
}
