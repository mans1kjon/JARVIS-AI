package com.jarvis.ai

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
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
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.net.HttpURLConnection
import java.net.URL
import org.json.JSONArray
import org.json.JSONObject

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
    val prefs = remember { context.getSharedPreferences("jarvis_settings", android.content.Context.MODE_PRIVATE) }
    val securePrefs = remember {
        val masterKey = MasterKey.Builder(context).setKeyScheme(MasterKey.KeyScheme.AES256_GCM).build()
        EncryptedSharedPreferences.create(
            context,
            "jarvis_secure_settings",
            masterKey,
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
        )
    }
    var status by remember { mutableStateOf("СИСТЕМА ГОТОВА") }
    var input by remember { mutableStateOf("") }
    var showSettings by remember { mutableStateOf(false) }
    var endpoint by remember { mutableStateOf(prefs.getString("ai_endpoint", "") ?: "") }
    var accessToken by remember { mutableStateOf(securePrefs.getString("access_token", "") ?: "") }
    var busy by remember { mutableStateOf(false) }
    val messages = remember {
        val saved = mutableStateListOf<ChatMessage>()
        val raw = prefs.getString("chat_history", null)
        if (!raw.isNullOrBlank()) {
            try {
                val array = JSONArray(raw)
                for (i in 0 until array.length()) {
                    val item = array.getJSONObject(i)
                    saved.add(ChatMessage(item.optString("text"), item.optBoolean("fromJarvis")))
                }
            } catch (_: Exception) { saved.clear() }
        }
        if (saved.isEmpty()) saved.add(ChatMessage("Добрый вечер. Я JARVIS. Чем могу помочь?", true))
        saved
    }

    fun saveHistory() {
        val array = JSONArray()
        messages.takeLast(100).forEach { item ->
            array.put(JSONObject().put("text", item.text).put("fromJarvis", item.fromJarvis))
        }
        prefs.edit().putString("chat_history", array.toString()).apply()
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

    fun askAi(userText: String) {
        val target = endpoint.trim()
        if (target.isBlank()) {
            val reply = "Локальные команды работают. Для ИИ-чата открой настройки и укажи HTTPS-адрес своего JARVIS API. Ключ провайдера должен храниться на сервере."
            messages.add(ChatMessage(reply, true)); saveHistory(); status = "НУЖЕН АДРЕС ИИ-СЕРВЕРА"; speak(reply); return
        }
        if (!target.startsWith("https://", ignoreCase = true)) {
            val reply = "Адрес ИИ-сервера должен начинаться с HTTPS. Незащищённые HTTP-подключения запрещены."
            messages.add(ChatMessage(reply, true)); saveHistory(); status = "НЕЗАЩИЩЁННЫЙ АДРЕС"; speak(reply); return
        }
        val requestToken = accessToken.trim()
        val historyPayload = JSONArray()
        messages.takeLast(21).dropLast(1).forEach { m ->
            historyPayload.put(JSONObject().put("role", if (m.fromJarvis) "assistant" else "user").put("content", m.text))
        }
        val requestPayload = JSONObject().put("message", userText).put("history", historyPayload).toString()
        busy = true
        status = "СВЯЗЬ С ИИ-СЕРВЕРОМ…"
        Thread {
            var answer: String? = null
            var error: String? = null
            var connection: HttpURLConnection? = null
            try {
                val conn = (URL(target).openConnection() as HttpURLConnection).apply {
                    requestMethod = "POST"
                    connectTimeout = 90000
                    readTimeout = 90000
                    doOutput = true
                    setRequestProperty("Content-Type", "application/json; charset=utf-8")
                    setRequestProperty("Accept", "application/json")
                    if (requestToken.isNotBlank()) setRequestProperty("Authorization", "Bearer $requestToken")
                }
                connection = conn
                conn.outputStream.use { it.write(requestPayload.toByteArray(Charsets.UTF_8)) }
                val code = conn.responseCode
                val stream = if (code in 200..299) conn.inputStream else conn.errorStream
                val body = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
                if (code in 200..299) answer = JSONObject(body).optString("reply").takeIf { it.isNotBlank() }
                else error = "Сервер вернул ошибку HTTP $code."
                if (answer == null && error == null) error = "Ответ сервера не содержит поле reply."
            } catch (e: Exception) {
                val detail = e.message?.takeIf { it.isNotBlank() }?.take(120) ?: e.javaClass.simpleName
                error = "Ошибка соединения: $detail. Проверь интернет и доступность сервера."
            } finally { connection?.disconnect() }
            Handler(Looper.getMainLooper()).post {
                val reply = answer ?: error ?: "Неизвестная ошибка."
                messages.add(ChatMessage(reply, true))
                saveHistory()
                busy = false
                status = if (answer != null) "ИИ НА СВЯЗИ" else "ОШИБКА СВЯЗИ"
                speak(reply)
            }
        }.start()
    }
    fun respondTo(commandText: String) {
        val command = commandText.trim()
        if (command.isEmpty()) return
        messages.add(ChatMessage(command, false))
        saveHistory()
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
                "Я могу сообщить время и дату, открыть YouTube, браузер, камеру и настройки. На обычные вопросы я обращаюсь к подключённому ИИ-серверу."
            else -> null
        }
        if (reply == null) {
            askAi(command)
            return
        }
        messages.add(ChatMessage(reply, true))
        saveHistory()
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
                IconButton(onClick = { showSettings = true }) {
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
                        enabled = !busy,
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
                    Text(if (busy) "JARVIS обрабатывает запрос…" else "Нажми и произнеси команду", color = Muted, fontSize = 12.sp, modifier = Modifier.padding(top = 7.dp))
                }
            }
            Text("JARVIS AI • ANDROID 1.4.0", color = Color(0xFF668398), fontSize = 10.sp,
                letterSpacing = 1.5.sp, modifier = Modifier.fillMaxWidth().padding(top = 12.dp), textAlign = TextAlign.Center)
        }
        if (showSettings) {
            AlertDialog(
                onDismissRequest = { showSettings = false },
                title = { Text("Настройки JARVIS") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("HTTPS-адрес API-сервера. Сервер должен принимать POST с полями message и history и возвращать JSON с полем reply.")
                        OutlinedTextField(
                            value = endpoint,
                            onValueChange = { endpoint = it },
                            label = { Text("HTTPS URL ИИ-сервера") },
                            placeholder = { Text("https://example.com/api/chat") },
                            singleLine = true
                        )
                        OutlinedTextField(
                            value = accessToken,
                            onValueChange = { accessToken = it },
                            label = { Text("Токен доступа к серверу") },
                            visualTransformation = PasswordVisualTransformation(),
                            singleLine = true
                        )
                        Text("Токен сохраняется в зашифрованном хранилище Android.")
                        TextButton(onClick = {
                            messages.clear()
                            messages.add(ChatMessage("История очищена. Я JARVIS, готов к работе.", true))
                            saveHistory()
                        }) { Text("Очистить историю чата") }
                    }
                },
                confirmButton = {
                    TextButton(onClick = {
                        prefs.edit().putString("ai_endpoint", endpoint.trim()).apply()
                        securePrefs.edit().putString("access_token", accessToken.trim()).apply()
                        showSettings = false
                        status = "НАСТРОЙКИ СОХРАНЕНЫ"
                    }) { Text("Сохранить") }
                },
                dismissButton = {
                    TextButton(onClick = { showSettings = false }) { Text("Закрыть") }
                }
            )
        }
    }
}
