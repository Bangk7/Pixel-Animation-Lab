package com.spritestudio.ai.data.remote

import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import java.util.concurrent.TimeUnit

object ApiClient {
    private val httpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(30, TimeUnit.SECONDS)
            .writeTimeout(60, TimeUnit.SECONDS)
            // Image generation can take longer than OkHttp's 10-second default.
            .readTimeout(240, TimeUnit.SECONDS)
            .callTimeout(270, TimeUnit.SECONDS)
            .build()
    }

    fun create(baseUrl: String): SpriteStudioApi =
        Retrofit.Builder()
            .baseUrl(baseUrl)
            .client(httpClient)
            .addConverterFactory(GsonConverterFactory.create())
            .build()
            .create(SpriteStudioApi::class.java)
}
