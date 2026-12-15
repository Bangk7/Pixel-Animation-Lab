package com.spritestudio.ai.data.repository

import com.spritestudio.ai.data.local.EditorSessionDao
import com.spritestudio.ai.data.local.ProjectDao
import com.spritestudio.ai.data.local.ProjectEntity
import kotlinx.coroutines.flow.Flow
import java.util.UUID

class ProjectRepository(
    private val dao: ProjectDao,
    private val editorSessionDao: EditorSessionDao
) {
    fun observeProjects(): Flow<List<ProjectEntity>> = dao.observeAll()

    suspend fun createLocalProject(name: String): ProjectEntity {
        val cleanName = name.trim().ifBlank { "Untitled Project" }
        val project = ProjectEntity(id = UUID.randomUUID().toString(), name = cleanName)
        dao.upsert(project)
        return project
    }

    suspend fun deleteLocalProject(id: String) {
        // Remove editor state first so deleting a project cannot leave an orphan session.
        editorSessionDao.delete(id)
        dao.deleteById(id)
    }
}
