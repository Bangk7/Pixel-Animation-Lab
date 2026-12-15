package com.spritestudio.ai

import android.os.Bundle
import android.net.Uri
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.spritestudio.ai.data.local.SpriteStudioDatabase
import com.spritestudio.ai.data.repository.ProjectRepository
import com.spritestudio.ai.data.repository.CharacterRepository
import com.spritestudio.ai.ui.dashboard.DashboardViewModel
import com.spritestudio.ai.ui.dashboard.DashboardViewModelFactory
import com.spritestudio.ai.ui.characters.CharacterViewModel
import com.spritestudio.ai.ui.characters.CharacterViewModelFactory
import com.spritestudio.ai.ui.characters.CharacterStudioScreen
import com.spritestudio.ai.ui.editor.SpriteEditorScreen
import com.spritestudio.ai.ui.ai.AiSpriteGeneratorScreen
import com.spritestudio.ai.ui.equipment.EquipmentDesignerScreen

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val database = SpriteStudioDatabase.get(this)
        val projectRepository = ProjectRepository(database.projectDao(), database.editorSessionDao())
        val characterRepository = CharacterRepository(applicationContext, database.characterDao())
        setContent {
            MaterialTheme(colorScheme = darkColorScheme(primary = Color(0xFF9BA6FF), background = Color(0xFF101116), surface = Color(0xFF1B1D26))) {
                val characterVm: CharacterViewModel = viewModel(factory = CharacterViewModelFactory(characterRepository))
                val savedCharacters by characterVm.characters.collectAsState()
                var selectedTab by remember { mutableIntStateOf(0) }
                var activeProjectId by remember { mutableStateOf<String?>(null) }
                var pendingAiFrames by remember { mutableStateOf<List<Uri>>(emptyList()) }
                Scaffold(containerColor = Color(0xFF101116), bottomBar = {
                    NavigationBar(containerColor = Color(0xFF1B1D26)) {
                        NavigationBarItem(selected = selectedTab == 0, onClick = { selectedTab = 0 }, icon = { Text("⌂") }, label = { Text("Projects") })
                        NavigationBarItem(selected = selectedTab == 1, onClick = { selectedTab = 1 }, icon = { Text("▧") }, label = { Text("Characters") })
                        NavigationBarItem(selected = selectedTab == 2, onClick = { selectedTab = 2 }, icon = { Text("▶") }, label = { Text("Editor") })
                        NavigationBarItem(selected = selectedTab == 3, onClick = { selectedTab = 3 }, icon = { Text("✦") }, label = { Text("AI Draw") })
                        NavigationBarItem(selected = selectedTab == 4, onClick = { selectedTab = 4 }, icon = { Text("⚔") }, label = { Text("Equipment") })
                    }
                }) { padding ->
                    Box(Modifier.fillMaxSize().padding(padding)) {
                        when (selectedTab) {
                            0 -> { val vm: DashboardViewModel = viewModel(factory = DashboardViewModelFactory(projectRepository)); Dashboard(vm) { projectId -> activeProjectId = projectId; selectedTab = 2 } }
                            1 -> CharacterStudioScreen(characterVm)
                            2 -> { val projectId = activeProjectId; if (projectId == null) { Column(Modifier.fillMaxSize().padding(24.dp), verticalArrangement = Arrangement.Center) { Text("Choose or create a project first.", color = Color.White); Button(onClick = { selectedTab = 0 }) { Text("Open projects") } } } else SpriteEditorScreen(projectId, database.editorSessionDao(), pendingAiFrames) { pendingAiFrames = emptyList() } }
                            3 -> AiSpriteGeneratorScreen(hasActiveProject = activeProjectId != null, savedCharacters = savedCharacters, characterViewModel = characterVm, onUseFrames = { frames -> pendingAiFrames = frames; selectedTab = 2 })
                            4 -> EquipmentDesignerScreen()
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Dashboard(vm: DashboardViewModel, onOpenProject: (String) -> Unit) {
    val projects by vm.projects.collectAsState()
    Column(Modifier.fillMaxSize().padding(20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Text("SPRITE STUDIO AI", color = Color(0xFF9BA6FF), fontWeight = FontWeight.Bold, fontSize = 13.sp)
        Text("Pixel animation,\nmade simpler.", fontSize = 30.sp, fontWeight = FontWeight.Bold, lineHeight = 36.sp, color = Color.White)
        Text("Create and organize 2D game sprite sheets.", color = Color(0xFFB7B9C5))
        Button(onClick = { vm.createProject("New Sprite Project", onOpenProject) }, modifier = Modifier.fillMaxWidth()) { Text("＋  New project") }
        Text("YOUR PROJECTS · " + projects.size, color = Color(0xFF9BA6FF), fontWeight = FontWeight.Bold, fontSize = 12.sp)
        if (projects.isEmpty()) Text("No projects yet. Tap New project to create your first workspace.", color = Color(0xFFB7B9C5))
        else projects.forEach { project ->
            Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF222532))) {
                Row(Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                    TextButton(onClick = { onOpenProject(project.id) }) { Text(project.name, color = Color.White) }
                    TextButton(onClick = { vm.deleteProject(project.id) }) { Text("Delete") }
                }
            }
        }
        Spacer(Modifier.weight(1f))
        Text("Sprite Studio AI • Android", color = Color(0xFF777B89), fontSize = 11.sp)
    }
}
