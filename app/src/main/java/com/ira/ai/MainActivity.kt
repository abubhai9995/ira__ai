package com.ira.ai

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.speech.*
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import java.util.Locale
import kotlin.concurrent.thread

class MainActivity : ComponentActivity() {
    private val db by lazy { Db(this) }
    private val prefs by lazy { getSharedPreferences("ira", MODE_PRIVATE) }
    private lateinit var tts: TextToSpeech
    private var recognizer: SpeechRecognizer? = null
    private var chat by mutableStateOf(listOf<Row>())
    private var memory by mutableStateOf(listOf<Row>())
    private var status by mutableStateOf("Ready")
    private var level by mutableFloatStateOf(0f)
    private var error by mutableStateOf("")
    private var suggestion by mutableStateOf("")
    private var voiceMode by mutableStateOf(false)
    private val askMic = registerForActivityResult(ActivityResultContracts.RequestPermission()) {
        if (it) listen() else error = "Microphone permission is needed for voice. You can still type."
    }

    private fun get(k: String, d: String = "") = prefs.getString(k, d)!!
    private fun put(k: String, v: String) = prefs.edit().putString(k, v).apply()
    private fun refresh() { chat = db.all("chat"); memory = db.all("memory") }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        tts = TextToSpeech(this) { if (it != TextToSpeech.SUCCESS) error = "Text-to-speech is unavailable." }
        tts.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(id: String?) {}
            override fun onDone(id: String?) = runOnUiThread { status = "Ready"; if (voiceMode) listen() }
            @Deprecated("Deprecated in Java")
            override fun onError(id: String?) = runOnUiThread { status = "Ready" }
        })
        refresh()
        setContent {
            MaterialTheme(darkColorScheme(primary = Rose, secondary = Cyan, background = Night, surface = Night)) { App() }
        }
    }

    override fun onStop() { super.onStop(); voiceMode = false; recognizer?.cancel(); tts.stop(); if (status != "Thinking") status = "Ready" }
    override fun onDestroy() { recognizer?.destroy(); tts.shutdown(); super.onDestroy() }

    private fun listen() {
        if (status == "Thinking") return
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED)
            return askMic.launch(Manifest.permission.RECORD_AUDIO)
        if (!SpeechRecognizer.isRecognitionAvailable(this)) { error = "No speech recognition service on this phone."; return }
        tts.stop(); recognizer?.destroy()
        recognizer = SpeechRecognizer.createSpeechRecognizer(this).apply {
            setRecognitionListener(object : RecognitionListener {
                override fun onResults(r: Bundle) {
                    status = "Ready"
                    r.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()?.let { send(it) }
                }
                override fun onError(e: Int) { status = "Ready"; voiceMode = false; error = "Didn't catch that (code $e). Tap Talk." }
                override fun onRmsChanged(v: Float) { level = (v / 10f).coerceIn(0f, 1f) }
                override fun onReadyForSpeech(p: Bundle?) { status = "Listening" }
                override fun onBeginningOfSpeech() {}
                override fun onBufferReceived(b: ByteArray?) {}
                override fun onEndOfSpeech() {}
                override fun onPartialResults(p: Bundle?) {}
                override fun onEvent(t: Int, p: Bundle?) {}
            })
            startListening(Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                .putExtra(RecognizerIntent.EXTRA_LANGUAGE, get("lang", "hi-IN")))
        }
    }

    private fun send(text: String) {
        if (text.isBlank() || status == "Thinking") return
        db.add("chat", "user", text.trim()); refresh()
        status = "Thinking"; error = ""
        val url = get("url"); val token = get("token"); val history = chat
        val mem = if (prefs.getBoolean("useMemory", true)) memory else emptyList()
        thread {
            val result = runCatching { askIra(url, token, history, mem) }
            runOnUiThread {
                status = "Ready"
                result.onSuccess { (reply, m) ->
                    db.add("chat", "model", reply); refresh()
                    if (prefs.getBoolean("useMemory", true)) suggestion = m
                    speak(reply)
                }.onFailure { error = it.message ?: "Request failed"; voiceMode = false }
            }
        }
    }

    private fun speak(text: String) {
        if (isDestroyed || !lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.STARTED)) return
        val hindi = text.any { it in '\u0900'..'\u097F' }
        tts.language = Locale.forLanguageTag(if (hindi) "hi-IN" else "en-IN")
        tts.voices?.firstOrNull { it.name == get("voice_${tts.voice?.locale?.language}") }?.let { tts.voice = it }
        tts.setPitch(1.15f); tts.setSpeechRate(prefs.getFloat("rate", 1f))
        val p = Bundle().apply { putFloat(TextToSpeech.Engine.KEY_PARAM_VOLUME, prefs.getFloat("volume", 1f)) }
        status = "Speaking"
        if (tts.speak(text, TextToSpeech.QUEUE_FLUSH, p, "ira") != TextToSpeech.SUCCESS) status = "Ready"
    }

    /** Switches to the next installed voice. Android does not report voice gender, so the user picks by ear. */
    private fun nextVoice(tag: String) {
        val loc = Locale.forLanguageTag(tag)
        val list = tts.voices?.filter { it.locale.language == loc.language }?.sortedBy { it.name }.orEmpty()
        if (list.isEmpty()) { error = "Install $tag voice data in Android text-to-speech settings."; return }
        val next = list[(list.indexOfFirst { it.name == get("voice_${loc.language}") } + 1) % list.size]
        put("voice_${loc.language}", next.name)
        speak(if (loc.language == "hi") "नमस्ते, मैं इरा हूँ" else "Hi, I am Ira")
    }

    @Composable
    private fun App() {
        var tab by remember { mutableIntStateOf(0) }
        Scaffold(bottomBar = {
            NavigationBar { listOf("Chat", "Memory", "Settings").forEachIndexed { i, n ->
                NavigationBarItem(tab == i, { tab = i }, icon = {}, label = { Text(n) }) } }
        }) { pad ->
            Column(Modifier.padding(pad).imePadding().padding(horizontal = 16.dp).fillMaxSize()) {
                if (error.isNotEmpty()) TextButton({ error = "" }) { Text("$error  (dismiss)") }
                when (tab) { 0 -> Chat(); 1 -> Memories(); else -> Settings() }
            }
        }
        if (suggestion.isNotBlank()) AlertDialog(
            onDismissRequest = { suggestion = "" },
            title = { Text("Should IRA remember this?") }, text = { Text(suggestion) },
            confirmButton = { TextButton({ db.add("memory", "memory", suggestion); suggestion = ""; refresh() }) { Text("Remember") } },
            dismissButton = { TextButton({ suggestion = "" }) { Text("Don't save") } })
    }

    @Composable
    private fun ColumnScope.Chat() {
        var input by remember { mutableStateOf("") }
        Avatar(status, level, Modifier.fillMaxWidth().weight(.8f))
        Text("IRA: $status", color = Cyan)
        LazyColumn(Modifier.weight(1f), reverseLayout = true) {
            items(chat.asReversed()) { Text((if (it.role == "user") "You: " else "IRA: ") + it.text, Modifier.padding(vertical = 6.dp)) }
        }
        OutlinedTextField(input, { input = it }, Modifier.fillMaxWidth(), placeholder = { Text("Message IRA") })
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button({ send(input); input = "" }, enabled = status != "Thinking") { Text("Send") }
            OutlinedButton({ listen() }) { Text("🎤 Talk") }
            FilterChip(voiceMode, { voiceMode = !voiceMode; if (voiceMode) listen() else recognizer?.cancel() }, { Text("Voice mode") })
        }
    }

    @Composable
    private fun ColumnScope.Memories() {
        var input by remember { mutableStateOf("") }
        var editing by remember { mutableStateOf<Long?>(null) }
        OutlinedTextField(input, { input = it }, Modifier.fillMaxWidth(), label = { Text("Preference or important date") })
        Button({
            if (input.isNotBlank()) {
                editing?.let { db.edit(it, input) } ?: db.add("memory", "memory", input)
                input = ""; editing = null; refresh()
            }
        }) { Text(if (editing == null) "Save memory" else "Save changes") }
        if (memory.isEmpty()) Text("No memories yet. Add one above.")
        LazyColumn(Modifier.weight(1f)) {
            items(memory) { m ->
                Text(m.text)
                Row {
                    TextButton({ input = m.text; editing = m.id }) { Text("Edit") }
                    TextButton({ db.delete("memory", m.id); editing = null; input = ""; refresh() }) { Text("Delete") }
                }
            }
        }
    }

    @Composable
    private fun ColumnScope.Settings() {
        var url by remember { mutableStateOf(get("url", "http://127.0.0.1:8787")) }
        var token by remember { mutableStateOf(get("token")) }
        var lang by remember { mutableStateOf(get("lang", "hi-IN")) }
        var rate by remember { mutableFloatStateOf(prefs.getFloat("rate", 1f)) }
        var volume by remember { mutableFloatStateOf(prefs.getFloat("volume", 1f)) }
        var use by remember { mutableStateOf(prefs.getBoolean("useMemory", true)) }
        var confirm by remember { mutableStateOf(false) }
        LaunchedEffect(Unit) { put("url", url) }
        LazyColumn(Modifier.weight(1f)) { item {
            OutlinedTextField(url, { url = it; put("url", it) }, label = { Text("Server URL") })
            OutlinedTextField(token, { token = it; put("token", it) }, label = { Text("App token") },
                visualTransformation = PasswordVisualTransformation())
            TextButton({ lang = if (lang == "hi-IN") "en-IN" else "hi-IN"; put("lang", lang) }) { Text("Listening language: $lang (change)") }
            Text("Voice speed"); Slider(rate, { rate = it; prefs.edit().putFloat("rate", it).apply() }, valueRange = .5f..1.5f)
            Text("Voice volume"); Slider(volume, { volume = it; prefs.edit().putFloat("volume", it).apply() })
            TextButton({ nextVoice("hi-IN") }) { Text("Try next Hindi voice") }
            TextButton({ nextVoice("en-IN") }) { Text("Try next English voice") }
            Row { Switch(use, { use = it; prefs.edit().putBoolean("useMemory", it).apply() }); Text("  Use and suggest memories") }
            TextButton({ if (confirm) { db.delete("chat"); db.delete("memory"); refresh() }; confirm = !confirm }) {
                Text(if (confirm) "Tap again to erase everything" else "Erase chats and memories") }
        } }
    }
}
