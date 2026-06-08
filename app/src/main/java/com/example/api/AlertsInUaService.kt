package com.example.api

import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import retrofit2.http.GET
import retrofit2.http.Header
import java.util.concurrent.TimeUnit

@JsonClass(generateAdapter = true)
data class AlertItem(
    @Json(name = "id") val id: Long,
    @Json(name = "location_title") val locationTitle: String?,
    @Json(name = "location_type") val locationType: String?,
    @Json(name = "started_at") val startedAt: String?,
    @Json(name = "finished_at") val finishedAt: String?,
    @Json(name = "location_uid") val locationUid: String?,
    @Json(name = "alert_type") val alertType: String?,
    @Json(name = "notes") val notes: String?
)

@JsonClass(generateAdapter = true)
data class ActiveAlertsResponse(
    @Json(name = "alerts") val alerts: List<AlertItem>?,
    @Json(name = "last_updated_at") val lastUpdatedAt: String?,
    @Json(name = "disclaimer") val disclaimer: String?
)

interface AlertsInUaService {
    @GET("alerts/active.json")
    suspend fun getActiveAlerts(
        @Header("Authorization") token: String
    ): ActiveAlertsResponse
}

object RetrofitClient {
    private val logging = HttpLoggingInterceptor().apply {
        level = HttpLoggingInterceptor.Level.BODY
    }

    private val okHttpClient = OkHttpClient.Builder()
        .addInterceptor(logging)
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .build()

    val alertsService: AlertsInUaService by lazy {
        Retrofit.Builder()
            .baseUrl("https://api.alerts.in.ua/v3/")
            .client(okHttpClient)
            .addConverterFactory(MoshiConverterFactory.create())
            .build()
            .create(AlertsInUaService::class.java)
    }
}
