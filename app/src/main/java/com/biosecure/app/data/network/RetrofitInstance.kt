package com.biosecure.app.data.network

import kotlinx.coroutines.runBlocking
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.ResponseBody
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import java.io.IOException
import java.util.concurrent.TimeUnit

object RetrofitInstance {

    // La URL real se resuelve en ApiConfig. Retrofit usa un host de relleno y
    // el interceptor reescribe cada petición con la URL vigente, de modo que un
    // cambio de túnel o de red se aplica sin reiniciar la app.
    private const val PLACEHOLDER_BASE_URL = "https://api.invalid/"

    /**
     * El backend responde errores con { ok:false, error, code } y HTTP 4xx/5xx.
     * Retrofit lanza HttpException y pierde ese cuerpo; lo convertimos a HTTP 200
     * para que ApiResponse conserve el código y el mensaje real del servidor.
     */
    private val errorBodyInterceptor = { chain: okhttp3.Interceptor.Chain ->
        val response = chain.proceed(chain.request())
        val body = response.body
        if (response.code in 400..599 && body != null) {
            val buffered = okio.Buffer()
            body.source().use { it.readAll(buffered) }
            val raw = buffered.clone().readUtf8()
            if (raw.trimStart().startsWith("{")) {
                response.newBuilder()
                    .code(200)
                    .message("OK")
                    .body(ResponseBody.create(body.contentType(), buffered.readByteArray()))
                    .build()
            } else response
        } else response
    }

    /**
     * Reescribe el host con la URL vigente y, si falla la conexión (WiFi que
     * bloquea, cambio de red, túnel reiniciado), re-resuelve la URL y reintenta
     * una vez. Así funciona igual en datos móviles que en cualquier WiFi.
     */
    private val backendInterceptor = okhttp3.Interceptor { chain ->
        val original = chain.request()

        fun withBase(base: String): Request {
            val parsed = base.toHttpUrlOrNull() ?: return original
            val url = original.url.newBuilder()
                .scheme(parsed.scheme)
                .host(parsed.host)
                .port(parsed.port)
                .build()
            return original.newBuilder().url(url).build()
        }

        var response = try {
            chain.proceed(withBase(ApiConfig.baseUrl))
        } catch (e: IOException) {
            val fresh = runBlocking { ApiConfig.refresh() }
            if (fresh.isNullOrBlank()) throw e
            chain.proceed(withBase(fresh))
        }

        // Túnel caído: Cloudflare responde 502/503/530 con HTML en vez de JSON.
        // Se re-resuelve la URL y se reintenta una sola vez.
        val contentType = response.body?.contentType()?.toString().orEmpty()
        if (response.code >= 500 && contentType.contains("text/html")) {
            response.close()
            val fresh = runBlocking { ApiConfig.refresh() }
            if (!fresh.isNullOrBlank()) {
                response = chain.proceed(withBase(fresh))
            }
        }
        response
    }

    private val client = OkHttpClient.Builder()
        .addInterceptor(errorBodyInterceptor)
        .addInterceptor(backendInterceptor)
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .callTimeout(45, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .build()

    val api: ApiService by lazy {
        Retrofit.Builder()
            .baseUrl(PLACEHOLDER_BASE_URL)
            .client(client)
            .addConverterFactory(GsonConverterFactory.create())
            .build()
            .create(ApiService::class.java)
    }

    val mongoApi: MongoApi by lazy {
        Retrofit.Builder()
            .baseUrl(PLACEHOLDER_BASE_URL)
            .client(client)
            .addConverterFactory(GsonConverterFactory.create())
            .build()
            .create(MongoApi::class.java)
    }
}
