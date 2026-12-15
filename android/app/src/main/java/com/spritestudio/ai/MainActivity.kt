package com.spritestudio.ai

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme(colorScheme = darkColorScheme(primary = Color(0xFF9BA6FF), background = Color(0xFF101116), surface = Color(0xFF1B1D26))) {
                Dashboard()
            }
        }
    }
}

@Composable
private fun Dashboard() {
    Column(Modifier.fillMaxSize().padding(20.dp), verticalArrangement = Arrangement.spacedBy(18.dp)) {
        Text("SPRITE STUDIO AI", color = Color(0xFF9BA6FF), fontWeight = FontWeight.Bold, fontSize = 13.sp)
        Text("Pixel animation,\nmade simpler.", fontSize = 30.sp, fontWeight = FontWeight.Bold, lineHeight = 36.sp)
        Text("Create and organize 2D game sprite sheets.", color = Color(0xFFB7B9C5))
        Button(onClick = { /* Project creation is the next milestone. */ }, modifier = Modifier.fillMaxWidth()) { Text("New project") }
        Card(shape = RoundedCornerShape(18.dp), colors = CardDefaults.cardColors(containerColor = Color(0xFF222532))) {
            Column(Modifier.padding(18.dp)) {
                Text("WORKSPACE", color = Color(0xFF9BA6FF), fontWeight = FontWeight.Bold, fontSize = 12.sp)
                Spacer(Modifier.height(8.dp))
                Text("Your sprite projects will appear here.", fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(4.dp))
                Text("AI generation becomes available after configuring real providers.", color = Color(0xFFB7B9C5), fontSize = 13.sp)
            }
        }
        Text("QUICK TOOLS", color = Color(0xFF9BA6FF), fontWeight = FontWeight.Bold, fontSize = 12.sp)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            QuickCard("Character", "Reference images", Modifier.weight(1f))
            QuickCard("Animations", "Frame library", Modifier.weight(1f))
        }
        Spacer(Modifier.weight(1f))
        Text("v1.0.0 • Foundation", color = Color(0xFF777B89), fontSize = 11.sp)
    }
}

@Composable
private fun QuickCard(title: String, subtitle: String, modifier: Modifier = Modifier) {
    Card(modifier.height(104.dp), colors = CardDefaults.cardColors(containerColor = Color(0xFF1B1D26))) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(title, fontWeight = FontWeight.Bold)
            Text(subtitle, color = Color(0xFFB7B9C5), fontSize = 12.sp)
        }
    }
}
