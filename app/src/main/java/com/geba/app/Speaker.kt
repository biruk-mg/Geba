package com.geba.app

import android.content.Context
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

/** Speaks payments. Uses Amharic TTS if the phone has it, else English.
 *  If Amharic TTS is missing on cheap phones, replace with recorded audio clips. */
class Speaker(ctx: Context) {
    @Volatile var amharic = false; private set
    @Volatile private var ready = false
    private val queue = ArrayDeque<Pair<String, () -> Unit>>()
    private val done = ConcurrentHashMap<String, () -> Unit>()
    private var tts: TextToSpeech? = null

    init {
        tts = TextToSpeech(ctx.applicationContext) { status ->
            if (status != TextToSpeech.SUCCESS) return@TextToSpeech
            val r = tts?.setLanguage(Locale("am", "ET"))
            amharic = r != TextToSpeech.LANG_MISSING_DATA && r != TextToSpeech.LANG_NOT_SUPPORTED
            if (!amharic) tts?.setLanguage(Locale.ENGLISH)
            tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(id: String?) {}
                override fun onDone(id: String?) { done.remove(id)?.invoke() }
                @Deprecated("") override fun onError(id: String?) { done.remove(id)?.invoke() }
            })
            synchronized(this) { ready = true; while (queue.isNotEmpty()) queue.removeFirst().let { speak(it.first, it.second) } }
        }
    }

    fun payment(name: String, amount: Double, onDone: () -> Unit = {}) {
        val a = if (amount % 1.0 == 0.0) amount.toLong().toString() else "%.2f".format(amount)
        say(if (amharic) "$a ብር ገብቷል, $name" else "$a birr received from $name", onDone)
    }

    fun say(text: String, onDone: () -> Unit = {}) = synchronized(this) {
        if (ready) speak(text, onDone) else queue.addLast(text to onDone)
    }

    private fun speak(text: String, onDone: () -> Unit) {
        val id = System.nanoTime().toString()
        done[id] = onDone
        tts?.speak(text, TextToSpeech.QUEUE_ADD, null, id)
    }
}
