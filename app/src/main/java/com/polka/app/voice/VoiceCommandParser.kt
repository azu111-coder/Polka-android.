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
        val priceMatch = Regex("(?:,?\\s*)(?:за\\s+)?([0-9]+(?:[,.][0-9]{1,2})?)\\s*(?:рублей|рубля|рубль|руб|р)\\s*$").find(text)
        if (priceMatch != null) {
            price = priceMatch.groupValues[1].replace(',', '.').toDoubleOrNull()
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
