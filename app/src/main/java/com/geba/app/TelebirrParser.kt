package com.geba.app

data class Parsed(val name: String, val amount: Double, val txId: String)

/** Written against two real 127 messages (bank -> telebirr, telebirr -> telebirr). */
object TelebirrParser {
    private val opts = setOf(RegexOption.IGNORE_CASE)
    private val num = """([0-9][0-9,]*(?:\.[0-9]+)?)"""
    private val amountRxs = listOf(
        Regex("""received\s+(?:ETB|Birr|ብር)\s*$num""", opts),
        Regex("""(?:ETB|Birr|ብር)\s*$num""", opts),
        Regex("""$num\s*(?:ETB|Birr|ብር)""", opts)
    )
    // name = text after "from", up to "(", "," , "to your", "on <date>", a long number, or the next sentence
    private val nameRx = Regex("""from\s+(.{1,60}?)(?=\s*[(\[,]|\s+to\s+your|\s+on\s+\d|\s+\d{7,}|\.\s+(?:your|thank|current|balance)|\s*$)""", opts)
    private val txRx = Regex("""transaction\s*(?:number|id|no\.?)(?:\s+is\b)?\s*:?\s*([A-Z0-9]{8,})""", opts)

    /** The crew's own payment confirmation (anything that is not a "received" message): only the transaction number is taken. */
    fun sentTx(body: String): String? =
        if (body.contains("received", true)) null else txRx.find(body)?.groupValues?.get(1)?.uppercase()

    fun parse(body: String): Parsed? {
        val isReceive = body.contains("received", true) || body.contains("ተቀብ")
        if (!isReceive) return null            // ignore "sent/paid/airtime" messages
        val amount = amountRxs.firstNotNullOfOrNull { it.find(body) }
            ?.groupValues?.get(1)?.replace(",", "")?.toDoubleOrNull() ?: return null
        val name = nameRx.find(body)?.groupValues?.get(1)?.trim()?.take(40)?.takeIf { it.isNotEmpty() } ?: "Unknown"
        val tx = txRx.find(body)?.groupValues?.get(1)?.uppercase() ?: "hash:" + body.hashCode()
        return Parsed(name, amount, tx)
    }
}
