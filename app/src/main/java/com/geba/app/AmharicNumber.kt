package com.geba.app

/** Numbers as Amharic words, so the Amharic voice reads "ሃያ ብር" instead of guessing at digits. */
object AmharicNumber {
    private val ones = arrayOf("", "አንድ", "ሁለት", "ሶስት", "አራት", "አምስት", "ስድስት", "ሰባት", "ስምንት", "ዘጠኝ")
    private val tens = arrayOf("", "አስር", "ሃያ", "ሰላሳ", "አርባ", "ሃምሳ", "ስልሳ", "ሰባ", "ሰማንያ", "ዘጠና")

    private fun below100(n: Int): String = when {
        n == 0 -> ""
        n < 10 -> ones[n]
        n < 20 -> if (n == 10) "አስር" else "አስራ " + ones[n - 10]
        else -> (tens[n / 10] + " " + ones[n % 10]).trim()
    }

    private fun below1000(n: Int): String {
        val h = n / 100
        val head = when (h) { 0 -> ""; 1 -> "መቶ"; else -> ones[h] + " መቶ" }
        return (head + " " + below100(n % 100)).trim()
    }

    /** 0 up to 999,999. Larger numbers are returned as digits. */
    fun words(n: Long): String {
        if (n < 0 || n >= 1_000_000) return n.toString()
        if (n == 0L) return "ዜሮ"
        val th = (n / 1000).toInt()
        val rest = (n % 1000).toInt()
        val head = when {
            th == 0 -> ""
            th == 1 -> "አንድ ሺህ"
            else -> below1000(th) + " ሺህ"
        }
        return (head + " " + below1000(rest)).trim()
    }

    /** "15.50" -> "አስራ አምስት ብር ከሃምሳ ሳንቲም" */
    fun birr(amount: Double): String {
        val cents = Math.round(amount * 100)
        val b = cents / 100
        val c = (cents % 100).toInt()
        return words(b) + " ብር" + (if (c != 0) " ከ" + words(c.toLong()) + " ሳንቲም" else "")
    }
}
