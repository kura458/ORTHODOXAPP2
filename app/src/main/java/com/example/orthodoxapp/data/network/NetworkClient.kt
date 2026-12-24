package com.example.orthodoxapp.data.network

import android.os.Build
import com.example.orthodoxapp.BuildConfig
import com.example.orthodoxapp.security.SecurityManager
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import java.util.concurrent.TimeUnit

/**
 * Network Client - The Central Connection Hub
 * Supports seamless switching between the cloud API and a configured church LAN server.
 */
object NetworkClient {

    private const val EXCHANGE_API_BASE_URL = "https://api.exchangerate-api.com/v4/"

    internal fun normalizeApiBaseUrl(rawUrl: String?): String? {
        val trimmed = rawUrl?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        val withScheme = if (trimmed.startsWith("http://", true) || trimmed.startsWith("https://", true)) {
            trimmed
        } else {
            "http://$trimmed"
        }
        val parsed = withScheme.toHttpUrlOrNull() ?: return null
        val path = if (parsed.encodedPath.endsWith("/api/")) {
            parsed.encodedPath
        } else if (parsed.encodedPath.endsWith("/api")) {
            "${parsed.encodedPath}/"
        } else {
            val base = parsed.encodedPath.trimEnd('/')
            "$base/api/"
        }
        return parsed.newBuilder().encodedPath(path).build().toString()
    }

    fun getActiveBaseUrl(): String {
        if (SecurityManager.isUseLocalServer()) {
            normalizeApiBaseUrl(SecurityManager.getLocalServerUrl())?.let { return it }
        }
        return DebugApiUrl.resolve(
            isDebug = BuildConfig.DEBUG,
            defaultBaseUrl = BuildConfig.API_BASE_URL,
            physicalBaseUrl = BuildConfig.DEBUG_PHYSICAL_API_URL,
            isEmulator = isRunningOnEmulator()
        )
    }

    private fun isRunningOnEmulator(): Boolean {
        return DebugApiUrl.isEmulator(
            fingerprint = Build.FINGERPRINT.orEmpty(),
            model = Build.MODEL.orEmpty(),
            manufacturer = Build.MANUFACTURER.orEmpty(),
            brand = Build.BRAND.orEmpty(),
            device = Build.DEVICE.orEmpty(),
            product = Build.PRODUCT.orEmpty(),
            hardware = Build.HARDWARE.orEmpty()
        )
    }

    fun getSignalRHubUrl(): String {
        val active = getActiveBaseUrl().trimEnd('/')
        val root = if (active.endsWith("/api", ignoreCase = true)) {
            active.dropLast(4)
        } else {
            active
        }
        return "$root/liveDashboardHub"
    }

    private val dynamicBaseUrlInterceptor = Interceptor { chain ->
        val original = chain.request()
        val activeBase = getActiveBaseUrl().toHttpUrlOrNull()
        val defaultBase = BuildConfig.API_BASE_URL.toHttpUrlOrNull()

        if (activeBase == null || defaultBase == null || activeBase == defaultBase) {
            return@Interceptor chain.proceed(original)
        }

        val defaultPath = defaultBase.encodedPath.trimEnd('/')
        val currentPath = original.url.encodedPath
        val relativePath = if (currentPath.startsWith(defaultPath)) {
            currentPath.removePrefix(defaultPath).trimStart('/')
        } else {
            currentPath.trimStart('/')
        }

        val newBasePath = activeBase.encodedPath.trimEnd('/')
        val newUrl = original.url.newBuilder()
            .scheme(activeBase.scheme)
            .host(activeBase.host)
            .port(activeBase.port)
            .encodedPath("$newBasePath/$relativePath")
            .build()

        chain.proceed(original.newBuilder().url(newUrl).build())
    }

    private val debugUsbFallbackInterceptor = Interceptor { chain ->
        val request = chain.request()
        try {
            chain.proceed(request)
        } catch (error: java.io.IOException) {
            val usbBase = BuildConfig.DEBUG_USB_API_URL.toHttpUrlOrNull()
            val physicalBase = BuildConfig.DEBUG_PHYSICAL_API_URL.toHttpUrlOrNull()
            val defaultBase = BuildConfig.API_BASE_URL.toHttpUrlOrNull()
            if (!BuildConfig.DEBUG || usbBase == null) throw error
            val host = request.url.host
            val isDebugHost = host == physicalBase?.host || host == defaultBase?.host
            if (!isDebugHost || host == usbBase.host) throw error
            val retryUrl = request.url.newBuilder()
                .scheme(usbBase.scheme)
                .host(usbBase.host)
                .port(usbBase.port)
                .build()
            chain.proceed(request.newBuilder().url(retryUrl).build())
        }
    }

    private val authInterceptor = Interceptor { chain ->
        val original = chain.request()
        val token = SecurityManager.getAuthToken()

        val requestBuilder = original.newBuilder()
        if (!token.isNullOrBlank()) {
            requestBuilder.header("Authorization", "Bearer $token")
        }

        chain.proceed(requestBuilder.build())
    }

    private val okHttpClient: OkHttpClient by lazy {
        val builder = OkHttpClient.Builder()
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(45, TimeUnit.SECONDS)
            .writeTimeout(45, TimeUnit.SECONDS)
            .addInterceptor(dynamicBaseUrlInterceptor)
            .addInterceptor(debugUsbFallbackInterceptor)
            .addInterceptor(authInterceptor)

        if (BuildConfig.DEBUG) {
            val logging = HttpLoggingInterceptor().apply {
                level = HttpLoggingInterceptor.Level.BASIC
                redactHeader("Authorization")
                redactHeader("Cookie")
                redactHeader("Set-Cookie")
            }
            builder.addInterceptor(logging)
        }

        builder.build()
    }

    val apiService: ApiService by lazy {
        Retrofit.Builder()
            .baseUrl(BuildConfig.API_BASE_URL)
            .client(okHttpClient)
            .addConverterFactory(GsonConverterFactory.create())
            .build()
            .create(ApiService::class.java)
    }

    val exchangeRateApiService: ExchangeRateApiService by lazy {
        Retrofit.Builder()
            .baseUrl(EXCHANGE_API_BASE_URL)
            .client(
                OkHttpClient.Builder()
                    .connectTimeout(15, TimeUnit.SECONDS)
                    .readTimeout(15, TimeUnit.SECONDS)
                    .build()
            )
            .addConverterFactory(GsonConverterFactory.create())
            .build()
            .create(ExchangeRateApiService::class.java)
    }
}
