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

    private val linkRx = Regex("""https?://[^\s]*(?:ethiotelecom\.et|leul\.et)/[^\s]*""", opts)
    private val linkCodeRx = Regex("""(?:receipt/(?:view\?transactionno=)?|transactionno=|reference=)([A-Z0-9]{8,24})""", opts)

    /** The receipt link in a telebirr message, if there is one. */
    fun receiptLink(body: String): String? = linkRx.find(body)?.value?.trimEnd('.', ',', ')', ';')

    /** The crew's own payment confirmation (anything that is not a "received" message): the transaction number, from the text or from the receipt link. */
    fun sentTx(body: String): String? {
        if (body.contains("received", true)) return null
        txRx.find(body)?.groupValues?.get(1)?.let { return it.uppercase() }
        return receiptLink(body)?.let { linkCodeRx.find(it)?.groupValues?.get(1)?.uppercase() }
    }

    private val toRx = Regex("""\(\s*\d{3,4}\*{2,}(\d{4})\s*\)""")

    /** Last 4 digits of the number a "you transferred" message was sent to, e.g. "(2519****4719)" -> "4719". null if not shown. */
    fun sentTo(body: String): String? = toRx.find(body)?.groupValues?.get(1)

    /** What the crew pasted: a transaction number or the whole receipt link. */
    fun anyCode(s: String): String = linkCodeRx.find(s)?.groupValues?.get(1)?.uppercase() ?: s.trim().uppercase()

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
