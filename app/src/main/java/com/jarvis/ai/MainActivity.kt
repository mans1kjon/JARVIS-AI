package com.jarvis.ai

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val Midnight = Color(0xFF07111F)
private val Cyan = Color(0xFF55DFFF)
private val Muted = Color(0xFF9CB5C8)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { JarvisApp() }
    }
}

@Composable
private fun JarvisApp() {
    var status by remember { mutableStateOf("СИСТЕМА ГОТОВА") }
    var message by remember { mutableStateOf("Добрый вечер. Чем могу помочь?") }

    MaterialTheme(colorScheme = darkColorScheme(
        primary = Cyan,
        background = Midnight,
        surface = Color(0xFF101F30),
        onBackground = Color.White,
        onSurface = Color.White
    )) {
        Box(
            modifier = Modifier.fillMaxSize().background(
                Brush.verticalGradient(listOf(Color(0xFF10263A), Midnight, Color(0xFF030810)))
            )
        ) {
            Column(
                modifier = Modifier.fillMaxSize().padding(horizontal = 24.dp, vertical = 22.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text("J.A.R.V.I.S.", color = Cyan, fontSize = 23.sp, fontWeight = FontWeight.Bold, letterSpacing = 3.sp)
                        Text("PERSONAL AI ASSISTANT", color = Muted, fontSize = 10.sp, letterSpacing = 2.sp)
                    }
                    IconButton(onClick = { status = "НАСТРОЙКИ БУДУТ ДОБАВЛЕНЫ" }) {
                        Icon(Icons.Default.Settings, contentDescription = "Settings", tint = Muted)
                    }
                }

                Spacer(Modifier.weight(1f))

                Box(
                    modifier = Modifier.size(230.dp).background(
                        Brush.radialGradient(listOf(Color(0x5535CFFF), Color(0x22208BC0), Color.Transparent)),
                        CircleShape
                    ),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier.size(164.dp).background(
                            Brush.radialGradient(listOf(Color(0xFF1B5975), Color(0xFF0A2034))),
                            CircleShape
                        ),
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            modifier = Modifier.size(118.dp).background(
                                Brush.linearGradient(listOf(Color(0xFF153C55), Color(0xFF071522))),
                                CircleShape
                            ),
                            contentAlignment = Alignment.Center
                        ) {
                            Text("J", color = Cyan, fontSize = 64.sp, fontWeight = FontWeight.Light)
                        }
                    }
                }

                Spacer(Modifier.height(26.dp))
                Text(status, color = Cyan, fontSize = 11.sp, letterSpacing = 2.sp, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(12.dp))
                Text(message, color = Color.White, fontSize = 19.sp, textAlign = TextAlign.Center, fontWeight = FontWeight.Medium)
                Spacer(Modifier.weight(1f))

                Surface(
                    color = Color(0xCC102438),
                    shape = RoundedCornerShape(22.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(Modifier.padding(18.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("ГОЛОСОВОЙ ИНТЕРФЕЙС", color = Muted, fontSize = 10.sp, letterSpacing = 2.sp)
                        Spacer(Modifier.height(14.dp))
                        FilledIconButton(
                            onClick = {
                                status = "ГОЛОСОВОЙ МОДУЛЬ: СКОРО"
                                message = "Микрофон и распознавание речи подключим на следующем этапе."
                            },
                            modifier = Modifier.size(76.dp),
                            colors = IconButtonDefaults.filledIconButtonColors(containerColor = Color(0xFF123F59))
                        ) {
                            Icon(Icons.Default.Mic, contentDescription = "Microphone", tint = Cyan, modifier = Modifier.size(34.dp))
                        }
                        Spacer(Modifier.height(12.dp))
                        Text("Нажмите, чтобы поговорить", color = Muted, fontSize = 12.sp)
                    }
                }
                Spacer(Modifier.height(18.dp))
                Text("JARVIS AI  •  VERSION 1.0.0", color = Color(0xFF668398), fontSize = 10.sp, letterSpacing = 1.5.sp)
            }
        }
    }
}
