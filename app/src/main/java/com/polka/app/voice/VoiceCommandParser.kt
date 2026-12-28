package com.polka.app.voice

data class ParsedAddCommand(
    val itemName: String,
    val quantity: Double,
    val unit: String,
    val zone: String?,
    val totalPrice: Double? = null
)

object VoiceCommandParser {
    private val numberWords = mapOf(
        "один" to 1.0, "одна" to 1.0, "одно" to 1.0,
        "два" to 2.0, "две" to 2.0, "три" to 3.0,
        "четыре" to 4.0, "пять" to 5.0, "шесть" to 6.0,
        "семь" to 7.0, "восемь" to 8.0, "девять" to 9.0,
        "десять" to 10.0
    )
    private val spokenPrices = mapOf(
        "сто" to 100.0, "двести" to 200.0, "триста" to 300.0, "четыреста" to 400.0,
        "пятьсот" to 500.0, "шестьсот" to 600.0, "семьсот" to 700.0,
        "восемьсот" to 800.0, "девятьсот" to 900.0,
        "тысяча" to 1000.0, "тысячу" to 1000.0, "тысячи" to 2000.0
    )
    private val units = setOf(
        "шт", "штука", "штуки", "штук", "упаковка", "упаковки", "упаковок",
        "бутылка", "бутылки", "бутылок", "банка", "банки", "банок",
        "пачка", "пачки", "пачек", "кг", "килограмм", "килограмма",
        "г", "грамм", "л", "литр", "литра", "мл"
    )

    fun parseAddCommand(recognizedText: String): ParsedAddCommand? {
        var text = recognizedText.lowercase().replace("ё", "е")
            .replace(Regex("[.!?]"), " ").trim()
        if (!text.startsWith("добавь ")) return null
        text = text.removePrefix("добавь ").trim()

        var price: Double? = null
        val priceMatch = Regex("(?:,?\\s*)(?:за\\s+)?([0-9]+(?:[,.][0-9]{1,2})?|сто|двести|триста|четыреста|пятьсот|шестьсот|семьсот|восемьсот|девятьсот|тысяча|тысячу|тысячи)\\s*(?:рублей|рубля|рубль|руб|р)\\s*$").find(text)
        if (priceMatch != null) {
            val priceToken = priceMatch.groupValues[1]
            price = spokenPrices[priceToken] ?: priceToken.replace(',', '.').toDoubleOrNull()
            if (price == null || price < 0.0) return null
            text = text.substring(0, priceMatch.range.first).trim().trimEnd(',', ' ')
        }

        val zoneMatch = Regex("\\s+в\\s+(холодильник|аптечку|ванную|гараж)$").find(text)
        val zone = zoneMatch?.groupValues?.get(1)?.let {
            when (it) {
                "холодильник" -> "Холодильник"
                "аптечку" -> "Аптечка"
                "ванную" -> "Ванная"
                "гараж" -> "Гараж"
                else -> null
            }
        }
        if (zoneMatch != null) text = text.substring(0, zoneMatch.range.first).trim()

        val quantityMatch = Regex("^(\\d+(?:[,.]\\d+)?|один|одна|одно|два|две|три|четыре|пять|шесть|семь|восемь|девять|десять)\\s+(.+)$").matchEntire(text)
        val quantity = if (quantityMatch == null) 1.0 else {
            val token = quantityMatch.groupValues[1]
            if (token in numberWords) numberWords.getValue(token)
            else token.replace(',', '.').toDoubleOrNull() ?: return null
        }
        val productPhrase = quantityMatch?.groupValues?.get(2) ?: text
        val words = productPhrase.split(Regex("\\s+"))
        val unitIndex = words.indexOfFirst { it in units }
        val unit = if (unitIndex >= 0) words[unitIndex] else "шт."
        val name = if (unitIndex >= 0) {
            (words.take(unitIndex) + words.drop(unitIndex + 1)).joinToString(" ")
        } else productPhrase

        if (name.isBlank() || quantity <= 0.0) return null
        return ParsedAddCommand(name.trim(), quantity, unit, zone, price)
    }
}
