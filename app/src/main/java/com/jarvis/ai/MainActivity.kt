package com.jarvis.ai

import android.Manifest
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
import androidx.compose.runtime.LaunchedEffect
import com.google.android.gms.common.api.ApiException
import com.google.android.gms.auth.api.signin.GoogleSignInOptions
import com.google.android.gms.auth.api.signin.GoogleSignIn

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

private fun normalizedText(value: String): String =
    value.lowercase(Locale.ROOT).replace(Regex("[^\\p{L}\\p{N}]"), "")

internal fun launchInstalledApp(context: android.content.Context, command: String): String? {
    val requested = command.lowercase(Locale.ROOT)
        .replace(Regex("^(пожалуйста\\s*)?(открой|запусти|включи|перейди в|зайди в|открывай)\\s*"), "")
        .trim()
        .replace(Regex("[.!?]+$"), "")
    if (requested.isBlank()) return null

    val aliases = listOf(
        listOf("whatsapp", "ватсап", "вотсап") to "com.whatsapp",
        listOf("telegram", "телеграм", "телеграмм") to "org.telegram.messenger",
        listOf("youtube", "ютуб") to "com.google.android.youtube",
        listOf("instagram", "инстаграм") to "com.instagram.android",
        listOf("tiktok", "тикток") to "com.zhiliaoapp.musically",
        listOf("facebook", "фейсбук") to "com.facebook.katana",
        listOf("chrome", "хром") to "com.android.chrome",
        listOf("gmail", "почта", "джимейл") to "com.google.android.gm",
        listOf("maps", "карты", "гугл карты") to "com.google.android.apps.maps",
        listOf("camera", "камера") to "com.android.camera"
    )
    val normalizedRequest = normalizedText(requested)
    val packageAlias = aliases.firstOrNull { entry ->
        entry.first.any { normalizedRequest.contains(normalizedText(it)) }
    }?.second
    if (packageAlias != null) {
        val launch = context.packageManager.getLaunchIntentForPackage(packageAlias)
        if (launch != null) {
            launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(launch)
            return "Открываю $requested."
        }
    }

    val launcher = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
    val matches = context.packageManager.queryIntentActivities(launcher, 0)
    val match = matches.firstOrNull { info ->
        val label = normalizedText(info.loadLabel(context.packageManager).toString())
        label == normalizedRequest || label.contains(normalizedRequest) || normalizedRequest.contains(label)
    } ?: return null

    val launch = context.packageManager.getLaunchIntentForPackage(match.activityInfo.packageName) ?: return null
    launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    context.startActivity(launch)
    return "Открываю ${match.loadLabel(context.packageManager)}."
}

internal fun openSystemPanel(context: android.content.Context, kind: String): String {
    val intent = when (kind) {
        "wifi" -> if (android.os.Build.VERSION.SDK_INT >= 29)
            Intent(android.provider.Settings.Panel.ACTION_WIFI)
        else Intent(android.provider.Settings.ACTION_WIFI_SETTINGS)
        "bluetooth" -> Intent(android.provider.Settings.ACTION_BLUETOOTH_SETTINGS)
        "internet" -> if (android.os.Build.VERSION.SDK_INT >= 29)
            Intent(android.provider.Settings.Panel.ACTION_INTERNET_CONNECTIVITY)
        else Intent(android.provider.Settings.ACTION_WIRELESS_SETTINGS)
        "display" -> Intent(android.provider.Settings.ACTION_DISPLAY_SETTINGS)
        "sound" -> Intent(android.provider.Settings.ACTION_SOUND_SETTINGS)
        "location" -> Intent(android.provider.Settings.ACTION_LOCATION_SOURCE_SETTINGS)
        else -> Intent(android.provider.Settings.ACTION_SETTINGS)
    }
    intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    context.startActivity(intent)
    return when (kind) {
        "wifi" -> "Открываю панель Wi-Fi. Переключение подтвердите в системном окне."
        "bluetooth" -> "Открываю панель Bluetooth. Переключение подтвердите в системном окне."
        "internet" -> "Открываю настройки подключения к интернету."
        "display" -> "Открываю настройки экрана и яркости."
        "sound" -> "Открываю настройки звука."
        "location" -> "Открываю настройки геолокации. Переключение доступно в системе."
        else -> "Открываю системные настройки."
    }
}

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

    var cloudSessionToken by remember { mutableStateOf(securePrefs.getString("account_session", "") ?: "") }
    var cloudSyncStatus by remember { mutableStateOf("Облачная синхронизация готовится") }
    val cloudHandler = remember { Handler(Looper.getMainLooper()) }
    var pendingCloudSync by remember { mutableStateOf<Runnable?>(null) }

    fun cloudBaseUrl(): String {
        val configured = endpoint.trim()
        val base = if (configured.isBlank()) "https://jarvis-ai-1-vqhx.onrender.com"
            else configured.substringBefore("/api/chat").trimEnd('/')
        return base
    }

    fun localCloudData(): JSONObject {
        val history = try { JSONArray(prefs.getString("chat_history", "[]") ?: "[]") }
            catch (_: Exception) { JSONArray() }
        return JSONObject()
            .put("schemaVersion", 1)
            .put("chatHistory", history)
            .put("settings", JSONObject().put("aiEndpoint", endpoint.trim()))
    }

    fun pushCloudData() {
        val token = cloudSessionToken
        if (token.isBlank()) return
        val payload = localCloudData().toString()
        val base = cloudBaseUrl()
        Thread {
            var ok = false
            try {
                val conn = (URL("$base/sync").openConnection() as HttpURLConnection).apply {
                    requestMethod = "PUT"
                    connectTimeout = 15000
                    readTimeout = 20000
                    doOutput = true
                    setRequestProperty("Content-Type", "application/json; charset=utf-8")
                    setRequestProperty("Authorization", "Bearer $token")
                }
                conn.outputStream.use { it.write(JSONObject().put("data", JSONObject(payload)).toString().toByteArray(Charsets.UTF_8)) }
                ok = conn.responseCode in 200..299
                conn.disconnect()
            } catch (_: Exception) { }
            Handler(Looper.getMainLooper()).post {
                cloudSyncStatus = if (ok) "Данные сохранены в облаке" else "Облачное сохранение ожидает подключения"
            }
        }.start()
    }

    fun scheduleCloudSync() {
        pendingCloudSync?.let { cloudHandler.removeCallbacks(it) }
        val job = Runnable { pushCloudData() }
        pendingCloudSync = job
        cloudHandler.postDelayed(job, 1200)
    }

    fun saveHistory() {
        val array = JSONArray()
        messages.takeLast(100).forEach { item ->
            array.put(JSONObject().put("text", item.text).put("fromJarvis", item.fromJarvis))
        }
        prefs.edit().putString("chat_history", array.toString()).apply()
        scheduleCloudSync()
    }


    fun syncAccount(token: String) {
        val base = cloudBaseUrl()
        Thread {
            var restoredHistory: JSONArray? = null
            var restoredEndpoint: String? = null
            var uploadedLocal = false
            var success = false
            try {
                val get = (URL("$base/sync").openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    connectTimeout = 15000
                    readTimeout = 20000
                    setRequestProperty("Authorization", "Bearer $token")
                }
                val code = get.responseCode
                val body = (if (code in 200..299) get.inputStream else get.errorStream)
                    ?.bufferedReader()?.use { it.readText() }.orEmpty()
                get.disconnect()
                if (code == 200) {
                    val cloud = JSONObject(body).optJSONObject("data") ?: JSONObject()
                    val cloudHistory = cloud.optJSONArray("chatHistory") ?: JSONArray()
                    val local = localCloudData()
                    val localHistory = local.optJSONArray("chatHistory") ?: JSONArray()
                    if ((cloud.length() == 0 || cloudHistory.length() == 0) && localHistory.length() > 0) {
                        val put = (URL("$base/sync").openConnection() as HttpURLConnection).apply {
                            requestMethod = "PUT"
                            connectTimeout = 15000
                            readTimeout = 20000
                            doOutput = true
                            setRequestProperty("Content-Type", "application/json; charset=utf-8")
                            setRequestProperty("Authorization", "Bearer $token")
                        }
                        put.outputStream.use {
                            it.write(JSONObject().put("data", local).toString().toByteArray(Charsets.UTF_8))
                        }
                        uploadedLocal = put.responseCode in 200..299
                        put.disconnect()
                    } else {
                        if (cloudHistory.length() > 0) restoredHistory = cloudHistory
                        restoredEndpoint = cloud.optJSONObject("settings")?.optString("aiEndpoint")
                            ?.takeIf { !it.isNullOrBlank() }
                    }
                    success = true
                }
            } catch (_: Exception) { }
            Handler(Looper.getMainLooper()).post {
                if (restoredHistory != null) {
                    prefs.edit().putString("chat_history", restoredHistory.toString()).apply()
                    messages.clear()
                    for (i in 0 until restoredHistory!!.length()) {
                        val item = restoredHistory!!.optJSONObject(i) ?: continue
                        messages.add(ChatMessage(item.optString("text"), item.optBoolean("fromJarvis")))
                    }
                }
                if (!restoredEndpoint.isNullOrBlank()) {
                    endpoint = restoredEndpoint!!
                    prefs.edit().putString("ai_endpoint", endpoint).apply()
                }
                cloudSyncStatus = when {
                    uploadedLocal -> "История этого телефона перенесена в облако"
                    success -> "Аккаунт JARVIS синхронизирован"
                    else -> "Не удалось подключиться к облаку"
                }
                if (success && !uploadedLocal) scheduleCloudSync()
            }
        }.start()
    }

    fun completeGoogleLogin(idToken: String) {
        val base = cloudBaseUrl()
        Thread {
            var session: String? = null
            try {
                val conn = (URL("$base/auth/google").openConnection() as HttpURLConnection).apply {
                    requestMethod = "POST"
                    connectTimeout = 15000
                    readTimeout = 20000
                    doOutput = true
                    setRequestProperty("Content-Type", "application/json; charset=utf-8")
                }
                conn.outputStream.use {
                    it.write(JSONObject().put("idToken", idToken).toString().toByteArray(Charsets.UTF_8))
                }
                val code = conn.responseCode
                val body = (if (code in 200..299) conn.inputStream else conn.errorStream)
                    ?.bufferedReader()?.use { it.readText() }.orEmpty()
                if (code in 200..299) session = JSONObject(body).optString("token").takeIf { it.isNotBlank() }
                conn.disconnect()
            } catch (_: Exception) { }
            Handler(Looper.getMainLooper()).post {
                if (!session.isNullOrBlank()) {
                    cloudSessionToken = session!!
                    securePrefs.edit().putString("account_session", session).apply()
                    cloudSyncStatus = "Google-аккаунт подключён"
                    syncAccount(session!!)
                } else {
                    cloudSyncStatus = "Google-вход не настроен на сервере"
                }
            }
        }.start()
    }

    val googleSignInOptions = remember {
        GoogleSignInOptions.Builder(GoogleSignInOptions.DEFAULT_SIGN_IN)
            .requestEmail()
            .requestIdToken(context.getString(R.string.default_web_client_id))
            .build()
    }
    val googleSignInClient = remember { GoogleSignIn.getClient(context, googleSignInOptions) }
    val googleSignInLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        try {
            val account = GoogleSignIn.getSignedInAccountFromIntent(result.data)
                .getResult(ApiException::class.java)
            val idToken = account.idToken
            if (!idToken.isNullOrBlank()) completeGoogleLogin(idToken)
            else cloudSyncStatus = "Google не выдал токен входа"
        } catch (_: Exception) {
            cloudSyncStatus = "Вход Google отменён или не завершён"
        }
    }

    LaunchedEffect(Unit) {
        val webClientId = context.getString(R.string.default_web_client_id)
        if (webClientId.contains("YOUR_WEB_CLIENT_ID")) {
            cloudSyncStatus = "Нужно настроить Google OAuth и базу данных на сервере"
        } else if (cloudSessionToken.isNotBlank()) {
            syncAccount(cloudSessionToken)
        } else {
            googleSignInClient.silentSignIn().addOnCompleteListener { task ->
                if (task.isSuccessful) {
                    val token = task.result?.idToken
                    if (!token.isNullOrBlank()) completeGoogleLogin(token)
                    else googleSignInLauncher.launch(googleSignInClient.signInIntent)
                } else {
                    googleSignInLauncher.launch(googleSignInClient.signInIntent)
                }
            }
        }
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
        messages.takeLast(9).dropLast(1).forEach { m ->
            historyPayload.put(JSONObject().put("role", if (m.fromJarvis) "assistant" else "user").put("content", m.text))
        }
        val requestPayload = JSONObject().put("message", userText).put("history", historyPayload).toString()
        busy = true
        status = "JARVIS ДУМАЕТ…"
        Thread {
            var answer: String? = null
            var error: String? = null
            var connection: HttpURLConnection? = null
            try {
                val conn = (URL(target).openConnection() as HttpURLConnection).apply {
                    requestMethod = "POST"
                    connectTimeout = 30000
                    readTimeout = 35000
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
        val accessibilityReply = JarvisAccessibilityService.dispatch(command)
        if (accessibilityReply != null) {
            messages.add(ChatMessage(accessibilityReply, true))
            saveHistory()
            status = "УПРАВЛЕНИЕ ЭКРАНОМ"
            speak(accessibilityReply)
            return
        }
        val normalized = command.lowercase(Locale.ROOT)
        val reply = when {
            normalized.contains("привет") || normalized.contains("здравств") ->
                "Здравствуйте. Система JARVIS активна."
            normalized.contains("время") ->
                "Сейчас " + SimpleDateFormat("HH:mm", Locale("ru", "RU")).format(Date())
            normalized.contains("дата") || normalized.contains("число") ->
                "Сегодня " + SimpleDateFormat("d MMMM yyyy", Locale("ru", "RU")).format(Date())
            normalized.contains("включи wi-fi") || normalized.contains("включи wifi") ||
                normalized.contains("открой wi-fi") || normalized.contains("открой wifi") ||
                normalized.contains("выключи wi-fi") || normalized.contains("выключи wifi") ->
                openSystemPanel(context, "wifi")
            normalized.contains("включи bluetooth") || normalized.contains("открой bluetooth") ||
                normalized.contains("выключи bluetooth") || normalized.contains("включи блютуз") ||
                normalized.contains("выключи блютуз") || normalized.contains("открой блютуз") ->
                openSystemPanel(context, "bluetooth")
            normalized.contains("мобильн") && (normalized.contains("интернет") || normalized.contains("данн")) ->
                openSystemPanel(context, "internet")
            normalized.contains("яркост") || normalized.contains("экран") ->
                openSystemPanel(context, "display")
            normalized.contains("громкост") || normalized.contains("звук") ->
                openSystemPanel(context, "sound")
            normalized.contains("геолокац") || normalized.contains("местоположен") || normalized.contains("gps") ->
                openSystemPanel(context, "location")
            normalized.contains("быстрые настройки") || normalized.contains("шторк") -> {
                context.startActivity(Intent(android.provider.Settings.ACTION_SETTINGS))
                "Открываю системные настройки. Быструю шторку можно открыть свайпом сверху."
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
            normalized.startsWith("открой ") || normalized.startsWith("запусти ") ||
                normalized.startsWith("зайди в ") || normalized.startsWith("включи ") ->
                launchInstalledApp(context, command)
            normalized.contains("помощь") || normalized.contains("что ты умеешь") ->
                "Я могу открывать установленные приложения, управлять экраном командами «Назад» и «Домой», открывать уведомления и быстрые настройки, нажимать и удерживать видимые элементы, выполнять свайпы и прокрутку, открывать панели Wi-Fi, Bluetooth, интернета, экрана, звука и геолокации, а также отвечать через ИИ. Для управления экраном включи службу JARVIS в специальных возможностях. Защищённые переключатели Android требуют системного подтверждения."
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

    var backgroundListening by remember { mutableStateOf(false) }
    fun startBackgroundService() {
        val serviceIntent = Intent(context, JarvisVoiceService::class.java).setAction(JarvisVoiceService.ACTION_START)
        context.startForegroundService(serviceIntent)
        backgroundListening = true
        status = "ФОНОВОЕ ПРОСЛУШИВАНИЕ"
    }
    val microphonePermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) startBackgroundService()
        else status = "ДЛЯ ФОНОВОГО РЕЖИМА НУЖЕН МИКРОФОН"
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
                    Spacer(Modifier.height(10.dp))
                    OutlinedButton(
                        onClick = {
                            if (backgroundListening) {
                                context.startService(Intent(context, JarvisVoiceService::class.java).setAction(JarvisVoiceService.ACTION_STOP))
                                backgroundListening = false
                                status = "ФОНОВОЕ ПРОСЛУШИВАНИЕ ОСТАНОВЛЕНО"
                            } else if (context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == android.content.pm.PackageManager.PERMISSION_GRANTED) {
                                startBackgroundService()
                            } else {
                                microphonePermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(if (backgroundListening) "Остановить JARVIS в фоне" else "Запустить JARVIS в фоне")
                    }
                    Text("В фоновом режиме сначала скажи «Джарвис», затем команду. Остановить можно здесь или через уведомление.", color = Muted, fontSize = 11.sp, textAlign = TextAlign.Center)
                }
            }
            Text("JARVIS AI • ANDROID 1.9.0", color = Color(0xFF668398), fontSize = 10.sp,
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
                        Text(cloudSyncStatus, color = Cyan, fontSize = 12.sp)
                        OutlinedButton(onClick = {
                            showSettings = false
                            context.startActivity(Intent(android.provider.Settings.ACTION_ACCESSIBILITY_SETTINGS))
                        }, modifier = Modifier.fillMaxWidth()) {
                            Text("Включить управление экраном")
                        }
                        Text("После открытия системного раздела найди JARVIS AI и включи службу вручную. Разрешение можно отключить в любой момент.")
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
                        scheduleCloudSync()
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
