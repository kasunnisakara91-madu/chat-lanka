package com.example.data.remote

import com.example.data.prefs.SessionStore
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import java.util.concurrent.TimeUnit

class NetworkClient(private val sessionStore: SessionStore) {
    private val moshi = Moshi.Builder()
        .addLast(KotlinJsonAdapterFactory())
        .build()

    @Volatile
    private var currentBaseUrl: String = "http://10.0.2.2:3000"

    @Volatile
    private var cachedApi: ChatLankaApi? = null

    fun setBaseUrl(url: String) {
        val cleaned = url.trim().trimEnd('/')
        if (cleaned.isNotBlank() && cleaned != currentBaseUrl) {
            currentBaseUrl = cleaned
            cachedApi = null
        }
    }

    fun getBaseUrl(): String = currentBaseUrl

    private val authInterceptor = Interceptor { chain ->
        val session = runBlocking { sessionStore.sessionFlow.first() }
        if (session.serverUrl.isNotBlank()) {
            currentBaseUrl = session.serverUrl
        }

        val original = chain.request()
        val parsedBase = currentBaseUrl.toHttpUrlOrNull()
        val targetUrl = if (parsedBase != null) {
            original.url.newBuilder()
                .scheme(parsedBase.scheme)
                .host(parsedBase.host)
                .port(parsedBase.port)
                .build()
        } else {
            original.url
        }

        val reqBuilder = original.newBuilder().url(targetUrl)
        if (session.accessToken.isNotBlank() && !original.url.encodedPath.contains("/auth/refresh")) {
            reqBuilder.header("Authorization", "Bearer ${session.accessToken}")
        }
        val response = chain.proceed(reqBuilder.build())

        // Attempt automatic rotating JWT refresh once on 401
        if (response.code == 401 &&
            session.refreshToken.isNotBlank() &&
            !original.url.encodedPath.contains("/auth/login") &&
            !original.url.encodedPath.contains("/auth/refresh")
        ) {
            response.close()
            val refreshed = tryRefreshTokenSync(session.refreshToken, session.deviceId.ifBlank { "default" })
            if (refreshed != null) {
                val retried = original.newBuilder()
                    .url(targetUrl)
                    .header("Authorization", "Bearer ${refreshed.accessToken}")
                    .build()
                return@Interceptor chain.proceed(retried)
            }
        }
        response
    }

    private val okHttpClient: OkHttpClient by lazy {
        val logging = HttpLoggingInterceptor().apply {
            level = HttpLoggingInterceptor.Level.BASIC
        }
        OkHttpClient.Builder()
            .addInterceptor(authInterceptor)
            .addInterceptor(logging)
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .writeTimeout(45, TimeUnit.SECONDS)
            .build()
    }

    fun api(): ChatLankaApi {
        cachedApi?.let { return it }
        val safeBase = if (currentBaseUrl.startsWith("http")) "$currentBaseUrl/" else "http://10.0.2.2:3000/"
        val retrofit = Retrofit.Builder()
            .baseUrl(safeBase)
            .client(okHttpClient)
            .addConverterFactory(MoshiConverterFactory.create(moshi))
            .build()
        return retrofit.create(ChatLankaApi::class.java).also { cachedApi = it }
    }

    @Synchronized
    private fun tryRefreshTokenSync(refreshToken: String, deviceId: String): RefreshDataDto? {
        return try {
            val bareRetrofit = Retrofit.Builder()
                .baseUrl("${currentBaseUrl.trimEnd('/')}/")
                .addConverterFactory(MoshiConverterFactory.create(moshi))
                .build()
            val bareApi = bareRetrofit.create(ChatLankaApi::class.java)
            val res = runBlocking {
                bareApi.refresh(RefreshRequest(refreshToken = refreshToken, deviceId = deviceId))
            }
            val tokens = res.data
            if (res.success && tokens != null) {
                runBlocking { sessionStore.updateTokens(tokens.accessToken, tokens.refreshToken) }
                tokens
            } else {
                null
            }
        } catch (_: Exception) {
            null
        }
    }
}
