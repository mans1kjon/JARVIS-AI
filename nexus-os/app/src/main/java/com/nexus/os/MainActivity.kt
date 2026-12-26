package com.nexus.os

import android.os.Bundle
import android.content.Intent
import android.provider.Settings
import android.net.Uri
import android.speech.RecognizerIntent
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val Night = Color(0xFF050B16)
private val Panel = Color(0xFF0D1B2E)
private val Blue = Color(0xFF42A5F5)
private val Muted = Color(0xFF91A8C4)

data class NexusModule(
    val name: String,
    val subtitle: String,
    val symbol: String,
    val description: String
)

private val modules = listOf(
    NexusModule("NEXUS AI", "Голосовой интеллект", "◉", "Персональный помощник. Голосовой ввод и ответы, быстрые команды и история диалога. Фоновое пробуждение добавим отдельно с явным разрешением."),
    NexusModule("NEXUS Control", "Управление устройствами", "⌘", "Центр быстрых действий: системные настройки, подключённые Bluetooth-устройства и доступные Android-переключатели. Некоторые переключатели требуют системного подтверждения."),
    NexusModule("NEXUS Garage", "Автомобильный центр", "⚙", "Каталог автомобилей, справочник обслуживания, поиск неисправностей и подготовка к подключению OBD-II адаптера."),
    NexusModule("NEXUS World", "Интерактивный 3D-мир", "◎", "Основа интерактивной карты и 3D-сцены. Реальные 3D-города, модели и навигационные данные будут подключаться отдельными этапами."),
    NexusModule("NEXUS Studio", "Творческая лаборатория", "✦", "Рабочее пространство для изображений, видео и анимации. Генерация будет подключаться через выбранные сервисы и API."),
    NexusModule("NEXUS Security", "Цифровая защита", "⬡", "Проверка надёжности паролей локально, советы по защите аккаунтов и анализ подозрительных ссылок без сбора чужих личных данных.")
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { NexusApp() }
    }
}

@Composable
private fun NexusApp() {
    var selected by remember { mutableStateOf<NexusModule?>(null) }
    val context = LocalContext.current
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = Blue,
            background = Night,
            surface = Panel,
            onBackground = Color.White,
            onSurface = Color.White
        )
    ) {
        Surface(modifier = Modifier.fillMaxSize(), color = Night) {
            if (selected == null) {
                Dashboard(
                    onOpen = { selected = it },
                    onSwitchHome = {
                        context.startActivity(Intent(Settings.ACTION_HOME_SETTINGS))
                    }
                )
            } else {
                ModulePage(
                    module = selected!!,
                    onBack = { selected = null },
                    onAction = { launchModuleAction(context, selected!!) }
                )
            }
        }
    }
}

@Composable
private fun Dashboard(onOpen: (NexusModule) -> Unit, onSwitchHome: () -> Unit) {
    Column(
        modifier = Modifier.fillMaxSize().background(Night).statusBarsPadding().padding(horizontal = 20.dp)
    ) {
        Spacer(Modifier.height(18.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text("NEXUS", color = Color.White, fontSize = 30.sp, fontWeight = FontWeight.Black, letterSpacing = 5.sp)
                Text("JARVIS EDITION  •  SYSTEM ONLINE", color = Blue, fontSize = 10.sp, letterSpacing = 1.5.sp)
            }
            Box(
                modifier = Modifier.size(46.dp).background(Panel, RoundedCornerShape(50)),
                contentAlignment = Alignment.Center
            ) {
                Text("N", color = Blue, fontSize = 25.sp, fontWeight = FontWeight.Bold)
            }
        }
        Spacer(Modifier.height(26.dp))
        Text("ДОБРО ПОЖАЛОВАТЬ", color = Muted, fontSize = 11.sp, letterSpacing = 2.sp)
        Text("Твой цифровой мир.", color = Color.White, fontSize = 25.sp, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(18.dp))
        Row(
            modifier = Modifier.fillMaxWidth().background(Panel, RoundedCornerShape(18.dp)).padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(Modifier.size(10.dp).background(Color(0xFF42D6A4), RoundedCornerShape(50)))
            Spacer(Modifier.width(10.dp))
            Column {
                Text("NEXUS CORE", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                Text("Интерфейс запущен • Android Launcher", color = Muted, fontSize = 11.sp)
            }
        }
        Spacer(Modifier.height(14.dp))
        Button(
            onClick = onSwitchHome,
            modifier = Modifier.fillMaxWidth().height(52.dp),
            shape = RoundedCornerShape(14.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = Color(0xFF12345A),
                contentColor = Color.White
            )
        ) {
            Text("⇄  СМЕНИТЬ ГЛАВНЫЙ ЭКРАН", fontSize = 12.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.5.sp)
        }
        Spacer(Modifier.height(22.dp))
        Text("МОДУЛИ СИСТЕМЫ", color = Muted, fontSize = 11.sp, letterSpacing = 2.sp)
        Spacer(Modifier.height(12.dp))
        LazyVerticalGrid(
            columns = GridCells.Fixed(2),
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            contentPadding = PaddingValues(bottom = 18.dp)
        ) {
            items(modules) { module ->
                ModuleCard(module = module, onClick = { onOpen(module) })
            }
        }
        Text(
            "NEXUS OS  •  BUILD 1.0.0  •  PERSONAL EDITION",
            color = Color(0xFF536984),
            fontSize = 9.sp,
            letterSpacing = 1.sp,
            modifier = Modifier.align(Alignment.CenterHorizontally).padding(bottom = 14.dp)
        )
    }
}

@Composable
private fun ModuleCard(module: NexusModule, onClick: () -> Unit) {
    Column(
        modifier = Modifier.fillMaxWidth().height(142.dp)
            .background(Panel, RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
            .padding(15.dp),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Text(module.symbol, color = Blue, fontSize = 27.sp, fontWeight = FontWeight.Light)
        Column {
            Text(module.name, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(3.dp))
            Text(module.subtitle, color = Muted, fontSize = 10.sp)
        }
    }
}

@Composable
private fun ModulePage(module: NexusModule, onBack: () -> Unit, onAction: () -> Unit) {
    Column(
        modifier = Modifier.fillMaxSize().background(Night).statusBarsPadding().padding(22.dp)
    ) {
        Text("‹  НАЗАД", color = Blue, fontSize = 14.sp, modifier = Modifier.clickable(onClick = onBack).padding(vertical = 12.dp))
        Spacer(Modifier.height(32.dp))
        Text(module.symbol, color = Blue, fontSize = 54.sp)
        Spacer(Modifier.height(14.dp))
        Text(module.name, color = Color.White, fontSize = 25.sp, fontWeight = FontWeight.Bold)
        Text(module.subtitle, color = Blue, fontSize = 13.sp)
        Spacer(Modifier.height(24.dp))
        Text(module.description, color = Muted, fontSize = 15.sp, lineHeight = 23.sp)
        Spacer(Modifier.height(24.dp))
        val actionLabel = when (module.name) {
            "NEXUS AI" -> "🎙  ЗАПУСТИТЬ ГОЛОСОВОЙ ВВОД"
            "NEXUS Control" -> "⚙  ОТКРЫТЬ УПРАВЛЕНИЕ ANDROID"
            "NEXUS Garage" -> "⌁  ПОДКЛЮЧИТЬ OBD-II ПО BLUETOOTH"
            "NEXUS World" -> "◎  ОТКРЫТЬ КАРТУ"
            "NEXUS Studio" -> "✦  ВЫБРАТЬ ФОТО ИЛИ ВИДЕО"
            else -> "⬡  ОТКРЫТЬ НАСТРОЙКИ БЕЗОПАСНОСТИ"
        }
        Button(
            onClick = onAction,
            modifier = Modifier.fillMaxWidth().height(54.dp),
            shape = RoundedCornerShape(14.dp),
            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF12345A))
        ) {
            Text(actionLabel, fontSize = 11.sp, fontWeight = FontWeight.Bold)
        }
        Spacer(Modifier.height(24.dp))
        Text(
            "МОДУЛЬ ВКЛЮЧЁН В NEXUS CORE",
            color = Color(0xFF42D6A4),
            fontSize = 10.sp,
            letterSpacing = 1.2.sp
        )
        Spacer(Modifier.height(10.dp))
        Text(
            "Это стартовая версия интерфейса. Рабочие функции модуля будут реализовываться поэтапно и проверяться на устройстве.",
            color = Muted,
            fontSize = 12.sp,
            lineHeight = 19.sp
        )
    }
}


private fun launchModuleAction(context: android.content.Context, module: NexusModule) {
    val intent = when (module.name) {
        "NEXUS AI" -> Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "ru-RU")
            putExtra(RecognizerIntent.EXTRA_PROMPT, "Скажите команду")
        }
        "NEXUS Control" -> Intent(Settings.ACTION_SETTINGS)
        "NEXUS Garage" -> Intent(Settings.ACTION_BLUETOOTH_SETTINGS)
        "NEXUS World" -> Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q=Dushanbe"))
        "NEXUS Studio" -> Intent(Intent.ACTION_GET_CONTENT).apply {
            type = "*/*"
            putExtra(Intent.EXTRA_MIME_TYPES, arrayOf("image/*", "video/*"))
        }
        else -> Intent(Settings.ACTION_SECURITY_SETTINGS)
    }
    try {
        context.startActivity(intent)
    } catch (_: Exception) {
        Toast.makeText(context, "Это действие не поддерживается на данном устройстве", Toast.LENGTH_LONG).show()
    }
}
