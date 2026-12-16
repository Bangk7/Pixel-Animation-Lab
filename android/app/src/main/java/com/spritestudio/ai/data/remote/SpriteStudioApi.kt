package com.spritestudio.ai.data.remote

import okhttp3.MultipartBody
import okhttp3.RequestBody
import okhttp3.ResponseBody
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.Multipart
import retrofit2.http.Part
import retrofit2.http.POST
import retrofit2.http.Path
import retrofit2.http.Streaming
import retrofit2.http.PartMap

data class ReferencePromptDto(val prompt: String, val provider: String, val model: String? = null)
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
    @Multipart
    @Streaming
    @POST("api/animations/export-gif")
    suspend fun exportAnimationGif(
        @Part files: List<MultipartBody.Part>,
        @Part("fps") fps: RequestBody,
        @Part("loop") loop: RequestBody,
        @Part("frame_width") frameWidth: RequestBody,
        @Part("frame_height") frameHeight: RequestBody
    ): Response<ResponseBody>
    @Multipart
    @POST("api/ai/analyze-reference")
    suspend fun analyzeReferenceImage(@Part image: MultipartBody.Part): Response<ReferencePromptDto>

    @Multipart
    @Streaming
    @POST("api/ai/generate-sprite-with-reference")
    suspend fun generateSpriteWithReference(
        @Part image: MultipartBody.Part,
        @Part("character_description") description: RequestBody,
        @Part("animation") animation: RequestBody,
        @Part("frame_count") frameCount: RequestBody,
        @Part("background") background: RequestBody,
        @Part("frame_width") frameWidth: RequestBody,
        @Part("frame_height") frameHeight: RequestBody,
        @Part("style") style: RequestBody
    ): Response<ResponseBody>
}
