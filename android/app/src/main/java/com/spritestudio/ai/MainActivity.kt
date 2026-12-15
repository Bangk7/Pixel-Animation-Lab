package com.spritestudio.ai

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.spritestudio.ai.data.local.SpriteStudioDatabase
import com.spritestudio.ai.data.repository.ProjectRepository
import com.spritestudio.ai.ui.dashboard.DashboardViewModel
import com.spritestudio.ai.ui.dashboard.DashboardViewModelFactory

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val repository = ProjectRepository(SpriteStudioDatabase.get(this).projectDao())
        setContent {
            MaterialTheme(colorScheme = darkColorScheme(primary = Color(0xFF9BA6FF), background = Color(0xFF101116), surface = Color(0xFF1B1D26))) {
                val vm: DashboardViewModel = viewModel(factory = DashboardViewModelFactory(repository))
                Dashboard(vm)
            }
        }
    }
}

@Composable
private fun Dashboard(vm: DashboardViewModel) {
    val projects by vm.projects.collectAsState()
    Scaffold(containerColor = Color(0xFF101116)) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).padding(20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Text("SPRITE STUDIO AI", color = Color(0xFF9BA6FF), fontWeight = FontWeight.Bold, fontSize = 13.sp)
            Text("Pixel animation,\nmade simpler.", fontSize = 30.sp, fontWeight = FontWeight.Bold, lineHeight = 36.sp, color = Color.White)
            Text("Create and organize 2D game sprite sheets.", color = Color(0xFFB7B9C5))
            Button(onClick = { vm.createProject("New Sprite Project") }, modifier = Modifier.fillMaxWidth()) {
                Text("＋  New project")
            }
            Text("YOUR PROJECTS  ·  ${projects.size}", color = Color(0xFF9BA6FF), fontWeight = FontWeight.Bold, fontSize = 12.sp)
            if (projects.isEmpty()) {
                Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF222532)), shape = RoundedCornerShape(16.dp)) {
                    Text("No projects yet. Tap New project to create your first workspace.", Modifier.padding(18.dp), color = Color(0xFFB7B9C5))
                }
            } else {
                LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(projects, key = { it.id }) { project ->
                        Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF1B1D26)), shape = RoundedCornerShape(14.dp)) {
                            Row(Modifier.fillMaxWidth().padding(14.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                                Column(Modifier.weight(1f)) {
                                    Text(project.name, color = Color.White, fontWeight = FontWeight.SemiBold)
                                    Text("Local project · saved on device", color = Color(0xFF9B9EAC), fontSize = 12.sp)
                                }
                                TextButton(onClick = { vm.deleteProject(project.id) }) { Text("Delete") }
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.weight(1f))
            Text("v1.1.0 • Android Core", color = Color(0xFF777B89), fontSize = 11.sp)
        }
    }
}
