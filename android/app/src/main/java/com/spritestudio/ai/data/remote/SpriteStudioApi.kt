package com.spritestudio.ai.data.remote

import okhttp3.ResponseBody
import retrofit2.Response
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.Path
import retrofit2.http.Streaming

object ApiClient {
    fun create(baseUrl: String): SpriteStudioApi =
        Retrofit.Builder().baseUrl(baseUrl).addConverterFactory(GsonConverterFactory.create()).build()
            .create(SpriteStudioApi::class.java)
}

data class ProjectRequest(val name: String)
data class ProjectDto(val id: String, val name: String, val created_at: String? = null)
data class SpriteGenerationRequest(
    val character_description: String,
    val animation: String = "idle",
    val frame_count: Int = 1,
    val frame_width: Int = 64,
    val frame_height: Int = 64,
    val style: String = "16-bit pixel art",
    val background: String = "transparent"
)

interface SpriteStudioApi {
    @GET("api/health")
    suspend fun health(): Map<String, String>
    @GET("api/projects")
    suspend fun listProjects(): List<ProjectDto>
    @POST("api/projects")
    suspend fun createProject(@Body request: ProjectRequest): ProjectDto
    @DELETE("api/projects/{projectId}")
    suspend fun deleteProject(@Path("projectId") projectId: String): Response<Unit>
    @Streaming
    @POST("api/ai/generate-sprite")
    suspend fun generateSprite(@Body request: SpriteGenerationRequest): Response<ResponseBody>
}
