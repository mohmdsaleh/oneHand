package com.appname.onehand.core.overlay

import android.app.Activity
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.speech.RecognizerIntent
import android.speech.tts.TextToSpeech
import android.widget.Toast
import java.io.File
import java.util.Locale

/**
 * What the editor window needs an activity for: asking another app to change the text, listening to speech and
 * saving a file where the user picks. A window of a service cannot get results back; this see-through screen can.
 */
internal object EditorBridge {
    var hide: ((Boolean) -> Unit)? = null
    var result: ((String) -> Unit)? = null

    fun process(context: Context, app: ComponentName, text: String, done: (String) -> Unit) {
        result = done
        start(context) { putExtra(JOB, "process").putExtra("app", app).putExtra("text", text) }
    }

    /** [language] like "ar" or "en"; empty leaves it to the phone. */
    fun dictate(context: Context, language: String, done: (String) -> Unit) {
        result = done
        start(context) { putExtra(JOB, "speak").putExtra("language", language) }
    }

    fun save(context: Context, file: File, mime: String) {
        result = null
        start(context) { putExtra(JOB, "save").putExtra("path", file.path).putExtra("mime", mime) }
    }

    private fun start(context: Context, extras: Intent.() -> Unit) {
        val intent = Intent(context, EditorBridgeActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        intent.extras()
        runCatching { context.startActivity(intent) }
    }

    const val JOB = "job"
}

class EditorBridgeActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        EditorBridge.hide?.invoke(true)
        if (savedInstanceState != null) return
        val next = when (intent?.getStringExtra(EditorBridge.JOB)) {
            "process" -> Intent(Intent.ACTION_PROCESS_TEXT).setType("text/plain")
                .putExtra(Intent.EXTRA_PROCESS_TEXT, intent.getStringExtra("text"))
                .putExtra(Intent.EXTRA_PROCESS_TEXT_READONLY, false)
                .setComponent(@Suppress("DEPRECATION") intent.getParcelableExtra("app"))
            "speak" -> Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                .also { i ->
                    intent.getStringExtra("language")?.takeIf { it.isNotEmpty() }?.let { i.putExtra(RecognizerIntent.EXTRA_LANGUAGE, it) }
                }
            "save" -> Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
                .setType(intent.getStringExtra("mime"))
                .putExtra(Intent.EXTRA_TITLE, File(intent.getStringExtra("path").orEmpty()).name.removePrefix("export-"))
            else -> null
        }
        if (next == null) { finish(); return }
        runCatching { startActivityForResult(next, 1) }.onFailure {
            Toast.makeText(applicationContext, R.string.editor_no_app, Toast.LENGTH_SHORT).show()
            finish()
        }
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (resultCode == RESULT_OK && data != null) {
            when (intent?.getStringExtra(EditorBridge.JOB)) {
                "process" -> data.getCharSequenceExtra(Intent.EXTRA_PROCESS_TEXT)?.let { EditorBridge.result?.invoke(it.toString()) }
                "speak" -> data.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()?.let { EditorBridge.result?.invoke(it) }
                "save" -> data.data?.let { target ->
                    val ok = runCatching {
                        contentResolver.openOutputStream(target)!!.use { out -> File(intent.getStringExtra("path")!!).inputStream().use { it.copyTo(out) } }
                    }.isSuccess
                    Toast.makeText(applicationContext, if (ok) R.string.editor_saved else R.string.snip_failed, Toast.LENGTH_SHORT).show()
                }
            }
        }
        finish()
    }

    override fun onDestroy() {
        if (isFinishing) {
            EditorBridge.result = null
            EditorBridge.hide?.invoke(false)
        }
        super.onDestroy()
    }
}

/** Reads text aloud with the phone's own voice. */
internal class Speaker(private val context: Context) {
    private var engine: TextToSpeech? = null
    private var ready = false
    private var waiting = ""

    fun speak(text: String) {
        waiting = text
        if (ready) { say(); return }
        if (engine != null) return
        engine = TextToSpeech(context.applicationContext) { status ->
            ready = status == TextToSpeech.SUCCESS
            if (ready) say() else Toast.makeText(context, R.string.editor_no_voice, Toast.LENGTH_SHORT).show()
        }
    }

    private fun say() {
        val tts = engine ?: return
        val arabic = waiting.count { it in '\u0621'..'\u064A' } > waiting.count { it in 'a'..'z' || it in 'A'..'Z' }
        tts.language = if (arabic) Locale("ar") else Locale.getDefault().takeIf { it.language != "ar" } ?: Locale.US
        tts.stop()
        // The engine takes a limited length at a time.
        waiting.chunked(3500).forEachIndexed { i, part ->
            tts.speak(part, if (i == 0) TextToSpeech.QUEUE_FLUSH else TextToSpeech.QUEUE_ADD, null, "onehand$i")
        }
    }

    fun stop() {
        waiting = ""
        engine?.stop()
    }

    fun close() {
        engine?.shutdown()
        engine = null
        ready = false
    }
}
