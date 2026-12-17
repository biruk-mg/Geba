package com.geba.app

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.provider.Telephony
import java.util.concurrent.atomic.AtomicBoolean

class SmsReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        if (intent.action != Telephony.Sms.Intents.SMS_RECEIVED_ACTION) return
        val msgs = Telephony.Sms.Intents.getMessagesFromIntent(intent) ?: return
        if (msgs.isEmpty() || msgs[0].originatingAddress?.trim() != "127") return
        val body = msgs.joinToString("") { it.messageBody ?: "" }
        val app = ctx.applicationContext as GebaApp
        val parsed = TelebirrParser.parse(body)
        if (parsed == null) {
            // Not a "received" message. If this crew is on the payment screen, it may be their own payment confirmation: keep only its code.
            if (app.license.collectorKey == null && app.license.payArmed()) {
                val to = TelebirrParser.sentTo(body); val mine = app.license.payLast4
                if (to != null && mine != null && to != mine) return // this payment went to somebody else, not to you
                TelebirrParser.sentTx(body)?.let { app.license.pendingLink = TelebirrParser.receiptLink(body); app.license.pendingTx = it }
            }
            return
        }
        val ckey = app.license.collectorKey
        if (ckey != null) { // collector phone: save first, send when the server answers; never announce or lock
            if (!parsed.txId.startsWith("hash:")) {
                PaymentQueue.add(ctx.applicationContext, parsed)
                PaymentQueue.schedule(ctx.applicationContext)
            }
            return
        }
        if (app.license.locked()) return // plan ended: stay silent
        if (!app.store.add(parsed)) return

        val pending = goAsync()
        val finished = AtomicBoolean(false)
        val finish = { if (finished.compareAndSet(false, true)) pending.finish() }
        app.speaker.payment(parsed.name, parsed.amount) { finish() }
        Equb.announceIfDone(app) // says it once when the equb ring is full
        Handler(Looper.getMainLooper()).postDelayed({ finish() }, 8000) // safety timeout
    }
}
