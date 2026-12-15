package com.spritestudio.ai.data.remote

import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.Path

data class ProjectRequest(val name: String)
data class ProjectDto(val id: String, val name: String, val created_at: String? = null)

interface SpriteStudioApi {
    @GET("api/health")
    suspend fun health(): Map<String, String>

    @GET("api/projects")
    suspend fun listProjects(): List<ProjectDto>

    @POST("api/projects")
    suspend fun createProject(@Body request: ProjectRequest): ProjectDto

    @DELETE("api/projects/{projectId}")
    suspend fun deleteProject(@Path("projectId") projectId: String): Response<Unit>
}
