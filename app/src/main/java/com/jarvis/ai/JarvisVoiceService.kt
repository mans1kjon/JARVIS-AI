package com.jarvis.ai

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class JarvisVoiceService : Service() {
    private val handler = Handler(Looper.getMainLooper())
    private var recognizer: SpeechRecognizer? = null
    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private var stopping = false
    private var processing = false

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
        tts = TextToSpeech(this) { result ->
            ttsReady = result == TextToSpeech.SUCCESS
            if (ttsReady) tts?.language = Locale("ru", "RU")
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopSelf()
            return START_NOT_STICKY
        }
        stopping = false
        val notification = buildNotification()
        if (Build.VERSION.SDK_INT >= 29) {
            startForeground(NOTIFICATION_ID, notification, android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE)
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            speak("На этом устройстве нет доступной службы распознавания речи.")
            handler.postDelayed({ stopSelf() }, 2500)
            return START_NOT_STICKY
        }
        startRecognition()
        return START_STICKY
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= 26) {
            val channel = NotificationChannel(CHANNEL_ID, "JARVIS — фоновый голос", NotificationManager.IMPORTANCE_LOW).apply {
                description = "Показывает, когда JARVIS ожидает голосовую команду."
            }
            getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }
    }

    private fun buildNotification(): Notification {
        val stopIntent = Intent(this, JarvisVoiceService::class.java).setAction(ACTION_STOP)
        val stopPending = PendingIntent.getService(
            this, 10, stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or if (Build.VERSION.SDK_INT >= 23) PendingIntent.FLAG_IMMUTABLE else 0
        )
        val openPending = PendingIntent.getActivity(
            this, 11, Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or if (Build.VERSION.SDK_INT >= 23) PendingIntent.FLAG_IMMUTABLE else 0
        )
        return Notification.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setContentTitle("JARVIS активен")
            .setContentText("Скажите: «Джарвис» и вашу команду")
            .setContentIntent(openPending)
            .setOngoing(true)
            .addAction(android.R.drawable.ic_media_pause, "Остановить", stopPending)
            .build()
    }

    private fun startRecognition(delay: Long = 350L) {
        if (stopping || processing) return
        handler.removeCallbacksAndMessages(null)
        handler.postDelayed({
            if (stopping || processing) return@postDelayed
            try {
                if (recognizer == null) {
                    recognizer = SpeechRecognizer.createSpeechRecognizer(this).also { speech ->
                        speech.setRecognitionListener(object : RecognitionListener {
                            override fun onReadyForSpeech(params: android.os.Bundle?) = Unit
                            override fun onBeginningOfSpeech() = Unit
                            override fun onRmsChanged(rmsdB: Float) = Unit
                            override fun onBufferReceived(buffer: ByteArray?) = Unit
                            override fun onEndOfSpeech() = Unit
                            override fun onEvent(eventType: Int, params: android.os.Bundle?) = Unit
                            override fun onPartialResults(partialResults: android.os.Bundle?) = Unit
                            override fun onError(error: Int) {
                                if (!stopping && !processing) startRecognition(if (error == SpeechRecognizer.ERROR_RECOGNIZER_BUSY) 1200L else 900L)
                            }
                            override fun onResults(results: android.os.Bundle?) {
                                val spoken = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()
                                if (!spoken.isNullOrBlank()) handleRecognized(spoken)
                                else startRecognition(400L)
                            }
                        })
                    }
                }
                val request = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE, "ru-RU")
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, "ru-RU")
                    putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
                    putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, false)
                    putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, packageName)
                }
                recognizer?.startListening(request)
            } catch (_: Exception) {
                startRecognition(1800L)
            }
        }, delay)
    }

    private fun handleRecognized(spoken: String) {
        val clean = spoken.trim()
        val normalized = clean.lowercase(Locale.ROOT)
        val wake = Regex("джарвис[ ,.!?]*", RegexOption.IGNORE_CASE)
        if (!normalized.contains("джарвис")) {
            startRecognition(250L)
            return
        }
        val command = clean.replace(wake, "").trim().trim(',', '.', '!', '?', ' ')
        if (command.isBlank()) {
            speak("Слушаю вас.")
            startRecognition(1500L)
            return
        }
        processing = true
        recognizer?.cancel()
        val reply = runLocalCommand(command)
        if (reply != null) {
            speak(reply)
            processing = false
            startRecognition(1400L)
        } else {
            askAi(command)
        }
    }

    private fun runLocalCommand(command: String): String? {
        val value = command.lowercase(Locale.ROOT)
        JarvisAccessibilityService.dispatch(command)?.let { return it }
        return try {
            when {
                value.contains("привет") || value.contains("здравств") ->
                    "Здравствуйте. Я на связи."
                value.contains("время") ->
                    "Сейчас " + SimpleDateFormat("HH:mm", Locale("ru", "RU")).format(Date())
                value.contains("дата") || value.contains("число") ->
                    "Сегодня " + SimpleDateFormat("d MMMM yyyy", Locale("ru", "RU")).format(Date())
                value.contains("wi-fi") || value.contains("wifi") ->
                    openSystemPanel(this, "wifi")
                value.contains("блютуз") || value.contains("bluetooth") ->
                    openSystemPanel(this, "bluetooth")
                value.contains("мобильн") && (value.contains("интернет") || value.contains("данн")) ->
                    openSystemPanel(this, "internet")
                value.contains("яркост") || value.contains("экран") ->
                    openSystemPanel(this, "display")
                value.contains("громкост") || value.contains("звук") ->
                    openSystemPanel(this, "sound")
                value.contains("геолокац") || value.contains("местоположен") || value.contains("gps") ->
                    openSystemPanel(this, "location")
                value.contains("настройк") -> {
                    startActivity(Intent(android.provider.Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                    "Открываю настройки Android."
                }
                value.contains("браузер") || value == "интернет" -> {
                    startActivity(Intent(Intent.ACTION_VIEW, android.net.Uri.parse("https://www.google.com")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                    "Открываю браузер."
                }
                value.contains("камер") -> {
                    startActivity(Intent("android.media.action.IMAGE_CAPTURE").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                    "Запускаю камеру."
                }
                value.startsWith("открой ") || value.startsWith("запусти ") || value.startsWith("зайди в ") || value.startsWith("включи ") ->
                    launchInstalledApp(this, command) ?: "Не нашёл такое приложение."
                value.contains("помощь") || value.contains("что ты умеешь") ->
                    "Я слушаю обращение «Джарвис». Могу запускать приложения, открывать настройки и управлять экраном, если включена служба специальных возможностей."
                else -> null
            }
        } catch (_: Exception) {
            "Не удалось выполнить эту команду. Проверьте разрешения Android."
        }
    }

    private fun askAi(message: String) {
        val endpoint = getSharedPreferences("jarvis_settings", Context.MODE_PRIVATE)
            .getString("ai_endpoint", "https://jarvis-ai-1-vqhx.onrender.com/api/chat")
            ?.takeIf { it.startsWith("https://", true) }
            ?: "https://jarvis-ai-1-vqhx.onrender.com/api/chat"
        val token = try {
            val masterKey = MasterKey.Builder(this).setKeyScheme(MasterKey.KeyScheme.AES256_GCM).build()
            EncryptedSharedPreferences.create(
                this, "jarvis_secure_settings", masterKey,
                EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
            ).getString("access_token", "").orEmpty()
        } catch (_: Exception) { "" }

        Thread {
            var reply = "Не удалось связаться с ИИ-сервером. Проверь интернет."
            var connection: HttpURLConnection? = null
            try {
                val conn = (URL(endpoint).openConnection() as HttpURLConnection).apply {
                    requestMethod = "POST"
                    connectTimeout = 20000
                    readTimeout = 30000
                    doOutput = true
                    setRequestProperty("Content-Type", "application/json; charset=utf-8")
                    setRequestProperty("Accept", "application/json")
                    if (token.isNotBlank()) setRequestProperty("Authorization", "Bearer $token")
                }
                connection = conn
                val payload = JSONObject().put("message", message).put("history", JSONArray()).toString()
                conn.outputStream.use { it.write(payload.toByteArray(Charsets.UTF_8)) }
                val code = conn.responseCode
                val stream = if (code in 200..299) conn.inputStream else conn.errorStream
                val body = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
                if (code in 200..299) reply = JSONObject(body).optString("reply").ifBlank { reply }
                else reply = "ИИ-сервер вернул ошибку HTTP $code."
            } catch (_: Exception) {
                // Keep the safe fallback reply.
            } finally {
                connection?.disconnect()
            }
            handler.post {
                if (!stopping) {
                    speak(reply)
                    processing = false
                    startRecognition(1800L)
                }
            }
        }.start()
    }

    private fun speak(message: String) {
        if (ttsReady) {
            tts?.speak(message, TextToSpeech.QUEUE_FLUSH, null, "jarvis_background_reply")
        }
    }

    override fun onDestroy() {
        stopping = true
        handler.removeCallbacksAndMessages(null)
        recognizer?.cancel()
        recognizer?.destroy()
        recognizer = null
        tts?.stop()
        tts?.shutdown()
        tts = null
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        const val ACTION_START = "com.jarvis.ai.action.START_VOICE"
        const val ACTION_STOP = "com.jarvis.ai.action.STOP_VOICE"
        private const val CHANNEL_ID = "jarvis_voice_channel"
        private const val NOTIFICATION_ID = 7102
    }
}
