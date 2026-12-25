package com.jarvis.ai

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.speech.RecognizerIntent
import android.speech.tts.TextToSpeech
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Send
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val Midnight = Color(0xFF07111F)
private val Cyan = Color(0xFF55DFFF)
private val Muted = Color(0xFF9CB5C8)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { JarvisApp() }
    }
}

private data class ChatMessage(val text: String, val fromJarvis: Boolean)

@Composable
private fun JarvisApp() {
    val context = LocalContext.current
    val pulseTransition = rememberInfiniteTransition(label = "jarvis_pulse")
    val pulseScale by pulseTransition.animateFloat(initialValue = 0.94f, targetValue = 1.06f, animationSpec = infiniteRepeatable(animation = tween(1400), repeatMode = RepeatMode.Reverse), label = "pulse_scale")
    var status by remember { mutableStateOf("СИСТЕМА ГОТОВА") }
    var input by remember { mutableStateOf("") }
    val messages = remember {
        mutableStateListOf(ChatMessage("Добрый вечер. Я JARVIS. Чем могу помочь?", true))
    }
    var tts by remember { mutableStateOf<TextToSpeech?>(null) }
    var ttsReady by remember { mutableStateOf(false) }

    DisposableEffect(context) {
        lateinit var engine: TextToSpeech
        engine = TextToSpeech(context) { result ->
            ttsReady = result == TextToSpeech.SUCCESS
            if (result == TextToSpeech.SUCCESS) {
                engine.language = Locale("ru", "RU")
            }
        }
        tts = engine
        onDispose {
            engine.stop()
            engine.shutdown()
            tts = null
        }
    }

    fun speak(text: String) {
        if (ttsReady) tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "jarvis_reply")
    }

    fun respondTo(commandText: String) {
        val command = commandText.trim()
        if (command.isEmpty()) return
        messages.add(ChatMessage(command, false))
        val normalized = command.lowercase(Locale.ROOT)
        val reply = when {
            normalized.contains("привет") || normalized.contains("здравств") ->
                "Здравствуйте. Система JARVIS активна."
            normalized.contains("время") ->
                "Сейчас " + SimpleDateFormat("HH:mm", Locale("ru", "RU")).format(Date())
            normalized.contains("дата") || normalized.contains("число") ->
                "Сегодня " + SimpleDateFormat("d MMMM yyyy", Locale("ru", "RU")).format(Date())
            normalized.contains("ютуб") || normalized.contains("youtube") -> {
                val intent = context.packageManager.getLaunchIntentForPackage("com.google.android.youtube")
                    ?: Intent(Intent.ACTION_VIEW, android.net.Uri.parse("https://www.youtube.com"))
                context.startActivity(intent)
                "Открываю YouTube."
            }
            normalized.contains("браузер") || normalized.contains("интернет") ->
                "Открываю браузер.".also {
                    context.startActivity(Intent(Intent.ACTION_VIEW, android.net.Uri.parse("https://www.google.com")))
                }
            normalized.contains("камер") -> {
                context.startActivity(Intent("android.media.action.IMAGE_CAPTURE"))
                "Запускаю камеру."
            }
            normalized.contains("настройк") -> {
                context.startActivity(Intent(android.provider.Settings.ACTION_SETTINGS))
                "Открываю настройки Android."
            }
            normalized.contains("помощь") || normalized.contains("что ты умеешь") ->
                "Я могу сообщить время и дату, открыть YouTube, браузер, камеру и настройки. Подключение полноценного ИИ пока не настроено."
            else ->
                "Я получил сообщение: $command. Для свободного общения нужно подключить защищённый ИИ-сервер. Сейчас я выполняю базовые команды локально."
        }
        messages.add(ChatMessage(reply, true))
        status = "КОМАНДА ОБРАБОТАНА"
        speak(reply)
    }

    val speechLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val spoken = result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()
            if (!spoken.isNullOrBlank()) {
                input = spoken
                respondTo(spoken)
                input = ""
            } else {
                status = "РЕЧЬ НЕ РАСПОЗНАНА"
            }
        } else {
            status = "ГОЛОСОВОЙ ВВОД ОТМЕНЁН"
        }
    }

    MaterialTheme(colorScheme = darkColorScheme(
        primary = Cyan,
        background = Midnight,
        surface = Color(0xFF102438),
        onBackground = Color.White,
        onSurface = Color.White
    )) {
        Column(
            modifier = Modifier.fillMaxSize().background(
                Brush.verticalGradient(listOf(Color(0xFF10263A), Midnight, Color(0xFF030810)))
            ).padding(horizontal = 20.dp, vertical = 18.dp)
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
                IconButton(onClick = {
                    context.startActivity(Intent(android.provider.Settings.ACTION_SETTINGS))
                }) {
                    Icon(Icons.Default.Settings, contentDescription = "Настройки", tint = Muted)
                }
            }

            Spacer(Modifier.height(18.dp))
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                Box(
                    Modifier.size(116.dp).graphicsLayer { scaleX = pulseScale; scaleY = pulseScale }.background(
                        Brush.radialGradient(listOf(Color(0xFF1B5975), Color(0xFF0A2034), Color.Transparent)),
                        CircleShape
                    ),
                    contentAlignment = Alignment.Center
                ) {
                    Text("J", color = Cyan, fontSize = 62.sp, fontWeight = FontWeight.Light)
                }
            }
            Text(status, color = Cyan, fontSize = 11.sp, letterSpacing = 2.sp, textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 12.dp))

            LazyColumn(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(messages) { item ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = if (item.fromJarvis) Arrangement.Start else Arrangement.End
                    ) {
                        Surface(
                            color = if (item.fromJarvis) Color(0xCC102438) else Color(0xFF12445D),
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier.widthIn(max = 300.dp)
                        ) {
                            Text(item.text, color = Color.White, fontSize = 14.sp, modifier = Modifier.padding(13.dp))
                        }
                    }
                }
            }

            Surface(color = Color(0xCC102438), shape = RoundedCornerShape(22.dp), modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("ГОЛОСОВОЙ ИНТЕРФЕЙС", color = Muted, fontSize = 10.sp, letterSpacing = 2.sp)
                    Spacer(Modifier.height(10.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(
                            value = input,
                            onValueChange = { input = it },
                            modifier = Modifier.weight(1f),
                            placeholder = { Text("Напиши команду…", color = Muted) },
                            singleLine = true
                        )
                        IconButton(onClick = { respondTo(input); input = "" }) {
                            Icon(Icons.Default.Send, contentDescription = "Отправить", tint = Cyan)
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    FilledIconButton(
                        onClick = {
                            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                                putExtra(RecognizerIntent.EXTRA_LANGUAGE, "ru-RU")
                                putExtra(RecognizerIntent.EXTRA_PROMPT, "Говорите, я слушаю")
                            }
                            try {
                                speechLauncher.launch(intent)
                                status = "СЛУШАЮ…"
                            } catch (_: Exception) {
                                status = "НЕТ СЛУЖБЫ РАСПОЗНАВАНИЯ РЕЧИ"
                            }
                        },
                        modifier = Modifier.size(64.dp),
                        colors = IconButtonDefaults.filledIconButtonColors(containerColor = Color(0xFF123F59))
                    ) {
                        Text("🎙", fontSize = 30.sp)
                    }
                    Text("Нажми и произнеси команду", color = Muted, fontSize = 12.sp, modifier = Modifier.padding(top = 7.dp))
                }
            }
            Text("JARVIS AI • ANDROID 1.2.0", color = Color(0xFF668398), fontSize = 10.sp,
                letterSpacing = 1.5.sp, modifier = Modifier.fillMaxWidth().padding(top = 12.dp), textAlign = TextAlign.Center)
        }
    }
}
