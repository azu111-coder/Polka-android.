package com.polka.app.voice

data class ParsedAddCommand(
    val itemName: String,
    val quantity: Double,
    val unit: String,
    val zone: String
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
        "шт", "штука", "штуки", "штук",
        "упаковка", "упаковки", "упаковок",
        "бутылка", "бутылки", "бутылок",
        "банка", "банки", "банок",
        "пачка", "пачки", "пачек",
        "кг", "килограмм", "килограмма", "г", "грамм",
        "л", "литр", "литра", "мл"
    )

    fun parseAddCommand(recognizedText: String): ParsedAddCommand? {
        val text = recognizedText.lowercase()
            .replace("ё", "е")
            .replace(Regex("[.!?,]"), " ")
            .trim()

        val match = Regex(
            "^добавь\\s+(?:(\\d+(?:[,.]\\d+)?|один|одна|одно|два|две|три|четыре|пять|шесть|семь|восемь|девять|десять)\\s+)?(.+?)\\s+в\\s+(холодильник|аптечку|ванную|гараж)$"
        ).matchEntire(text) ?: return null

        val quantityToken = match.groupValues[1]
        val productPhrase = match.groupValues[2].trim()
        val zoneWord = match.groupValues[3]

        val quantity = when {
            quantityToken.isBlank() -> 1.0
            quantityToken in numberWords -> numberWords.getValue(quantityToken)
            else -> quantityToken.replace(',', '.').toDoubleOrNull() ?: return null
        }

        val words = productPhrase.split(Regex("\\s+"))
        val unitIndex = words.indexOfFirst { it in units }
        val unit = if (unitIndex >= 0) words[unitIndex] else "шт."
        val name = if (unitIndex >= 0) {
            (words.take(unitIndex) + words.drop(unitIndex + 1)).joinToString(" ")
        } else {
            productPhrase
        }.trim()

        if (name.isBlank() || quantity <= 0.0) return null

        val zone = when (zoneWord) {
            "холодильник" -> "Холодильник"
            "аптечку" -> "Аптечка"
            "ванную" -> "Ванная"
            "гараж" -> "Гараж"
            else -> return null
        }

        return ParsedAddCommand(name, quantity, unit, zone)
    }
}
