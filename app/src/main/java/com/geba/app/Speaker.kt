package com.geba.app

import android.content.Context
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

/** Speaks payments. In Amharic mode it uses the phone's Amharic voice and reads numbers as Amharic words.
 *  If the phone has no Amharic voice it falls back to English (Settings shows how to install the voice). */
class Speaker(ctx: Context) {
    @Volatile var amharic = false; private set
    @Volatile private var ready = false
    private class Item(val text: String, val am: Boolean, val onDone: () -> Unit)
    private val queue = ArrayDeque<Item>()
    private val done = ConcurrentHashMap<String, () -> Unit>()
    private var tts: TextToSpeech? = null

    init {
        tts = TextToSpeech(ctx.applicationContext) { status ->
            if (status != TextToSpeech.SUCCESS) return@TextToSpeech
            val r = tts?.setLanguage(Locale("am", "ET"))
            amharic = r != TextToSpeech.LANG_MISSING_DATA && r != TextToSpeech.LANG_NOT_SUPPORTED
            tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(id: String?) {}
                override fun onDone(id: String?) { done.remove(id)?.invoke() }
                @Deprecated("") override fun onError(id: String?) { done.remove(id)?.invoke() }
            })
            synchronized(this) { ready = true; while (queue.isNotEmpty()) queue.removeFirst().let { speak(it) } }
        }
    }

    fun payment(name: String, amount: Double, onDone: () -> Unit = {}) {
        if (Lang.am && amharic) say(AmharicNumber.birr(amount) + " ገብቷል, " + name, true, onDone)
        else say(Stats.money(amount) + " birr received from " + name, false, onDone)
    }

    /** Speaks the Amharic text if Amharic is chosen and the voice exists, else the English text. */
    fun speakLocalized(am: String, en: String, onDone: () -> Unit = {}) =
        if (Lang.am && amharic) say(am, true, onDone) else say(en, false, onDone)

    fun say(text: String, am: Boolean = false, onDone: () -> Unit = {}) = synchronized(this) {
        val item = Item(text, am, onDone)
        if (ready) speak(item) else queue.addLast(item)
    }

    private fun speak(item: Item) {
        val id = System.nanoTime().toString()
        done[id] = item.onDone
        tts?.setLanguage(if (item.am) Locale("am", "ET") else Locale.ENGLISH)
        tts?.speak(item.text, TextToSpeech.QUEUE_ADD, null, id)
    }
}
