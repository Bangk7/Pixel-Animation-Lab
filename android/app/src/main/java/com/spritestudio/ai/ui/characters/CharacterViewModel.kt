package com.spritestudio.ai.ui.characters

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.spritestudio.ai.data.local.CharacterEntity
import com.spritestudio.ai.data.local.CharacterVariantEntity
import com.spritestudio.ai.data.repository.CharacterRepository
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class CharacterViewModel(private val repository: CharacterRepository) : ViewModel() {
    val characters: StateFlow<List<CharacterEntity>> = repository.observeCharacters()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun observeVariants(characterId: String) = repository.observeVariants(characterId)

    fun importCharacter(name: String, uri: Uri, description: String, outfit: String, palette: String, onError: (String) -> Unit, onSaved: () -> Unit) {
        viewModelScope.launch {
            runCatching { repository.importCharacter(name, uri, description, outfit, palette) }
                .onSuccess { onSaved() }.onFailure { onError(it.message ?: "Character profile save failed") }
        }
    }

    fun updateCharacter(existing: CharacterEntity, name: String, description: String, outfit: String, palette: String, onError: (String) -> Unit, onSaved: () -> Unit) {
        viewModelScope.launch {
            runCatching { repository.updateCharacter(existing, name, description, outfit, palette) }
                .onSuccess { onSaved() }.onFailure { onError(it.message ?: "Character profile update failed") }
        }
    }

    fun saveVariant(character: CharacterEntity, name: String, uri: Uri, notes: String, onError: (String) -> Unit, onSaved: () -> Unit) {
        viewModelScope.launch {
            runCatching { repository.saveVariant(character, name, uri, notes) }
                .onSuccess { onSaved() }.onFailure { onError(it.message ?: "Variant save failed") }
        }
    }

    suspend fun saveVariantNow(character: CharacterEntity, name: String, uri: Uri, notes: String) {
        repository.saveVariant(character, name, uri, notes)
    }

    fun deleteVariant(variant: CharacterVariantEntity) {
        viewModelScope.launch { repository.deleteVariant(variant) }
    }

    fun deleteCharacter(character: CharacterEntity) {
        viewModelScope.launch { repository.deleteCharacter(character) }
    }
}
