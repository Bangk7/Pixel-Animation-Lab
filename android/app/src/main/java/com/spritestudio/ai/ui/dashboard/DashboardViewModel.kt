package com.spritestudio.ai.ui.dashboard

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.spritestudio.ai.data.local.ProjectEntity
import com.spritestudio.ai.data.repository.ProjectRepository
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class DashboardViewModel(private val repository: ProjectRepository) : ViewModel() {
    val projects: StateFlow<List<ProjectEntity>> = repository.observeProjects()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun createProject(name: String) {
        viewModelScope.launch { repository.createLocalProject(name) }
    }

    fun deleteProject(id: String) {
        viewModelScope.launch { repository.deleteLocalProject(id) }
    }
}
