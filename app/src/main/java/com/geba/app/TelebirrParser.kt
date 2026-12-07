package com.geba.app

data class Parsed(val name: String, val amount: Double, val txId: String)

/** Tolerant parser. TUNE the regexes against a real 127 "money received" message. */
object TelebirrParser {
    private val opts = setOf(RegexOption.IGNORE_CASE)
    private val num = """([0-9][0-9,]*(?:\.[0-9]+)?)"""
    private val amountRxs = listOf(
        Regex("""(?:ETB|Birr|ብር)\s*$num""", opts),
        Regex("""$num\s*(?:ETB|Birr|ብር)""", opts)
    )
    private val nameRx = Regex("""from\s+(.+?)(?=\s*[(\[,]|\s+\d{7,}|\s+on\s|\s+at\s|\.\s|$)""", opts)
    private val txRx = Regex("""(?:transaction\s*(?:number|id|no\.?)|txn(?:\s*id)?)\D{0,6}([A-Z0-9]{8,})""", opts)

    fun parse(body: String): Parsed? {
        val isReceive = body.contains("received", true) || body.contains("ተቀብ")
        if (!isReceive) return null            // ignore "sent/paid/airtime" messages
        val amount = amountRxs.firstNotNullOfOrNull { it.find(body) }
            ?.groupValues?.get(1)?.replace(",", "")?.toDoubleOrNull() ?: return null
        val name = nameRx.find(body)?.groupValues?.get(1)?.trim()?.take(40)?.takeIf { it.isNotEmpty() } ?: "Unknown"
        val tx = txRx.find(body)?.groupValues?.get(1) ?: "hash:" + body.hashCode()
        return Parsed(name, amount, tx)
    }
}
