package ru.foden.candyquest

import android.annotation.SuppressLint
import android.app.Activity
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.speech.tts.Voice
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.webkit.WebViewClient
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale

class MainActivity : Activity(), TextToSpeech.OnInitListener {
    private lateinit var webView: WebView
    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private var engineMessage = "Подключение к Google Speech Services…"

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        tts = TextToSpeech(this, this, "com.google.android.tts")

        webView = WebView(this)
        setContentView(webView)
        webView.settings.javaScriptEnabled = true
        webView.settings.domStorageEnabled = true
        webView.settings.allowFileAccess = true
        webView.webChromeClient = WebChromeClient()
        webView.webViewClient = WebViewClient()
        webView.addJavascriptInterface(AndroidTtsBridge(), "AndroidTTS")
        webView.loadUrl("file:///android_asset/index.html")
    }

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            val result = tts?.setLanguage(Locale("ru", "RU"))
            ttsReady = result != TextToSpeech.LANG_MISSING_DATA &&
                    result != TextToSpeech.LANG_NOT_SUPPORTED
            engineMessage = if (ttsReady) {
                "Движок: Google Speech Services. Русский язык доступен."
            } else {
                "Google Speech Services запущен, но русский голос не установлен. Установи русский язык в настройках Служб речи Google."
            }
        } else {
            ttsReady = false
            engineMessage = "Не удалось запустить Google Speech Services. Проверь, что приложение «Службы речи Google» установлено и обновлено."
        }
        if (::webView.isInitialized) {
            webView.post {
                webView.evaluateJavascript("if(window.refreshVoiceList){refreshVoiceList();}", null)
            }
        }
    }

    private inner class AndroidTtsBridge {
        @JavascriptInterface
        fun getEngineStatus(): String = engineMessage

        @JavascriptInterface
        fun getVoicesJson(): String {
            val arr = JSONArray()
            if (!ttsReady) return arr.toString()
            val voices = tts?.voices ?: emptySet<Voice>()
            voices.filter { it.locale.language.equals("ru", true) }
                .sortedBy { it.name }
                .forEach { voice ->
                    val item = JSONObject()
                    item.put("name", voice.name)
                    item.put("lang", voice.locale.toLanguageTag())
                    item.put("default", voice.name == tts?.defaultVoice?.name)
                    item.put("gender", inferGender(voice.name))
                    arr.put(item)
                }
            return arr.toString()
        }

        @JavascriptInterface
        fun speak(text: String, voiceName: String, rate: Float): Boolean {
            if (!ttsReady) return false
            val engine = tts ?: return false
            val chosen = engine.voices?.firstOrNull {
                it.name == voiceName && it.locale.language.equals("ru", true)
            } ?: engine.voices?.firstOrNull { it.locale.language.equals("ru", true) }
            if (chosen != null) engine.voice = chosen
            engine.setSpeechRate(rate.coerceIn(0.65f, 1.25f))
            engine.setPitch(0.95f)
            engine.speak(text, TextToSpeech.QUEUE_FLUSH, null, "candyquest-${System.currentTimeMillis()}")
            return true
        }

        @JavascriptInterface
        fun stop() {
            tts?.stop()
        }
    }

    private fun inferGender(name: String): String {
        val n = name.lowercase(Locale.ROOT)
        return when {
            listOf("female", "woman", "alena", "milena", "victoria", "katya", "irina").any { n.contains(it) } -> "female"
            listOf("male", "man", "dmitri", "dmitry", "yuri", "alexander", "pavel").any { n.contains(it) } -> "male"
            else -> "unknown"
        }
    }

    override fun onDestroy() {
        webView.destroy()
        tts?.stop()
        tts?.shutdown()
        super.onDestroy()
    }
}
